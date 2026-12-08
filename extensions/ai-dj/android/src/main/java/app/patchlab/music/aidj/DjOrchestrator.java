package app.patchlab.music.aidj;

import android.content.Context;
import android.util.Log;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Central AI DJ Intelligence 2.1 Agentic Orchestrator.
 * - Latest-wins execution (never silently drops new track transitions while a previous call is finishing)
 * - 650ms track-change debounce to absorb partial metadata bursts & rapid skips cleanly
 * - Non-blocking InnerTube candidate retrieval on a separate background pool (never stalls speech)
 * - Buffering-safe playback state handling (only cancels on explicit PAUSED / STOPPED / ERROR)
 * - Anticipated pre-generation (~26s before track end) into an instant zero-latency transition slot
 */
public final class DjOrchestrator {

    private static final String TAG = "PatchLabAIDJ.Orch";
    private static final long TRACK_DEBOUNCE_MS = 650L;
    private static final long PREFETCH_LEAD_MS = 26_000L;

    private static final class PrefetchedClip {
        final String targetTrackKey;
        final String script;
        final byte[] audioBytes;
        final String mimeType;
        final DjBrainContract.BrainDecision decision;
        final long createdMs;

        PrefetchedClip(String targetTrackKey, String script, byte[] audioBytes, String mimeType, DjBrainContract.BrainDecision decision) {
            this.targetTrackKey = targetTrackKey;
            this.script = script;
            this.audioBytes = audioBytes;
            this.mimeType = mimeType;
            this.decision = decision;
            this.createdMs = System.currentTimeMillis();
        }

        boolean isFreshFor(String trackKey) {
            return trackKey != null && trackKey.equals(targetTrackKey)
                    && audioBytes != null && audioBytes.length > 64
                    && (System.currentTimeMillis() - createdMs) < 5 * 60_000L;
        }
    }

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

    private ExecutorService speechPool;
    private ExecutorService backgroundPool;
    private ScheduledExecutorService timerPool;
    private volatile ScheduledFuture<?> pendingDebounceTask;
    private volatile ScheduledFuture<?> pendingSpeakTask;
    private volatile ScheduledFuture<?> pendingPrefetchTimer;

    private final AtomicLong activeRunToken = new AtomicLong(0L);
    private final AtomicReference<PrefetchedClip> prefetchedNext = new AtomicReference<>(null);
    private volatile String lastPrefetchedForKey = "";
    private volatile String activeSpeechTrackKey = "";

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

    private synchronized ExecutorService ensureSpeechPool() {
        if (speechPool == null || speechPool.isShutdown()) {
            speechPool = Executors.newFixedThreadPool(2, r -> {
                Thread t = new Thread(r, "PatchLabAIDJ-Speech");
                t.setDaemon(true);
                return t;
            });
        }
        return speechPool;
    }

