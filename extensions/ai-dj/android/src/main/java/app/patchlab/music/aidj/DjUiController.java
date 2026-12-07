package app.patchlab.music.aidj;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;

/**
 * Injects a sleek, theme-aware native AI DJ pill button + discrete activity indicator
 * directly next to YouTube Music's watch player toggle bar without disturbing existing controls.
 * Single tap = Toggle AI DJ ON/OFF. Long press = Open AI DJ Settings.
 */
public final class DjUiController {
    private static final String VIEW_TAG = "patchlab_aidj_pill";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static WeakReference<TextView> pillRef = new WeakReference<>(null);
    private static WeakReference<View> dotRef = new WeakReference<>(null);
    private static volatile boolean listenerRegistered = false;

    private DjUiController() {}

    public static void attachNearPlayerToggle(final View toggleView) {
        if (toggleView == null) return;
        try {
            DjCore.init(toggleView.getContext());
            toggleView.post(() -> tryAttach(toggleView));
        } catch (Throwable ignored) {}
    }

    private static void tryAttach(View toggleView) {
        try {
            if (!DjSettings.isShowPlayerButton()) return;
            ViewParent vp = toggleView.getParent();
            if (!(vp instanceof ViewGroup)) return;
            ViewGroup parent = (ViewGroup) vp;
            if (parent.findViewWithTag(VIEW_TAG) != null) {
                refreshIndicator();
                return;
            }

            Context ctx = toggleView.getContext();
            boolean dark = isDarkTheme(ctx);

            LinearLayout pill = new LinearLayout(ctx);
            pill.setTag(VIEW_TAG);
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            int padH = dp(ctx, 10);
            int padV = dp(ctx, 5);
            pill.setPadding(padH, padV, padH, padV);
            pill.setClickable(true);
            pill.setFocusable(true);
            pill.setContentDescription("PatchLab AI DJ");

            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(ctx, 16));
            bg.setColor(dark ? 0xCC1E1E24 : 0xDDEEEEF2);
            bg.setStroke(dp(ctx, 1), dark ? 0x44FFFFFF : 0x33000000);
            pill.setBackground(bg);

            View dot = new View(ctx);
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(ctx, 7), dp(ctx, 7));
            dotLp.rightMargin = dp(ctx, 5);
            dot.setLayoutParams(dotLp);

            TextView label = new TextView(ctx);
            label.setText("DJ");
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            label.setTextColor(dark ? Color.WHITE : 0xFF181818);
            label.setSingleLine(true);

            pill.addView(dot);
            pill.addView(label);

            pill.setOnClickListener(v -> {
                Context c = v.getContext();
                if (!DjSettings.isEnabled()) {
                    if (!DjSecurity.hasApiKey()) {
                        Toast.makeText(c, "AI DJ: configura tu API Key de Gemini para activar", Toast.LENGTH_SHORT).show();
                        DjSettingsDialog.show(c);
                        return;
                    }
                    DjCore.get().setEnabled(true);
                    Toast.makeText(c, "AI DJ activado (Charon)", Toast.LENGTH_SHORT).show();
                } else {
                    DjCore.get().setEnabled(false);
                    Toast.makeText(c, "AI DJ desactivado", Toast.LENGTH_SHORT).show();
                }
                refreshIndicator();
            });

            pill.setOnLongClickListener(v -> {
                DjSettingsDialog.show(v.getContext());
                return true;
            });

            ViewGroup.MarginLayoutParams lp = new ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.leftMargin = dp(ctx, 6);
            lp.rightMargin = dp(ctx, 4);
            parent.addView(pill, lp);

            pillRef = new WeakReference<>(label);
            dotRef = new WeakReference<>(dot);
            registerStateListenerOnce();
            refreshIndicator();
        } catch (Throwable ignored) {}
    }

    private static void registerStateListenerOnce() {
        if (listenerRegistered) return;
        listenerRegistered = true;
        DjCore.get().getStateMachine().addListener((prev, curr, detail) ->
                MAIN.post(DjUiController::refreshIndicator));
    }

    public static void refreshIndicator() {
        TextView label = pillRef.get();
        View dot = dotRef.get();
        if (label == null || dot == null) return;
        DjStateMachine.State st = DjCore.get().getStateMachine().getState();
        int dotColor;
        String text;
        switch (st) {
            case DISABLED:
                dotColor = 0xFF777777;
                text = "DJ";
                break;
            case GENERATING_SCRIPT:
            case GENERATING_AUDIO:
                dotColor = 0xFF42A5F5;
                text = "DJ · ...";
                break;
            case AUDIO_READY:
            case SCHEDULED:
                dotColor = 0xFF26C6DA;
                text = "DJ · Listo";
                break;
            case DUCKING:
            case SPEAKING:
            case RESTORING_VOLUME:
                dotColor = 0xFFFF7043;
                text = "DJ · Aire";
                break;
            case ERROR:
                dotColor = 0xFFEF5350;
                text = "DJ · !";
                break;
            default:
                dotColor = 0xFF66BB6A;
                text = "DJ · ON";
                break;
        }
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(dotColor);
        dot.setBackground(d);
        label.setText(text);
    }

    private static boolean isDarkTheme(Context ctx) {
        int mode = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode != Configuration.UI_MODE_NIGHT_NO;
    }

    private static int dp(Context ctx, int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.getResources().getDisplayMetrics()));
    }
}
