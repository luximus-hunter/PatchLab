package app.patchlab.music.aidj;

import android.util.Log;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Asynchronous, cancellable prefetch & playback orchestration engine.
 * Prepares upcoming track introductions BEFORE the current song ends, caches valid WAV clips,
 * and immediately cancels/invalidates stale audio on skips, queue edits, or disable.
 * Never blocks the main thread and never pauses music waiting for Gemini.
 */
public final class DjPrefetchEngine {
    private static final String TAG = "PatchLabAiDjPrefetch";

    public static final class PreparedClip {
        public final String targetTrackKey;
        public final String script;
        public final byte[] audioBytes;
        public final String mimeType;
        public final long createdAtMs;

        public PreparedClip(String targetTrackKey, String script, byte[] audioBytes, String mimeType) {
            this.targetTrackKey = targetTrackKey;
            this.script = script;
            this.audioBytes = audioBytes;
            this.mimeType = mimeType;
            this.createdAtMs = System.currentTimeMillis();
        }
    }

    private final DjStateMachine stateMachine;
    private final DjContextEngine contextEngine;
    private final DjScriptGenerator scriptGenerator;
    private final GeminiTtsClient ttsClient;
    private final DjCacheManager cacheManager;
    private final DjAudioEngine audioEngine;
    private final DjAudioMixer audioMixer;
    private final DjScheduler scheduler;

    private final AtomicReference<PreparedClip> prefetchedNext = new AtomicReference<>(null);
    private volatile ExecutorService worker;
    private volatile ScheduledExecutorService timer;

    public DjPrefetchEngine(
            DjStateMachine stateMachine,
            DjContextEngine contextEngine,
            DjScriptGenerator scriptGenerator,
            GeminiTtsClient ttsClient,
            DjCacheManager cacheManager,
            DjAudioEngine audioEngine,
            DjAudioMixer audioMixer,
            DjScheduler scheduler
    ) {
        this.stateMachine = stateMachine;
        this.contextEngine = contextEngine;
        this.scriptGenerator = scriptGenerator;
        this.ttsClient = ttsClient;
        this.cacheManager = cacheManager;
        this.audioEngine = audioEngine;
        this.audioMixer = audioMixer;
        this.scheduler = scheduler;
    }

