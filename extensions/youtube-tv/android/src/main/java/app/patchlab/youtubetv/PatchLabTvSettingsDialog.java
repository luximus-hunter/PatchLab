package app.patchlab.youtubetv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Native Android TV D-Pad & touch friendly PatchLab Settings Dialog.
 * Triggered via TV remote MENU / SETTINGS / INFO / PROG_BLUE keys or window.PatchLabTV.openSettings().
 */
public final class PatchLabTvSettingsDialog {
    private static final float[] SPEEDS = { 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f };
    private static AlertDialog currentDialog;

    private PatchLabTvSettingsDialog() {
    }

    public static void show(final Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        PatchLabTvPrefs.init(activity);
        if (currentDialog != null && currentDialog.isShowing()) {
            try {
                currentDialog.dismiss();
            } catch (Throwable ignored) {
            }
            currentDialog = null;
            return;
        }

        final float density = activity.getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0F0F14"));
        int pad = dp(density, 20);
        root.setPadding(pad, pad, pad, pad);

        // Header
        TextView title = new TextView(activity);
        title.setText("PatchLab · YouTube for Android TV");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView subtitle = new TextView(activity);
        subtitle.setText(
            "v" + PatchLabTvPrefs.getHostVersion()
            + "  ·  Bridge: " + (PatchLabTvJsInterface.jsInjectedCount.get() > 0 ? "Active" : "Ready")
            + "  ·  Ads blocked: " + PatchLabTvJsInterface.adsBlockedCount.get()
            + "  ·  SB skips: " + PatchLabTvJsInterface.sbSkippedCount.get()
        );
        subtitle.setTextColor(Color.parseColor("#A0A4B8"));
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        subtitle.setPadding(0, dp(density, 4), 0, dp(density, 12));
        root.addView(subtitle);

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);

        addToggleRow(activity, list, density, "Block video & feed ads",
            "Strip Innertube ad placements, mastheads, and skip fallback ads",
            PatchLabTvPrefs.KEY_BLOCK_ADS, PatchLabTvPrefs.isBlockAdsEnabled());

        addToggleRow(activity, list, density, "SponsorBlock auto-skip",
            "Automatically skip sponsor, self-promo, intro, and outro segments",
            PatchLabTvPrefs.KEY_SPONSORBLOCK, PatchLabTvPrefs.isSponsorBlockEnabled());

        addToggleRow(activity, list, density, "Return YouTube Dislike",
            "Show estimated dislike counts on TV video action buttons",
            PatchLabTvPrefs.KEY_RYD, PatchLabTvPrefs.isRydEnabled());

        addToggleRow(activity, list, density, "Hide Shorts shelves & tab",
            "Remove Shorts shelves and Shorts navigation entry from YouTube TV",
            PatchLabTvPrefs.KEY_HIDE_SHORTS, PatchLabTvPrefs.isHideShortsEnabled());

        addToggleRow(activity, list, density, "Hide Premium promos & surveys",
            "Suppress YouTube Premium upsell dialogs, mealbars, and surveys",
            PatchLabTvPrefs.KEY_HIDE_PROMOS, PatchLabTvPrefs.isHidePromosEnabled());

        addToggleRow(activity, list, density, "Background audio playback",
            "Keep audio playing when switching apps or turning off TV display",
            PatchLabTvPrefs.KEY_BG_PLAYBACK, PatchLabTvPrefs.isBackgroundPlaybackEnabled());

        addToggleRow(activity, list, density, "Disable autoplay countdown",
            "Stop automatic next-video playback countdown at video end",
            PatchLabTvPrefs.KEY_DISABLE_AUTOPLAY, PatchLabTvPrefs.isDisableAutoplayEnabled());

        addSpeedRow(activity, list, density);

        addToggleRow(activity, list, density, "Skip startup splash screen",
            "Bypass Cobalt splash screen on launch (takes effect next start)",
            PatchLabTvPrefs.KEY_SKIP_SPLASH, PatchLabTvPrefs.isSkipSplashEnabled());

