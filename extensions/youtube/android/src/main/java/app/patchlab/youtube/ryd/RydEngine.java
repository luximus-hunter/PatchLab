package app.patchlab.youtube.ryd;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;

import app.patchlab.settings.PatchLabPrefs;

/**
 * PatchLab Return YouTube Dislike — Advanced Counters Engine.
 *
 * Queries the documented public RYD endpoint:
 *   GET https://returnyoutubedislikeapi.com/votes?videoId=VIDEO_ID
 *
 * Privacy & integrity guarantees:
 * - Zero Google account credentials, cookies, tokens, or PII sent.
 * - No vote submission to RYD without explicit user consent (read-only by default).
 * - Dislikes are explicitly labelled as RYD estimates, never official YouTube counts.
 * - Never fabricates numbers or substitutes "0" when data is unavailable.
 * - Handles HTTP 400, 404, 429 rate-limit backoff, stale-request cancellation,
 *   in-flight deduplication, and per-video local caching with configurable TTL.
 *
 * Attribution: Powered by Return YouTube Dislike (https://returnyoutubedislike.com, GPLv3).
 */
public final class RydEngine {
    private static final String TAG = "PatchLab-RYD";
    private static final String API_BASE = "https://returnyoutubedislikeapi.com/votes?videoId=";
    private static final String CACHE_PREFS = "patchlab_ryd_cache";
    private static final int CONNECT_TIMEOUT_MS = 6000;
    private static final int READ_TIMEOUT_MS = 8000;
    private static final int MAX_RETRIES = 1;
    private static final int MAX_MEM_CACHE = 120;

    public static final class VoteData {
        public final String videoId;
        public final long likes;
        public final long dislikes;
        public final double rating;
        public final long viewCount;
        public final boolean deleted;
        public final long fetchedAtWallMs;
        public final boolean available;
        public final String errorReason;

        public VoteData(
                String videoId, long likes, long dislikes, double rating,
                long viewCount, boolean deleted, long fetchedAtWallMs,
                boolean available, String errorReason
        ) {
            this.videoId = videoId;
            this.likes = likes;
            this.dislikes = dislikes;
            this.rating = rating;
            this.viewCount = viewCount;
            this.deleted = deleted;
            this.fetchedAtWallMs = fetchedAtWallMs;
            this.available = available;
            this.errorReason = errorReason;
        }

        public static VoteData unavailable(String videoId, String reason) {
            return new VoteData(videoId, -1L, -1L, -1.0, -1L, false,
                    System.currentTimeMillis(), false, reason);
        }

        public double approvalPercent(long officialLikesOverride) {
            long effectiveLikes = officialLikesOverride >= 0 ? officialLikesOverride : likes;
            if (effectiveLikes < 0 || dislikes < 0) return -1.0;
            long total = effectiveLikes + dislikes;
            if (total <= 0) return -1.0;
            return (effectiveLikes * 100.0) / total;
        }
    }

    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ConcurrentHashMap<String, VoteData> MEM_CACHE =
            new ConcurrentHashMap<String, VoteData>();
    private static final ConcurrentHashMap<String, Future<?>> IN_FLIGHT =
            new ConcurrentHashMap<String, Future<?>>();
    private static final AtomicReference<String> ACTIVE_VIDEO_ID = new AtomicReference<String>(null);
    private static volatile long rateLimitedUntilElapsedMs = 0L;
    private static volatile WeakReference<Activity> hostActivityRef = new WeakReference<Activity>(null);
    private static volatile WeakReference<View> overlayBannerRef = new WeakReference<View>(null);
    private static volatile long lastOfficialLikes = -1L;
    private static volatile String lastOfficialLikesVideoId = null;

    private RydEngine() {}

    public static void attachActivity(Activity activity) {
        if (activity != null) {
            hostActivityRef = new WeakReference<Activity>(activity);
        }
    }

    public static void recordOfficialLikes(String videoId, long officialLikes) {
        if (videoId != null && officialLikes >= 0) {
            lastOfficialLikesVideoId = videoId;
            lastOfficialLikes = officialLikes;
        }
    }

