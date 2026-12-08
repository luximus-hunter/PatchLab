package app.patchlab.youtube.ai;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.patchlab.settings.PatchLabPrefs;
import app.patchlab.youtube.player.AdvancedPlayerController;

/**
 * PatchLab AI Video Assistant integrated directly into YouTube.
 *
 * Supported providers:
 * - Gemini (generativelanguage.googleapis.com)
 * - OpenAI (api.openai.com)
 * - OpenRouter (openrouter.ai)
 * - OpenAI-compatible endpoints & custom servers
 *
 * Features:
 * - Summary, Q&A, Smart Chapters (with clickable MM:SS timestamp seek!), Key Points,
 *   Study Notes, Transcript Translation, Bilingual Subtitles, Quizzes, Markdown Export
 * - Local history, result caching, async execution, request cancellation
 * - Strictly OFF by default until user configures provider + API key + explicit consent
 * - Uses only legitimate transcripts or user-supplied text; NEVER fabricates video content!
 */
public final class AiVideoAssistant {
    private static final String TAG = "PatchLab-AI";
    private static final String HISTORY_PREFS = "patchlab_yt_ai_history";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ConcurrentHashMap<String, String> RESULT_CACHE =
            new ConcurrentHashMap<String, String>();
    private static volatile Future<?> activeRequest = null;
    private static volatile String lastCapturedTranscriptVideoId = null;
    private static volatile String lastCapturedTranscript = null;

    public static final String PROVIDER_GEMINI = "gemini";
    public static final String PROVIDER_OPENAI = "openai";
    public static final String PROVIDER_OPENROUTER = "openrouter";
    public static final String PROVIDER_COMPATIBLE = "openai_compatible";
    public static final String PROVIDER_CUSTOM = "custom";

    private AiVideoAssistant() {}

    public static void captureTranscript(String videoId, String transcript) {
        if (videoId != null && transcript != null && transcript.trim().length() >= 20) {
            lastCapturedTranscriptVideoId = videoId;
            lastCapturedTranscript = transcript.trim();
        }
    }

    public static String getDefaultBaseUrl(String provider) {
        if (PROVIDER_GEMINI.equals(provider)) {
            return "https://generativelanguage.googleapis.com/v1beta";
        } else if (PROVIDER_OPENAI.equals(provider)) {
            return "https://api.openai.com/v1";
        } else if (PROVIDER_OPENROUTER.equals(provider)) {
            return "https://openrouter.ai/api/v1";
        }
        return PatchLabPrefs.getString("ai_base_url", "https://api.openai.com/v1");
    }

    public static String getDefaultModel(String provider) {
        if (PROVIDER_GEMINI.equals(provider)) return "gemini-2.5-flash";
        if (PROVIDER_OPENAI.equals(provider)) return "gpt-4o-mini";
        if (PROVIDER_OPENROUTER.equals(provider)) return "google/gemini-2.5-flash";
        return PatchLabPrefs.getString("ai_model_id", "gpt-4o-mini");
    }

    public static void cancelActiveRequest() {
        Future<?> f = activeRequest;
        if (f != null && !f.isDone()) {
            f.cancel(true);
            activeRequest = null;
        }
    }

