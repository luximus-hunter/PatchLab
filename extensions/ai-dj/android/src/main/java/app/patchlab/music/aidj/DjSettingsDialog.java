package app.patchlab.music.aidj;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Native YouTube Music dark-palette settings dialog for PatchLab AI DJ — Signature Experience.
 * Covers General, Audio/Ducking, Gemini BYOK (Keystore), Style Instructions V4.1 editor,
 * Cache management, and live local Diagnostics.
 */
public final class DjSettingsDialog {
    private static final String TAG = "PatchLabAiDjUI";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int YTM_BG = 0xFF141418;
    private static final int YTM_PRIMARY = Color.WHITE;
    private static final int YTM_SUB = 0xFFB8B8C2;
    private static final int YTM_ACCENT = 0xFF42A5F5;

    private DjSettingsDialog() {}

    public static void show(final Context ctx) {
        if (ctx == null) return;
        try {
            DjCore.init(ctx);

            ScrollView scroll = new ScrollView(ctx);
            scroll.setBackgroundColor(YTM_BG);
            LinearLayout root = new LinearLayout(ctx);
            root.setOrientation(LinearLayout.VERTICAL);
            int p = dp(ctx, 16);
            root.setPadding(p, dp(ctx, 10), p, p);
            scroll.addView(root);

            addSectionHeader(ctx, root, "GENERAL");

            Switch enableSwitch = new Switch(ctx);
            enableSwitch.setText("Activar AI DJ (Signature Experience)");
            enableSwitch.setTextColor(YTM_PRIMARY);
            enableSwitch.setChecked(DjSettings.isEnabled());
            enableSwitch.setOnCheckedChangeListener((btn, checked) -> {
                if (checked && !DjSecurity.hasApiKey()) {
                    Toast.makeText(ctx, "Aviso: guarda tu API Key de Gemini para generar voz con Charon", Toast.LENGTH_SHORT).show();
                }
                DjCore.get().setEnabled(checked);
                DjUiController.refreshIndicator();
            });
            root.addView(enableSwitch);

            CheckBox btnToggle = new CheckBox(ctx);
            btnToggle.setText("Mostrar botón discreto AI DJ en el reproductor");
            btnToggle.setTextColor(YTM_PRIMARY);
            btnToggle.setChecked(DjSettings.isShowPlayerButton());
            btnToggle.setOnCheckedChangeListener((b, c) -> DjSettings.setShowPlayerButton(c));
            root.addView(btnToggle);

            addLabel(ctx, root, "Frecuencia de intervenciones:");
            DjSettings.Frequency[] freqs = DjSettings.Frequency.values();
            String[] freqLabels = new String[freqs.length];
            int freqSel = 0;
            for (int i = 0; i < freqs.length; i++) {
                freqLabels[i] = freqs[i].labelEs;
                if (freqs[i] == DjSettings.getFrequency()) freqSel = i;
            }
            Spinner freqSpinner = createDarkSpinner(ctx, freqLabels, freqSel, pos -> DjSettings.setFrequency(freqs[pos]));
            root.addView(freqSpinner);

            addLabel(ctx, root, "Duración de comentarios:");
            DjSettings.CommentLength[] lens = DjSettings.CommentLength.values();
            String[] lenLabels = new String[lens.length];
            int lenSel = 0;
            for (int i = 0; i < lens.length; i++) {
                lenLabels[i] = lens[i].labelEs;
                if (lens[i] == DjSettings.getCommentLength()) lenSel = i;
            }
            Spinner lenSpinner = createDarkSpinner(ctx, lenLabels, lenSel, pos -> DjSettings.setCommentLength(lens[pos]));
            root.addView(lenSpinner);

            addLabel(ctx, root, "Idioma de locución:");
            DjSettings.Language[] langs = DjSettings.Language.values();
            String[] langLabels = new String[langs.length];
            int langSel = 0;
            for (int i = 0; i < langs.length; i++) {
                langLabels[i] = langs[i].labelEs;
                if (langs[i] == DjSettings.getLanguage()) langSel = i;
            }
            Spinner langSpinner = createDarkSpinner(ctx, langLabels, langSel, pos -> DjSettings.setLanguage(langs[pos]));
            root.addView(langSpinner);

            addLabel(ctx, root, "Generador de guión:");
            DjSettings.ScriptMode[] modes = DjSettings.ScriptMode.values();
            String[] modeLabels = new String[modes.length];
            int modeSel = 0;
            for (int i = 0; i < modes.length; i++) {
                modeLabels[i] = modes[i].labelEs;
                if (modes[i] == DjSettings.getScriptMode()) modeSel = i;
            }
            Spinner modeSpinner = createDarkSpinner(ctx, modeLabels, modeSel, pos -> DjSettings.setScriptMode(modes[pos]));
            root.addView(modeSpinner);

            TextView styleStatus = addSubText(ctx, root, "Personalidad: " + DjPersonalityEngine.getProfileSummary());
            Button editV41Btn = new Button(ctx);
            editV41Btn.setText("Configurar Style Instructions V4.1 Signature DJ");
            editV41Btn.setOnClickListener(v -> showStyleV41Editor(ctx, () ->
                    styleStatus.setText("Personalidad: " + DjPersonalityEngine.getProfileSummary())));
            root.addView(editV41Btn);

            addSectionHeader(ctx, root, "AUDIO Y MEZCLA (DUCKING)");

            TextView voiceVolLabel = addLabel(ctx, root, "Volumen de voz Charon: " + DjSettings.getDjVoicePercent() + "%");
            SeekBar voiceSeek = new SeekBar(ctx);
            voiceSeek.setMax(80);
            voiceSeek.setProgress(DjSettings.getDjVoicePercent() - 20);
            voiceSeek.setOnSeekBarChangeListener(new SimpleSeekListener(val -> {
                int pct = val + 20;
                DjSettings.setDjVoicePercent(pct);
                voiceVolLabel.setText("Volumen de voz Charon: " + pct + "%");
            }));
            root.addView(voiceSeek);

            TextView duckLabel = addLabel(ctx, root, "Volumen de música durante intervención: " + DjSettings.getMusicDuckPercent() + "%");
            SeekBar duckSeek = new SeekBar(ctx);
            duckSeek.setMax(60);
            duckSeek.setProgress(DjSettings.getMusicDuckPercent() - 10);
            duckSeek.setOnSeekBarChangeListener(new SimpleSeekListener(val -> {
                int pct = val + 10;
                DjSettings.setMusicDuckPercent(pct);
                duckLabel.setText("Volumen de música durante intervención: " + pct + "%");
            }));
            root.addView(duckSeek);

            TextView fadeInLabel = addLabel(ctx, root, "Velocidad de reducción (fade-in): " + DjSettings.getDuckFadeInMs() + " ms");
            SeekBar fadeInSeek = new SeekBar(ctx);
            fadeInSeek.setMax(18);
            fadeInSeek.setProgress(Math.max(0, Math.min(18, (DjSettings.getDuckFadeInMs() - 200) / 100)));
            fadeInSeek.setOnSeekBarChangeListener(new SimpleSeekListener(val -> {
                int ms = 200 + val * 100;
                DjSettings.setDuckFadeInMs(ms);
                fadeInLabel.setText("Velocidad de reducción (fade-in): " + ms + " ms");
            }));
            root.addView(fadeInSeek);

            TextView fadeOutLabel = addLabel(ctx, root, "Velocidad de restauración (fade-out): " + DjSettings.getDuckFadeOutMs() + " ms");
            SeekBar fadeOutSeek = new SeekBar(ctx);
            fadeOutSeek.setMax(23);
            fadeOutSeek.setProgress(Math.max(0, Math.min(23, (DjSettings.getDuckFadeOutMs() - 200) / 100)));
            fadeOutSeek.setOnSeekBarChangeListener(new SimpleSeekListener(val -> {
                int ms = 200 + val * 100;
                DjSettings.setDuckFadeOutMs(ms);
                fadeOutLabel.setText("Velocidad de restauración (fade-out): " + ms + " ms");
            }));
            root.addView(fadeOutSeek);

            Button testMixBtn = new Button(ctx);
            testMixBtn.setText("Probar mezcla y ducking (sin gastar cuota)");
            testMixBtn.setOnClickListener(v -> {
                testMixBtn.setEnabled(false);
                DjCore.get().testOfflineDuckingMixAsync((ok, msg) -> MAIN.post(() -> {
                    testMixBtn.setEnabled(true);
                    Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show();
                }));
            });
            root.addView(testMixBtn);

            addSectionHeader(ctx, root, "GEMINI TTS — BYOK (CLAVE PROPIA)");
            addSubText(ctx, root, "Modelo: " + DjSettings.getTtsModel() + " · Voz: " + DjPersonalityEngine.getActiveVoice()
                    + "\nCifrado local con Android Keystore (AES-256-GCM). Solo se envían metadatos de canción/guión a Gemini; nunca tu cuenta Google ni audio musical. Costo aprox. Google AI Studio: ~$0.81/hora de locución hablada.");

            TextView keyStateTv = addLabel(ctx, root, "API Key actual: " + DjSecurity.getMaskedApiKey());
            EditText keyInput = new EditText(ctx);
            keyInput.setHint("Pega tu API Key de Gemini (AIza...)");
            keyInput.setTextColor(YTM_PRIMARY);
            keyInput.setHintTextColor(YTM_SUB);
            keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            keyInput.setSingleLine(true);
            root.addView(keyInput);

            CheckBox showKeyCb = new CheckBox(ctx);
            showKeyCb.setText("Mostrar API Key");
            showKeyCb.setTextColor(YTM_PRIMARY);
            showKeyCb.setOnCheckedChangeListener((b, show) -> {
                keyInput.setInputType(show
                        ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
                        : (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD));
                keyInput.setSelection(keyInput.getText().length());
            });
            root.addView(showKeyCb);

            LinearLayout keyRow = new LinearLayout(ctx);
            keyRow.setOrientation(LinearLayout.HORIZONTAL);
            Button saveKeyBtn = new Button(ctx);
            saveKeyBtn.setText("Guardar Key");
            saveKeyBtn.setOnClickListener(v -> {
                String raw = keyInput.getText().toString().trim();
                if (raw.isEmpty()) {
                    Toast.makeText(ctx, "Introduce una API Key primero", Toast.LENGTH_SHORT).show();
                    return;
                }
                boolean saved = DjSecurity.saveApiKey(raw);
                keyInput.setText("");
                keyStateTv.setText("API Key actual: " + DjSecurity.getMaskedApiKey());
                Toast.makeText(ctx, saved ? "API Key cifrada en Android Keystore" : "Error al cifrar en Keystore", Toast.LENGTH_SHORT).show();
            });
            Button delKeyBtn = new Button(ctx);
            delKeyBtn.setText("Eliminar Key");
            delKeyBtn.setOnClickListener(v -> {
                DjSecurity.deleteApiKey();
                keyStateTv.setText("API Key actual: " + DjSecurity.getMaskedApiKey());
                Toast.makeText(ctx, "API Key eliminada", Toast.LENGTH_SHORT).show();
            });
            keyRow.addView(saveKeyBtn);
            keyRow.addView(delKeyBtn);
            root.addView(keyRow);

            TextView connStatusTv = addSubText(ctx, root, "Estado conexión: sin probar");
            LinearLayout testRow = new LinearLayout(ctx);
            testRow.setOrientation(LinearLayout.HORIZONTAL);
            Button validateBtn = new Button(ctx);
            validateBtn.setText("Validar conexión");
            validateBtn.setOnClickListener(v -> {
                connStatusTv.setText("Validando conexión con Gemini...");
                DjCore.get().validateApiKeyAsync((ok, msg) -> MAIN.post(() ->
                        connStatusTv.setText((ok ? "OK: " : "Error: ") + msg)));
            });
            Button testCharonBtn = new Button(ctx);
            testCharonBtn.setText("Probar voz Charon");
            testCharonBtn.setOnClickListener(v -> {
                connStatusTv.setText("Sintetizando prueba con Charon...");
                DjCore.get().testVoiceCharonAsync((ok, msg) -> MAIN.post(() ->
                        connStatusTv.setText((ok ? "OK: " : "Error: ") + msg)));
            });
            testRow.addView(validateBtn);
            testRow.addView(testCharonBtn);
            root.addView(testRow);

            addSectionHeader(ctx, root, "ALMACENAMIENTO Y CACHÉ");
            DjCacheManager cache = DjCore.get().getCacheManager();
            TextView cacheTv = addSubText(ctx, root, formatCacheInfo(cache));
            Button clearCacheBtn = new Button(ctx);
            clearCacheBtn.setText("Limpiar caché de locuciones");
            clearCacheBtn.setOnClickListener(v -> {
                if (cache != null) cache.clearAll();
                cacheTv.setText(formatCacheInfo(cache));
                Toast.makeText(ctx, "Caché de AI DJ vaciada", Toast.LENGTH_SHORT).show();
            });
            root.addView(clearCacheBtn);

            addSectionHeader(ctx, root, "DIAGNÓSTICO LOCAL");
            TextView diagTv = addSubText(ctx, root,
                    DjDiagnostics.buildSummary(DjCore.get().getStateMachine(), DjCore.get().getAudioMixer(), cache));
            diagTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);

            new AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("AI DJ — Signature Experience")
                    .setView(scroll)
                    .setPositiveButton("Cerrar", (d, w) -> DjUiController.refreshIndicator())
                    .show();
        } catch (Throwable t) {
            Log.e(TAG, "Failed to show AI DJ settings dialog: " + t.getClass().getSimpleName());
        }
    }

    private static Spinner createDarkSpinner(Context ctx, String[] items, int selected, java.util.function.IntConsumer onSelect) {
        Spinner sp = new Spinner(ctx);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(ctx, android.R.layout.simple_spinner_dropdown_item, items) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                if (v instanceof TextView) ((TextView) v).setTextColor(YTM_PRIMARY);
                return v;
            }
            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                View v = super.getDropDownView(position, convertView, parent);
                v.setBackgroundColor(0xFF22222A);
                if (v instanceof TextView) ((TextView) v).setTextColor(YTM_PRIMARY);
                return v;
            }
        };
        sp.setAdapter(adapter);
        sp.setSelection(selected);
        sp.setOnItemSelectedListener(new SimpleSelectListener(onSelect));
        return sp;
    }

    private static void showStyleV41Editor(Context ctx, Runnable onSaved) {
        EditText ed = new EditText(ctx);
        ed.setMinLines(6);
        ed.setMaxLines(14);
        ed.setTextColor(YTM_PRIMARY);
        ed.setHintTextColor(YTM_SUB);
        ed.setBackgroundColor(YTM_BG);
        ed.setHint("Pega aquí tus instrucciones originales de Style Instructions V4.1 Signature DJ.\nSe envían separadas del guión vía speech_metadata.style (nunca se leen en voz alta).");
        ed.setText(DjSettings.getStyleInstructionsV41());
        new AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Style Instructions V4.1 Signature DJ")
                .setView(ed)
                .setPositiveButton("Guardar V4.1", (d, w) -> {
                    DjSettings.setStyleInstructionsV41(ed.getText().toString());
                    if (onSaved != null) onSaved.run();
                    Toast.makeText(ctx, "Instrucciones de estilo V4.1 guardadas", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private static String formatCacheInfo(DjCacheManager cache) {
        if (cache == null) return "Caché: 0.00 MB (límite " + DjSettings.getCacheMaxMb() + " MB)";
        return String.format(java.util.Locale.US, "Uso actual: %.2f MB (%d clips) · Límite: %d MB",
                cache.getTotalBytes() / (1024.0 * 1024.0), cache.getEntryCount(), DjSettings.getCacheMaxMb());
    }

    private static void addSectionHeader(Context ctx, LinearLayout parent, String title) {
        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTextColor(YTM_ACCENT);
        tv.setPadding(0, dp(ctx, 14), 0, dp(ctx, 4));
        parent.addView(tv);
    }

    private static TextView addLabel(Context ctx, LinearLayout parent, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(YTM_PRIMARY);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setPadding(0, dp(ctx, 6), 0, dp(ctx, 2));
        parent.addView(tv);
        return tv;
    }

    private static TextView addSubText(Context ctx, LinearLayout parent, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTextColor(YTM_SUB);
        tv.setPadding(0, dp(ctx, 3), 0, dp(ctx, 6));
        parent.addView(tv);
        return tv;
    }

    private static int dp(Context ctx, int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.getResources().getDisplayMetrics()));
    }

    private static final class SimpleSelectListener implements AdapterView.OnItemSelectedListener {
        private final java.util.function.IntConsumer cb;
        SimpleSelectListener(java.util.function.IntConsumer cb) { this.cb = cb; }
        @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) { cb.accept(pos); }
        @Override public void onNothingSelected(AdapterView<?> parent) {}
    }

    private static final class SimpleSeekListener implements SeekBar.OnSeekBarChangeListener {
        private final java.util.function.IntConsumer cb;
        SimpleSeekListener(java.util.function.IntConsumer cb) { this.cb = cb; }
        @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
            if (fromUser) cb.accept(progress);
        }
        @Override public void onStartTrackingTouch(SeekBar seekBar) {}
        @Override public void onStopTrackingTouch(SeekBar seekBar) {}
    }
}