    public static void onVideoChanged(String videoId) {
        if (!PatchLabPrefs.isRydEnabled()) {
            ACTIVE_VIDEO_ID.set(null);
            hideOverlayOnMain();
            return;
        }
        if (videoId == null || videoId.trim().isEmpty()) return;
        final String cleanId = videoId.trim();
        String prev = ACTIVE_VIDEO_ID.getAndSet(cleanId);
        if (cleanId.equals(prev)) {
            VoteData existing = getCachedValid(cleanId);
            if (existing != null) {
                renderOverlayOnMain(existing);
                return;
            }
        } else {
            // Immediately clear previous video's counters so stale info NEVER lingers!
            hideOverlayOnMain();
            if (prev != null) {
                Future<?> stale = IN_FLIGHT.remove(prev);
                if (stale != null) stale.cancel(true);
            }
        }

        VoteData cached = getCachedValid(cleanId);
        if (cached != null) {
            renderOverlayOnMain(cached);
            return;
        }

        if (IN_FLIGHT.containsKey(cleanId)) return;

        Future<?> f = EXECUTOR.submit(new Runnable() {
            @Override
            public void run() {
                try {
                    VoteData data = fetchVotes(cleanId);
                    if (data.available) {
                        putCache(cleanId, data);
                    }
                    // Verify this videoId is still active before updating UI
                    if (cleanId.equals(ACTIVE_VIDEO_ID.get())) {
                        renderOverlayOnMain(data);
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "RYD fetch error for " + cleanId + ": " + t.getMessage());
                    if (cleanId.equals(ACTIVE_VIDEO_ID.get())) {
                        renderOverlayOnMain(VoteData.unavailable(cleanId, "error"));
                    }
                } finally {
                    IN_FLIGHT.remove(cleanId);
                }
            }
        });
        IN_FLIGHT.put(cleanId, f);
    }

    public static VoteData getCurrentVoteData() {
        String id = ACTIVE_VIDEO_ID.get();
        return id != null ? MEM_CACHE.get(id) : null;
    }

