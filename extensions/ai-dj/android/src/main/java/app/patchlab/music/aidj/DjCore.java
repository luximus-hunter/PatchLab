package app.patchlab.music.aidj;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.session.PlaybackState;
import android.util.Log;

import java.util.List;

/**
 * Singleton coordinator for PatchLab AI DJ Signature Experience.
 * Zero active threads and zero network calls when disabled.
 */
public final class DjCore {
    private static final String TAG = "PatchLabAiDj";

    public interface TextCallback {
        void onResult(boolean ok, String message);
    }

    private static volatile DjCore instance;
    private static volatile Context appContext;

    private final DjStateMachine stateMachine = new DjStateMachine();
    private final DjContextEngine contextEngine = new DjContextEngine();
    private final DjScriptGenerator scriptGenerator = new DjScriptGenerator();
    private final GeminiTtsClient ttsClient = new GeminiTtsClient();
    private final DjAudioEngine audioEngine = new DjAudioEngine();
    private final DjAudioMixer audioMixer = new DjAudioMixer();
    private final DjScheduler scheduler = new DjScheduler();
    private volatile DjCacheManager cacheManager;
    private volatile DjPrefetchEngine prefetchEngine;
    private volatile BroadcastReceiver noisyReceiver;

    private DjCore() {}

    public static DjCore get() {
        if (instance == null) {
            synchronized (DjCore.class) {
                if (instance == null) {
                    instance = new DjCore();
                }
            }
        }
        return instance;
    }

    public static void init(Context ctx) {
        if (ctx == null) return;
        Context app = ctx.getApplicationContext();
        if (app == null) app = ctx;
        appContext = app;
        DjSettings.init(app);
        DjSecurity.init(app);
        DjCore core = get();
        if (core.cacheManager == null) {
            synchronized (core) {
                if (core.cacheManager == null) {
                    core.cacheManager = new DjCacheManager(app);
                    core.prefetchEngine = new DjPrefetchEngine(
                            core.stateMachine, core.contextEngine, core.scriptGenerator,
                            core.ttsClient, core.cacheManager, core.audioEngine,
                            core.audioMixer, core.scheduler
                    );
                }
            }
        }
        if (DjSettings.isEnabled()) {
            core.stateMachine.compareAndTransition(DjStateMachine.State.DISABLED, DjStateMachine.State.IDLE, "");
            core.registerNoisyReceiver(app);
        } else {
            core.stateMachine.transition(DjStateMachine.State.DISABLED, "");
        }
    }

    public DjStateMachine getStateMachine() { return stateMachine; }
    public DjAudioMixer getAudioMixer() { return audioMixer; }
    public DjCacheManager getCacheManager() { return cacheManager; }
    public DjContextEngine getContextEngine() { return contextEngine; }

    public void setEnabled(boolean enabled) {
        DjSettings.setEnabled(enabled);
        if (enabled) {
            scheduler.resetSession();
            stateMachine.transition(DjStateMachine.State.IDLE, "Listo");
            if (appContext != null) registerNoisyReceiver(appContext);
            Log.i(TAG, "AI DJ enabled (model=" + DjSettings.getTtsModel() + ", voice=" + DjPersonalityEngine.getActiveVoice() + ")");
        } else {
            unregisterNoisyReceiver();
            if (prefetchEngine != null) prefetchEngine.shutdown();
            audioMixer.restoreImmediately();
            stateMachine.transition(DjStateMachine.State.DISABLED, "Desactivado");
            Log.i(TAG, "AI DJ disabled cleanly; resources released & volume restored");
        }
    }

    public static void onMetadataChanged(MediaMetadata metadata) {
        try {
            DjCore core = get();
            boolean isNew = core.contextEngine.onMetadataChanged(metadata);
            if (!DjSettings.isEnabled() || !isNew) return;
            core.scheduler.recordTrackStarted();
            if (core.prefetchEngine != null) {
                core.prefetchEngine.onNewTrackPlaying(core.contextEngine.snapshot());
            }
        } catch (Throwable ignored) {}
    }

    public static void onPlaybackStateChanged(PlaybackState state) {
        try {
            DjCore core = get();
            core.contextEngine.onPlaybackStateChanged(state);
            if (!DjSettings.isEnabled() || state == null) return;
            int st = state.getState();
            if (st == PlaybackState.STATE_PAUSED || st == PlaybackState.STATE_STOPPED) {
                if (core.stateMachine.isSpeakingOrDucking() && core.prefetchEngine != null) {
                    core.prefetchEngine.cancelCurrentAndInvalidate();
                }
            }
        } catch (Throwable ignored) {}
    }

    public static void onQueueChanged(List<?> queue) {
        try {
            DjCore core = get();
            core.contextEngine.onQueueChanged(queue);
            if (!DjSettings.isEnabled() || core.prefetchEngine == null) return;
            core.prefetchEngine.onQueueUpdated(core.contextEngine.snapshot());
        } catch (Throwable ignored) {}
    }

    public static void onMusicTrackPlay(AudioTrack track) {
        try {
            get().audioMixer.registerMusicTrack(track);
        } catch (Throwable ignored) {}
    }

    public static float onMusicTrackSetVolume(AudioTrack track, float volume) {
        try {
            return get().audioMixer.onMusicTrackSetVolume(track, volume);
        } catch (Throwable ignored) {
            return volume;
        }
    }

