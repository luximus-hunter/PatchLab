package app.patchlab.music.aidj;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;

/**
 * Motor B: Voice Engine Manager.
 * Completely decoupled from Motor A (AI DJ Brain).
 * Default: Google Gemini 3.8 Flash TTS (gemini-3.8-flash-tts), voice Charon,
 * Single Speaker, Style Instructions V4.1 Signature DJ.
 * Also supports alternative OpenAI-compatible TTS endpoints (/v1/audio/speech).
 */
public final class VoiceProviderManager {

    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 25_000;

    private final GeminiTtsClient geminiClient;

    public VoiceProviderManager(GeminiTtsClient geminiClient) {
        this.geminiClient = geminiClient != null ? geminiClient : new GeminiTtsClient();
    }

    public GeminiTtsClient.TtsResult synthesize(
            String spokenText,
            String styleInstructions,
            String voiceName,
            BooleanSupplier isCancelled
    ) {
        DjSettings.VoiceProvider provider = DjSettings.getVoiceProvider();
        String apiKey = DjSecurity.resolveVoiceApiKey();
        if (provider == DjSettings.VoiceProvider.OPENAI_COMPATIBLE_TTS) {
            return synthesizeOpenAiCompatible(apiKey, spokenText, voiceName, isCancelled);
        }
        return synthesizeGemini(apiKey, spokenText, styleInstructions, voiceName, isCancelled);
    }

    public GeminiTtsClient.ValidationResult validateVoiceProvider() {
        DjSettings.VoiceProvider provider = DjSettings.getVoiceProvider();
        String apiKey = DjSecurity.resolveVoiceApiKey();
        if (provider == DjSettings.VoiceProvider.OPENAI_COMPATIBLE_TTS) {
            String ep = DjSettings.getVoiceEndpoint();
            String err = DjSecurity.validateEndpointUrl(ep, DjSettings.isAllowLocalHttp());
            if (err != null) return new GeminiTtsClient.ValidationResult(false, 0, 0, "Endpoint inválido: " + err);
            GeminiTtsClient.TtsResult probe = synthesizeOpenAiCompatible(apiKey, "Test", DjSettings.getVoiceName(), () -> false);
            return new GeminiTtsClient.ValidationResult(probe.ok, probe.httpCode, probe.latencyMs,
                    probe.ok ? "TTS OpenAI-compatible OK (" + probe.latencyMs + " ms)" : probe.errorMessage);
        }
        return geminiClient.validateApiKey(apiKey);
    }

    private GeminiTtsClient.TtsResult synthesizeGemini(
            String apiKey,
            String spokenText,
            String styleInstructions,
            String voiceName,
            BooleanSupplier isCancelled
    ) {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            return GeminiTtsClient.TtsResult.fail(0, "Falta API Key de Gemini para el motor de voz", 0);
        }
        String endpoint = DjSettings.getVoiceEndpoint();
        if (endpoint == null || endpoint.trim().isEmpty() || GeminiTtsClient.INTERACTIONS_URL.equals(endpoint.trim())) {
            return geminiClient.synthesize(apiKey, spokenText, styleInstructions, voiceName, isCancelled);
        }
        // Custom Gemini-compatible Interactions endpoint (e.g. proxy or test server)
        String urlErr = DjSecurity.validateEndpointUrl(endpoint, DjSettings.isAllowLocalHttp());
        if (urlErr != null) {
            return GeminiTtsClient.TtsResult.fail(0, "Endpoint de voz bloqueado: " + urlErr, 0);
        }
        long start = System.currentTimeMillis();
        HttpURLConnection conn = null;
        try {
            JSONObject payload = GeminiTtsClient.buildInteractionsPayload(
                    DjSettings.getTtsModel(), spokenText, styleInstructions, voiceName
            );
            byte[] bodyBytes = payload.toString().getBytes(StandardCharsets.UTF_8);
            conn = (HttpURLConnection) new URL(endpoint.trim()).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("x-goog-api-key", apiKey.trim());
            try (OutputStream os = conn.getOutputStream()) {
                os.write(bodyBytes);
            }
            if (isCancelled != null && isCancelled.getAsBoolean()) {
                return GeminiTtsClient.TtsResult.fail(0, "Cancelado", System.currentTimeMillis() - start);
            }
            int code = conn.getResponseCode();
            byte[] resp = readBytes(code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream(), 8 * 1024 * 1024);
            long elapsed = System.currentTimeMillis() - start;
            if (code >= 200 && code < 300) {
                return GeminiTtsClient.parseAudioResponse(new String(resp, StandardCharsets.UTF_8), elapsed);
            }
            return GeminiTtsClient.TtsResult.fail(code, "Gemini TTS HTTP " + code, elapsed);
        } catch (Throwable t) {
            return GeminiTtsClient.TtsResult.fail(0, "Error Gemini TTS: " + t.getClass().getSimpleName(),
                    System.currentTimeMillis() - start);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private GeminiTtsClient.TtsResult synthesizeOpenAiCompatible(
            String apiKey,
            String spokenText,
            String voiceName,
            BooleanSupplier isCancelled
    ) {
        long start = System.currentTimeMillis();
        String endpoint = DjSettings.getVoiceEndpoint();
        if (endpoint == null || endpoint.trim().isEmpty()) {
            endpoint = "https://api.openai.com/v1/audio/speech";
        }
        String urlErr = DjSecurity.validateEndpointUrl(endpoint, DjSettings.isAllowLocalHttp());
        if (urlErr != null) {
            return GeminiTtsClient.TtsResult.fail(0, "Endpoint TTS bloqueado: " + urlErr, 0);
        }
        HttpURLConnection conn = null;
        try {
            JSONObject payload = new JSONObject();
            payload.put("model", DjSettings.getTtsModel());
            payload.put("voice", voiceName != null && !voiceName.isEmpty() ? voiceName : DjSettings.getVoiceName());
            payload.put("input", spokenText);
            payload.put("response_format", "wav");

            conn = (HttpURLConnection) new URL(endpoint.trim()).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            if (apiKey != null && !apiKey.trim().isEmpty()) {
                conn.setRequestProperty("Authorization", "Bearer " + apiKey.trim());
            }
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload.toString().getBytes(StandardCharsets.UTF_8));
            }
            if (isCancelled != null && isCancelled.getAsBoolean()) {
                return GeminiTtsClient.TtsResult.fail(0, "Cancelado", System.currentTimeMillis() - start);
            }
            int code = conn.getResponseCode();
            long elapsed = System.currentTimeMillis() - start;
            if (code >= 200 && code < 300) {
                byte[] audio = readBytes(conn.getInputStream(), 8 * 1024 * 1024);
                String ct = conn.getContentType();
                if (audio.length < 44) {
                    return GeminiTtsClient.TtsResult.fail(code, "Audio TTS vacío", elapsed);
                }
                return GeminiTtsClient.TtsResult.success(audio, ct != null ? ct : "audio/wav", elapsed);
            }
            return GeminiTtsClient.TtsResult.fail(code, "TTS HTTP " + code, elapsed);
        } catch (Throwable t) {
            return GeminiTtsClient.TtsResult.fail(0, "Error TTS: " + t.getClass().getSimpleName(),
                    System.currentTimeMillis() - start);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static byte[] readBytes(InputStream is, int maxBytes) throws Exception {
        if (is == null) return new byte[0];
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int total = 0, r;
        while ((r = is.read(buf)) != -1) {
            int take = Math.min(r, maxBytes - total);
            if (take > 0) {
                out.write(buf, 0, take);
                total += take;
            }
            if (total >= maxBytes) break;
        }
        return out.toByteArray();
    }
}