    private synchronized ExecutorService ensureBackgroundPool() {
        if (backgroundPool == null || backgroundPool.isShutdown()) {
            backgroundPool = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "PatchLabAIDJ-Bg");
                t.setDaemon(true);
                return t;
            });
        }
        return backgroundPool;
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
        ensureBackgroundPool().execute(task);
    }

    public void onTrackChanged(DjContextEngine.ContextSnapshot snap) {
        if (!DjSettings.isEnabled() || snap == null || snap.current == null) return;
        String incomingKey = snap.current.identityKey();
        if (incomingKey.equals(activeSpeechTrackKey) && stateMachine.isSpeakingOrDucking()) {
            return;
        }
        DjDiagnostics.recordMetadataEvent(snap.current.toString());

        cancelSpeechNow();
        activeSpeechTrackKey = incomingKey;
        decisionEngine.onTrackStarted(snap.current);
        memoryEngine.recordTrackPlayed(snap.current, false);

        scheduleNextTrackPrefetch(snap);

        boolean speechAllowed = decisionEngine.isSpeechAllowedNow(snap, contextEngine.getRapidSkipCount(), false);
        String gateReason = decisionEngine.getLastGateReason();
        boolean needsReplan = decisionEngine.shouldReplanQueue(queueController.size(), false);

        if (needsReplan) {
            runReplanBackgroundAsync("auto_replan", null);
        }

        if (!speechAllowed) {
            DjDiagnostics.logEvent("En silencio (" + gateReason + ")");
            stateMachine.transition(DjStateMachine.State.IDLE, "music_flow_silent");
            return;
        }

        PrefetchedClip ready = prefetchedNext.get();
        if (ready != null && ready.isFreshFor(incomingKey)) {
            prefetchedNext.set(null);
            DjDiagnostics.recordPrefetchHit();
            DjDiagnostics.logEvent("Transición pre-generada lista (0 ms)");
            final long token = activeRunToken.incrementAndGet();
            scheduleAudioPlayback(token, ready.script, ready.audioBytes, ready.mimeType, ready.decision, snap, 250L);
            return;
        }

        final long token = activeRunToken.incrementAndGet();
        final boolean mustSpeak = decisionEngine.shouldStronglySpeak("track_changed");
        final String trigger = mustSpeak ? "track_changed_speak" : "track_changed";
        ScheduledFuture<?> prevDeb = pendingDebounceTask;
        if (prevDeb != null) prevDeb.cancel(false);

        pendingDebounceTask = ensureTimerPool().schedule(() -> {
            if (activeRunToken.get() != token || !DjSettings.isEnabled()) return;
            ensureSpeechPool().execute(() -> {
                try {
                    executeSpeechCycle(token, trigger, true, null, null);
                } catch (Throwable t) {
                    Log.w(TAG, "Speech cycle error: " + t.getClass().getSimpleName());
                    DjDiagnostics.recordError("Orchestrator: " + t.getClass().getSimpleName());
                }
            });
        }, TRACK_DEBOUNCE_MS, TimeUnit.MILLISECONDS);
    }

    public void onPlaybackStateChanged(DjContextEngine.ContextSnapshot snap) {
        if (!DjSettings.isEnabled() || snap == null) return;
        if (contextEngine.isExplicitlyPausedOrStopped() && stateMachine.isSpeakingOrDucking()) {
            DjDiagnostics.logEvent("Reproducción pausada — restaurando volumen");
            cancelSpeechNow();
            return;
        }
        if (contextEngine.isPlaying() && snap.current != null && snap.next != null && snap.current.durationMs >= 35_000L) {
            long remaining = snap.current.durationMs - snap.positionMs;
            if (remaining > 5_000L && remaining <= PREFETCH_LEAD_MS) {
                triggerPrefetchForNextTrack(snap);
            }
        }
    }

    private void scheduleNextTrackPrefetch(DjContextEngine.ContextSnapshot snap) {
        ScheduledFuture<?> prev = pendingPrefetchTimer;
        if (prev != null) prev.cancel(false);
        if (snap == null || snap.current == null || snap.next == null) return;
        if (snap.current.durationMs < 40_000L) return;
        long waitMs = Math.max(5_000L, snap.current.durationMs - PREFETCH_LEAD_MS);
        final String expectedCurrentKey = snap.current.identityKey();
        pendingPrefetchTimer = ensureTimerPool().schedule(() -> {
            if (!DjSettings.isEnabled()) return;
            DjContextEngine.ContextSnapshot liveSnap = contextEngine.snapshot();
            if (liveSnap != null && liveSnap.current != null
                    && expectedCurrentKey.equals(liveSnap.current.identityKey())
                    && liveSnap.next != null && contextEngine.isPlaying()) {
                triggerPrefetchForNextTrack(liveSnap);
            }
        }, waitMs, TimeUnit.MILLISECONDS);
    }

    private void triggerPrefetchForNextTrack(DjContextEngine.ContextSnapshot snap) {
        if (snap == null || snap.next == null || !snap.next.isValid()) return;
        final String nextKey = snap.next.identityKey();
        if (nextKey.equals(lastPrefetchedForKey)) return;
        if (!ResourceCostManager.canConsumeBrainRequest()) return;
        if (!hasBrainOrVoiceConfigured()) return;
        lastPrefetchedForKey = nextKey;

        ensureBackgroundPool().execute(() -> {
            try {
                DjDiagnostics.logEvent("Pre-generando transición para: " + snap.next.title);
                String sysPrompt = DjBrainContract.resolveSystemPrompt(true);
                String userPrompt = DjBrainContract.buildUserContextPrompt(
                        snap, profileEngine, memoryEngine, feedbackEngine, null,
                        "prefetch_next", true, DjSettings.getCustomSessionPrompt()
                );
                LlmProviderManager.LlmResult llmRes = llmManager.completeWithFallback(
                        sysPrompt, userPrompt, true, () -> !DjSettings.isEnabled()
                );
                DjDiagnostics.recordBrainCall(llmRes.providerUsed, llmRes.latencyMs, llmRes.ok, false);
                if (!llmRes.ok) return;

                DjBrainContract.BrainDecision dec = DjBrainContract.parseAndValidate(
                        llmRes.text, null, memoryEngine.hasGreetedInSession()
                );
                if (!dec.valid || dec.script.isEmpty()) return;

                List<String> recent = memoryEngine.getRecentScripts(16);
                if (!SemanticRepetitionDetector.evaluate(dec.script, recent).accepted) return;

                GeminiTtsClient.TtsResult tts = voiceManager.synthesize(
                        dec.script,
                        DjPersonalityEngine.resolveSpeechMetadataStyle(),
                        DjPersonalityEngine.getActiveVoice(),
                        () -> !DjSettings.isEnabled()
                );
                if (!tts.ok || tts.audioBytes == null || tts.audioBytes.length <= 64) return;
                String mime = tts.mimeType != null ? tts.mimeType : "audio/wav";
                prefetchedNext.set(new PrefetchedClip(nextKey, dec.script, tts.audioBytes, mime, dec));
                DjDiagnostics.recordGenerated(tts.latencyMs, tts.audioBytes.length, dec.script);
                DjDiagnostics.logEvent("Pre-generación lista (" + tts.latencyMs + " ms) para " + snap.next.title);
            } catch (Throwable ignored) {}
        });
    }

    public void requestReplanAsync(String triggerReason) {
        if (!DjSettings.isEnabled()) return;
        runReplanBackgroundAsync(triggerReason, null);
    }

    public void triggerOnDemandIntervention(DjCore.TextCallback cb) {
        if (!DjSettings.isEnabled()) {
            DjCore.get().setEnabled(true);
        }
        cancelSpeechNow();
        final long token = activeRunToken.incrementAndGet();
        ensureSpeechPool().execute(() -> {
            try {
                executeSpeechCycle(token, "on_demand", true, null, cb);
            } catch (Throwable t) {
                Log.w(TAG, "On-demand error: " + t.getClass().getSimpleName());
                DjDiagnostics.recordError("OnDemand: " + t.getClass().getSimpleName());
                if (cb != null) cb.onResult(false, "Error del agente: " + t.getClass().getSimpleName());
            }
        });
    }

    public void startCustomAiSession(String prompt, DjCore.TextCallback cb) {
        String clean = DjSecurity.sanitizeMetadata(prompt, 260);
        if (clean.isEmpty()) {
            if (cb != null) cb.onResult(false, "Escribe una descripción para la sesión.");
            return;
        }
        if (!DjSettings.isEnabled()) {
            DjCore.get().setEnabled(true);
        }
        DjSettings.setMusicMode(DjSettings.MusicMode.CUSTOM_AI_SESSION);
        DjSettings.setCustomSessionPrompt(clean);
        memoryEngine.recordMoodShift("custom:" + clean.substring(0, Math.min(32, clean.length())));
        runReplanBackgroundAsync("custom_ai_session", clean);
        if (DjSettings.getFrequency() != DjSettings.Frequency.SILENT) {
            cancelSpeechNow();
            final long token = activeRunToken.incrementAndGet();
            ensureSpeechPool().execute(() -> {
                try {
                    executeSpeechCycle(token, "on_demand", true, clean, cb);
                } catch (Throwable t) {
                    if (cb != null) cb.onResult(false, "Error: " + t.getClass().getSimpleName());
                }
            });
        } else if (cb != null) {
            cb.onResult(true, "Sesión AI guardada y curando cola en segundo plano.");
        }
    }

    public void cancelSpeechNow() {
        long token = activeRunToken.incrementAndGet();
        stateMachine.bumpToken();
        ScheduledFuture<?> deb = pendingDebounceTask;
        pendingDebounceTask = null;
        if (deb != null) deb.cancel(false);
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
        prefetchedNext.set(null);
        lastPrefetchedForKey = "";
        activeSpeechTrackKey = "";
        decisionEngine.resetSession();
        queueController.clear();
        feedbackEngine.resetSessionFeedback();
        memoryEngine.resetSession();
    }

    public synchronized void shutdown() {
        cancelSpeechNow();
        ScheduledFuture<?> pf = pendingPrefetchTimer;
        pendingPrefetchTimer = null;
        if (pf != null) pf.cancel(false);
        if (speechPool != null) {
            speechPool.shutdownNow();
            speechPool = null;
        }
        if (backgroundPool != null) {
            backgroundPool.shutdownNow();
            backgroundPool = null;
        }
        if (timerPool != null) {
            timerPool.shutdownNow();
            timerPool = null;
        }
        stateMachine.transition(DjStateMachine.State.DISABLED, "disabled");
    }

    private boolean hasBrainOrVoiceConfigured() {
        LlmProviderConfig primary = DjSettings.getBrainPrimaryConfig();
        String primaryKey = DjSecurity.resolveBrainApiKey(primary, false);
        String voiceFallbackKey = DjSecurity.getSecretInternal(DjSecurity.SLOT_VOICE_KEY);
        return !primary.requiresApiKey
                || (primaryKey != null && !primaryKey.isEmpty())
                || (voiceFallbackKey != null && !voiceFallbackKey.isEmpty());
    }

    private void runReplanBackgroundAsync(final String triggerReason, final String customPrompt) {
        ensureBackgroundPool().execute(() -> {
            try {
                DjContextEngine.ContextSnapshot snap = contextEngine.snapshot();
                DjSettings.MusicMode mode = DjSettings.getMusicMode();
                DjSettings.Mood mood = DjSettings.getSessionMood();
                String activePrompt = (customPrompt != null && !customPrompt.isEmpty())
                        ? customPrompt : DjSettings.getCustomSessionPrompt();
                List<MusicCandidateRetrieval.CandidateTrack> pool = recommendationEngine.buildVerifiedCandidatePool(
                        snap, mode, mood, activePrompt, feedbackEngine.getSessionSteeringHint()
                );
                if (!pool.isEmpty()) {
                    List<MusicCandidateRetrieval.CandidateTrack> block = recommendationEngine.recommendLocally(pool, mode, 6);
                    if (!block.isEmpty()) {
                        queueController.replacePlannedBlock(block);
                        decisionEngine.recordReplanCompleted();
                        DjDiagnostics.logEvent("Cola curada: " + block.size() + " pistas reales");
                    }
                }
            } catch (Throwable ignored) {}
        });
    }

    private void executeSpeechCycle(
            long token,
            String triggerReason,
            boolean speechAllowed,
            String customPrompt,
            DjCore.TextCallback callback
    ) {
        if (activeRunToken.get() != token) return;
        DjContextEngine.ContextSnapshot snap = contextEngine.snapshot();
        String activePrompt = (customPrompt != null && !customPrompt.isEmpty())
                ? customPrompt : DjSettings.getCustomSessionPrompt();

        LlmProviderConfig primary = DjSettings.getBrainPrimaryConfig();
        LlmProviderConfig fallback = DjSettings.isBrainFallbackEnabled() ? DjSettings.getBrainFallbackConfig() : null;
        boolean brainConfigured = hasBrainOrVoiceConfigured();

        if (!brainConfigured) {
            stateMachine.transition(DjStateMachine.State.IDLE, "no_api_key");
            if (callback != null) callback.onResult(false, "Guarda tu API Key en Cerebro y Voz para activar el AI DJ.");
            return;
        }
        if (!ResourceCostManager.canConsumeBrainRequest()) {
            stateMachine.transition(DjStateMachine.State.IDLE, "budget_reached");
            if (callback != null) callback.onResult(false, "Límite diario/horario alcanzado.");
            return;
        }

        stateMachine.transition(DjStateMachine.State.GENERATING_SCRIPT, "brain:" + primary.name);
        DjDiagnostics.logEvent("Cerebro pensando (" + triggerReason + ")...");

        boolean mustSpeak = "on_demand".equals(triggerReason) || "track_changed_speak".equals(triggerReason);
        String sysPrompt = DjBrainContract.resolveSystemPrompt(mustSpeak);
        String userPrompt = DjBrainContract.buildUserContextPrompt(
                snap, profileEngine, memoryEngine, feedbackEngine, null,
                triggerReason, speechAllowed, activePrompt
        );

        LlmProviderManager.LlmResult llmRes = llmManager.completeWithFallback(
                sysPrompt, userPrompt, true, () -> activeRunToken.get() != token
        );
        DjDiagnostics.recordBrainCall(llmRes.providerUsed, llmRes.latencyMs, llmRes.ok,
                fallback != null && fallback.name.equals(llmRes.providerUsed));

        if (activeRunToken.get() != token) return;
        if (!llmRes.ok) {
            DjDiagnostics.recordError("Brain " + llmRes.providerUsed + ": " + llmRes.errorMessage);
            stateMachine.transition(DjStateMachine.State.IDLE, "brain_failed");
            if (callback != null) callback.onResult(false, "El Cerebro no respondió: " + llmRes.errorMessage);
            return;
        }

        DjBrainContract.BrainDecision brainDecision = DjBrainContract.parseAndValidate(
                llmRes.text, null, memoryEngine.hasGreetedInSession()
        );
        if (!brainDecision.valid && mustSpeak) {
            DjBrainContract.BrainDecision salvaged = DjBrainContract.salvagePlainTextScript(llmRes.text);
            if (salvaged.valid) {
                brainDecision = salvaged;
            }
        }
        if (!brainDecision.valid) {
            String repairPrompt = DjBrainContract.buildRepairPrompt(llmRes.text, brainDecision.error, null);
            LlmProviderManager.LlmResult repRes = llmManager.completeWithFallback(
                    sysPrompt, repairPrompt, true, () -> activeRunToken.get() != token
            );
            if (repRes.ok) {
                brainDecision = DjBrainContract.parseAndValidate(
                        repRes.text, null, memoryEngine.hasGreetedInSession()
                );
                if (!brainDecision.valid && mustSpeak) {
                    DjBrainContract.BrainDecision salvaged = DjBrainContract.salvagePlainTextScript(repRes.text);
                    if (salvaged.valid) brainDecision = salvaged;
                }
            }
        }
        if (activeRunToken.get() != token) return;
        boolean willSpeak = speechAllowed && brainDecision != null && brainDecision.valid
                && !brainDecision.script.isEmpty() && (brainDecision.shouldSpeak || mustSpeak);
        String finalScript = willSpeak ? brainDecision.script : "";

        if (willSpeak) {
            DjDiagnostics.logEvent("Cerebro OK (" + llmRes.latencyMs + " ms · " + llmRes.providerUsed + ")");
            List<String> recentScripts = memoryEngine.getRecentScripts(16);
            SemanticRepetitionDetector.Evaluation repEval = SemanticRepetitionDetector.evaluate(finalScript, recentScripts);
            if (!repEval.accepted) {
                DjDiagnostics.recordRepetitionBlocked(repEval.reason);
                String regenPrompt = DjBrainContract.buildAntiRepetitionRegenPrompt(finalScript, repEval.reason, recentScripts);
                LlmProviderManager.LlmResult regenRes = llmManager.completeWithFallback(
                        sysPrompt, regenPrompt, true, () -> activeRunToken.get() != token
                );
                willSpeak = false;
                finalScript = "";
                if (regenRes.ok) {
                    DjBrainContract.BrainDecision regenDec = DjBrainContract.parseAndValidate(
                            regenRes.text, null, memoryEngine.hasGreetedInSession()
                    );
                    if (regenDec.valid && !regenDec.script.isEmpty() && (regenDec.shouldSpeak || mustSpeak)) {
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

        if (willSpeak && !finalScript.isEmpty()) {
            boolean ok = synthesizeAndScheduleSpeech(token, finalScript, brainDecision, snap);
            if (callback != null) {
                callback.onResult(ok, ok
                        ? "Hablando (" + DjSettings.getVoiceName() + "): " + finalScript.substring(0, Math.min(72, finalScript.length()))
                        : "Error en Motor de Voz: " + DjDiagnostics.getLastError());
            }
        } else {
            String why = (brainDecision == null) ? "null"
                    : (!brainDecision.valid ? ("json_err=" + brainDecision.error)
                    : ("dec=" + brainDecision.decision + ",scriptLen=" + brainDecision.script.length()));
            DjDiagnostics.logEvent("Cerebro eligió silencio (" + llmRes.providerUsed + " " + llmRes.latencyMs + "ms · " + why + ")");
            stateMachine.transition(DjStateMachine.State.IDLE, "brain_chose_silence");
            if (callback != null) {
                callback.onResult(true, "El AI DJ dejó correr la música en silencio.");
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
            DjDiagnostics.logEvent("Audio desde caché listo");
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
            DjDiagnostics.logEvent("Voz " + DjSettings.getVoiceName() + " OK (" + tts.latencyMs + " ms, " + (audioBytes.length / 1024) + " KB)");
        }

        if (activeRunToken.get() != token) return false;
        long delayMs = computeTransitionDelayMs(snap);
        scheduleAudioPlayback(token, script, audioBytes, mimeType, decision, snap, delayMs);
        return true;
    }

    private void scheduleAudioPlayback(
            final long token,
            final String script,
            final byte[] finalAudio,
            final String finalMime,
            final DjBrainContract.BrainDecision decision,
            final DjContextEngine.ContextSnapshot snap,
            long delayMs
    ) {
        stateMachine.transition(DjStateMachine.State.AUDIO_READY, "prefetched");
        final float duckLevel = (float) Math.min(DjSettings.getMusicDuckLevel(),
                (decision != null && !Double.isNaN(decision.duckingLevel)) ? decision.duckingLevel : DjSettings.getMusicDuckLevel());
        final String artistMentioned = (snap != null && snap.current != null) ? snap.current.artist : "";
        final boolean isGreeting = !memoryEngine.hasGreetedInSession() && DjBrainContract.looksLikeGreeting(script);

        pendingSpeakTask = ensureTimerPool().schedule(() -> {
            if (activeRunToken.get() != token || !DjSettings.isEnabled()) return;
            try {
                int linked = audioMixer.getActiveTrackCount();
                DjDiagnostics.logEvent("Mezclando: duck " + Math.round(duckLevel * 100) + "% (pistas: " + linked + ")");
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
                    DjDiagnostics.logEvent("Intervención completada — restaurando 100%");
                    decisionEngine.recordInterventionPlayed(
                            decision != null ? decision.nextMinTracks : 2,
                            decision != null ? decision.nextMinMinutes : 1
                    );
                    memoryEngine.recordIntervention(script, decision != null ? decision.sessionMood : "", artistMentioned, isGreeting);
                    if (decision != null && decision.sessionMood != null && !decision.sessionMood.isEmpty()) {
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
    }

    private static long computeTransitionDelayMs(DjContextEngine.ContextSnapshot snap) {
        if (snap == null || snap.current == null) return 200L;
        DjSettings.TransitionMode tm = DjSettings.getTransitionMode();
        if (tm == DjSettings.TransitionMode.SOFT_OVERLAY) {
            return snap.positionMs < 4_000L ? 300L : 150L;
        }
        return 200L;
    }
}
