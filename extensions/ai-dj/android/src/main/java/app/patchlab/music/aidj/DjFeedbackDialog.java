package app.patchlab.music.aidj;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Quick interactive feedback & Custom AI Session panel accessible from the player DJ pill
 * or PatchLab Settings. Exposes all 13 real feedback actions plus natural-language session steering.
 */
public final class DjFeedbackDialog {

    private static final int BG_DARK = 0xFF141418;
    private static final int CARD_DARK = 0xFF1E1E26;
    private static final int BTN_DARK = 0xFF282834;
    private static final int ACCENT = 0xFFE53935;
    private static final int TEXT_PRIMARY = 0xFFF5F5F7;
    private static final int TEXT_SECONDARY = 0xFFB0B3BE;

    private DjFeedbackDialog() {}

    public static void show(final Context ctx) {
        if (ctx == null) return;
        final Handler main = new Handler(Looper.getMainLooper());
        final DjCore core = DjCore.get();
        final float dp = ctx.getResources().getDisplayMetrics().density;

        ScrollView scroll = new ScrollView(ctx);
        scroll.setBackgroundColor(BG_DARK);

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (14 * dp);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(BG_DARK);
        scroll.addView(root);

        TextView header = makeText(ctx, "PatchLab AI DJ 2.0 · Control Rápido", 17, TEXT_PRIMARY, true);
        root.addView(header);

        DjContextEngine.ContextSnapshot snap = core.getContextEngine().snapshot();
        String nowPlaying = (snap != null && snap.current != null && snap.current.isValid())
                ? (snap.current.title + " · " + snap.current.artist)
                : "Sin pista activa detectada";
        final TextView statusTv = makeText(ctx,
                "Sonando: " + nowPlaying
                        + "\nModo: " + DjSettings.getMusicMode().labelEs
                        + " · Mood: " + DjSettings.getSessionMood().labelEs
                        + " · Bloque: " + core.getQueueController().size() + " pistas",
                12, TEXT_SECONDARY, false);
        statusTv.setPadding(0, (int) (4 * dp), 0, (int) (10 * dp));
        root.addView(statusTv);

        // Quick AI DJ triggers row
        LinearLayout quickRow = new LinearLayout(ctx);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        Button speakNowBtn = makeBtn(ctx, "Hablar ahora", ACCENT, dp);
        speakNowBtn.setOnClickListener(v -> {
            statusTv.setText("Evaluando con AI DJ Brain…");
            core.triggerDjNowAsync((ok, msg) -> main.post(() -> {
                statusTv.setText(msg);
                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
            }));
        });
        Button playNextBtn = makeBtn(ctx, "Siguiente del bloque", BTN_DARK, dp);
        playNextBtn.setOnClickListener(v -> {
            String msg = core.playNextPlannedTrack();
            statusTv.setText(msg);
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
        });
        addWeighted(quickRow, speakNowBtn, dp);
        addWeighted(quickRow, playNextBtn, dp);
        root.addView(quickRow);

        // Custom AI Session natural language box
        root.addView(makeSectionTitle(ctx, "Sesión AI Personalizada", dp));
        final EditText promptInput = makeInput(ctx, "Ej: música nocturna relajada para programar sin distracciones", dp);
        promptInput.setText(DjSettings.getCustomSessionPrompt());
        root.addView(promptInput);

        Button customSessionBtn = makeBtn(ctx, "Crear sesión con este prompt", 0xFF2D3561, dp);
        customSessionBtn.setOnClickListener(v -> {
            String p = promptInput.getText().toString().trim();
            statusTv.setText("Buscando candidatos reales en YouTube Music…");
            core.startCustomAiSessionAsync(p, (ok, msg) -> main.post(() -> {
                statusTv.setText(msg);
                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show();
            }));
        });
        root.addView(customSessionBtn);

        // All 13 quick feedback controls grouped in 2-column rows
        root.addView(makeSectionTitle(ctx, "Feedback inmediato (13 acciones)", dp));
        FeedbackLearningEngine.Action[] actions = FeedbackLearningEngine.Action.values();
        for (int i = 0; i < actions.length; i += 2) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            final FeedbackLearningEngine.Action a1 = actions[i];
            Button b1 = makeBtn(ctx, a1.labelEs, BTN_DARK, dp);
            b1.setOnClickListener(v -> handleAction(ctx, core, a1, statusTv));
            addWeighted(row, b1, dp);

            if (i + 1 < actions.length) {
                final FeedbackLearningEngine.Action a2 = actions[i + 1];
                Button b2 = makeBtn(ctx, a2.labelEs, BTN_DARK, dp);
                b2.setOnClickListener(v -> handleAction(ctx, core, a2, statusTv));
                addWeighted(row, b2, dp);
            }
            root.addView(row);
        }