    public static void clearCache() {
        MEM_CACHE.clear();
        try {
            Context ctx = PatchLabPrefs.getAppContext();
            if (ctx != null) {
                ctx.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE).edit().clear().apply();
            }
        } catch (Throwable ignored) {
        }
        Log.i(TAG, "RYD cache cleared");
    }

    public static int getCacheSize() {
        return MEM_CACHE.size();
    }

    private static long getTtlMs() {
        return PatchLabPrefs.getRydCacheTtlMin() * 60_000L;
    }

    private static VoteData getCachedValid(String videoId) {
        long ttl = getTtlMs();
        long now = System.currentTimeMillis();
        VoteData mem = MEM_CACHE.get(videoId);
        if (mem != null && (now - mem.fetchedAtWallMs) <= ttl) {
            return mem;
        }
        try {
            Context ctx = PatchLabPrefs.getAppContext();
            if (ctx != null) {
                SharedPreferences sp = ctx.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE);
                String raw = sp.getString("v_" + videoId, null);
                if (raw != null) {
                    JSONObject j = new JSONObject(raw);
                    long ts = j.optLong("ts", 0L);
                    if ((now - ts) <= ttl) {
                        VoteData restored = new VoteData(
                                videoId,
                                j.optLong("likes", -1L),
                                j.optLong("dislikes", -1L),
                                j.optDouble("rating", -1.0),
                                j.optLong("views", -1L),
                                j.optBoolean("deleted", false),
                                ts, true, null
                        );
                        MEM_CACHE.put(videoId, restored);
                        return restored;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void putCache(String videoId, VoteData data) {
        if (MEM_CACHE.size() >= MAX_MEM_CACHE) {
            MEM_CACHE.clear();
        }
        MEM_CACHE.put(videoId, data);
        try {
            Context ctx = PatchLabPrefs.getAppContext();
            if (ctx != null) {
                JSONObject j = new JSONObject();
                j.put("likes", data.likes);
                j.put("dislikes", data.dislikes);
                j.put("rating", data.rating);
                j.put("views", data.viewCount);
                j.put("deleted", data.deleted);
                j.put("ts", data.fetchedAtWallMs);
                ctx.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
                        .edit().putString("v_" + videoId, j.toString()).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    private static VoteData fetchVotes(String videoId) {
        long nowElapsed = SystemClock.elapsedRealtime();
        if (nowElapsed < rateLimitedUntilElapsedMs) {
            return VoteData.unavailable(videoId, "rate_limited");
        }
        for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
            if (!videoId.equals(ACTIVE_VIDEO_ID.get()) || Thread.currentThread().isInterrupted()) {
                return VoteData.unavailable(videoId, "cancelled");
            }
            HttpURLConnection conn = null;
            try {
                String urlStr = API_BASE + URLEncoder.encode(videoId, "UTF-8");
                conn = app.patchlab.youtube.net.PatchLabHttp.openConnection(new URL(urlStr));
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
                conn.setReadTimeout(READ_TIMEOUT_MS);
                conn.setUseCaches(false);
                conn.setRequestProperty("Accept", "application/json");
                conn.setRequestProperty("User-Agent", "PatchLab-YouTube/" + PatchLabPrefs.BUNDLE_VERSION);
                // Strictly no Cookie, Authorization, or Google identity headers!

                int code = conn.getResponseCode();
                if (code == 200) {
                    String body = readStream(conn.getInputStream());
                    JSONObject obj = new JSONObject(body);
                    long likes = obj.has("likes") && !obj.isNull("likes") ? obj.optLong("likes", -1L) : -1L;
                    long dislikes = obj.has("dislikes") && !obj.isNull("dislikes") ? obj.optLong("dislikes", -1L) : -1L;
                    double rating = obj.optDouble("rating", -1.0);
                    long views = obj.optLong("viewCount", -1L);
                    boolean deleted = obj.optBoolean("deleted", false);
                    Log.i(TAG, "Fetched RYD for " + videoId + ": likes=" + likes + " est_dislikes=" + dislikes);
                    return new VoteData(videoId, likes, dislikes, rating, views, deleted,
                            System.currentTimeMillis(), true, null);
                } else if (code == 400) {
                    return VoteData.unavailable(videoId, "http_400_invalid_id");
                } else if (code == 404) {
                    return VoteData.unavailable(videoId, "http_404_not_found");
                } else if (code == 429) {
                    // Respect RYD API rate limit with 60s backoff
                    rateLimitedUntilElapsedMs = SystemClock.elapsedRealtime() + 60_000L;
                    Log.w(TAG, "RYD API HTTP 429 rate-limited; backing off 60s");
                    return VoteData.unavailable(videoId, "http_429_rate_limit");
                } else if (code >= 500 && attempt < MAX_RETRIES) {
                    Thread.sleep(750L);
                } else {
                    return VoteData.unavailable(videoId, "http_" + code);
                }
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                return VoteData.unavailable(videoId, "cancelled");
            } catch (Throwable t) {
                if (attempt >= MAX_RETRIES) {
                    return VoteData.unavailable(videoId, "network_error");
                }
                try { Thread.sleep(500L); } catch (InterruptedException ignored) { break; }
            } finally {
                if (conn != null) {
                    try { conn.disconnect(); } catch (Throwable ignored) {}
                }
            }
        }
        return VoteData.unavailable(videoId, "unavailable");
    }

    private static String readStream(InputStream is) throws Exception {
        StringBuilder sb = new StringBuilder(256);
        BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        } finally {
            try { br.close(); } catch (Throwable ignored) {}
        }
        return sb.toString();
    }

    // ---- Formatting helpers (locale-aware full & abbreviated numbers) ----

    public static String formatCount(long count, boolean fullNumbers) {
        if (count < 0) return PatchLabPrefs.tr("No disponible");
        Locale loc = Locale.getDefault();
        if (fullNumbers || count < 1000L) {
            NumberFormat nf = NumberFormat.getIntegerInstance(loc);
            nf.setGroupingUsed(true);
            return nf.format(count);
        }
        DecimalFormat df = (DecimalFormat) NumberFormat.getNumberInstance(loc);
        df.applyPattern("#.#");
        if (count >= 1_000_000_000L) {
            return df.format(count / 1_000_000_000.0) + " B";
        } else if (count >= 1_000_000L) {
            return df.format(count / 1_000_000.0) + " M";
        } else {
            return df.format(count / 1_000.0) + " K";
        }
    }

    public static String formatApprovalPercent(double pct) {
        if (pct < 0) return "";
        DecimalFormat df = (DecimalFormat) NumberFormat.getNumberInstance(Locale.getDefault());
        df.applyPattern("0.0");
        return df.format(pct) + "%";
    }

    // ---- Native non-intrusive RYD counter badge & rating ratio bar ----

    private static void hideOverlayOnMain() {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                View v = overlayBannerRef.get();
                if (v != null && v.getParent() instanceof ViewGroup) {
                    ((ViewGroup) v.getParent()).removeView(v);
                }
                overlayBannerRef = new WeakReference<View>(null);
            }
        });
    }

    private static void renderOverlayOnMain(final VoteData data) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!PatchLabPrefs.isRydEnabled() || data == null) return;
                    if (!data.videoId.equals(ACTIVE_VIDEO_ID.get())) return;
                    Activity act = hostActivityRef.get();
                    if (act == null || act.isFinishing() || act.isDestroyed()) return;
                    ViewGroup root = (ViewGroup) act.findViewById(android.R.id.content);
                    if (root == null) return;

                    View prev = overlayBannerRef.get();
                    if (prev != null && prev.getParent() instanceof ViewGroup) {
                        ((ViewGroup) prev.getParent()).removeView(prev);
                    }
                    overlayBannerRef = new WeakReference<View>(null);

                    // Keep PiP mini-windows and landscape fullscreen 100% unobstructed.
                    if (act.isInPictureInPictureMode()
                            || act.getResources().getConfiguration().orientation
                               == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
                        return;
                    }

                    boolean showLikes = PatchLabPrefs.isRydShowLikes();
                    boolean showDislikes = PatchLabPrefs.isRydShowDislikes();
                    if (!showLikes && !showDislikes) return;

                    float d = act.getResources().getDisplayMetrics().density;
                    boolean full = PatchLabPrefs.isRydFullNumbers();
                    boolean showPct = PatchLabPrefs.isRydShowPercent();
                    boolean showBar = PatchLabPrefs.isRydShowRatioBar();

                    LinearLayout pill = new LinearLayout(act);
                    pill.setOrientation(LinearLayout.VERTICAL);
                    pill.setTag("patchlab_ryd_pill");
                    pill.setPadding(Math.round(12 * d), Math.round(6 * d), Math.round(12 * d), Math.round(6 * d));
                    GradientDrawable bg = new GradientDrawable();
                    bg.setColor(0xDC1B1B1B);
                    bg.setCornerRadius(12 * d);
                    bg.setStroke(Math.max(1, Math.round(d)), 0xFF333333);
                    pill.setBackground(bg);

                    StringBuilder line = new StringBuilder();
                    long officialOverride = data.videoId.equals(lastOfficialLikesVideoId) ? lastOfficialLikes : -1L;
                    long displayLikes = officialOverride >= 0 ? officialOverride : data.likes;

                    if (data.available) {
                        if (showLikes) {
                            line.append(PatchLabPrefs.tr("Me gusta")).append(": ")
                                    .append(formatCount(displayLikes, full));
                        }
                        if (showDislikes) {
                            if (line.length() > 0) line.append("   |   ");
                            line.append(PatchLabPrefs.tr("No me gusta (est.)")).append(": ")
                                    .append(formatCount(data.dislikes, full));
                        }
                        double pct = data.approvalPercent(officialOverride);
                        if (showPct && pct >= 0) {
                            line.append("  (").append(formatApprovalPercent(pct)).append(")");
                        }
                    } else {
                        line.append(PatchLabPrefs.tr("Valoraciones RYD: No disponible"));
                    }

                    TextView tv = new TextView(act);
                    tv.setText(line.toString());
                    tv.setTextColor(0xFFF1F1F1);
                    tv.setTextSize(12f);
                    tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    pill.addView(tv);

                    if (data.available && showBar) {
                        double pct = data.approvalPercent(officialOverride);
                        if (pct >= 0) {
                            LinearLayout bar = new LinearLayout(act);
                            bar.setOrientation(LinearLayout.HORIZONTAL);
                            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT, Math.round(3 * d));
                            blp.topMargin = Math.round(4 * d);
                            bar.setLayoutParams(blp);

                            View likePart = new View(act);
                            likePart.setBackgroundColor(0xFFA8C7FA);
                            likePart.setLayoutParams(new LinearLayout.LayoutParams(
                                    0, ViewGroup.LayoutParams.MATCH_PARENT, (float) Math.max(1.0, pct)));
                            View dislikePart = new View(act);
                            dislikePart.setBackgroundColor(0xFF555555);
                            dislikePart.setLayoutParams(new LinearLayout.LayoutParams(
                                    0, ViewGroup.LayoutParams.MATCH_PARENT, (float) Math.max(0.0, 100.0 - pct)));
                            bar.addView(likePart);
                            bar.addView(dislikePart);
                            pill.addView(bar);
                        }
                    }

                    TextView attr = new TextView(act);
                    attr.setText("Return YouTube Dislike · " + PatchLabPrefs.tr("cifras estimadas"));
                    attr.setTextColor(0xFF9E9E9E);
                    attr.setTextSize(10f);
                    pill.addView(attr);

                    // Dismiss on tap so user always has unobstructed view
                    pill.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            hideOverlayOnMain();
                        }
                    });

                    FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL
                    );
                    flp.bottomMargin = Math.round(68 * d);
                    flp.leftMargin = Math.round(12 * d);
                    flp.rightMargin = Math.round(12 * d);
                    root.addView(pill, flp);
                    overlayBannerRef = new WeakReference<View>(pill);
                } catch (Throwable t) {
                    Log.w(TAG, "Overlay render error: " + t.getMessage());
                }
            }
        });
    }
}
