package app.patchlab.music.aidj;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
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
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;

/**
 * Compact, draggable floating DJ capsule attached to MusicActivity's root FrameLayout.
 * - Charcoal surface (#151920) with turquoise active accent (#1DE9B6), min 48 dp touch target.
 * - 3-bar equalizer icon that animates subtly ONLY during real voice speech or real track transition.
 * - Labels: "DJ" (inactive), "DJ · En vivo" (active session), "DJ · Pausado" (paused session).
 * - Tap opens DjConsoleSheet ("Mezclador DJ"); Long-press opens DjSettingsDialog ("Ajustes").
 * - Full TalkBack accessibility labels.
 */
public final class DjUiController {

    private static final String PILL_TAG = "patchlab_ai_dj_floating_pill_v2";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static final int BG_CHARCOAL = 0xEE151920;
    private static final int BG_CHARCOAL_ACTIVE = 0xF2121820;
    private static final int BORDER_IDLE = 0xFF3A4454;
    private static final int ACCENT_TURQUOISE = 0xFF1DE9B6;
    private static final int ACCENT_PAUSED = 0xFFFFB74D;
    private static final int TEXT_LIGHT = 0xFFF2F5F8;
    private static final int TEXT_MUTED = 0xFFB0BCCB;

    private static WeakReference<LinearLayout> pillRef = new WeakReference<>(null);
    private static WeakReference<TextView> labelRef = new WeakReference<>(null);
    private static WeakReference<EqualizerBarsView> eqRef = new WeakReference<>(null);
    private static WeakReference<Activity> activityRef = new WeakReference<>(null);

    private DjUiController() {}

    /**
     * Minimal 3-bar equalizer icon. Animates subtly ONLY when setAnimating(true) is active
     * (real DJ voice intervention or real track transition).
     */
    static final class EqualizerBarsView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private boolean animating = false;
        private int barColor = TEXT_LIGHT;
        private float phase = 0f;

        private final Runnable tickRunnable = new Runnable() {
            @Override
            public void run() {
                if (!animating || !isAttachedToWindow()) return;
                phase += 0.34f;
                if (phase > 628.0f) phase = 0f;
                invalidate();
                postDelayed(this, 65L);
            }
        };

        EqualizerBarsView(Context ctx) {
            super(ctx);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(barColor);
        }

        void setBarColor(int color) {
            if (this.barColor != color) {
                this.barColor = color;
                paint.setColor(color);
                invalidate();
            }
        }

