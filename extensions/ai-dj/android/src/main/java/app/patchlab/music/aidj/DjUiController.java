package app.patchlab.music.aidj;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;

/**
 * Integrates a subtle native-feeling "DJ" pill near the YouTube Music player toggle.
 * - Tap when enabled: opens Quick Feedback & Custom AI Session panel (DjFeedbackDialog).
 * - Tap when disabled: opens centralized 7-section PatchLab AI DJ 2.0 Settings.
 * - Long-press: toggles AI DJ ON/OFF directly.
 */
public final class DjUiController {

    private static final String PILL_TAG = "patchlab_ai_dj_pill";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static WeakReference<TextView> pillRef = new WeakReference<>(null);

    private DjUiController() {}

    public static void attachNearPlayerToggle(final View toggleView) {
        if (toggleView == null) return;
        MAIN.post(() -> {
            try {
                if (!(toggleView.getParent() instanceof ViewGroup)) return;
                ViewGroup parent = (ViewGroup) toggleView.getParent();
                View existing = parent.findViewWithTag(PILL_TAG);
                if (existing instanceof TextView) {
                    pillRef = new WeakReference<>((TextView) existing);
                    stylePill((TextView) existing);
                    return;
                }

                Context ctx = toggleView.getContext();
                float dp = ctx.getResources().getDisplayMetrics().density;

                TextView pill = new TextView(ctx);
                pill.setTag(PILL_TAG);
                pill.setText("DJ");
                pill.setGravity(Gravity.CENTER);
                pill.setTypeface(Typeface.DEFAULT_BOLD);
                pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                int hPad = (int) (10 * dp);
                int vPad = (int) (4 * dp);
                pill.setPadding(hPad, vPad, hPad, vPad);

                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                lp.setMargins((int) (6 * dp), 0, (int) (6 * dp), 0);
                lp.gravity = Gravity.CENTER_VERTICAL;
                pill.setLayoutParams(lp);

                pill.setOnClickListener(v -> {
                    Context c = v.getContext();
                    if (DjSettings.isEnabled()) {
                        DjFeedbackDialog.show(c);
                    } else {
                        DjSettingsDialog.show(c);
                    }
                });

                pill.setOnLongClickListener(v -> {
                    boolean next = !DjSettings.isEnabled();
                    DjCore.get().setEnabled(next);
                    Toast.makeText(v.getContext(),
                            next ? "AI DJ 2.0 activado" : "AI DJ 2.0 desactivado",
                            Toast.LENGTH_SHORT).show();
                    return true;
                });

                parent.addView(pill);
                pillRef = new WeakReference<>(pill);
                stylePill(pill);
            } catch (Throwable ignored) {}
        });
    }

    public static void refreshIndicator() {
        MAIN.post(() -> {
            TextView pill = pillRef.get();
            if (pill != null) stylePill(pill);
        });
    }

    private static void stylePill(TextView pill) {
        if (!DjSettings.isShowPlayerButton()) {
            pill.setVisibility(View.GONE);
            return;
        }
        pill.setVisibility(View.VISIBLE);
        boolean enabled = DjSettings.isEnabled();
        DjStateMachine.State st = DjCore.get().getStateMachine().getState();
        float dp = pill.getResources().getDisplayMetrics().density;

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(14 * dp);
        if (!enabled) {
            bg.setColor(0x6622222A);
            bg.setStroke((int) Math.max(1, dp), 0x66FFFFFF);
            pill.setTextColor(0xCCDDDDDD);
            pill.setText("DJ");
        } else if (st == DjStateMachine.State.SPEAKING || st == DjStateMachine.State.DUCKING) {
            bg.setColor(0xFFE53935);
            pill.setTextColor(Color.WHITE);
            pill.setText("DJ ●");
        } else if (st == DjStateMachine.State.GENERATING_SCRIPT || st == DjStateMachine.State.GENERATING_AUDIO) {
            bg.setColor(0xFFFB8C00);
            pill.setTextColor(Color.WHITE);
            pill.setText("DJ …");
        } else {
            bg.setColor(0xCC1E88E5);
            pill.setTextColor(Color.WHITE);
            pill.setText("DJ ✓");
        }
        pill.setBackground(bg);
    }
}
