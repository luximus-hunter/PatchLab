package app.patchlab.music.aidj;

import android.media.AudioTrack;

import java.lang.ref.WeakReference;
import java.util.Iterator;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

/**
 * Independent software audio mixer and smooth cosine ducker for YouTube Music.
 * Controls ONLY the app's own music AudioTrack gain (never modifies global Android system volume,
 * never pauses music, and never captures/re-encodes protected media streams).
 * Guarantees automatic volume restoration to 1.0f on finish, cancel, error, or disable.
 */
public final class DjAudioMixer {
    private static final int RAMP_STEP_MS = 20;

    private static final class TrackedMusic {
        final WeakReference<AudioTrack> ref;
        volatile float baseVolume = 1.0f;

        TrackedMusic(AudioTrack track, float baseVolume) {
            this.ref = new WeakReference<>(track);
            this.baseVolume = clamp(baseVolume, 0.0f, 1.0f);
        }
    }

    private final CopyOnWriteArrayList<TrackedMusic> musicTracks = new CopyOnWriteArrayList<>();
    private final Object rampLock = new Object();
    private volatile float currentMultiplier = 1.0f;
    private volatile long duckStartedMs = 0L;

    public float getCurrentMultiplier() {
        return currentMultiplier;
    }

    public int getActiveTrackCount() {
        pruneDeadTracks();
        return musicTracks.size();
    }

    public void registerMusicTrack(AudioTrack track) {
        if (track == null || DjAudioEngine.isOwnAudioTrack(track)) return;
        pruneDeadTracks();
        for (TrackedMusic tm : musicTracks) {
            if (tm.ref.get() == track) {
                if (currentMultiplier < 0.999f) {
                    applyGainSafely(track, tm.baseVolume * currentMultiplier);
                }
                return;
            }
        }
        TrackedMusic added = new TrackedMusic(track, 1.0f);
        musicTracks.add(added);
        if (currentMultiplier < 0.999f) {
            applyGainSafely(track, added.baseVolume * currentMultiplier);
        }
    }

    public float onMusicTrackSetVolume(AudioTrack track, float requestedVolume) {
        if (track == null || DjAudioEngine.isOwnAudioTrack(track)) return requestedVolume;
        float base = clamp(requestedVolume, 0.0f, 1.0f);
        boolean found = false;
        for (TrackedMusic tm : musicTracks) {
            if (tm.ref.get() == track) {
                tm.baseVolume = base;
                found = true;
                break;
            }
        }
        if (!found) {
            pruneDeadTracks();
            musicTracks.add(new TrackedMusic(track, base));
        }
        if (currentMultiplier < 0.999f && duckStartedMs > 0 && (System.currentTimeMillis() - duckStartedMs) > 40_000L) {
            restoreImmediately();
            return base;
        }
        return clamp(base * currentMultiplier, 0.0f, 1.0f);
    }

    public void duckForSpeech(float targetLevel, int fadeInMs, BooleanSupplier isCancelled) {
        float target = clamp(targetLevel, 0.05f, 0.95f);
        synchronized (rampLock) {
            duckStartedMs = System.currentTimeMillis();
            rampMultiplier(currentMultiplier, target, fadeInMs, isCancelled);
        }
    }

    public void restoreAfterSpeech(int fadeOutMs) {
        synchronized (rampLock) {
            try {
                rampMultiplier(currentMultiplier, 1.0f, fadeOutMs, () -> false);
            } finally {
                currentMultiplier = 1.0f;
                duckStartedMs = 0L;
                applyMultiplierToAll(1.0f);
            }
        }
    }

    public void restoreImmediately() {
        currentMultiplier = 1.0f;
        duckStartedMs = 0L;
        applyMultiplierToAll(1.0f);
    }

    public static float computeCosineRamp(float from, float to, float progress) {
        float t = clamp(progress, 0.0f, 1.0f);
        float eased = (float) (0.5 * (1.0 - Math.cos(Math.PI * t)));
        return from + (to - from) * eased;
    }

    private void rampMultiplier(float from, float to, int durationMs, BooleanSupplier isCancelled) {
        int steps = Math.max(1, durationMs / RAMP_STEP_MS);
        for (int i = 1; i <= steps; i++) {
            if (isCancelled != null && isCancelled.getAsBoolean()) {
                return;
            }
            float progress = (float) i / (float) steps;
            float next = computeCosineRamp(from, to, progress);
            currentMultiplier = next;
            applyMultiplierToAll(next);
            try {
                Thread.sleep(RAMP_STEP_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        currentMultiplier = to;
        applyMultiplierToAll(to);
    }

    private void applyMultiplierToAll(float mult) {
        pruneDeadTracks();
        for (TrackedMusic tm : musicTracks) {
            AudioTrack track = tm.ref.get();
            if (track != null) {
                applyGainSafely(track, tm.baseVolume * mult);
            }
        }
    }

    private static void applyGainSafely(AudioTrack track, float gain) {
        try {
            if (track.getState() == AudioTrack.STATE_INITIALIZED) {
                track.setVolume(clamp(gain, 0.0f, 1.0f));
            }
        } catch (Throwable ignored) {}
    }

    private void pruneDeadTracks() {
        for (Iterator<TrackedMusic> it = musicTracks.iterator(); it.hasNext(); ) {
            TrackedMusic tm = it.next();
            AudioTrack t = tm.ref.get();
            if (t == null) {
                musicTracks.remove(tm);
            } else {
                try {
                    if (t.getState() == AudioTrack.STATE_UNINITIALIZED) {
                        musicTracks.remove(tm);
                    }
                } catch (Throwable ignored) {
                    musicTracks.remove(tm);
                }
            }
        }
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