        addToggleRow(activity, list, density, "Performance & QUIC optimization",
            "Tune Chrobalt cache, memory eviction, and QUIC switches (next start)",
            PatchLabTvPrefs.KEY_PERF_OPT, PatchLabTvPrefs.isPerfOptimizeEnabled());

        addToggleRow(activity, list, density, "Disable analytics & telemetry",
            "Block AdvertisingId, crash annotations, and background telemetry",
            PatchLabTvPrefs.KEY_DISABLE_TELEMETRY, PatchLabTvPrefs.isDisableTelemetryEnabled());

        addToggleRow(activity, list, density, "Allow screenshots & recording",
            "Disable secure surface restrictions on non-DRM video surfaces",
            PatchLabTvPrefs.KEY_ALLOW_SCREENSHOTS, PatchLabTvPrefs.isAllowScreenshotsEnabled());

        addToggleRow(activity, list, density, "Show PatchLab HUD toasts",
            "Display non-intrusive corner toast when SponsorBlock skips a segment",
            PatchLabTvPrefs.KEY_SHOW_TOASTS, PatchLabTvPrefs.isShowToastsEnabled());

        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f
        );
        root.addView(scroll, scrollLp);

        // Close button
        TextView closeBtn = new TextView(activity);
        closeBtn.setText("Done  (Apply Live)");
        closeBtn.setTextColor(Color.WHITE);
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        closeBtn.setTypeface(Typeface.DEFAULT_BOLD);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setPadding(dp(density, 18), dp(density, 12), dp(density, 18), dp(density, 12));
        closeBtn.setFocusable(true);
        closeBtn.setFocusableInTouchMode(true);
        closeBtn.setClickable(true);
        closeBtn.setBackground(makeRowBackground(density, Color.parseColor("#D50032"), Color.parseColor("#FF1744")));
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        btnLp.topMargin = dp(density, 14);
        root.addView(closeBtn, btnLp);

        AlertDialog.Builder builder = new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        builder.setView(root);
        final AlertDialog dialog = builder.create();
        currentDialog = dialog;

        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                PatchLabTvRuntime.pushConfigToJs();
                dialog.dismiss();
                currentDialog = null;
                Toast.makeText(activity, "PatchLab TV settings applied", Toast.LENGTH_SHORT).show();
            }
        });

        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawableResource(android.R.color.transparent);
            WindowManager.LayoutParams lp = w.getAttributes();
            int screenW = activity.getResources().getDisplayMetrics().widthPixels;
            int screenH = activity.getResources().getDisplayMetrics().heightPixels;
            lp.width = Math.min((int) (screenW * 0.72f), dp(density, 640));
            lp.height = Math.min((int) (screenH * 0.84f), dp(density, 560));
            w.setAttributes(lp);
        }
        if (list.getChildCount() > 0) {
            list.getChildAt(0).requestFocus();
        }
    }

    private static void addToggleRow(
        final Context ctx,
        LinearLayout parent,
        final float density,
        String label,
        String desc,
        final String key,
        boolean initial
    ) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(density, 14), dp(density, 10), dp(density, 14), dp(density, 10));
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        row.setClickable(true);
        row.setBackground(makeRowBackground(density, Color.parseColor("#181A24"), Color.parseColor("#2A2E42")));

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView tvLabel = new TextView(ctx);
        tvLabel.setText(label);
        tvLabel.setTextColor(Color.WHITE);
        tvLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvLabel.setTypeface(Typeface.DEFAULT_BOLD);
        textCol.addView(tvLabel);

        TextView tvDesc = new TextView(ctx);
        tvDesc.setText(desc);
        tvDesc.setTextColor(Color.parseColor("#9DA3B8"));
        tvDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        textCol.addView(tvDesc);

        row.addView(textCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        final TextView pill = new TextView(ctx);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setPadding(dp(density, 12), dp(density, 5), dp(density, 12), dp(density, 5));
        updatePill(pill, density, initial);
        row.addView(pill);

        final boolean[] state = new boolean[]{ initial };
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                state[0] = !state[0];
                PatchLabTvPrefs.setBoolean(key, state[0]);
                updatePill(pill, density, state[0]);
                PatchLabTvRuntime.pushConfigToJs();
            }
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = dp(density, 8);
        parent.addView(row, lp);
    }

    private static void addSpeedRow(final Context ctx, LinearLayout parent, final float density) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(density, 14), dp(density, 10), dp(density, 14), dp(density, 10));
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        row.setClickable(true);
        row.setBackground(makeRowBackground(density, Color.parseColor("#181A24"), Color.parseColor("#2A2E42")));

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView tvLabel = new TextView(ctx);
        tvLabel.setText("Default playback speed");
        tvLabel.setTextColor(Color.WHITE);
        tvLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvLabel.setTypeface(Typeface.DEFAULT_BOLD);
        textCol.addView(tvLabel);

        TextView tvDesc = new TextView(ctx);
        tvDesc.setText("Press OK / Select to cycle playback speed (0.5x – 2.0x)");
        tvDesc.setTextColor(Color.parseColor("#9DA3B8"));
        tvDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        textCol.addView(tvDesc);
        row.addView(textCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        final TextView pill = new TextView(ctx);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setTextColor(Color.WHITE);
        pill.setPadding(dp(density, 12), dp(density, 5), dp(density, 12), dp(density, 5));
        pill.setBackground(makePillBg(density, Color.parseColor("#2E344D")));
        float cur = PatchLabTvPrefs.getPlaybackSpeed();
        pill.setText(formatSpeed(cur));
        row.addView(pill);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                float now = PatchLabTvPrefs.getPlaybackSpeed();
                int idx = 2;
                for (int i = 0; i < SPEEDS.length; i++) {
                    if (Math.abs(SPEEDS[i] - now) < 0.05f) {
                        idx = (i + 1) % SPEEDS.length;
                        break;
                    }
                }
                float next = SPEEDS[idx];
                PatchLabTvPrefs.setFloat(PatchLabTvPrefs.KEY_PLAYBACK_SPEED, next);
                pill.setText(formatSpeed(next));
                PatchLabTvRuntime.pushConfigToJs();
            }
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = dp(density, 8);
        parent.addView(row, lp);
    }

    private static String formatSpeed(float s) {
        if (Math.abs(s - Math.round(s)) < 0.01f) {
            return ((int) Math.round(s)) + ".0x";
        }
        return s + "x";
    }

    private static void updatePill(TextView pill, float density, boolean on) {
        pill.setText(on ? "ON" : "OFF");
        pill.setTextColor(on ? Color.WHITE : Color.parseColor("#A0A4B8"));
        pill.setBackground(makePillBg(density, on ? Color.parseColor("#FF1744") : Color.parseColor("#262938")));
    }

    private static GradientDrawable makePillBg(float density, int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(density, 16));
        return d;
    }

    private static StateListDrawable makeRowBackground(float density, int normalColor, int focusedColor) {
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(focusedColor);
        focused.setCornerRadius(dp(density, 10));
        focused.setStroke(dp(density, 2), Color.parseColor("#FF1744"));

        GradientDrawable normal = new GradientDrawable();
        normal.setColor(normalColor);
        normal.setCornerRadius(dp(density, 10));
        normal.setStroke(dp(density, 1), Color.parseColor("#242736"));

        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{ android.R.attr.state_focused }, focused);
        sld.addState(new int[]{ android.R.attr.state_pressed }, focused);
        sld.addState(new int[]{}, normal);
        return sld;
    }

    private static int dp(float density, int v) {
        return Math.round(v * density);
    }
}