    private synchronized void ensureExecutors() {
        if (worker == null || worker.isShutdown()) {
            worker = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "PatchLab-AiDj-Worker");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY + 1);
                return t;
            });
        }
        if (timer == null || timer.isShutdown()) {
            timer = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "PatchLab-AiDj-Timer");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY + 1);
                return t;
            });
        }
    }

    public synchronized void shutdown() {
        stateMachine.bumpToken();
        prefetchedNext.set(null);
        audioEngine.stopImmediately();
        audioMixer.restoreImmediately();
        if (worker != null) {
            worker.shutdownNow();
            worker = null;
        }
        if (timer != null) {
            timer.shutdownNow();
            timer = null;
        }
    }

    public void cancelCurrentAndInvalidate() {
        stateMachine.bumpToken();
        audioEngine.stopImmediately();
        audioMixer.restoreImmediately();
        if (DjSettings.isEnabled()) {
            stateMachine.transition(DjStateMachine.State.CANCELLED, "Cambio de pista / cancelación");
            stateMachine.transition(DjStateMachine.State.IDLE, "");
        }
    }

    public void onNewTrackPlaying(DjContextEngine.ContextSnapshot ctx) {
        if (!DjSettings.isEnabled() || ctx == null || ctx.current == null || !ctx.current.isValid()) return;
        ensureExecutors();

        if (stateMachine.isSpeakingOrDucking()) {
            audioEngine.stopImmediately();
            audioMixer.restoreImmediately();
            DjDiagnostics.recordCancelled();
        }
        final long token = stateMachine.bumpToken();
        final String curKey = ctx.current.identityKey();

        PreparedClip ready = prefetchedNext.getAndSet(null);
        if (ready != null && curKey.equals(ready.targetTrackKey) && (System.currentTimeMillis() - ready.createdAtMs) < 600_000L) {
            Log.i(TAG, "Using prefetched clip for " + ctx.current.title);
            stateMachine.transition(DjStateMachine.State.SCHEDULED, "Locución lista para " + ctx.current.title);
            timer.schedule(() -> worker.execute(() -> playPreparedClip(ready, token)), 2200L, TimeUnit.MILLISECONDS);
            schedulePrefetchForNext(ctx, token);
            return;
        }

        DjScheduler.Decision dec = scheduler.evaluateForTrack(ctx, ctx.current, false, contextEngine.getRapidSkipCount());
        if (dec.shouldSpeak) {
            worker.execute(() -> {
                PreparedClip clip = prepareClip(ctx, ctx.current, dec.type, token);
                if (clip != null && stateMachine.isTokenValid(token)) {
                    if (contextEngine.getEstimatedPositionMs() > 22_000L || !contextEngine.isPlaying()) {
                        DjDiagnostics.recordCancelled();
                        stateMachine.transition(DjStateMachine.State.IDLE, "Ventana superada");
                        return;
                    }
                    playPreparedClip(clip, token);
                }
            });
        } else {
            stateMachine.transition(DjStateMachine.State.IDLE, dec.reason);
        }

        schedulePrefetchForNext(ctx, token);
    }

    public void onQueueUpdated(DjContextEngine.ContextSnapshot ctx) {
        if (!DjSettings.isEnabled() || ctx == null || ctx.next == null) return;
        PreparedClip existing = prefetchedNext.get();
        if (existing != null && !existing.targetTrackKey.equals(ctx.next.identityKey())) {
            prefetchedNext.set(null);
        }
        ensureExecutors();
        schedulePrefetchForNext(ctx, stateMachine.currentToken());
    }

    private void schedulePrefetchForNext(DjContextEngine.ContextSnapshot ctx, long token) {
        if (ctx == null || ctx.next == null || !ctx.next.isValid()) return;
        PreparedClip existing = prefetchedNext.get();
        if (existing != null && existing.targetTrackKey.equals(ctx.next.identityKey())) return;

        DjScheduler.Decision nextDec = scheduler.evaluateForTrack(ctx, ctx.next, true, contextEngine.getRapidSkipCount());
        if (!nextDec.shouldSpeak) return;

        timer.schedule(() -> {
            if (!stateMachine.isTokenValid(token)) return;
            if (worker == null || worker.isShutdown()) return;
            worker.execute(() -> {
                if (!stateMachine.isTokenValid(token)) return;
                PreparedClip clip = prepareClip(ctx, ctx.next, nextDec.type, token);
                if (clip != null && stateMachine.isTokenValid(token)) {
                    prefetchedNext.set(clip);
                    stateMachine.transition(DjStateMachine.State.AUDIO_READY, "Próxima lista: " + ctx.next.title);
                    Log.i(TAG, "Prefetched upcoming clip for: " + ctx.next.title);
                }
            });
        }, 10_000L, TimeUnit.MILLISECONDS);
    }

    private PreparedClip prepareClip(
            DjContextEngine.ContextSnapshot ctx,
            DjContextEngine.TrackInfo target,
            DjScriptGenerator.InterventionType type,
            long token
    ) {
        if (!stateMachine.isTokenValid(token)) return null;
        stateMachine.transition(DjStateMachine.State.GENERATING_SCRIPT, target.title);

        String script = scriptGenerator.generateScript(ctx, type, target, () -> !stateMachine.isTokenValid(token));
        if (script == null || script.isEmpty() || !stateMachine.isTokenValid(token)) {
            DjDiagnostics.recordCancelled();
            stateMachine.transition(DjStateMachine.State.IDLE, "");
            return null;
        }

        String model = DjSettings.getTtsModel();
        String voice = DjPersonalityEngine.getActiveVoice();
        String style = DjPersonalityEngine.resolveSpeechMetadataStyle();
        String cacheKey = DjCacheManager.buildCacheKey(model, voice, DjPersonalityEngine.getStyleHash(), ctx.resolvedLang, script);

        byte[] cached = cacheManager.get(cacheKey);
        if (cached != null && cached.length > 1024) {
            DjDiagnostics.recordCacheHit();
            return new PreparedClip(target.identityKey(), script, cached, "audio/wav");
        }

        if (!DjSettings.consumeDailyRequestBudget()) {
            DjDiagnostics.recordError("Límite diario de solicitudes alcanzado");
            stateMachine.transition(DjStateMachine.State.IDLE, "Límite diario");
            return null;
        }

        String apiKey = DjSecurity.getApiKeyInternal();
        if (apiKey == null || apiKey.isEmpty()) {
            stateMachine.transition(DjStateMachine.State.IDLE, "Sin API Key");
            return null;
        }

        stateMachine.transition(DjStateMachine.State.GENERATING_AUDIO, "Charon TTS");
        GeminiTtsClient.TtsResult res = ttsClient.synthesize(
                apiKey, script, style, voice, () -> !stateMachine.isTokenValid(token)
        );
        if (!res.ok || !stateMachine.isTokenValid(token)) {
            if (!stateMachine.isTokenValid(token)) {
                DjDiagnostics.recordCancelled();
                stateMachine.transition(DjStateMachine.State.CANCELLED, "");
            } else {
                DjDiagnostics.recordError(res.errorMessage);
                stateMachine.transition(DjStateMachine.State.ERROR, res.errorMessage);
            }
            return null;
        }

        cacheManager.put(cacheKey, res.audioBytes);
        DjDiagnostics.recordGenerated(res.latencyMs, res.audioBytes.length, script);
        return new PreparedClip(target.identityKey(), script, res.audioBytes, res.mimeType);
    }

    public void playPreparedClip(PreparedClip clip, long token) {
        if (clip == null || !stateMachine.isTokenValid(token)) return;
        try {
            stateMachine.transition(DjStateMachine.State.DUCKING, "Atenuando música");
            audioMixer.duckForSpeech(
                    DjSettings.getMusicDuckLevel(),
                    DjSettings.getDuckFadeInMs(),
                    () -> !stateMachine.isTokenValid(token)
            );
            if (!stateMachine.isTokenValid(token)) {
                DjDiagnostics.recordCancelled();
                return;
            }

            stateMachine.transition(DjStateMachine.State.SPEAKING, "Charon al aire");
            boolean played = audioEngine.play(
                    clip.audioBytes,
                    clip.mimeType,
                    DjSettings.getDjVoiceVolume(),
                    () -> !stateMachine.isTokenValid(token)
            );
            if (played) {
                DjDiagnostics.recordPlayed();
                scheduler.recordInterventionPlayed();
            } else {
                DjDiagnostics.recordCancelled();
            }
        } catch (Throwable t) {
            DjDiagnostics.recordError("Error al reproducir voz: " + t.getClass().getSimpleName());
            stateMachine.transition(DjStateMachine.State.ERROR, "Error de audio");
        } finally {
            stateMachine.transition(DjStateMachine.State.RESTORING_VOLUME, "Restaurando música");
            audioMixer.restoreAfterSpeech(DjSettings.getDuckFadeOutMs());
            if (DjSettings.isEnabled()) {
                stateMachine.transition(DjStateMachine.State.IDLE, "");
            } else {
                stateMachine.transition(DjStateMachine.State.DISABLED, "");
            }
        }
    }

    public void runDiagnosticAsync(Runnable task) {
        ensureExecutors();
        worker.execute(task);
    }
}
