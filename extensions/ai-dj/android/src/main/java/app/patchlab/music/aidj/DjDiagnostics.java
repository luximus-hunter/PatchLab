package app.patchlab.music.aidj;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lightweight, privacy-safe diagnostics and observability for AI DJ Intelligence 2.0.
 * Never logs or exposes API keys, bearer tokens, or private headers.
 */
public final class DjDiagnostics {

    public static final String MODULE_VERSION = "2.0.0";

    private static final AtomicInteger generatedCount = new AtomicInteger(0);
    private static final AtomicInteger playedCount = new AtomicInteger(0);
    private static final AtomicInteger cancelledCount = new AtomicInteger(0);
    private static final AtomicInteger cacheHitCount = new AtomicInteger(0);
    private static final AtomicInteger errorCount = new AtomicInteger(0);
    private static final AtomicInteger brainCallsCount = new AtomicInteger(0);
    private static final AtomicInteger brainFallbackCount = new AtomicInteger(0);
    private static final AtomicInteger repetitionsBlockedCount = new AtomicInteger(0);

    private static final AtomicLong lastTtsLatencyMs = new AtomicLong(0L);
    private static final AtomicLong lastBrainLatencyMs = new AtomicLong(0L);
    private static final AtomicLong lastAudioBytes = new AtomicLong(0L);

    private static volatile String lastBrainProvider = "N/A";
    private static volatile String lastError = "Ninguno";
    private static volatile String lastScriptPreview = "";
    private static volatile String lastRepetitionReason = "";

    private DjDiagnostics() {}

    public static void recordBrainCall(String provider, long latencyMs, boolean ok, boolean wasFallback) {
        brainCallsCount.incrementAndGet();
        if (wasFallback) brainFallbackCount.incrementAndGet();
        lastBrainProvider = provider != null ? provider : "unknown";
        lastBrainLatencyMs.set(latencyMs);
        if (!ok) errorCount.incrementAndGet();
    }

    public static void recordRepetitionBlocked(String reason) {
        repetitionsBlockedCount.incrementAndGet();
        lastRepetitionReason = reason != null ? reason : "similar";
    }

    public static void recordGenerated(long latencyMs, int bytes, String scriptPreview) {
        generatedCount.incrementAndGet();
        lastTtsLatencyMs.set(latencyMs);
        lastAudioBytes.set(bytes);
        lastScriptPreview = scriptPreview != null
                ? scriptPreview.substring(0, Math.min(scriptPreview.length(), 90))
                : "";
    }

    public static void recordPlayed() { playedCount.incrementAndGet(); }
    public static void recordCancelled() { cancelledCount.incrementAndGet(); }
    public static void recordCacheHit() { cacheHitCount.incrementAndGet(); }

    public static void recordError(String message) {
        errorCount.incrementAndGet();
        lastError = DjSecurity.redactText(message != null ? message : "Error");
    }

    public static int getGeneratedCount() { return generatedCount.get(); }
    public static int getPlayedCount() { return playedCount.get(); }
    public static int getCancelledCount() { return cancelledCount.get(); }
    public static int getCacheHitCount() { return cacheHitCount.get(); }
    public static int getErrorCount() { return errorCount.get(); }
    public static int getBrainCallsCount() { return brainCallsCount.get(); }
    public static int getBrainFallbackCount() { return brainFallbackCount.get(); }
    public static int getRepetitionsBlockedCount() { return repetitionsBlockedCount.get(); }
    public static long getLastTtsLatencyMs() { return lastTtsLatencyMs.get(); }
    public static long getLastBrainLatencyMs() { return lastBrainLatencyMs.get(); }
    public static long getLastAudioBytes() { return lastAudioBytes.get(); }
    public static String getLastError() { return lastError; }
    public static String getLastScriptPreview() { return lastScriptPreview; }

    public static String buildSummary(
            DjStateMachine sm,
            DjAudioMixer mixer,
            DjCacheManager cache,
            PlaybackQueueController queue,
            ListeningProfileEngine profile,
            DjMemoryEngine memory
    ) {
        StringBuilder sb = new StringBuilder();
        LlmProviderConfig brainCfg = DjSettings.getBrainPrimaryConfig();
        sb.append("AI DJ Intelligence ").append(MODULE_VERSION).append("\n");
        sb.append("Estado: ").append(sm != null ? sm.getState().name() : "N/A")
                .append(" · ").append(DjSettings.isEnabled() ? "ACTIVO" : "DESACTIVADO").append("\n");
        sb.append("Motor A (Brain): ").append(brainCfg.name).append(" / ").append(brainCfg.modelId)
                .append(" [").append(brainCfg.protocol.name()).append("]\n");
        sb.append("Fallback Brain: ").append(DjSettings.isBrainFallbackEnabled()
                ? DjSettings.getBrainFallbackConfig().name : "Desactivado").append("\n");
        sb.append("Motor B (Voz): ").append(DjPersonalityEngine.getProfileSummary()).append("\n");
        sb.append("Modo musical: ").append(DjSettings.getMusicMode().labelEs)
                .append(" · Mood: ").append(DjSettings.getSessionMood().labelEs).append("\n");
        sb.append("Frecuencia: ").append(DjSettings.getFrequency().labelEs)
                .append(" · Bloque curado: ").append(queue != null ? queue.size() : 0).append(" pistas\n");
        sb.append("Pistas audio enlazadas: ").append(mixer != null ? mixer.getActiveTrackCount() : 0)
                .append(" · Duck: ").append(DjSettings.getMusicDuckPercent()).append("%\n");
        sb.append("Brain calls: ").append(getBrainCallsCount())
                .append(" (fallbacks: ").append(getBrainFallbackCount())
                .append(", latencia: ").append(getLastBrainLatencyMs()).append(" ms)\n");
        sb.append("Anti-repetición bloqueados: ").append(getRepetitionsBlockedCount());
        if (!lastRepetitionReason.isEmpty()) sb.append(" (últ: ").append(lastRepetitionReason).append(")");
        sb.append("\n");
        sb.append("Voz generadas: ").append(getGeneratedCount())
                .append(" · Reproducidas: ").append(getPlayedCount())
                .append(" · Cache hits: ").append(getCacheHitCount()).append("\n");
        sb.append("Uso/Coste: ").append(ResourceCostManager.getUsageSummary()).append("\n");
        if (cache != null) {
            sb.append("Caché audio: ").append(cache.getEntryCount())
                    .append(" clips (").append(cache.getTotalBytes() / 1024).append(" KB)\n");
        }
        if (profile != null) sb.append(profile.buildHumanSummary()).append("\n");
        if (memory != null) sb.append(memory.buildHumanSummary()).append("\n");
        sb.append("Último error: ").append(lastError);
        return sb.toString();
    }

    /** Backward-compatible overload */
    public static String buildSummary(DjStateMachine sm, DjAudioMixer mixer, DjCacheManager cache) {
        return buildSummary(sm, mixer, cache, null, null, null);
    }
}
