package app.patchlab.music.aidj;

/**
 * Event-driven intervention planner deciding WHEN the AI DJ should speak.
 * Prioritizes music continuity, enforces minimum cooldowns, backs off during rapid skips,
 * and enforces the user's daily Gemini request budget.
 */
public final class DjScheduler {

    public static final class Decision {
        public final boolean shouldSpeak;
        public final DjScriptGenerator.InterventionType type;
        public final String reason;

        public Decision(boolean shouldSpeak, DjScriptGenerator.InterventionType type, String reason) {
            this.shouldSpeak = shouldSpeak;
            this.type = type;
            this.reason = reason;
        }
    }

    private long lastInterventionMs = 0L;
    private int tracksSinceLastIntervention = 0;

    public synchronized void resetSession() {
        lastInterventionMs = 0L;
        tracksSinceLastIntervention = 0;
    }

    public synchronized void recordTrackStarted() {
        tracksSinceLastIntervention++;
    }

    public synchronized void recordInterventionPlayed() {
        lastInterventionMs = System.currentTimeMillis();
        tracksSinceLastIntervention = 0;
    }

    public synchronized Decision evaluateForTrack(
            DjContextEngine.ContextSnapshot ctx,
            DjContextEngine.TrackInfo target,
            boolean isPrefetchForNext,
            int rapidSkipCount
    ) {
        if (!DjSettings.isEnabled()) {
            return new Decision(false, DjScriptGenerator.InterventionType.TRACK_INTRO, "disabled");
        }
        if (!DjSecurity.hasApiKey()) {
            return new Decision(false, DjScriptGenerator.InterventionType.TRACK_INTRO, "no_api_key");
        }
        if (target == null || !target.isValid()) {
            return new Decision(false, DjScriptGenerator.InterventionType.TRACK_INTRO, "missing_metadata");
        }
        if (DjSettings.getDailyRequestsUsed() >= DjSettings.getDailyRequestLimit()) {
            return new Decision(false, DjScriptGenerator.InterventionType.TRACK_INTRO, "daily_limit_reached");
        }
        if (rapidSkipCount >= 2 && !isPrefetchForNext) {
            return new Decision(false, DjScriptGenerator.InterventionType.TRACK_INTRO, "rapid_skip_backoff");
        }

        DjSettings.Frequency freq = DjSettings.getFrequency();
        long now = System.currentTimeMillis();
        long elapsedSinceLast = lastInterventionMs == 0L ? Long.MAX_VALUE : (now - lastInterventionMs);

        if (ctx.tracksPlayedInSession <= 1 && lastInterventionMs == 0L && !isPrefetchForNext) {
            return new Decision(true, DjScriptGenerator.InterventionType.SESSION_WELCOME, "session_welcome");
        }

        int effectiveTracks = isPrefetchForNext ? (tracksSinceLastIntervention + 1) : tracksSinceLastIntervention;
        if (elapsedSinceLast < freq.minIntervalMs) {
            return new Decision(false, DjScriptGenerator.InterventionType.TRACK_INTRO, "cooldown_active");
        }
        if (effectiveTracks < freq.everyNTracks) {
            if (freq == DjSettings.Frequency.SMART
                    && elapsedSinceLast >= 120_000L
                    && ctx.previous != null
                    && !target.artist.equalsIgnoreCase(ctx.previous.artist)) {
                return new Decision(true,
                        isPrefetchForNext ? DjScriptGenerator.InterventionType.NEXT_UP_TEASE : DjScriptGenerator.InterventionType.TRACK_TRANSITION,
                        "smart_artist_transition");
            }
            return new Decision(false, DjScriptGenerator.InterventionType.TRACK_INTRO, "waiting_track_cadence");
        }

        DjScriptGenerator.InterventionType type = isPrefetchForNext
                ? DjScriptGenerator.InterventionType.NEXT_UP_TEASE
                : (ctx.previous != null ? DjScriptGenerator.InterventionType.TRACK_TRANSITION : DjScriptGenerator.InterventionType.TRACK_INTRO);
        return new Decision(true, type, "scheduled_" + freq.name().toLowerCase(java.util.Locale.ROOT));
    }
}
