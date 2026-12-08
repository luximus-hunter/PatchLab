package app.patchlab.music.aidj;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;

/**
 * Always-visible, sleek, draggable floating "DJ" pill attached directly to MusicActivity's root
 * FrameLayout (android.R.id.content), so it is never hidden by AudioVideoSwitcherToggleView or
 * clipped by ConstraintLayout.
 * - Tap: opens Quick AI DJ Control (Speak Now, Live Status, Vibes, Custom AI Session)
 * - Long-press: opens unified 4-tab PatchLab Hub directly
 * - Drag: reposition anywhere on screen (persisted in DjSettings)
 */
public final class DjUiController {

    private static final String PILL_TAG = "patchlab_ai_dj_floating_pill";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static WeakReference<TextView> pillRef = new WeakReference<>(null);
    private static WeakReference<Activity> activityRef = new WeakReference<>(null);

    private DjUiController() {}

    public static void attachFloatingPill(final Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        activityRef = new WeakReference<>(activity);
        MAIN.postDelayed(() -> installOnActivity(activity), 350L);
    }

    private static void installOnActivity(final Activity activity) {
        try {
            if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
            View contentView = activity.findViewById(android.R.id.content);
            if (!(contentView instanceof FrameLayout)) return;
            final FrameLayout root = (FrameLayout) contentView;

            View existing = root.findViewWithTag(PILL_TAG);
            if (existing instanceof TextView) {
                pillRef = new WeakReference<>((TextView) existing);
                stylePill((TextView) existing);
                existing.bringToFront();
                return;
            }

            final float dp = activity.getResources().getDisplayMetrics().density;
            final int touchSlop = ViewConfiguration.get(activity).getScaledTouchSlop();

            final TextView pill = new TextView(activity);
            pill.setTag(PILL_TAG);
            pill.setContentDescription("PatchLab AI DJ");
            pill.setText("DJ");
            pill.setGravity(Gravity.CENTER);
            pill.setTypeface(Typeface.DEFAULT_BOLD);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            pill.setElevation(24f * dp);
            pill.setClickable(true);
            pill.setFocusable(false);
            int hPad = (int) (13 * dp);
            int vPad = (int) (7 * dp);
            pill.setPadding(hPad, vPad, hPad, vPad);

            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            int savedX = DjSettings.getPillPosX();
            int savedY = DjSettings.getPillPosY();
            if (savedX >= 0 && savedY >= 0) {
                lp.gravity = Gravity.TOP | Gravity.START;
                lp.leftMargin = savedX;
                lp.topMargin = savedY;
            } else {
                lp.gravity = Gravity.TOP | Gravity.END;
                lp.topMargin = (int) (112 * dp);
                lp.rightMargin = (int) (12 * dp);
            }
            pill.setLayoutParams(lp);

            // Smooth drag + tap + long-press detector
            pill.setOnTouchListener(new View.OnTouchListener() {
                private float downRawX, downRawY;
                private int startLeft, startTop;
                private boolean dragging;
                private boolean longPressFired;
                private final Runnable longPressRunnable = () -> {
                    if (!dragging) {
                        longPressFired = true;
                        DjSettingsDialog.show(activity);
                    }
                };

                @Override
                public boolean onTouch(View v, MotionEvent ev) {
                    switch (ev.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            downRawX = ev.getRawX();
                            downRawY = ev.getRawY();
                            startLeft = v.getLeft();
                            startTop = v.getTop();
                            dragging = false;
                            longPressFired = false;
                            MAIN.postDelayed(longPressRunnable, 550L);
                            return true;

                        case MotionEvent.ACTION_MOVE:
                            float dx = ev.getRawX() - downRawX;
                            float dy = ev.getRawY() - downRawY;
                            if (!dragging && (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop)) {
                                dragging = true;
                                MAIN.removeCallbacks(longPressRunnable);
                            }
                            if (dragging) {
                                int maxX = Math.max(0, root.getWidth() - v.getWidth() - (int) (6 * dp));
                                int maxY = Math.max(0, root.getHeight() - v.getHeight() - (int) (24 * dp));
                                int newX = Math.max((int) (6 * dp), Math.min(maxX, (int) (startLeft + dx)));
                                int newY = Math.max((int) (36 * dp), Math.min(maxY, (int) (startTop + dy)));
                                FrameLayout.LayoutParams cur = (FrameLayout.LayoutParams) v.getLayoutParams();
                                cur.gravity = Gravity.TOP | Gravity.START;
                                cur.leftMargin = newX;
                                cur.topMargin = newY;
                                cur.rightMargin = 0;
                                cur.bottomMargin = 0;
                                v.setLayoutParams(cur);
                            }
                            return true;

                        case MotionEvent.ACTION_UP:
                            MAIN.removeCallbacks(longPressRunnable);
                            if (dragging) {
                                FrameLayout.LayoutParams cur = (FrameLayout.LayoutParams) v.getLayoutParams();
                                DjSettings.setPillPosX(cur.leftMargin);
                                DjSettings.setPillPosY(cur.topMargin);
                            } else if (!longPressFired) {
                                if (DjSettings.isEnabled()) {
                                    DjFeedbackDialog.show(activity);
                                } else {
                                    DjSettingsDialog.show(activity);
                                }
                            }
                            return true;

                        case MotionEvent.ACTION_CANCEL:
                            MAIN.removeCallbacks(longPressRunnable);
                            return true;
                    }
                    return false;
                }
            });

            root.addView(pill);
            pill.bringToFront();
            pillRef = new WeakReference<>(pill);
            stylePill(pill);
            DjDiagnostics.logEvent("Botón flotante DJ visible en pantalla");
        } catch (Throwable ignored) {}
    }

    /** Kept for backward bytecode compatibility; refreshes floating pill without broken parent injection. */
    public static void attachNearPlayerToggle(final View toggleView) {
        if (toggleView != null && toggleView.getContext() instanceof Activity) {
            attachFloatingPill((Activity) toggleView.getContext());
        } else {
            refreshIndicator();
        }
    }

    public static void refreshIndicator() {
        MAIN.post(() -> {
            TextView pill = pillRef.get();
            if (pill != null) {
                stylePill(pill);
                pill.bringToFront();
            } else {
                Activity a = activityRef.get();
                if (a != null && !a.isFinishing()) {
                    installOnActivity(a);
                }
            }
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
        bg.setCornerRadius(18 * dp);
        if (!enabled) {
            bg.setColor(0xDD1A1A22);
            bg.setStroke((int) Math.max(1.5f, 1.5f * dp), 0xAAFFFFFF);
            pill.setTextColor(0xFFF0F0F5);
            pill.setText("DJ");
        } else if (st == DjStateMachine.State.SPEAKING || st == DjStateMachine.State.DUCKING) {
            bg.setColor(0xFFE53935);
            bg.setStroke((int) Math.max(1.5f, 1.5f * dp), 0xFFFFCDD2);
            pill.setTextColor(Color.WHITE);
            pill.setText("DJ ●");
        } else if (st == DjStateMachine.State.GENERATING_SCRIPT || st == DjStateMachine.State.GENERATING_AUDIO) {
            bg.setColor(0xFFFB8C00);
            bg.setStroke((int) Math.max(1.5f, 1.5f * dp), 0xFFFFE0B2);
            pill.setTextColor(Color.WHITE);
            pill.setText("DJ …");
        } else {
            bg.setColor(0xEE1565C0);
            bg.setStroke((int) Math.max(1.5f, 1.5f * dp), 0xCC90CAF9);
            pill.setTextColor(Color.WHITE);
            pill.setText("DJ ✓");
        }
        pill.setBackground(bg);
    }
}
