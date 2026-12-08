package app.patchlab.music.aidj;

import android.content.Context;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Central AI DJ Intelligence 2.0 Agentic Orchestrator.
 * Executes the complete loop:
 *   OBSERVE -> ANALYZE -> PLAN -> DECIDE -> VALIDATE -> EXECUTE -> LEARN
 * Keeps heavy LLM/InnerTube/TTS work strictly off the Android main thread,
 * uses cooperative token cancellation, and spawns zero threads while disabled.
 */
public final class DjOrchestrator {

    private static final String TAG = "PatchLabAIDJ.Orch";

    private final Context appContext;
    private final DjStateMachine stateMachine;
    private final DjContextEngine contextEngine;
    private final ListeningProfileEngine profileEngine;
    private final DjMemoryEngine memoryEngine;
    private final MusicRecommendationEngine recommendationEngine;
    private final PlaybackQueueController queueController;
    private final FeedbackLearningEngine feedbackEngine;
    private final LlmProviderManager llmManager;
    private final VoiceProviderManager voiceManager;
    private final DjDecisionEngine decisionEngine;
    private final DjCacheManager cacheManager;
    private final DjAudioEngine audioEngine;
    private final DjAudioMixer audioMixer;

    private ExecutorService workerPool;
    private ScheduledExecutorService timerPool;
    private volatile ScheduledFuture<?> pendingSpeakTask;
    private final AtomicLong activeRunToken = new AtomicLong(0L);
    private final AtomicBoolean cycleInFlight = new AtomicBoolean(false);

    public DjOrchestrator(
            Context appContext,
            DjStateMachine stateMachine,
            DjContextEngine contextEngine,
            ListeningProfileEngine profileEngine,
            DjMemoryEngine memoryEngine,
            MusicRecommendationEngine recommendationEngine,
            PlaybackQueueController queueController,
            FeedbackLearningEngine feedbackEngine,
            LlmProviderManager llmManager,
            VoiceProviderManager voiceManager,
            DjDecisionEngine decisionEngine,
            DjCacheManager cacheManager,
            DjAudioEngine audioEngine,
            DjAudioMixer audioMixer
    ) {
        this.appContext = appContext;
        this.stateMachine = stateMachine;
        this.contextEngine = contextEngine;
        this.profileEngine = profileEngine;
        this.memoryEngine = memoryEngine;
        this.recommendationEngine = recommendationEngine;
        this.queueController = queueController;
        this.feedbackEngine = feedbackEngine;
        this.llmManager = llmManager;
        this.voiceManager = voiceManager;
        this.decisionEngine = decisionEngine;
        this.cacheManager = cacheManager;
        this.audioEngine = audioEngine;
        this.audioMixer = audioMixer;
    }

