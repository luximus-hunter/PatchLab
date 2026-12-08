package app.patchlab.music.aidj;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Centralized PatchLab AI DJ Intelligence 2.0 Settings Hub.
 * Organized into 7 functional dark-theme sections (zero fake/unimplemented controls):
 *   1. General
 *   2. AI DJ
 *   3. AI Brain (multi-provider + custom endpoints + fallback + live tests)
 *   4. Voice Engine (Gemini 3.8 Flash TTS / Charon / V4.1 Signature DJ + mixing)
 *   5. Music Intelligence (8 modes, mood, discovery/diversity, custom AI session, exclusions)
 *   6. Memoria y Privacidad (memory, profile sharing, local HTTP opt-in, clear actions)
 *   7. Advanced (cost/token budgets, cache, secret-free JSON export/import, diagnostics)
 */
public final class DjSettingsDialog {

    private static final int BG_DARK = 0xFF141418;
    private static final int CARD_DARK = 0xFF1E1E26;
    private static final int BTN_DARK = 0xFF2B2B38;
    private static final int ACCENT = 0xFFE53935;
    private static final int ACCENT_BLUE = 0xFF1E88E5;
    private static final int TEXT_PRIMARY = 0xFFF5F5F7;
    private static final int TEXT_SECONDARY = 0xFFB0B3BE;

    private static final String[] SECTIONS = new String[] {
            "General",
            "AI DJ",
            "AI Brain",
            "Voice Engine",
            "Music Intelligence",
            "Memoria y Privacidad",
            "Advanced"
    };

    private DjSettingsDialog() {}