        void setAnimating(boolean active) {
            if (this.animating == active) return;
            this.animating = active;
            removeCallbacks(tickRunnable);
            if (active && isAttachedToWindow()) {
                post(tickRunnable);
            } else {
                invalidate();
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (animating) {
                removeCallbacks(tickRunnable);
                post(tickRunnable);
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            removeCallbacks(tickRunnable);
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float gap = Math.max(2f, w * 0.16f);
            float barW = (w - 2f * gap) / 3f;
            float radius = barW * 0.5f;

            float[] ratios;
            if (animating) {
                float r0 = 0.35f + 0.55f * (0.5f + 0.5f * (float) Math.sin(phase));
                float r1 = 0.40f + 0.58f * (0.5f + 0.5f * (float) Math.sin(phase + 1.9f));
                float r2 = 0.32f + 0.54f * (0.5f + 0.5f * (float) Math.sin(phase + 3.7f));
                ratios = new float[] { r0, r1, r2 };
            } else {
                // Clean iconic 3-bar equalizer silhouette when steady
                ratios = new float[] { 0.52f, 0.92f, 0.66f };
            }

            paint.setColor(barColor);
            for (int i = 0; i < 3; i++) {
                float left = i * (barW + gap);
                float bh = Math.max(barW, h * ratios[i]);
                float top = h - bh;
                rect.set(left, top, left + barW, h);
                canvas.drawRoundRect(rect, radius, radius, paint);
            }
        }
    }

    public static void attachFloatingPill(final Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        activityRef = new WeakReference<>(activity);
        MAIN.postDelayed(() -> installOnActivity(activity), 300L);
    }

    private static void installOnActivity(final Activity activity) {
        try {
            if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
            View contentView = activity.findViewById(android.R.id.content);
            if (!(contentView instanceof FrameLayout)) return;
            final FrameLayout root = (FrameLayout) contentView;

            View existing = root.findViewWithTag(PILL_TAG);
            if (existing instanceof LinearLayout) {
                pillRef = new WeakReference<>((LinearLayout) existing);
                stylePill((LinearLayout) existing);
                existing.bringToFront();
                return;
            }

            final float dp = activity.getResources().getDisplayMetrics().density;
            final int touchSlop = ViewConfiguration.get(activity).getScaledTouchSlop();
            final int minTouchPx = (int) Math.ceil(48f * dp);

            final LinearLayout pill = new LinearLayout(activity);
            pill.setTag(PILL_TAG);
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            pill.setMinimumHeight(minTouchPx);
            pill.setMinimumWidth(minTouchPx);
            pill.setPadding((int) (14 * dp), (int) (10 * dp), (int) (15 * dp), (int) (10 * dp));
            pill.setElevation(18f * dp);
            pill.setClickable(true);
            pill.setFocusable(true);
            pill.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);

            final EqualizerBarsView eq = new EqualizerBarsView(activity);
            LinearLayout.LayoutParams eqLp = new LinearLayout.LayoutParams((int) (16 * dp), (int) (15 * dp));
            eqLp.rightMargin = (int) (7 * dp);
            eq.setLayoutParams(eqLp);
            eq.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            pill.addView(eq);

            final TextView label = new TextView(activity);
            label.setText("DJ");
            label.setTypeface(Typeface.DEFAULT_BOLD);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            label.setTextColor(TEXT_LIGHT);
            label.setSingleLine(true);
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            pill.addView(label);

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
                lp.topMargin = (int) (106 * dp);
                lp.rightMargin = (int) (12 * dp);
            }
            pill.setLayoutParams(lp);

            // Standard click/long-click for TalkBack accessibility services
            pill.setOnClickListener(v -> DjConsoleSheet.show(activity));
            pill.setOnLongClickListener(v -> {
                DjSettingsDialog.show(activity);
                return true;
            });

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
                                v.performClick();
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
            labelRef = new WeakReference<>(label);
            eqRef = new WeakReference<>(eq);
            stylePill(pill);
            DjDiagnostics.logEvent("Cápsula DJ visible sobre el reproductor");
        } catch (Throwable ignored) {}
    }

    /** Kept for backward bytecode compatibility. */
    public static void attachNearPlayerToggle(final View toggleView) {
        if (toggleView != null && toggleView.getContext() instanceof Activity) {
            attachFloatingPill((Activity) toggleView.getContext());
        } else {
            refreshIndicator();
        }
    }

    public static void refreshIndicator() {
        MAIN.post(() -> {
            LinearLayout pill = pillRef.get();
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

    private static void stylePill(LinearLayout pill) {
        if (!DjSettings.isShowPlayerButton()) {
            pill.setVisibility(View.GONE);
            return;
        }
        pill.setVisibility(View.VISIBLE);

        DjCore core = DjCore.get();
        DjOrchestrator orch = core.getOrchestrator();
        DjOrchestrator.SessionStatus status = orch != null
                ? orch.getSessionStatus()
                : DjOrchestrator.SessionStatus.INACTIVE;
        boolean speakingOrDucking = core.getStateMachine().isSpeakingOrDucking()
                || core.getAudioMixer().isDucking();
        boolean transitioning = orch != null && orch.isTransitioningTrack();
        boolean animateBars = speakingOrDucking || transitioning;

        float dp = pill.getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(24f * dp);

        String pillText;
        int strokeColor;
        int barColor;
        int textColor;
        String stateDesc;

        if (status == DjOrchestrator.SessionStatus.PAUSED) {
            bg.setColor(BG_CHARCOAL_ACTIVE);
            strokeColor = ACCENT_PAUSED;
            barColor = ACCENT_PAUSED;
            textColor = TEXT_LIGHT;
            pillText = "DJ · Pausado";
            stateDesc = "En pausa";
        } else if (status == DjOrchestrator.SessionStatus.LIVE
                || status == DjOrchestrator.SessionStatus.SPEAKING
                || status == DjOrchestrator.SessionStatus.PREPARING) {
            bg.setColor(BG_CHARCOAL_ACTIVE);
            strokeColor = ACCENT_TURQUOISE;
            barColor = ACCENT_TURQUOISE;
            textColor = TEXT_LIGHT;
            pillText = "DJ · En vivo";
            stateDesc = status.labelEs;
        } else {
            bg.setColor(BG_CHARCOAL);
            strokeColor = BORDER_IDLE;
            barColor = TEXT_MUTED;
            textColor = TEXT_LIGHT;
            pillText = "DJ";
            stateDesc = status == DjOrchestrator.SessionStatus.ERROR ? "Error" : "Inactivo";
        }

        bg.setStroke((int) Math.max(1.5f, 1.5f * dp), strokeColor);
        pill.setBackground(bg);

        TextView label = labelRef.get();
        if (label != null) {
            label.setText(pillText);
            label.setTextColor(textColor);
        }
        EqualizerBarsView eq = eqRef.get();
        if (eq != null) {
            eq.setBarColor(barColor);
            eq.setAnimating(animateBars);
        }

        pill.setContentDescription(
                "Botón " + pillText + ", estado: " + stateDesc
                        + ". Toca para abrir el Mezclador DJ o mantén pulsado para abrir Ajustes."
        );
    }
}