    private synchronized ExecutorService ensureWorkerPool() {
        if (workerPool == null || workerPool.isShutdown()) {
            workerPool = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "PatchLabAIDJ-Orchestrator");
                t.setDaemon(true);
                return t;
            });
        }
        return workerPool;
    }

    private synchronized ScheduledExecutorService ensureTimerPool() {
        if (timerPool == null || timerPool.isShutdown()) {
            timerPool = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "PatchLabAIDJ-Timer");
                t.setDaemon(true);
                return t;
            });
        }
        return timerPool;
    }

    public void runDiagnosticAsync(Runnable task) {
        if (task == null) return;
        ensureWorkerPool().execute(task);
    }

    public void onTrackChanged(DjContextEngine.ContextSnapshot snap) {
        if (!DjSettings.isEnabled() || snap == null || snap.current == null) return;
        cancelSpeechNow();
        decisionEngine.onTrackStarted(snap.current);
        memoryEngine.recordTrackPlayed(snap.current, false);

        boolean speechAllowed = decisionEngine.isSpeechAllowedNow(snap, contextEngine.getRapidSkipCount(), false);
        boolean needsReplan = decisionEngine.shouldReplanQueue(queueController.size(), false);
        if (!speechAllowed && !needsReplan) {
            stateMachine.transition(DjStateMachine.State.IDLE, "music_flow_silent");
            return;
        }
        runCycleAsync("track_changed", speechAllowed, false, null, null);
    }

    public void onPlaybackStateChanged(DjContextEngine.ContextSnapshot snap) {
        if (!DjSettings.isEnabled() || snap == null) return;
        if (!contextEngine.isPlaying() && stateMachine.isSpeakingOrDucking()) {
            cancelSpeechNow();
        }
    }

    public void requestReplanAsync(String triggerReason) {
        if (!DjSettings.isEnabled()) return;
        runCycleAsync(triggerReason, false, true, null, null);
    }

    public void triggerOnDemandIntervention(DjCore.TextCallback cb) {
        if (!DjSettings.isEnabled()) {
            if (cb != null) cb.onResult(false, "Activa AI DJ primero.");
            return;
        }
        runCycleAsync("on_demand", true, false, null, cb);
    }

    public void startCustomAiSession(String prompt, DjCore.TextCallback cb) {
        String clean = DjSecurity.sanitizeMetadata(prompt, 260);
        if (clean.isEmpty()) {
            if (cb != null) cb.onResult(false, "Escribe una descripción para la sesión.");
            return;
        }
        DjSettings.setMusicMode(DjSettings.MusicMode.CUSTOM_AI_SESSION);
        DjSettings.setCustomSessionPrompt(clean);
        memoryEngine.recordMoodShift("custom:" + clean.substring(0, Math.min(32, clean.length())));
        runCycleAsync("custom_ai_session", DjSettings.getFrequency() != DjSettings.Frequency.SILENT, true, clean, cb);
    }

    public void cancelSpeechNow() {
        long token = activeRunToken.incrementAndGet();
        stateMachine.bumpToken();
        ScheduledFuture<?> f = pendingSpeakTask;
        pendingSpeakTask = null;
        if (f != null) f.cancel(true);
        audioEngine.stopImmediately();
        audioMixer.restoreImmediately();
        if (stateMachine.getState() != DjStateMachine.State.DISABLED) {
            stateMachine.transition(DjStateMachine.State.IDLE, "cancelled_" + token);
        }
        DjDiagnostics.recordCancelled();
    }

    public void resetSession() {
        cancelSpeechNow();
        decisionEngine.resetSession();
        queueController.clear();
        feedbackEngine.resetSessionFeedback();
        memoryEngine.resetSession();
    }

    public synchronized void shutdown() {
        cancelSpeechNow();
        if (workerPool != null) {
            workerPool.shutdownNow();
            workerPool = null;
        }
        if (timerPool != null) {
            timerPool.shutdownNow();
            timerPool = null;
        }
        stateMachine.transition(DjStateMachine.State.DISABLED, "disabled");
    }

    private void runCycleAsync(
            String triggerReason,
            boolean speechAllowed,
            boolean forceReplan,
            String customPrompt,
            DjCore.TextCallback callback
    ) {
        if (!cycleInFlight.compareAndSet(false, true)) {
            if (callback != null) callback.onResult(false, "Ya hay una evaluación del AI DJ en curso.");
            return;
        }
        final long token = activeRunToken.incrementAndGet();
        ensureWorkerPool().execute(() -> {
            try {
                executeAgenticCycle(token, triggerReason, speechAllowed, forceReplan, customPrompt, callback);
            } catch (Throwable t) {
                Log.w(TAG, "Cycle error: " + t.getClass().getSimpleName());
                DjDiagnostics.recordError("Orchestrator: " + t.getClass().getSimpleName());
                if (callback != null) callback.onResult(false, "Error del agente: " + t.getClass().getSimpleName());
            } finally {
                cycleInFlight.set(false);
            }
        });
    }

    private void executeAgenticCycle(
            long token,
            String triggerReason,
            boolean speechAllowed,
            boolean forceReplan,
            String customPrompt,
            DjCore.TextCallback callback
    ) {
        // 1. OBSERVE
        DjContextEngine.ContextSnapshot snap = contextEngine.snapshot();
        DjSettings.MusicMode mode = DjSettings.getMusicMode();
        DjSettings.Mood mood = DjSettings.getSessionMood();
        String activePrompt = (customPrompt != null && !customPrompt.isEmpty())
                ? customPrompt : DjSettings.getCustomSessionPrompt();

        // 2. RETRIEVE VERIFIED CANDIDATES (zero hallucinations)
        List<MusicCandidateRetrieval.CandidateTrack> pool = new ArrayList<>();
        if (forceReplan || decisionEngine.shouldReplanQueue(queueController.size(), false)
                || mode == DjSettings.MusicMode.CUSTOM_AI_SESSION) {
            pool = recommendationEngine.buildVerifiedCandidatePool(
                    snap, mode, mood, activePrompt,
                    feedbackEngine.getSessionSteeringHint()
            );
        }
        if (activeRunToken.get() != token) return;

        // 3. ANALYZE + PLAN + DECIDE via AI DJ Brain (with automatic fallback)
        LlmProviderConfig primary = DjSettings.getBrainPrimaryConfig();
        String primaryKey = DjSecurity.resolveBrainApiKey(primary, false);
        LlmProviderConfig fallback = DjSettings.isBrainFallbackEnabled() ? DjSettings.getBrainFallbackConfig() : null;
        String fallbackKey = fallback != null ? DjSecurity.resolveBrainApiKey(fallback, true) : "";

        DjBrainContract.BrainDecision brainDecision = null;
        boolean usedBrain = false;

        boolean brainConfigured = !primary.requiresApiKey || (primaryKey != null && !primaryKey.isEmpty());
        if (brainConfigured && ResourceCostManager.canConsumeBrainRequest()) {
            stateMachine.transition(DjStateMachine.State.GENERATING_SCRIPT, "brain:" + primary.name);
            String sysPrompt = DjBrainContract.resolveSystemPrompt();
            String userPrompt = DjBrainContract.buildUserContextPrompt(
                    snap, profileEngine, memoryEngine, feedbackEngine, pool,
                    triggerReason, speechAllowed, activePrompt
            );

            LlmProviderManager.LlmResult llmRes = llmManager.completeWithFallback(
                    sysPrompt, userPrompt, true, () -> activeRunToken.get() != token
            );
            DjDiagnostics.recordBrainCall(llmRes.providerUsed, llmRes.latencyMs, llmRes.ok,
                    fallback != null && fallback.name.equals(llmRes.providerUsed));

            if (llmRes.ok && activeRunToken.get() == token) {
                usedBrain = true;
                brainDecision = DjBrainContract.parseAndValidate(
                        llmRes.text, pool, memoryEngine.hasGreetedInSession()
                );

                // Bounded 1-shot JSON repair if invalid
                if (!brainDecision.valid) {
                    String repairPrompt = DjBrainContract.buildRepairPrompt(llmRes.text, brainDecision.error, pool);
                    LlmProviderManager.LlmResult repRes = llmManager.completeWithFallback(
                            sysPrompt, repairPrompt, true, () -> activeRunToken.get() != token
                    );
                    if (repRes.ok) {
                        brainDecision = DjBrainContract.parseAndValidate(
                                repRes.text, pool, memoryEngine.hasGreetedInSession()
                        );
                    }
                }
            } else if (!llmRes.ok) {
                DjDiagnostics.recordError("Brain " + llmRes.providerUsed + ": " + llmRes.errorMessage);
            }
        }

        if (activeRunToken.get() != token) return;

        // 4. VALIDATE QUEUE CANDIDATES & UPDATE PLANNED BLOCK (never invent tracks!)
        List<MusicCandidateRetrieval.CandidateTrack> validatedBlock = new ArrayList<>();
        if (brainDecision != null && brainDecision.valid && !brainDecision.queueCandidateIds.isEmpty()) {
            validatedBlock = recommendationEngine.validateSelectedCandidates(brainDecision.queueCandidateIds, pool);
        }
        if (validatedBlock.isEmpty() && !pool.isEmpty()) {
            // Deterministic local hybrid fallback when LLM was skipped/unavailable/empty
            validatedBlock = recommendationEngine.recommendLocally(pool, mode, 6);
        }
        if (!validatedBlock.isEmpty()) {
            queueController.replacePlannedBlock(validatedBlock);
            decisionEngine.recordReplanCompleted();
        }

        // 5. VALIDATE SPEECH WITH SEMANTIC ANTI-REPETITION DETECTOR
        boolean willSpeak = speechAllowed && brainDecision != null && brainDecision.valid
                && brainDecision.shouldSpeak && !brainDecision.script.isEmpty();
        String finalScript = willSpeak ? brainDecision.script : "";

        if (willSpeak) {
            List<String> recentScripts = memoryEngine.getRecentScripts(16);
            SemanticRepetitionDetector.Evaluation repEval = SemanticRepetitionDetector.evaluate(finalScript, recentScripts);
            if (!repEval.accepted) {
                DjDiagnostics.recordRepetitionBlocked(repEval.reason);
                // Allow at most 1 regeneration; if still repetitive, stay silent!
                String regenPrompt = DjBrainContract.buildAntiRepetitionRegenPrompt(finalScript, repEval.reason, recentScripts);
                LlmProviderManager.LlmResult regenRes = llmManager.completeWithFallback(
                        DjBrainContract.resolveSystemPrompt(), regenPrompt, true, () -> activeRunToken.get() != token
                );
                willSpeak = false;
                finalScript = "";
                if (regenRes.ok) {
                    DjBrainContract.BrainDecision regenDec = DjBrainContract.parseAndValidate(
                            regenRes.text, pool, memoryEngine.hasGreetedInSession()
                    );
                    if (regenDec.valid && regenDec.shouldSpeak && !regenDec.script.isEmpty()) {
                        SemanticRepetitionDetector.Evaluation ev2 = SemanticRepetitionDetector.evaluate(regenDec.script, recentScripts);
                        if (ev2.accepted) {
                            willSpeak = true;
                            finalScript = regenDec.script;
                            brainDecision = regenDec;
                        } else {
                            DjDiagnostics.recordRepetitionBlocked("regen_" + ev2.reason);
                        }
                    }
                }
            }
        }

        if (activeRunToken.get() != token) return;

        // 6. EXECUTE: Synthesize via Motor B (Voice Engine) & Mix with Smooth Ducking
        if (willSpeak && !finalScript.isEmpty()) {
            boolean played = synthesizeAndScheduleSpeech(token, finalScript, brainDecision, snap);
            if (callback != null) {
                callback.onResult(played, played
                        ? "AI DJ en vivo (" + queueController.size() + " pistas verificadas en bloque)"
                        : "Bloque musical listo (" + queueController.size() + " pistas), voz no reproducida");
            }
        } else {
            stateMachine.transition(DjStateMachine.State.IDLE, usedBrain ? "brain_chose_silence" : "local_plan_ready");
            if (callback != null) {
                String msg = !validatedBlock.isEmpty()
                        ? "Sesión curada: " + validatedBlock.size() + " pistas reales verificadas"
                        : (usedBrain ? "El AI DJ decidió mantener el flujo musical en silencio"
                                : "Configura tu proveedor AI Brain para generar intervenciones inteligentes");
                callback.onResult(true, msg);
            }
        }
    }

    private boolean synthesizeAndScheduleSpeech(
            long token,
            String script,
            DjBrainContract.BrainDecision decision,
            DjContextEngine.ContextSnapshot snap
    ) {
        stateMachine.transition(DjStateMachine.State.GENERATING_AUDIO, "voice:" + DjSettings.getVoiceProvider().name());
        String cacheKey = DjCacheManager.buildCacheKey(
                DjSettings.getTtsModel(),
                DjSettings.getVoiceName(),
                DjPersonalityEngine.getStyleHash(),
                snap != null ? snap.resolvedLang : "es",
                script
        );

        byte[] audioBytes = cacheManager.get(cacheKey);
        String mimeType = "audio/wav";
        if (audioBytes != null && audioBytes.length > 64) {
            DjDiagnostics.recordCacheHit();
        } else {
            GeminiTtsClient.TtsResult tts = voiceManager.synthesize(
                    script,
                    DjPersonalityEngine.resolveSpeechMetadataStyle(),
                    DjPersonalityEngine.getActiveVoice(),
                    () -> activeRunToken.get() != token
            );
            if (!tts.ok || activeRunToken.get() != token) {
                if (!tts.ok) DjDiagnostics.recordError("Voice: " + tts.errorMessage);
                stateMachine.transition(DjStateMachine.State.IDLE, "tts_failed");
                return false;
            }
            audioBytes = tts.audioBytes;
            mimeType = tts.mimeType != null ? tts.mimeType : "audio/wav";
            cacheManager.put(cacheKey, audioBytes);
            DjDiagnostics.recordGenerated(tts.latencyMs, audioBytes.length, script);
            ResourceCostManager.recordTtsAudioSeconds(decision.estimatedDurationSeconds);
        }

        if (activeRunToken.get() != token) return false;
        stateMachine.transition(DjStateMachine.State.AUDIO_READY, "prefetched");

        final byte[] finalAudio = audioBytes;
        final String finalMime = mimeType;
        final float duckLevel = (float) Math.min(DjSettings.getMusicDuckLevel(), decision.duckingLevel);
        final String artistMentioned = (snap != null && snap.current != null) ? snap.current.artist : "";
        final boolean isGreeting = !memoryEngine.hasGreetedInSession() && DjBrainContract.looksLikeGreeting(script);

        // Schedule cleanly at brief intro window (or immediately if on-demand)
        long delayMs = computeTransitionDelayMs(snap);
        pendingSpeakTask = ensureTimerPool().schedule(() -> {
            if (activeRunToken.get() != token || !DjSettings.isEnabled()) return;
            try {
                stateMachine.transition(DjStateMachine.State.DUCKING, "fade_in");
                audioMixer.duckForSpeech(duckLevel, DjSettings.getDuckFadeInMs(), () -> activeRunToken.get() != token);
                if (activeRunToken.get() != token) {
                    audioMixer.restoreImmediately();
                    return;
                }
                stateMachine.transition(DjStateMachine.State.SPEAKING, "voice_active");
                boolean ok = audioEngine.play(finalAudio, finalMime, DjSettings.getDjVoiceVolume(),
                        () -> activeRunToken.get() != token);
                if (ok) {
                    DjDiagnostics.recordPlayed();
                    decisionEngine.recordInterventionPlayed(decision.nextMinTracks, decision.nextMinMinutes);
                    memoryEngine.recordIntervention(script, decision.sessionMood, artistMentioned, isGreeting);
                    if (decision.sessionMood != null && !decision.sessionMood.isEmpty()) {
                        memoryEngine.recordMoodShift(decision.sessionMood);
                    }
                }
            } finally {
                stateMachine.transition(DjStateMachine.State.RESTORING_VOLUME, "fade_out");
                audioMixer.restoreAfterSpeech(DjSettings.getDuckFadeOutMs());
                if (stateMachine.getState() != DjStateMachine.State.DISABLED) {
                    stateMachine.transition(DjStateMachine.State.IDLE, "done");
                }
            }
        }, delayMs, TimeUnit.MILLISECONDS);
        return true;
    }

    private static long computeTransitionDelayMs(DjContextEngine.ContextSnapshot snap) {
        if (snap == null || snap.current == null) return 300L;
        DjSettings.TransitionMode tm = DjSettings.getTransitionMode();
        if (tm == DjSettings.TransitionMode.SOFT_OVERLAY) {
            return snap.positionMs < 5_000L ? 400L : 150L;
        }
        return 300L;
    }
}