        // Planned queue preview
        List<MusicCandidateRetrieval.CandidateTrack> planned = core.getQueueController().snapshot();
        if (!planned.isEmpty()) {
            root.addView(makeSectionTitle(ctx, "Bloque curado verificado (" + planned.size() + ")", dp));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(6, planned.size()); i++) {
                MusicCandidateRetrieval.CandidateTrack t = planned.get(i);
                sb.append(i + 1).append(". ").append(t.title).append(" — ").append(t.artist)
                        .append(t.isDiscovery ? " [Discovery]" : "").append("\n");
            }
            root.addView(makeText(ctx, sb.toString().trim(), 12, TEXT_SECONDARY, false));
        }

        root.addView(makeSectionTitle(ctx, "Actividad en vivo", dp));
        root.addView(makeText(ctx, DjDiagnostics.getRecentEventsText(6), 11, TEXT_SECONDARY, false));

        AlertDialog dialog = new AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setView(scroll)
                .setPositiveButton("Ajustes PatchLab", (d, w) -> DjSettingsDialog.show(ctx))
                .setNegativeButton("Cerrar", null)
                .create();
        dialog.show();
    }

    private static void handleAction(Context ctx, DjCore core, FeedbackLearningEngine.Action action, TextView statusTv) {
        if (action == FeedbackLearningEngine.Action.CHANGE_MOOD) {
            DjSettings.Mood[] moods = DjSettings.Mood.values();
            String[] labels = new String[moods.length];
            for (int i = 0; i < moods.length; i++) labels[i] = moods[i].labelEs;
            new AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Cambiar ambiente / género")
                    .setItems(labels, (d, which) -> {
                        DjSettings.setSessionMood(moods[which]);
                        DjSettings.setMusicMode(DjSettings.MusicMode.MOOD_SESSION);
                        if (core.getOrchestrator() != null) core.getOrchestrator().requestReplanAsync("change_mood");
                        String m = "Ambiente cambiado a: " + moods[which].labelEs;
                        statusTv.setText(m);
                        Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show();
                    })
                    .show();
            return;
        }
        String res = core.applyFeedback(action);
        statusTv.setText(res);
        Toast.makeText(ctx, res, Toast.LENGTH_SHORT).show();
    }

    private static TextView makeSectionTitle(Context ctx, String text, float dp) {
        TextView tv = makeText(ctx, text, 13, 0xFFFF8A80, true);
        tv.setPadding(0, (int) (12 * dp), 0, (int) (4 * dp));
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

    private static EditText makeInput(Context ctx, String hint, float dp) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setHintTextColor(0xFF7A7E8C);
        et.setTextColor(TEXT_PRIMARY);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD_DARK);
        bg.setCornerRadius(8 * dp);
        bg.setStroke((int) Math.max(1, dp), 0xFF3A3A4A);
        et.setBackground(bg);
        int p = (int) (10 * dp);
        et.setPadding(p, p, p, p);
        return et;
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
        int p = (int) (8 * dp);
        b.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, (int) (4 * dp), 0, (int) (4 * dp));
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
}
