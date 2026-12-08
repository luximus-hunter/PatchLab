package app.patchlab.music.aidj;

/**
 * Deterministic safety and pacing gatekeeper for AI DJ interventions.
 * Enforces configured frequency modes (default SMART: ~3-6 tracks, min 12 min),
 * rapid-skip backoff, silence mode, and ResourceCostManager budgets.
 */
public final class DjDecisionEngine {

    private long lastInterventionCompletedMs = 0L;
    private int tracksSinceLastIntervention = 0;
    private int tracksSinceLastReplan = 0;
    private int dynamicMinTracks = 3;
    private long dynamicMinIntervalMs = 12 * 60_000L;
    private String lastEvaluatedTrackKey = "";

    public synchronized void onTrackStarted(DjContextEngine.TrackInfo track) {
        if (track == null || !track.isValid()) return;
        String key = track.identityKey();
        if (key.equals(lastEvaluatedTrackKey)) return;
        lastEvaluatedTrackKey = key;
        tracksSinceLastIntervention++;
        tracksSinceLastReplan++;
    }

    public synchronized void recordInterventionPlayed(int brainNextMinTracks, int brainNextMinMinutes) {
        lastInterventionCompletedMs = System.currentTimeMillis();
        tracksSinceLastIntervention = 0;
        if (brainNextMinTracks >= 2 && brainNextMinTracks <= 12) {
            dynamicMinTracks = brainNextMinTracks;
        }
        if (brainNextMinMinutes >= 3 && brainNextMinMinutes <= 60) {
            dynamicMinIntervalMs = brainNextMinMinutes * 60_000L;
        }
    }

    public synchronized void recordReplanCompleted() {
        tracksSinceLastReplan = 0;
    }

    public synchronized void resetSession() {
        lastInterventionCompletedMs = 0L;
        tracksSinceLastIntervention = 0;
        tracksSinceLastReplan = 0;
        dynamicMinTracks = 3;
        dynamicMinIntervalMs = 12 * 60_000L;
        lastEvaluatedTrackKey = "";
    }

    public synchronized boolean shouldReplanQueue(int currentPlannedSize, boolean forced) {
        if (forced) return true;
        return currentPlannedSize <= 1 && tracksSinceLastReplan >= 2;
    }

    /**
     * Evaluates whether the AI DJ is allowed to speak right now.
     * Note: even when true, the AI DJ Brain may still wisely choose silence!
     */
    public synchronized boolean isSpeechAllowedNow(DjContextEngine.ContextSnapshot snap, int rapidSkipCount, boolean forcedOnDemand) {
        if (!DjSettings.isEnabled()) return false;
        if (snap == null || snap.current == null || !snap.current.isValid()) return false;

        DjSettings.Frequency freq = DjSettings.getFrequency();
        if (freq == DjSettings.Frequency.SILENT) return false;
        if (forcedOnDemand) return true;
        if (freq == DjSettings.Frequency.ON_DEMAND) return false;

        // Avoid interrupting short tracks or active skimmers
        if (snap.current.durationMs > 0 && snap.current.durationMs < 45_000L) return false;
        if (rapidSkipCount >= 2) return false;

        // Respect hourly/daily request & token budgets
        if (!ResourceCostManager.canConsumeBrainRequest()) return false;

        long now = System.currentTimeMillis();
        long elapsed = lastInterventionCompletedMs == 0L ? Long.MAX_VALUE : (now - lastInterventionCompletedMs);

        int requiredTracks;
        long requiredIntervalMs;
        if (freq == DjSettings.Frequency.CUSTOM) {
            requiredTracks = 2;
            requiredIntervalMs = DjSettings.getCustomIntervalMinutes() * 60_000L;
        } else if (freq == DjSettings.Frequency.SMART) {
            // Default SMART: ~3-6 tracks, minimum 12 minutes
            requiredTracks = Math.max(3, Math.min(6, dynamicMinTracks));
            requiredIntervalMs = Math.max(12 * 60_000L, dynamicMinIntervalMs);
        } else {
            requiredTracks = freq.defaultMinTracks;
            requiredIntervalMs = freq.defaultMinIntervalMs;
        }

        // Allow first warm greeting smoothly on track 1 (or track 2) of a fresh session
        if (lastInterventionCompletedMs == 0L && snap.tracksPlayedInSession >= 1) {
            return true;
        }

        return tracksSinceLastIntervention >= requiredTracks && elapsed >= requiredIntervalMs;
    }
}
