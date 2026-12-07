package app.patchlab.music.aidj;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Local-only diagnostics for PatchLab AI DJ (zero PII, zero API keys, zero network telemetry).
 */
public final class DjDiagnostics {
    public static final String MODULE_VERSION = "1.0.0-rc1";

    private static final AtomicInteger generatedCount = new AtomicInteger(0);
    private static final AtomicInteger playedCount = new AtomicInteger(0);
    private static final AtomicInteger cancelledCount = new AtomicInteger(0);
    private static final AtomicInteger cacheHitCount = new AtomicInteger(0);
    private static final AtomicInteger errorCount = new AtomicInteger(0);
    private static final AtomicLong lastTtsLatencyMs = new AtomicLong(0L);
    private static final AtomicLong lastAudioBytes = new AtomicLong(0L);
    private static volatile String lastError = "(ninguno)";
    private static volatile String lastScriptPreview = "";

    private DjDiagnostics() {}

    public static void recordGenerated(long latencyMs, int bytes, String scriptPreview) {
        generatedCount.incrementAndGet();
        lastTtsLatencyMs.set(Math.max(0L, latencyMs));
        lastAudioBytes.set(Math.max(0, bytes));
        lastScriptPreview = scriptPreview != null ? scriptPreview : "";
    }

    public static void recordPlayed() { playedCount.incrementAndGet(); }
    public static void recordCancelled() { cancelledCount.incrementAndGet(); }
    public static void recordCacheHit() { cacheHitCount.incrementAndGet(); }

    public static void recordError(String message) {
        errorCount.incrementAndGet();
        lastError = DjSecurity.redactText(message == null ? "Error desconocido" : message);
    }

    public static int getGeneratedCount() { return generatedCount.get(); }
    public static int getPlayedCount() { return playedCount.get(); }
    public static int getCancelledCount() { return cancelledCount.get(); }
    public static int getCacheHitCount() { return cacheHitCount.get(); }
    public static int getErrorCount() { return errorCount.get(); }
    public static long getLastTtsLatencyMs() { return lastTtsLatencyMs.get(); }
    public static long getLastAudioBytes() { return lastAudioBytes.get(); }
    public static String getLastError() { return lastError; }
    public static String getLastScriptPreview() { return lastScriptPreview; }

    public static String buildSummary(DjStateMachine sm, DjAudioMixer mixer, DjCacheManager cache) {
        StringBuilder sb = new StringBuilder();
        sb.append("Versión módulo: PatchLab AI DJ ").append(MODULE_VERSION).append("\n");
        sb.append("Estado: ").append(sm != null ? sm.getState().name() : "UNKNOWN");
        if (sm != null && !sm.getLastDetail().isEmpty()) {
            sb.append(" (").append(sm.getLastDetail()).append(")");
        }
        sb.append("\n");
        sb.append("Modelo TTS: ").append(DjSettings.getTtsModel()).append(" · Voz: ").append(DjPersonalityEngine.getActiveVoice()).append("\n");
        sb.append("Perfil: ").append(DjPersonalityEngine.getProfileSummary()).append("\n");
        sb.append("Android Keystore: ").append(DjSecurity.isKeystoreReady() ? "Activo (AES-256-GCM)" : "Pendiente").append(" · Key: ").append(DjSecurity.getMaskedApiKey()).append("\n");
        sb.append("AudioTracks música enlazados: ").append(mixer != null ? mixer.getActiveTrackCount() : 0)
                .append(" · Multiplicador actual: ").append(mixer != null ? Math.round(mixer.getCurrentMultiplier() * 100) : 100).append("%\n");
        sb.append("Solicitudes hoy: ").append(DjSettings.getDailyRequestsUsed()).append(" / ").append(DjSettings.getDailyRequestLimit()).append("\n");
        sb.append("Última latencia TTS: ").append(lastTtsLatencyMs.get()).append(" ms (").append(lastAudioBytes.get() / 1024).append(" KB)\n");
        sb.append("Generadas: ").append(generatedCount.get())
                .append(" · Reproducidas: ").append(playedCount.get())
                .append(" · Caché hits: ").append(cacheHitCount.get())
                .append(" · Canceladas: ").append(cancelledCount.get())
                .append(" · Errores: ").append(errorCount.get()).append("\n");
        if (cache != null) {
            sb.append("Caché local: ").append(String.format(java.util.Locale.US, "%.2f MB", cache.getTotalBytes() / (1024.0 * 1024.0)))
                    .append(" (").append(cache.getEntryCount()).append(" clips)\n");
        }
        sb.append("Último error: ").append(lastError);
        return sb.toString();
    }
}