    public static void onMediaPlayerStart(MediaPlayer mp) {
        try {
            get().audioMixer.registerMediaPlayer(mp);
        } catch (Throwable ignored) {}
    }

    public static float onMediaPlayerSetVolume(MediaPlayer mp, float volume) {
        try {
            return get().audioMixer.onMediaPlayerSetVolume(mp, volume);
        } catch (Throwable ignored) {
            return volume;
        }
    }

    public void validateApiKeyAsync(TextCallback cb) {
        if (prefetchEngine == null) {
            if (cb != null) cb.onResult(false, "Motor no inicializado");
            return;
        }
        prefetchEngine.runDiagnosticAsync(() -> {
            String key = DjSecurity.getApiKeyInternal();
            GeminiTtsClient.ValidationResult res = ttsClient.validateApiKey(key);
            if (cb != null) cb.onResult(res.valid, res.message);
        });
    }

    public void testVoiceCharonAsync(TextCallback cb) {
        if (prefetchEngine == null) {
            if (cb != null) cb.onResult(false, "Motor no inicializado");
            return;
        }
        prefetchEngine.runDiagnosticAsync(() -> {
            String key = DjSecurity.getApiKeyInternal();
            if (key == null || key.isEmpty()) {
                if (cb != null) cb.onResult(false, "Guarda tu API Key de Gemini primero.");
                return;
            }
            String sample = DjSettings.getLanguage() == DjSettings.Language.EN
                    ? "PatchLab Signature AI DJ is live <short pause> mixing Charon right over your music."
                    : "PatchLab AI DJ en vivo <short pause> probando la voz Charon sobre tu música.";
            GeminiTtsClient.TtsResult res = ttsClient.synthesize(
                    key, sample, DjPersonalityEngine.resolveSpeechMetadataStyle(),
                    DjPersonalityEngine.getActiveVoice(), () -> false
            );
            if (!res.ok) {
                DjDiagnostics.recordError(res.errorMessage);
                if (cb != null) cb.onResult(false, res.errorMessage);
                return;
            }
            DjDiagnostics.recordGenerated(res.latencyMs, res.audioBytes.length, sample);
            try {
                audioMixer.duckForSpeech(DjSettings.getMusicDuckLevel(), DjSettings.getDuckFadeInMs(), () -> false);
                boolean ok = audioEngine.play(res.audioBytes, res.mimeType, DjSettings.getDjVoiceVolume(), () -> false);
                if (ok) DjDiagnostics.recordPlayed();
                if (cb != null) cb.onResult(ok, ok
                        ? "Charon OK (" + res.latencyMs + " ms, " + (res.audioBytes.length / 1024) + " KB)"
                        : "Audio recibido pero fallo en AudioTrack");
            } finally {
                audioMixer.restoreAfterSpeech(DjSettings.getDuckFadeOutMs());
            }
        });
    }

    public void testOfflineDuckingMixAsync(TextCallback cb) {
        if (prefetchEngine == null) {
            if (cb != null) cb.onResult(false, "Motor no inicializado");
            return;
        }
        prefetchEngine.runDiagnosticAsync(() -> {
            long start = System.currentTimeMillis();
            int tracksBefore = audioMixer.getActiveTrackCount();
            Log.i(TAG, "Starting live ducking mix test (linkedMusicTracks=" + tracksBefore
                    + ", duck=" + DjSettings.getMusicDuckPercent() + "%, fadeIn=" + DjSettings.getDuckFadeInMs()
                    + "ms, fadeOut=" + DjSettings.getDuckFadeOutMs() + "ms)");
            try {
                byte[] wav = DjAudioEngine.generateDiagnosticChimeWav(24000, 1600);
                audioMixer.duckForSpeech(DjSettings.getMusicDuckLevel(), DjSettings.getDuckFadeInMs(), () -> false);
                float minMult = audioMixer.getCurrentMultiplier();
                boolean played = audioEngine.play(wav, "audio/wav", DjSettings.getDjVoiceVolume(), () -> false);
                audioMixer.restoreAfterSpeech(DjSettings.getDuckFadeOutMs());
                float restoredMult = audioMixer.getCurrentMultiplier();
                long elapsed = System.currentTimeMillis() - start;
                String msg = "Mezcla OK (" + elapsed + " ms) · Pistas enlazadas: " + tracksBefore
                        + " · Ducking: " + Math.round(minMult * 100) + "% → Restaurado: " + Math.round(restoredMult * 100) + "%";
                Log.i(TAG, msg);
                if (cb != null) cb.onResult(played, msg);
            } catch (Throwable t) {
                audioMixer.restoreImmediately();
                String err = "Error en prueba de mezcla: " + t.getClass().getSimpleName();
                Log.w(TAG, err);
                if (cb != null) cb.onResult(false, err);
            }
        });
    }

    private void registerNoisyReceiver(Context ctx) {
        if (noisyReceiver != null || ctx == null) return;
        try {
            BroadcastReceiver r = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent != null ? intent.getAction() : null)) {
                        if (prefetchEngine != null) prefetchEngine.cancelCurrentAndInvalidate();
                    }
                }
            };
            ctx.registerReceiver(r, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
            noisyReceiver = r;
        } catch (Throwable ignored) {}
    }

    private void unregisterNoisyReceiver() {
        BroadcastReceiver r = noisyReceiver;
        noisyReceiver = null;
        if (r != null && appContext != null) {
            try { appContext.unregisterReceiver(r); } catch (Throwable ignored) {}
        }
    }
}