    public static void show(final Context ctx) {
        if (ctx == null) return;
        final Handler main = new Handler(Looper.getMainLooper());
        final DjCore core = DjCore.get();
        final float dp = ctx.getResources().getDisplayMetrics().density;

        LinearLayout outer = new LinearLayout(ctx);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(BG_DARK);

        // Header
        TextView title = makeText(ctx, "PatchLab · AI DJ Intelligence 2.0", 17, TEXT_PRIMARY, true);
        int pad = (int) (14 * dp);
        title.setPadding(pad, pad, pad, (int) (6 * dp));
        outer.addView(title);

        // Horizontal 7-section tab bar
        HorizontalScrollView tabScroll = new HorizontalScrollView(ctx);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.setBackgroundColor(0xFF1A1A22);
        LinearLayout tabBar = new LinearLayout(ctx);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setPadding((int) (8 * dp), (int) (6 * dp), (int) (8 * dp), (int) (6 * dp));
        tabScroll.addView(tabBar);
        outer.addView(tabScroll);

        // Scrollable section container
        ScrollView bodyScroll = new ScrollView(ctx);
        bodyScroll.setBackgroundColor(BG_DARK);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) (460 * dp));
        bodyScroll.setLayoutParams(scrollLp);
        final LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(pad, (int) (10 * dp), pad, pad);
        bodyScroll.addView(content);
        outer.addView(bodyScroll);

        final Button[] tabButtons = new Button[SECTIONS.length];
        final Runnable[] renderers = new Runnable[SECTIONS.length];

        final int[] activeIdx = new int[] { 0 };
        final Runnable refreshTabStyles = () -> {
            for (int i = 0; i < tabButtons.length; i++) {
                boolean sel = (i == activeIdx[0]);
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(sel ? ACCENT : BTN_DARK);
                bg.setCornerRadius(14 * dp);
                tabButtons[i].setBackground(bg);
                tabButtons[i].setTextColor(sel ? Color.WHITE : TEXT_SECONDARY);
            }
        };

        renderers[0] = () -> renderGeneral(ctx, content, core, dp);
        renderers[1] = () -> renderAiDj(ctx, content, core, main, dp);
        renderers[2] = () -> renderAiBrain(ctx, content, core, main, dp);
        renderers[3] = () -> renderVoiceEngine(ctx, content, core, main, dp);
        renderers[4] = () -> renderMusicIntelligence(ctx, content, core, main, dp);
        renderers[5] = () -> renderMemoryPrivacy(ctx, content, core, dp);
        renderers[6] = () -> renderAdvanced(ctx, content, core, dp);

        for (int i = 0; i < SECTIONS.length; i++) {
            final int idx = i;
            Button tb = new Button(ctx);
            tb.setText(SECTIONS[i]);
            tb.setAllCaps(false);
            tb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tb.setPadding((int) (12 * dp), (int) (6 * dp), (int) (12 * dp), (int) (6 * dp));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins((int) (4 * dp), 0, (int) (4 * dp), 0);
            tb.setLayoutParams(lp);
            tb.setOnClickListener(v -> {
                activeIdx[0] = idx;
                refreshTabStyles.run();
                content.removeAllViews();
                renderers[idx].run();
                bodyScroll.scrollTo(0, 0);
            });
            tabButtons[i] = tb;
            tabBar.addView(tb);
        }

        // Initial render: General
        refreshTabStyles.run();
        renderers[0].run();

        AlertDialog dialog = new AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setView(outer)
                .setPositiveButton("Cerrar", null)
                .create();
        dialog.show();
    }

    // ==================== 1. GENERAL ====================
    private static void renderGeneral(Context ctx, LinearLayout root, DjCore core, float dp) {
        root.addView(makeSectionHeader(ctx, "1. General · Control Maestro", dp));

        Switch enableSw = makeSwitch(ctx, "Activar AI DJ Intelligence 2.0", DjSettings.isEnabled(), dp);
        enableSw.setOnCheckedChangeListener((b, checked) -> {
            core.setEnabled(checked);
            toast(ctx, checked ? "AI DJ 2.0 activado" : "AI DJ 2.0 desactivado");
        });
        root.addView(enableSw);

        Switch pillSw = makeSwitch(ctx, "Mostrar botón DJ en el reproductor", DjSettings.isShowPlayerButton(), dp);
        pillSw.setOnCheckedChangeListener((b, checked) -> {
            DjSettings.setShowPlayerButton(checked);
            DjUiController.refreshIndicator();
        });
        root.addView(pillSw);

        root.addView(makeLabel(ctx, "Idioma preferido", dp));
        DjSettings.Language[] langs = DjSettings.Language.values();
        String[] langLabels = new String[langs.length];
        int langSel = 0;
        for (int i = 0; i < langs.length; i++) {
            langLabels[i] = langs[i].labelEs;
            if (langs[i] == DjSettings.getLanguage()) langSel = i;
        }
        Spinner langSp = makeSpinner(ctx, langLabels, langSel, dp);
        langSp.setOnItemSelectedListener(onSelect(pos -> DjSettings.setLanguage(langs[pos])));
        root.addView(langSp);

        root.addView(makeLabel(ctx, "Tu nombre o apodo (opcional)", dp));
        final EditText nameEt = makeInput(ctx, "Opcional: cómo te puede llamar el DJ", dp);
        nameEt.setText(DjSettings.getListenerName());
        root.addView(nameEt);

        Button saveNameBtn = makeBtn(ctx, "Guardar nombre", BTN_DARK, dp);
        saveNameBtn.setOnClickListener(v -> {
            DjSettings.setListenerName(nameEt.getText().toString().trim());
            toast(ctx, "Nombre guardado");
        });
        root.addView(saveNameBtn);

        Button quickPanelBtn = makeBtn(ctx, "Abrir Panel Rápido (13 controles de feedback)", ACCENT_BLUE, dp);
        quickPanelBtn.setOnClickListener(v -> DjFeedbackDialog.show(ctx));
        root.addView(quickPanelBtn);

        LlmProviderConfig brain = DjSettings.getBrainPrimaryConfig();
        root.addView(makeCardText(ctx,
                "Resumen activo:\n"
                        + "• Motor A (Brain): " + brain.name + " (" + brain.modelId + ")\n"
                        + "• Motor B (Voz): " + DjPersonalityEngine.getProfileSummary() + "\n"
                        + "• Modo musical: " + DjSettings.getMusicMode().labelEs + "\n"
                        + "• Frecuencia: " + DjSettings.getFrequency().labelEs,
                dp));
    }

    // ==================== 2. AI DJ ====================
    private static void renderAiDj(Context ctx, LinearLayout root, DjCore core, Handler main, float dp) {
        root.addView(makeSectionHeader(ctx, "2. AI DJ · Frecuencia y Comportamiento", dp));

        root.addView(makeLabel(ctx, "Frecuencia de intervenciones (predeterminado: Inteligente)", dp));
        DjSettings.Frequency[] freqs = DjSettings.Frequency.values();
        String[] freqLabels = new String[freqs.length];
        int fSel = 0;
        for (int i = 0; i < freqs.length; i++) {
            freqLabels[i] = freqs[i].labelEs;
            if (freqs[i] == DjSettings.getFrequency()) fSel = i;
        }
        Spinner freqSp = makeSpinner(ctx, freqLabels, fSel, dp);
        freqSp.setOnItemSelectedListener(onSelect(pos -> DjSettings.setFrequency(freqs[pos])));
        root.addView(freqSp);

        root.addView(makeSeekRow(ctx, "Intervalo personalizado (minutos)", 2, 60,
                DjSettings.getCustomIntervalMinutes(), " min", DjSettings::setCustomIntervalMinutes, dp));

        root.addView(makeSeekRow(ctx, "Duración máxima locución", 5, 25,
                DjSettings.getMaxSpeechSeconds(), " s", DjSettings::setMaxSpeechSeconds, dp));

        root.addView(makeSeekRow(ctx, "Nivel de energía del DJ", 10, 100,
                DjSettings.getEnergyLevel(), "%", DjSettings::setEnergyLevel, dp));

        root.addView(makeSeekRow(ctx, "Nivel de humor / espontaneidad", 0, 100,
                DjSettings.getHumorLevel(), "%", DjSettings::setHumorLevel, dp));

        root.addView(makeLabel(ctx, "Modo de transición", dp));
        DjSettings.TransitionMode[] tms = DjSettings.TransitionMode.values();
        String[] tmLabels = new String[tms.length];
        int tmSel = 0;
        for (int i = 0; i < tms.length; i++) {
            tmLabels[i] = tms[i].labelEs;
            if (tms[i] == DjSettings.getTransitionMode()) tmSel = i;
        }
        Spinner tmSp = makeSpinner(ctx, tmLabels, tmSel, dp);
        tmSp.setOnItemSelectedListener(onSelect(pos -> DjSettings.setTransitionMode(tms[pos])));
        root.addView(tmSp);

        Switch midSw = makeSwitch(ctx, "Permitir interrupción a mitad de canción (OFF recomendado)",
                DjSettings.isAllowMidSongInterrupt(), dp);
        midSw.setOnCheckedChangeListener((b, c) -> DjSettings.setAllowMidSongInterrupt(c));
        root.addView(midSw);

        root.addView(makeLabel(ctx, "System Prompt personalizado del Brain (vacío = oficial 2.0)", dp));
        final EditText sysPromptEt = makeMultilineInput(ctx, "Opcional: sobreescribe las reglas base del AI DJ Brain", 3, dp);
        sysPromptEt.setText(DjSettings.getCustomSystemPrompt());
        root.addView(sysPromptEt);

        LinearLayout spRow = new LinearLayout(ctx);
        spRow.setOrientation(LinearLayout.HORIZONTAL);
        Button saveSp = makeBtn(ctx, "Guardar prompt", BTN_DARK, dp);
        saveSp.setOnClickListener(v -> {
            DjSettings.setCustomSystemPrompt(sysPromptEt.getText().toString().trim());
            toast(ctx, "System prompt actualizado");
        });
        Button resetSp = makeBtn(ctx, "Restaurar oficial", BTN_DARK, dp);
        resetSp.setOnClickListener(v -> {
            DjSettings.setCustomSystemPrompt("");
            sysPromptEt.setText("");
            toast(ctx, "System prompt oficial restaurado");
        });
        addWeighted(spRow, saveSp, dp);
        addWeighted(spRow, resetSp, dp);
        root.addView(spRow);

        final TextView testOut = makeCardText(ctx, "Listo para evaluar una intervención bajo demanda.", dp);
        Button triggerBtn = makeBtn(ctx, "Probar evaluación / intervención ahora", ACCENT, dp);
        triggerBtn.setOnClickListener(v -> {
            testOut.setText("Ejecutando ciclo agéntico AI DJ 2.0…");
            core.triggerDjNowAsync((ok, msg) -> main.post(() -> testOut.setText(msg)));
        });
        root.addView(triggerBtn);
        root.addView(testOut);
    }

    // ==================== 3. AI BRAIN ====================
    private static void renderAiBrain(Context ctx, LinearLayout root, DjCore core, Handler main, float dp) {
        root.addView(makeSectionHeader(ctx, "3. AI Brain · Motor A (Multiproveedor)", dp));
        final LlmProviderConfig cfg = DjSettings.getBrainPrimaryConfig();

        root.addView(makeLabel(ctx, "Cargar preset editable (13 proveedores + local)", dp));
        LlmProviderConfig.Preset[] presets = LlmProviderConfig.Preset.values();
        String[] presetLabels = new String[presets.length + 1];
        presetLabels[0] = "— Mantener configuración actual (" + cfg.name + ") —";
        for (int i = 0; i < presets.length; i++) presetLabels[i + 1] = presets[i].label;
        Spinner presetSp = makeSpinner(ctx, presetLabels, 0, dp);
        root.addView(presetSp);

        root.addView(makeLabel(ctx, "Protocolo API", dp));
        LlmProviderConfig.Protocol[] protos = LlmProviderConfig.Protocol.values();
        String[] protoLabels = new String[protos.length];
        int pSel = 0;
        for (int i = 0; i < protos.length; i++) {
            protoLabels[i] = protos[i].label;
            if (protos[i] == cfg.protocol) pSel = i;
        }
        final Spinner protoSp = makeSpinner(ctx, protoLabels, pSel, dp);
        root.addView(protoSp);

        root.addView(makeLabel(ctx, "Nombre visible del proveedor", dp));
        final EditText nameEt = makeInput(ctx, "Ej: Anthropic Claude / DeepSeek / Ollama", dp);
        nameEt.setText(cfg.name);
        root.addView(nameEt);

        root.addView(makeLabel(ctx, "Base URL (HTTPS obligatorio; HTTP solo LAN/local opt-in)", dp));
        final EditText baseUrlEt = makeInput(ctx, "https://api.openai.com", dp);
        baseUrlEt.setText(cfg.baseUrl);
        root.addView(baseUrlEt);

        root.addView(makeLabel(ctx, "Endpoint path personalizado (opcional; vacío = estándar)", dp));
        final EditText pathEt = makeInput(ctx, "/v1/chat/completions", dp);
        pathEt.setText(cfg.endpointPath);
        root.addView(pathEt);

        root.addView(makeLabel(ctx, "Model ID", dp));
        final EditText modelEt = makeInput(ctx, "Ej: gpt-4.1-mini, claude-sonnet-4-5, deepseek-chat", dp);
        modelEt.setText(cfg.modelId);
        root.addView(modelEt);

        root.addView(makeLabel(ctx, "Headers personalizados JSON (opcional)", dp));
        final EditText headersEt = makeInput(ctx, "{\"HTTP-Referer\":\"https://patchlab\"}", dp);
        headersEt.setText(cfg.extraHeadersJson);
        root.addView(headersEt);

        root.addView(makeLabel(ctx, "Parámetros: Temp / TopP / MaxTokens / Timeout(ms) / Retries", dp));
        final EditText paramsEt = makeInput(ctx, "0.75, 0.95, 420, 15000, 1", dp);
        paramsEt.setText(cfg.temperature + ", " + cfg.topP + ", " + cfg.maxOutputTokens + ", "
                + cfg.timeoutMs + ", " + cfg.maxRetries);
        root.addView(paramsEt);

        root.addView(makeLabel(ctx, "Reasoning effort (opcional: low, medium, high o vacío)", dp));
        final EditText reasoningEt = makeInput(ctx, "Vacío / low / medium / high", dp);
        reasoningEt.setText(cfg.reasoningEffort);
        root.addView(reasoningEt);

        final Switch jsonSw = makeSwitch(ctx, "Soporta JSON estructurado", cfg.supportsStructuredJson, dp);
        final Switch reqKeySw = makeSwitch(ctx, "Requiere API Key", cfg.requiresApiKey, dp);
        final Switch localHttpSw = makeSwitch(ctx, "Permitir HTTP local/LAN en este endpoint", cfg.allowLocalHttp, dp);
        root.addView(jsonSw);
        root.addView(reqKeySw);
        root.addView(localHttpSw);

        presetSp.setOnItemSelectedListener(onSelect(pos -> {
            if (pos <= 0) return;
            LlmProviderConfig p = LlmProviderConfig.fromPreset(presets[pos - 1]);
            nameEt.setText(p.name);
            baseUrlEt.setText(p.baseUrl);
            pathEt.setText(p.endpointPath);
            modelEt.setText(p.modelId);
            jsonSw.setChecked(p.supportsStructuredJson);
            reqKeySw.setChecked(p.requiresApiKey);
            localHttpSw.setChecked(p.allowLocalHttp);
            for (int i = 0; i < protos.length; i++) {
                if (protos[i] == p.protocol) protoSp.setSelection(i);
            }
        }));

        // Brain Primary API Key (Keystore AES-256-GCM)
        root.addView(makeLabel(ctx, "API Key Motor A (cifrada en Android Keystore: "
                + DjSecurity.getMaskedSecret(DjSecurity.SLOT_BRAIN_PRIMARY_KEY) + ")", dp));
        final EditText keyEt = makePasswordInput(ctx, "Pega aquí tu API Key del proveedor Brain", dp);
        root.addView(keyEt);

        final Runnable saveBrainFromForm = () -> {
            LlmProviderConfig updated = new LlmProviderConfig();
            updated.name = nameEt.getText().toString().trim();
            if (updated.name.isEmpty()) updated.name = "Custom Brain";
            updated.protocol = protos[protoSp.getSelectedItemPosition()];
            updated.baseUrl = baseUrlEt.getText().toString().trim();
            updated.endpointPath = pathEt.getText().toString().trim();
            updated.modelId = modelEt.getText().toString().trim();
            updated.extraHeadersJson = headersEt.getText().toString().trim();
            if (updated.extraHeadersJson.isEmpty()) updated.extraHeadersJson = "{}";
            updated.reasoningEffort = reasoningEt.getText().toString().trim();
            updated.supportsStructuredJson = jsonSw.isChecked();
            updated.requiresApiKey = reqKeySw.isChecked();
            updated.allowLocalHttp = localHttpSw.isChecked();
            String[] pp = paramsEt.getText().toString().split(",");
            try { if (pp.length > 0) updated.temperature = Double.parseDouble(pp[0].trim()); } catch (Throwable ignored) {}
            try { if (pp.length > 1) updated.topP = Double.parseDouble(pp[1].trim()); } catch (Throwable ignored) {}
            try { if (pp.length > 2) updated.maxOutputTokens = Integer.parseInt(pp[2].trim()); } catch (Throwable ignored) {}
            try { if (pp.length > 3) updated.timeoutMs = Integer.parseInt(pp[3].trim()); } catch (Throwable ignored) {}
            try { if (pp.length > 4) updated.maxRetries = Integer.parseInt(pp[4].trim()); } catch (Throwable ignored) {}
            DjSettings.setBrainPrimaryConfig(updated);
            String rawKey = keyEt.getText().toString().trim();
            if (!rawKey.isEmpty()) {
                DjSecurity.saveSecret(DjSecurity.SLOT_BRAIN_PRIMARY_KEY, rawKey);
                keyEt.setText("");
            }
        };

        LinearLayout keyRow = new LinearLayout(ctx);
        keyRow.setOrientation(LinearLayout.HORIZONTAL);
        Button saveBrainBtn = makeBtn(ctx, "Guardar AI Brain", ACCENT, dp);
        saveBrainBtn.setOnClickListener(v -> {
            saveBrainFromForm.run();
            toast(ctx, "AI Brain guardado (Keystore: " + DjSecurity.getMaskedSecret(DjSecurity.SLOT_BRAIN_PRIMARY_KEY) + ")");
        });
        Button delBrainKeyBtn = makeBtn(ctx, "Borrar API Key", BTN_DARK, dp);
        delBrainKeyBtn.setOnClickListener(v -> {
            DjSecurity.deleteSecret(DjSecurity.SLOT_BRAIN_PRIMARY_KEY);
            toast(ctx, "API Key del Brain eliminada");
        });
        addWeighted(keyRow, saveBrainBtn, dp);
        addWeighted(keyRow, delBrainKeyBtn, dp);
        root.addView(keyRow);

        // Live Brain diagnostic tests
        final TextView brainDiagTv = makeCardText(ctx, "Pruebas listas: Listar modelos, Conexión, Razonamiento y JSON.", dp);
        LinearLayout testRow1 = new LinearLayout(ctx);
        testRow1.setOrientation(LinearLayout.HORIZONTAL);
        Button listModelsBtn = makeBtn(ctx, "Listar modelos", ACCENT_BLUE, dp);
        listModelsBtn.setOnClickListener(v -> {
            saveBrainFromForm.run();
            brainDiagTv.setText("Consultando modelos disponibles…");
            core.listBrainModelsAsync(DjSettings.getBrainPrimaryConfig(), false,
                    (ok, msg) -> main.post(() -> brainDiagTv.setText(msg)));
        });
        Button testConnBtn = makeBtn(ctx, "Probar conexión", ACCENT_BLUE, dp);
        testConnBtn.setOnClickListener(v -> {
            saveBrainFromForm.run();
            brainDiagTv.setText("Probando conexión con " + DjSettings.getBrainPrimaryConfig().name + "…");
            core.testBrainConnectionAsync(DjSettings.getBrainPrimaryConfig(), false,
                    (ok, msg) -> main.post(() -> brainDiagTv.setText(msg)));
        });
        addWeighted(testRow1, listModelsBtn, dp);
        addWeighted(testRow1, testConnBtn, dp);
        root.addView(testRow1);

        LinearLayout testRow2 = new LinearLayout(ctx);
        testRow2.setOrientation(LinearLayout.HORIZONTAL);
        Button testReasonBtn = makeBtn(ctx, "Probar razonamiento", BTN_DARK, dp);
        testReasonBtn.setOnClickListener(v -> {
            saveBrainFromForm.run();
            brainDiagTv.setText("Evaluando razonamiento musical…");
            core.testBrainReasoningAsync(DjSettings.getBrainPrimaryConfig(), false,
                    (ok, msg) -> main.post(() -> brainDiagTv.setText(msg)));
        });
        Button testJsonBtn = makeBtn(ctx, "Probar JSON estricto", BTN_DARK, dp);
        testJsonBtn.setOnClickListener(v -> {
            saveBrainFromForm.run();
            brainDiagTv.setText("Verificando contrato JSON 2.0…");
            core.testBrainStructuredJsonAsync(DjSettings.getBrainPrimaryConfig(), false,
                    (ok, msg) -> main.post(() -> brainDiagTv.setText(msg)));
        });
        addWeighted(testRow2, testReasonBtn, dp);
        addWeighted(testRow2, testJsonBtn, dp);
        root.addView(testRow2);
        root.addView(brainDiagTv);

        // Fallback Provider Section
        root.addView(makeSectionHeader(ctx, "Fallback automático (Proveedor Secundario)", dp));
        final LlmProviderConfig fbCfg = DjSettings.getBrainFallbackConfig();
        Switch fbSw = makeSwitch(ctx, "Activar fallback automático si falla el principal",
                DjSettings.isBrainFallbackEnabled(), dp);
        fbSw.setOnCheckedChangeListener((b, c) -> DjSettings.setBrainFallbackEnabled(c));
        root.addView(fbSw);

        final EditText fbUrlEt = makeInput(ctx, "Fallback Base URL", dp);
        fbUrlEt.setText(fbCfg.baseUrl);
        root.addView(fbUrlEt);

        final EditText fbModelEt = makeInput(ctx, "Fallback Model ID", dp);
        fbModelEt.setText(fbCfg.modelId);
        root.addView(fbModelEt);

        final EditText fbKeyEt = makePasswordInput(ctx, "Fallback API Key ("
                + DjSecurity.getMaskedSecret(DjSecurity.SLOT_BRAIN_FALLBACK_KEY) + ")", dp);
        root.addView(fbKeyEt);

        Button saveFbBtn = makeBtn(ctx, "Guardar proveedor fallback", BTN_DARK, dp);
        saveFbBtn.setOnClickListener(v -> {
            LlmProviderConfig nextFb = DjSettings.getBrainFallbackConfig();
            nextFb.baseUrl = fbUrlEt.getText().toString().trim();
            nextFb.modelId = fbModelEt.getText().toString().trim();
            nextFb.name = "Fallback (" + nextFb.modelId + ")";
            DjSettings.setBrainFallbackConfig(nextFb);
            String fk = fbKeyEt.getText().toString().trim();
            if (!fk.isEmpty()) {
                DjSecurity.saveSecret(DjSecurity.SLOT_BRAIN_FALLBACK_KEY, fk);
                fbKeyEt.setText("");
            }
            toast(ctx, "Fallback guardado");
        });
        root.addView(saveFbBtn);
    }

    // ==================== 4. VOICE ENGINE ====================
    private static void renderVoiceEngine(Context ctx, LinearLayout root, DjCore core, Handler main, float dp) {
        root.addView(makeSectionHeader(ctx, "4. Voice Engine · Motor B (Gemini 3.8 Flash TTS)", dp));

        root.addView(makeLabel(ctx, "Proveedor de voz", dp));
        DjSettings.VoiceProvider[] vps = DjSettings.VoiceProvider.values();
        String[] vpLabels = new String[vps.length];
        int vpSel = 0;
        for (int i = 0; i < vps.length; i++) {
            vpLabels[i] = vps[i].labelEs;
            if (vps[i] == DjSettings.getVoiceProvider()) vpSel = i;
        }
        Spinner vpSp = makeSpinner(ctx, vpLabels, vpSel, dp);
        vpSp.setOnItemSelectedListener(onSelect(pos -> DjSettings.setVoiceProvider(vps[pos])));
        root.addView(vpSp);

        Switch shareKeySw = makeSwitch(ctx, "Reutilizar API Key de Gemini del Brain (si no hay clave propia)",
                DjSettings.isShareBrainKeyForVoice(), dp);
        shareKeySw.setOnCheckedChangeListener((b, c) -> DjSettings.setShareBrainKeyForVoice(c));
        root.addView(shareKeySw);

        root.addView(makeLabel(ctx, "API Key Motor B / Gemini TTS ("
                + DjSecurity.getMaskedSecret(DjSecurity.SLOT_VOICE_KEY) + ")", dp));
        final EditText voiceKeyEt = makePasswordInput(ctx, "AIza... o clave del endpoint TTS", dp);
        root.addView(voiceKeyEt);

        root.addView(makeLabel(ctx, "Endpoint de voz", dp));
        final EditText voiceEpEt = makeInput(ctx, GeminiTtsClient.INTERACTIONS_URL, dp);
        voiceEpEt.setText(DjSettings.getVoiceEndpoint());
        root.addView(voiceEpEt);

        root.addView(makeLabel(ctx, "Modelo TTS (predeterminado: gemini-3.8-flash-tts)", dp));
        final EditText ttsModelEt = makeInput(ctx, DjSettings.DEFAULT_TTS_MODEL, dp);
        ttsModelEt.setText(DjSettings.getTtsModel());
        root.addView(ttsModelEt);

        root.addView(makeLabel(ctx, "Voz (predeterminado: Charon · Single Speaker)", dp));
        final EditText voiceNameEt = makeInput(ctx, DjSettings.DEFAULT_VOICE, dp);
        voiceNameEt.setText(DjSettings.getVoiceName());
        root.addView(voiceNameEt);

        root.addView(makeLabel(ctx, "Style Instructions V4.1 Signature DJ (precargadas verbatim)", dp));
        final EditText styleEt = makeMultilineInput(ctx, "Style Instructions V4.1 Signature DJ", 5, dp);
        styleEt.setText(DjSettings.getStyleInstructionsV41());
        root.addView(styleEt);

        LinearLayout vRow = new LinearLayout(ctx);
        vRow.setOrientation(LinearLayout.HORIZONTAL);
        Button saveVoiceBtn = makeBtn(ctx, "Guardar Voice Engine", ACCENT, dp);
        saveVoiceBtn.setOnClickListener(v -> {
            DjSettings.setVoiceEndpoint(voiceEpEt.getText().toString().trim());
            DjSettings.setTtsModel(ttsModelEt.getText().toString().trim());
            DjSettings.setVoiceName(voiceNameEt.getText().toString().trim());
            DjSettings.setStyleInstructionsV41(styleEt.getText().toString().trim());
            String k = voiceKeyEt.getText().toString().trim();
            if (!k.isEmpty()) {
                DjSecurity.saveSecret(DjSecurity.SLOT_VOICE_KEY, k);
                voiceKeyEt.setText("");
            }
            toast(ctx, "Voice Engine guardado (" + DjPersonalityEngine.getProfileSummary() + ")");
        });
        Button restoreV41Btn = makeBtn(ctx, "Restaurar V4.1 / Charon", BTN_DARK, dp);
        restoreV41Btn.setOnClickListener(v -> {
            DjSettings.restoreDefaultVoiceConfig();
            voiceEpEt.setText(DjSettings.getVoiceEndpoint());
            ttsModelEt.setText(DjSettings.getTtsModel());
            voiceNameEt.setText(DjSettings.getVoiceName());
            styleEt.setText(DjSettings.getStyleInstructionsV41());
            toast(ctx, "Configuración oficial V4.1 + Charon restaurada");
        });
        addWeighted(vRow, saveVoiceBtn, dp);
        addWeighted(vRow, restoreV41Btn, dp);
        root.addView(vRow);

        // Real-time Mixing / Ducking Controls
        root.addView(makeSectionHeader(ctx, "Mezcla en tiempo real y Ducking", dp));
        root.addView(makeSeekRow(ctx, "Volumen música durante voz (Ducking)", 10, 70,
                DjSettings.getMusicDuckPercent(), "%", DjSettings::setMusicDuckPercent, dp));
        root.addView(makeSeekRow(ctx, "Fade-in ducking", 150, 2500,
                DjSettings.getDuckFadeInMs(), " ms", DjSettings::setDuckFadeInMs, dp));
        root.addView(makeSeekRow(ctx, "Fade-out restauración", 150, 3000,
                DjSettings.getDuckFadeOutMs(), " ms", DjSettings::setDuckFadeOutMs, dp));
        root.addView(makeSeekRow(ctx, "Volumen voz del AI DJ", 20, 100,
                DjSettings.getDjVoicePercent(), "%", DjSettings::setDjVoicePercent, dp));

        final TextView voiceOut = makeCardText(ctx, DjPersonalityEngine.getProfileSummary(), dp);
        LinearLayout vtRow = new LinearLayout(ctx);
        vtRow.setOrientation(LinearLayout.HORIZONTAL);
        Button valVoiceBtn = makeBtn(ctx, "Validar clave", ACCENT_BLUE, dp);
        valVoiceBtn.setOnClickListener(v -> {
            voiceOut.setText("Validando proveedor de voz…");
            core.validateApiKeyAsync((ok, msg) -> main.post(() -> voiceOut.setText(msg)));
        });
        Button testCharonBtn = makeBtn(ctx, "Probar voz Charon", ACCENT_BLUE, dp);
        testCharonBtn.setOnClickListener(v -> {
            voiceOut.setText("Generando muestra con " + DjSettings.getVoiceName() + "…");
            core.testVoiceCharonAsync((ok, msg) -> main.post(() -> voiceOut.setText(msg)));
        });
        addWeighted(vtRow, valVoiceBtn, dp);
        addWeighted(vtRow, testCharonBtn, dp);
        root.addView(vtRow);

        Button testDuckBtn = makeBtn(ctx, "Probar mezcla y ducking en vivo (offline)", BTN_DARK, dp);
        testDuckBtn.setOnClickListener(v -> {
            voiceOut.setText("Probando rampa coseno y ducking sobre música activa…");
            core.testOfflineDuckingMixAsync((ok, msg) -> main.post(() -> voiceOut.setText(msg)));
        });
        root.addView(testDuckBtn);
        root.addView(voiceOut);
    }

    // ==================== 5. MUSIC INTELLIGENCE ====================
    private static void renderMusicIntelligence(Context ctx, LinearLayout root, DjCore core, Handler main, float dp) {
        root.addView(makeSectionHeader(ctx, "5. Music Intelligence · Curaduría Híbrida", dp));

        root.addView(makeLabel(ctx, "Modo musical activo (8 modos)", dp));
        DjSettings.MusicMode[] modes = DjSettings.MusicMode.values();
        String[] modeLabels = new String[modes.length];
        int mSel = 0;
        for (int i = 0; i < modes.length; i++) {
            modeLabels[i] = modes[i].labelEs;
            if (modes[i] == DjSettings.getMusicMode()) mSel = i;
        }
        Spinner modeSp = makeSpinner(ctx, modeLabels, mSel, dp);
        modeSp.setOnItemSelectedListener(onSelect(pos -> DjSettings.setMusicMode(modes[pos])));
        root.addView(modeSp);

        root.addView(makeLabel(ctx, "Ambiente / Mood de sesión", dp));
        DjSettings.Mood[] moods = DjSettings.Mood.values();
        String[] moodLabels = new String[moods.length];
        int mdSel = 0;
        for (int i = 0; i < moods.length; i++) {
            moodLabels[i] = moods[i].labelEs;
            if (moods[i] == DjSettings.getSessionMood()) mdSel = i;
        }
        Spinner moodSp = makeSpinner(ctx, moodLabels, mdSel, dp);
        moodSp.setOnItemSelectedListener(onSelect(pos -> DjSettings.setSessionMood(moods[pos])));
        root.addView(moodSp);

        root.addView(makeSeekRow(ctx, "Proporción Discovery (música nueva)", 0, 100,
                DjSettings.getDiscoveryPercent(), "%", DjSettings::setDiscoveryPercent, dp));
        root.addView(makeSeekRow(ctx, "Diversidad de artistas / géneros", 0, 100,
                DjSettings.getDiversityPercent(), "%", DjSettings::setDiversityPercent, dp));

        Switch queueAutoSw = makeSwitch(ctx, "Permitir lanzar pistas verificadas del bloque AI DJ",
                DjSettings.isAllowQueueAutomation(), dp);
        queueAutoSw.setOnCheckedChangeListener((b, c) -> DjSettings.setAllowQueueAutomation(c));
        root.addView(queueAutoSw);

        root.addView(makeLabel(ctx, "Sesión AI Personalizada (lenguaje natural)", dp));
        final EditText customSessionEt = makeMultilineInput(ctx,
                "Ej: clásicos rock 90s y 2000s con algo de indie actual para manejar de noche", 2, dp);
        customSessionEt.setText(DjSettings.getCustomSessionPrompt());
        root.addView(customSessionEt);

        final TextView miStatus = makeCardText(ctx,
                "Bloque verificado actual: " + core.getQueueController().size() + " pistas reales.", dp);
        LinearLayout miRow = new LinearLayout(ctx);
        miRow.setOrientation(LinearLayout.HORIZONTAL);
        Button startCustomBtn = makeBtn(ctx, "Curar sesión ahora", ACCENT, dp);
        startCustomBtn.setOnClickListener(v -> {
            miStatus.setText("Recuperando candidatos reales en YouTube Music…");
            core.startCustomAiSessionAsync(customSessionEt.getText().toString().trim(),
                    (ok, msg) -> main.post(() -> miStatus.setText(msg)));
        });
        Button playPlannedBtn = makeBtn(ctx, "Reproducir siguiente", ACCENT_BLUE, dp);
        playPlannedBtn.setOnClickListener(v -> miStatus.setText(core.playNextPlannedTrack()));
        addWeighted(miRow, startCustomBtn, dp);
        addWeighted(miRow, playPlannedBtn, dp);
        root.addView(miRow);
        root.addView(miStatus);

        // Exclusions management
        List<String> excl = core.getProfileEngine() != null ? core.getProfileEngine().getExcludedArtistsList() : null;
        root.addView(makeCardText(ctx,
                "Artistas excluidos explícitamente: " + (excl == null || excl.isEmpty() ? "Ninguno" : excl.toString()), dp));
        Button clearExclBtn = makeBtn(ctx, "Limpiar exclusiones de artistas y pistas", BTN_DARK, dp);
        clearExclBtn.setOnClickListener(v -> {
            if (core.getProfileEngine() != null) core.getProfileEngine().clearExclusions();
            toast(ctx, "Exclusiones limpiadas");
        });
        root.addView(clearExclBtn);
    }

    // ==================== 6. MEMORIA Y PRIVACIDAD ====================
    private static void renderMemoryPrivacy(Context ctx, LinearLayout root, DjCore core, float dp) {
        root.addView(makeSectionHeader(ctx, "6. Memoria y Privacidad", dp));

        Switch memSw = makeSwitch(ctx, "Activar memoria persistente entre sesiones", DjSettings.isMemoryEnabled(), dp);
        memSw.setOnCheckedChangeListener((b, c) -> DjSettings.setMemoryEnabled(c));
        root.addView(memSw);

        Switch shareProfSw = makeSwitch(ctx, "Compartir resumen compacto de gustos con el AI Brain",
                DjSettings.isShareProfileWithLlm(), dp);
        shareProfSw.setOnCheckedChangeListener((b, c) -> DjSettings.setShareProfileWithLlm(c));
        root.addView(shareProfSw);

        Switch timeSw = makeSwitch(ctx, "Incluir hora local del día en el contexto", DjSettings.isAllowLocalTime(), dp);
        timeSw.setOnCheckedChangeListener((b, c) -> DjSettings.setAllowLocalTime(c));
        root.addView(timeSw);

        Switch localHttpGlobalSw = makeSwitch(ctx, "Permitir endpoints HTTP en localhost / LAN privada",
                DjSettings.isAllowLocalHttp(), dp);
        localHttpGlobalSw.setOnCheckedChangeListener((b, c) -> DjSettings.setAllowLocalHttp(c));
        root.addView(localHttpGlobalSw);

        final TextView memSummary = makeCardText(ctx,
                (core.getProfileEngine() != null ? core.getProfileEngine().buildHumanSummary() : "")
                        + "\n"
                        + (core.getMemoryEngine() != null ? core.getMemoryEngine().buildHumanSummary() : ""),
                dp);
        root.addView(memSummary);

        Button resetSessBtn = makeBtn(ctx, "Reiniciar sesión actual", BTN_DARK, dp);
        resetSessBtn.setOnClickListener(v -> {
            if (core.getOrchestrator() != null) core.getOrchestrator().resetSession();
            memSummary.setText("Sesión actual reiniciada.");
            toast(ctx, "Sesión reiniciada");
        });
        root.addView(resetSessBtn);

        Button clearMemBtn = makeBtn(ctx, "Borrar memoria conversacional", BTN_DARK, dp);
        clearMemBtn.setOnClickListener(v -> {
            if (core.getMemoryEngine() != null) core.getMemoryEngine().clearAllMemory();
            memSummary.setText("Memoria conversacional borrada.");
            toast(ctx, "Memoria borrada");
        });
        root.addView(clearMemBtn);

        Button clearProfileBtn = makeBtn(ctx, "Borrar perfil musical aprendido", BTN_DARK, dp);
        clearProfileBtn.setOnClickListener(v -> {
            if (core.getProfileEngine() != null) core.getProfileEngine().resetProfile();
            memSummary.setText("Perfil musical reiniciado.");
            toast(ctx, "Perfil musical borrado");
        });
        root.addView(clearProfileBtn);

        Button wipeKeysBtn = makeBtn(ctx, "Eliminar todas las API Keys (Keystore)", 0xFF8E2424, dp);
        wipeKeysBtn.setOnClickListener(v -> {
            DjSecurity.deleteAllSecrets();
            toast(ctx, "Todas las claves API fueron eliminadas");
        });
        root.addView(wipeKeysBtn);
    }

    // ==================== 7. ADVANCED ====================
    private static void renderAdvanced(Context ctx, LinearLayout root, DjCore core, float dp) {
        root.addView(makeSectionHeader(ctx, "7. Advanced · Costes, Caché y Respaldo", dp));

        root.addView(makeSeekRow(ctx, "Límite peticiones / hora", 2, 100,
                DjSettings.getHourlyRequestLimit(), "/h", DjSettings::setHourlyRequestLimit, dp));
        root.addView(makeSeekRow(ctx, "Límite peticiones / día", 5, 500,
                DjSettings.getDailyRequestLimit(), "/día", DjSettings::setDailyRequestLimit, dp));
        root.addView(makeSeekRow(ctx, "Caché de audio máx.", 5, 150,
                DjSettings.getCacheMaxMb(), " MB", DjSettings::setCacheMaxMb, dp));

        Button clearCacheBtn = makeBtn(ctx, "Limpiar caché de audio TTS", BTN_DARK, dp);
        clearCacheBtn.setOnClickListener(v -> {
            if (core.getCacheManager() != null) core.getCacheManager().clearAll();
            toast(ctx, "Caché de audio vaciada");
        });
        root.addView(clearCacheBtn);

        // Export / Import JSON WITHOUT SECRETS
        LinearLayout expRow = new LinearLayout(ctx);
        expRow.setOrientation(LinearLayout.HORIZONTAL);
        Button exportBtn = makeBtn(ctx, "Exportar JSON (sin secretos)", ACCENT_BLUE, dp);
        exportBtn.setOnClickListener(v -> {
            String json = DjSettings.exportConfigWithoutSecrets();
            try {
                ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("PatchLab AI DJ Config", json));
            } catch (Throwable ignored) {}
            new AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Configuración exportada (sin claves API)")
                    .setMessage(json)
                    .setPositiveButton("OK", null)
                    .show();
        });
        Button importBtn = makeBtn(ctx, "Importar JSON", BTN_DARK, dp);
        importBtn.setOnClickListener(v -> {
            final EditText impEt = makeMultilineInput(ctx, "Pega aquí el JSON exportado sin secretos", 6, dp);
            new AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Importar configuración JSON")
                    .setView(impEt)
                    .setPositiveButton("Importar", (d, w) -> {
                        boolean ok = DjSettings.importConfigWithoutSecrets(impEt.getText().toString().trim());
                        toast(ctx, ok ? "Configuración importada correctamente" : "JSON inválido");
                    })
                    .setNegativeButton("Cancelar", null)
                    .show();
        });
        addWeighted(expRow, exportBtn, dp);
        addWeighted(expRow, importBtn, dp);
        root.addView(expRow);

        // Full Live Diagnostics
        root.addView(makeSectionHeader(ctx, "Diagnóstico en vivo", dp));
        root.addView(makeCardText(ctx, DjDiagnostics.buildSummary(
                core.getStateMachine(), core.getAudioMixer(), core.getCacheManager(),
                core.getQueueController(), core.getProfileEngine(), core.getMemoryEngine()
        ), dp));

        Button resetAllBtn = makeBtn(ctx, "Restablecer ajustes de fábrica (conserva API Keys)", 0xFF8E2424, dp);
        resetAllBtn.setOnClickListener(v -> {
            DjSettings.resetAllPreferences();
            toast(ctx, "Ajustes restablecidos a valores de fábrica");
        });
        root.addView(resetAllBtn);
    }

    // ==================== DARK UI HELPERS ====================

    private interface IntConsumer { void accept(int value); }

    private static AdapterView.OnItemSelectedListener onSelect(final IntConsumer fn) {
        return new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { fn.accept(pos); }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        };
    }

    private static TextView makeSectionHeader(Context ctx, String text, float dp) {
        TextView tv = makeText(ctx, text, 14, 0xFFFF8A80, true);
        tv.setPadding(0, (int) (8 * dp), 0, (int) (6 * dp));
        return tv;
    }

    private static TextView makeLabel(Context ctx, String text, float dp) {
        TextView tv = makeText(ctx, text, 12, TEXT_SECONDARY, false);
        tv.setPadding(0, (int) (8 * dp), 0, (int) (3 * dp));
        return tv;
    }

    private static TextView makeText(Context ctx, String text, int sp, int color, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private static TextView makeCardText(Context ctx, String text, float dp) {
        TextView tv = makeText(ctx, text, 12, TEXT_PRIMARY, false);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD_DARK);
        bg.setCornerRadius(8 * dp);
        bg.setStroke((int) Math.max(1, dp), 0xFF2F2F3D);
        tv.setBackground(bg);
        int p = (int) (10 * dp);
        tv.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, (int) (6 * dp), 0, (int) (6 * dp));
        tv.setLayoutParams(lp);
        return tv;
    }

    private static Switch makeSwitch(Context ctx, String label, boolean checked, float dp) {
        Switch sw = new Switch(ctx);
        sw.setText(label);
        sw.setTextColor(TEXT_PRIMARY);
        sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sw.setChecked(checked);
        sw.setPadding(0, (int) (6 * dp), 0, (int) (6 * dp));
        return sw;
    }

    private static Spinner makeSpinner(Context ctx, String[] items, int selectedIdx, float dp) {
        Spinner sp = new Spinner(ctx);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(ctx, android.R.layout.simple_spinner_item, items) {
            @Override
            public View getView(int pos, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getView(pos, convertView, parent);
                tv.setTextColor(TEXT_PRIMARY);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                return tv;
            }
            @Override
            public View getDropDownView(int pos, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getDropDownView(pos, convertView, parent);
                tv.setTextColor(TEXT_PRIMARY);
                tv.setBackgroundColor(CARD_DARK);
                int p = (int) (10 * dp);
                tv.setPadding(p, p, p, p);
                return tv;
            }
        };
        sp.setAdapter(adapter);
        if (selectedIdx >= 0 && selectedIdx < items.length) sp.setSelection(selectedIdx);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD_DARK);
        bg.setCornerRadius(8 * dp);
        bg.setStroke((int) Math.max(1, dp), 0xFF3A3A4A);
        sp.setBackground(bg);
        int p = (int) (8 * dp);
        sp.setPadding(p, p, p, p);
        return sp;
    }

    private static EditText makeInput(Context ctx, String hint, float dp) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setHintTextColor(0xFF7A7E8C);
        et.setTextColor(TEXT_PRIMARY);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        et.setSingleLine(true);
        styleInput(et, dp);
        return et;
    }

    private static EditText makePasswordInput(Context ctx, String hint, float dp) {
        EditText et = makeInput(ctx, hint, dp);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return et;
    }

    private static EditText makeMultilineInput(Context ctx, String hint, int lines, float dp) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setHintTextColor(0xFF7A7E8C);
        et.setTextColor(TEXT_PRIMARY);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        et.setMinLines(lines);
        et.setMaxLines(lines + 3);
        et.setGravity(Gravity.TOP | Gravity.START);
        styleInput(et, dp);
        return et;
    }

    private static void styleInput(EditText et, float dp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD_DARK);
        bg.setCornerRadius(8 * dp);
        bg.setStroke((int) Math.max(1, dp), 0xFF3A3A4A);
        et.setBackground(bg);
        int p = (int) (9 * dp);
        et.setPadding(p, p, p, p);
    }

    private static LinearLayout makeSeekRow(
            Context ctx, String label, final int min, int max, int current,
            final String suffix, final IntConsumer onChange, float dp
    ) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        final TextView tv = makeText(ctx, label + ": " + current + suffix, 12, TEXT_SECONDARY, false);
        tv.setPadding(0, (int) (6 * dp), 0, (int) (2 * dp));
        box.addView(tv);

        SeekBar sb = new SeekBar(ctx);
        sb.setMax(Math.max(1, max - min));
        sb.setProgress(Math.max(0, Math.min(max - min, current - min)));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                int v = min + p;
                tv.setText(label + ": " + v + suffix);
                if (fromUser) onChange.accept(v);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(sb);
        return box;
    }

    private static Button makeBtn(Context ctx, String label, int bgColor, float dp) {
        Button b = new Button(ctx);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(8 * dp);
        b.setBackground(bg);
        int p = (int) (9 * dp);
        b.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, (int) (5 * dp), 0, (int) (4 * dp));
        b.setLayoutParams(lp);
        return b;
    }

    private static void addWeighted(LinearLayout row, Button b, float dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        int m = (int) (3 * dp);
        lp.setMargins(m, m, m, m);
        b.setLayoutParams(lp);
        row.addView(b);
    }

    private static void toast(Context ctx, String msg) {
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
    }
}