    public static void clearCacheAndHistory(Context ctx) {
        RESULT_CACHE.clear();
        try {
            if (ctx != null) {
                ctx.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE).edit().clear().apply();
            }
        } catch (Throwable ignored) {
        }
    }

    public static String getStatusSummary(Context ctx) {
        if (!PatchLabPrefs.isAiAssistantEnabled()) return "Desactivado (sin configurar)";
        String prov = PatchLabPrefs.getString("ai_provider", PROVIDER_GEMINI);
        String model = PatchLabPrefs.getString("ai_model_id", getDefaultModel(prov));
        boolean hasKey = AiSecurity.hasApiKey(ctx);
        return prov + " · " + model + (hasKey ? " · Keystore OK" : " · Falta API Key");
    }

    /**
     * Opens the native AI Video Assistant workspace dialog for the currently playing video
     * (or user-provided transcript).
     */
    public static void openAssistantDialog(final Context ctx) {
        if (ctx == null) return;
        AiSecurity.init(ctx);
        if (!PatchLabPrefs.isAiAssistantEnabled() || !AiSecurity.hasApiKey(ctx)) {
            new AlertDialog.Builder(ctx)
                    .setTitle("Asistente de video IA")
                    .setMessage("El asistente permanece desactivado hasta que configures un proveedor, "
                            + "tu API key (almacenada cifrada en Android Keystore) y autorices el envío "
                            + "de transcripciones al proveedor seleccionado.")
                    .setPositiveButton("Configurar ahora", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) { openConfigDialog(ctx); }
                    })
                    .setNegativeButton("Cerrar", null)
                    .show();
            return;
        }

        final String videoId = AdvancedPlayerController.getActiveVideoId();
        final float d = ctx.getResources().getDisplayMetrics().density;

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Math.round(16 * d), Math.round(12 * d), Math.round(16 * d), Math.round(12 * d));
        root.setBackgroundColor(0xFF1D1D1D);

        TextView header = new TextView(ctx);
        header.setText("Asistente de video · " + (videoId != null ? ("ID: " + videoId) : "Sin video activo"));
        header.setTextColor(0xFFA8C7FA);
        header.setTextSize(15f);
        header.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        root.addView(header);

        TextView privacy = new TextView(ctx);
        privacy.setText("Privacidad: Solo se envía la transcripción legítima o el texto que pegues aquí. "
                + "Si no hay transcripción disponible, no se inventará contenido.");
        privacy.setTextColor(0xFFB3B3B3);
        privacy.setTextSize(12f);
        privacy.setPadding(0, Math.round(6 * d), 0, Math.round(8 * d));
        root.addView(privacy);

        final EditText transcriptBox = new EditText(ctx);
        transcriptBox.setHint("Transcripción (automática si existe o pega aquí el texto/subtítulos)");
        transcriptBox.setTextColor(0xFFF1F1F1);
        transcriptBox.setHintTextColor(0xFF888888);
        transcriptBox.setTextSize(13f);
        transcriptBox.setMinLines(3);
        transcriptBox.setMaxLines(6);
        transcriptBox.setBackgroundColor(0xFF141414);
        transcriptBox.setPadding(Math.round(10 * d), Math.round(8 * d), Math.round(10 * d), Math.round(8 * d));
        if (videoId != null && videoId.equals(lastCapturedTranscriptVideoId) && lastCapturedTranscript != null) {
            transcriptBox.setText(lastCapturedTranscript);
        }
        root.addView(transcriptBox);

        final EditText questionBox = new EditText(ctx);
        questionBox.setHint("Pregunta opcional sobre el video...");
        questionBox.setTextColor(0xFFF1F1F1);
        questionBox.setHintTextColor(0xFF888888);
        questionBox.setTextSize(13f);
        questionBox.setSingleLine(true);
        root.addView(questionBox);

        final TextView outputView = new TextView(ctx);
        outputView.setTextColor(0xFFE8E8E8);
        outputView.setTextSize(13f);
        outputView.setTextIsSelectable(true);
        outputView.setPadding(Math.round(8 * d), Math.round(10 * d), Math.round(8 * d), Math.round(10 * d));
        outputView.setText("Selecciona una acción para analizar la transcripción.");

        final String[] lastMarkdown = new String[]{""};

        // Action buttons grid (2 compact rows)
        String[][] actions = new String[][]{
                {"Resumir", "summary"},
                {"Puntos clave", "keypoints"},
                {"Capítulos", "chapters"},
                {"Apuntes", "notes"},
                {"Traducir", "translate"},
                {"Bilingüe", "bilingual"},
                {"Cuestionario", "quiz"},
                {"Preguntar", "qa"},
        };

        LinearLayout row1 = new LinearLayout(ctx);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout row2 = new LinearLayout(ctx);
        row2.setOrientation(LinearLayout.HORIZONTAL);

        for (int i = 0; i < actions.length; i++) {
            final String label = actions[i][0];
            final String mode = actions[i][1];
            Button btn = new Button(ctx);
            btn.setText(label);
            btn.setAllCaps(false);
            btn.setTextSize(11.5f);
            btn.setTextColor(0xFFF1F1F1);
            GradientDrawable bbg = new GradientDrawable();
            bbg.setColor(0xFF252930);
            bbg.setCornerRadius(8 * d);
            btn.setBackground(bbg);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            blp.setMargins(Math.round(2 * d), Math.round(4 * d), Math.round(2 * d), Math.round(2 * d));
            btn.setLayoutParams(blp);
            btn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    runTask(ctx, videoId, mode, transcriptBox.getText().toString(),
                            questionBox.getText().toString(), outputView, lastMarkdown);
                }
            });
            (i < 4 ? row1 : row2).addView(btn);
        }
        root.addView(row1);
        root.addView(row2);

        ScrollView outScroll = new ScrollView(ctx);
        outScroll.addView(outputView);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(220 * d));
        slp.topMargin = Math.round(8 * d);
        root.addView(outScroll, slp);

        AlertDialog dlg = new AlertDialog.Builder(ctx)
                .setView(root)
                .setPositiveButton("Exportar Markdown", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String md = lastMarkdown[0];
                        if (md == null || md.isEmpty()) {
                            Toast.makeText(ctx, "No hay resultado para exportar aún.", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("PatchLab AI Notes", md));
                            Toast.makeText(ctx, "Markdown copiado al portapapeles", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNeutralButton("Cancelar petición", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        cancelActiveRequest();
                        Toast.makeText(ctx, "Solicitud cancelada", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cerrar", null)
                .create();
        dlg.show();
    }

    public static void openConfigDialog(final Context ctx) {
        if (ctx == null) return;
        AiSecurity.init(ctx);
        float d = ctx.getResources().getDisplayMetrics().density;
        ScrollView sv = new ScrollView(ctx);
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Math.round(18 * d), Math.round(14 * d), Math.round(18 * d), Math.round(14 * d));
        box.setBackgroundColor(0xFF1D1D1D);

        final String[] providers = new String[]{
                PROVIDER_GEMINI, PROVIDER_OPENAI, PROVIDER_OPENROUTER, PROVIDER_COMPATIBLE, PROVIDER_CUSTOM
        };
        String curProv = PatchLabPrefs.getString("ai_provider", PROVIDER_GEMINI);

        final EditText edProv = makeField(ctx, "Proveedor (gemini / openai / openrouter / openai_compatible / custom)", curProv);
        final EditText edBaseUrl = makeField(ctx, "Base URL", PatchLabPrefs.getString("ai_base_url", getDefaultBaseUrl(curProv)));
        final EditText edModel = makeField(ctx, "ID del modelo", PatchLabPrefs.getString("ai_model_id", getDefaultModel(curProv)));
        final EditText edApiKey = makeField(ctx, "API Key (actual: " + AiSecurity.getMaskedApiKey(ctx) + ")", "");
        edApiKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText edTemp = makeField(ctx, "Temperature (opcional, ej. 0.4)", PatchLabPrefs.getString("ai_temperature", "0.4"));
        final EditText edMaxTokens = makeField(ctx, "Límite salida (tokens)", String.valueOf(PatchLabPrefs.getInt("ai_max_output_tokens", 1200)));
        final EditText edLang = makeField(ctx, "Idioma de respuesta (es / en)", PatchLabPrefs.getString("ai_language", "es"));
        final EditText edTimeout = makeField(ctx, "Timeout (segundos)", String.valueOf(PatchLabPrefs.getInt("ai_timeout_sec", 30)));

        box.addView(edProv);
        box.addView(edBaseUrl);
        box.addView(edModel);
        box.addView(edApiKey);
        box.addView(edTemp);
        box.addView(edMaxTokens);
        box.addView(edLang);
        box.addView(edTimeout);
        sv.addView(box);

        new AlertDialog.Builder(ctx)
                .setTitle("Configurar Asistente de Video IA")
                .setView(sv)
                .setPositiveButton("Guardar y activar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String prov = edProv.getText().toString().trim().toLowerCase(Locale.ROOT);
                        if (prov.isEmpty()) prov = PROVIDER_GEMINI;
                        String base = edBaseUrl.getText().toString().trim();
                        if (base.isEmpty()) base = getDefaultBaseUrl(prov);
                        boolean allowLan = PatchLabPrefs.isEnabled("ai_allow_local_http", false);
                        String urlErr = AiSecurity.validateEndpointUrl(base, allowLan);
                        if (urlErr != null) {
                            Toast.makeText(ctx, "URL inválida: " + urlErr, Toast.LENGTH_LONG).show();
                            return;
                        }
                        PatchLabPrefs.setString("ai_provider", prov);
                        PatchLabPrefs.setString("ai_base_url", base);
                        PatchLabPrefs.setString("ai_model_id", edModel.getText().toString().trim());
                        PatchLabPrefs.setString("ai_temperature", edTemp.getText().toString().trim());
                        PatchLabPrefs.setString("ai_language", edLang.getText().toString().trim());
                        try { PatchLabPrefs.setInt("ai_max_output_tokens", Integer.parseInt(edMaxTokens.getText().toString().trim())); } catch (Throwable ignored) {}
                        try { PatchLabPrefs.setInt("ai_timeout_sec", Integer.parseInt(edTimeout.getText().toString().trim())); } catch (Throwable ignored) {}
                        String keyIn = edApiKey.getText().toString().trim();
                        if (!keyIn.isEmpty()) {
                            AiSecurity.saveApiKey(ctx, keyIn);
                        }
                        PatchLabPrefs.setEnabled("ai_external_consent", true);
                        PatchLabPrefs.setEnabled("ai_assistant_enabled", AiSecurity.hasApiKey(ctx));
                        Toast.makeText(ctx, "Configuración IA guardada en Android Keystore", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNeutralButton("Borrar API Key", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        AiSecurity.deleteApiKey(ctx);
                        PatchLabPrefs.setEnabled("ai_assistant_enabled", false);
                        Toast.makeText(ctx, "API Key eliminada y asistente desactivado", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private static EditText makeField(Context ctx, String hint, String value) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setText(value);
        et.setTextColor(0xFFF1F1F1);
        et.setHintTextColor(0xFF9E9E9E);
        et.setTextSize(13.5f);
        return et;
    }

    private static void runTask(
            final Context ctx, final String videoId, final String mode,
            final String userTranscript, final String question,
            final TextView outputView, final String[] lastMarkdown
    ) {
        if (!PatchLabPrefs.isAiConsentGranted()) {
            outputView.setText("Se requiere consentimiento explícito antes de enviar datos a proveedores externos.");
            return;
        }
        final String transcript = userTranscript != null ? userTranscript.trim() : "";
        if (transcript.length() < 20) {
            outputView.setText("No existe una transcripción disponible para este video.\n\n"
                    + "PatchLab no inventa contenido del video. Activa los subtítulos del video o "
                    + "pega la transcripción en el cuadro superior para continuar.");
            return;
        }

        final String cacheKey = (videoId != null ? videoId : "manual") + "|" + mode + "|"
                + transcript.hashCode() + "|" + (question != null ? question.hashCode() : 0);
        String cached = RESULT_CACHE.get(cacheKey);
        if (cached != null) {
            lastMarkdown[0] = cached;
            outputView.setText(cached);
            return;
        }

        cancelActiveRequest();
        outputView.setText("Procesando con IA...");

        activeRequest = EXECUTOR.submit(new Runnable() {
            @Override
            public void run() {
                try {
                    String result = executeLlmRequest(ctx, mode, transcript, question);
                    RESULT_CACHE.put(cacheKey, result);
                    saveHistoryEntry(ctx, videoId, mode, result);
                    final String finalRes = result;
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            lastMarkdown[0] = finalRes;
                            outputView.setText(finalRes);
                            // If result contains a timestamp like [01:23], allow seeking via toast hint
                            Matcher m = Pattern.compile("\\b(\\d{1,2}):(\\d{2})\\b").matcher(finalRes);
                            if (m.find()) {
                                outputView.setOnLongClickListener(new View.OnLongClickListener() {
                                    @Override
                                    public boolean onLongClick(View v) {
                                        seekFirstTimestamp(finalRes);
                                        return true;
                                    }
                                });
                            }
                        }
                    });
                } catch (final Throwable t) {
                    final String safeErr = AiSecurity.redactSecrets(t.getMessage());
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            outputView.setText("Error al consultar el proveedor IA:\n" + safeErr);
                        }
                    });
                }
            }
        });
    }

    private static void seekFirstTimestamp(String text) {
        Matcher m = Pattern.compile("\\b(\\d{1,2}):(\\d{2})\\b").matcher(text);
        if (m.find()) {
            long min = Long.parseLong(m.group(1));
            long sec = Long.parseLong(m.group(2));
            AdvancedPlayerController.requestSeekToMs((min * 60L + sec) * 1000L);
        }
    }

    private static String buildPrompt(String mode, String transcript, String question, String lang) {
        int maxCtxChars = Math.max(2000, Math.min(48000, PatchLabPrefs.getInt("ai_max_context_chars", 16000)));
        String clipped = transcript.length() > maxCtxChars ? transcript.substring(0, maxCtxChars) : transcript;
        String baseRule = "Usa ÚNICAMENTE la transcripción proporcionada. No inventes datos que no aparezcan. "
                + "Idioma de respuesta: " + lang + ". Usa formato Markdown limpio con referencias de tiempo MM:SS cuando existan.\n\n";
        switch (mode) {
            case "keypoints":
                return baseRule + "Extrae los puntos importantes en viñetas concisas:\n\n" + clipped;
            case "chapters":
                return baseRule + "Genera capítulos inteligentes con marca de tiempo (MM:SS - Título - breve descripción):\n\n" + clipped;
            case "notes":
                return baseRule + "Genera apuntes de estudio estructurados (títulos, conceptos clave y conclusiones):\n\n" + clipped;
            case "translate":
                return baseRule + "Traduce fielmente la transcripción al idioma solicitado conservando marcas de tiempo:\n\n" + clipped;
            case "bilingual":
                return baseRule + "Genera subtítulos bilingües (línea original + traducción debajo) en bloques claros:\n\n" + clipped;
            case "quiz":
                return baseRule + "Crea un cuestionario de 5 preguntas de opción múltiple con respuestas explicadas al final:\n\n" + clipped;
            case "qa":
                return baseRule + "Responde a esta pregunta del usuario basándote solo en la transcripción.\nPregunta: "
                        + (question == null || question.trim().isEmpty() ? "¿De qué trata el video?" : question.trim())
                        + "\n\nTranscripción:\n" + clipped;
            case "summary":
            default:
                return baseRule + "Resume el video de forma clara, precisa y estructurada:\n\n" + clipped;
        }
    }

    private static String executeLlmRequest(Context ctx, String mode, String transcript, String question) throws Exception {
        String provider = PatchLabPrefs.getString("ai_provider", PROVIDER_GEMINI);
        String baseUrl = PatchLabPrefs.getString("ai_base_url", getDefaultBaseUrl(provider)).replaceAll("/+$", "");
        String model = PatchLabPrefs.getString("ai_model_id", getDefaultModel(provider));
        String apiKey = AiSecurity.getApiKey(ctx);
        if (apiKey == null || apiKey.isEmpty()) throw new IllegalStateException("Falta API Key en Keystore");
        boolean allowLan = PatchLabPrefs.isEnabled("ai_allow_local_http", false);
        String err = AiSecurity.validateEndpointUrl(baseUrl, allowLan);
        if (err != null) throw new IllegalArgumentException(err);

        String lang = PatchLabPrefs.getString("ai_language", "es");
        int timeoutMs = Math.max(5, Math.min(120, PatchLabPrefs.getInt("ai_timeout_sec", 30))) * 1000;
        int maxTokens = Math.max(128, Math.min(8192, PatchLabPrefs.getInt("ai_max_output_tokens", 1200)));
        String tempStr = PatchLabPrefs.getString("ai_temperature", "0.4").trim();
        String prompt = buildPrompt(mode, transcript, question, lang);

        HttpURLConnection conn = null;
        try {
            if (PROVIDER_GEMINI.equals(provider)) {
                String endpoint = baseUrl + "/models/" + model + ":generateContent";
                conn = app.patchlab.youtube.net.PatchLabHttp.openConnection(new URL(endpoint));
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(timeoutMs);
                conn.setReadTimeout(timeoutMs);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                conn.setRequestProperty("x-goog-api-key", apiKey);

                JSONObject part = new JSONObject().put("text", prompt);
                JSONObject content = new JSONObject().put("parts", new JSONArray().put(part));
                JSONObject genCfg = new JSONObject().put("maxOutputTokens", maxTokens);
                if (!tempStr.isEmpty()) {
                    try { genCfg.put("temperature", Double.parseDouble(tempStr)); } catch (Throwable ignored) {}
                }
                JSONObject payload = new JSONObject()
                        .put("contents", new JSONArray().put(content))
                        .put("generationConfig", genCfg);
                writeBody(conn, payload.toString());
                int code = conn.getResponseCode();
                String resp = readAll(code < 400 ? conn.getInputStream() : conn.getErrorStream());
                if (code >= 400) throw new IllegalStateException("HTTP " + code + ": " + resp);
                JSONObject json = new JSONObject(resp);
                return json.getJSONArray("candidates").getJSONObject(0)
                        .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
            } else {
                String endpoint = baseUrl.endsWith("/chat/completions") ? baseUrl : (baseUrl + "/chat/completions");
                conn = app.patchlab.youtube.net.PatchLabHttp.openConnection(new URL(endpoint));
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(timeoutMs);
                conn.setReadTimeout(timeoutMs);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                conn.setRequestProperty("Authorization", "Bearer " + apiKey);
                if (PROVIDER_OPENROUTER.equals(provider)) {
                    conn.setRequestProperty("HTTP-Referer", PatchLabPrefs.REPO_URL);
                    conn.setRequestProperty("X-Title", "PatchLab YouTube");
                }
                JSONArray msgs = new JSONArray();
                msgs.put(new JSONObject().put("role", "system")
                        .put("content", "Eres el asistente de video de PatchLab. Responde solo usando la transcripción."));
                msgs.put(new JSONObject().put("role", "user").put("content", prompt));
                JSONObject payload = new JSONObject()
                        .put("model", model)
                        .put("messages", msgs)
                        .put("max_tokens", maxTokens);
                if (!tempStr.isEmpty()) {
                    try { payload.put("temperature", Double.parseDouble(tempStr)); } catch (Throwable ignored) {}
                }
                writeBody(conn, payload.toString());
                int code = conn.getResponseCode();
                String resp = readAll(code < 400 ? conn.getInputStream() : conn.getErrorStream());
                if (code >= 400) throw new IllegalStateException("HTTP " + code + ": " + resp);
                JSONObject json = new JSONObject(resp);
                return json.getJSONArray("choices").getJSONObject(0)
                        .getJSONObject("message").getString("content");
            }
        } finally {
            if (conn != null) try { conn.disconnect(); } catch (Throwable ignored) {}
        }
    }

    private static void writeBody(HttpURLConnection conn, String body) throws Exception {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        OutputStream os = conn.getOutputStream();
        try { os.write(bytes); } finally { os.close(); }
    }

    private static String readAll(InputStream is) throws Exception {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
        } finally {
            br.close();
        }
        return sb.toString();
    }

    private static void saveHistoryEntry(Context ctx, String videoId, String mode, String result) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE);
            JSONArray arr = new JSONArray(sp.getString("entries", "[]"));
            JSONObject item = new JSONObject();
            item.put("ts", System.currentTimeMillis());
            item.put("videoId", videoId != null ? videoId : "manual");
            item.put("mode", mode);
            item.put("preview", result.length() > 240 ? result.substring(0, 240) : result);
            arr.put(item);
            while (arr.length() > 25) arr.remove(0);
            sp.edit().putString("entries", arr.toString()).apply();
        } catch (Throwable ignored) {
        }
    }
}
