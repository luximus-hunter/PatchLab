package app.patchlab.youtube.downloads;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

import app.patchlab.settings.PatchLabPrefs;
import app.patchlab.youtube.net.PatchLabHttp;
import app.patchlab.youtube.player.AdvancedPlayerController;

/**
 * PatchLab Downloads Engine for YouTube.
 *
 * Downloads HD/4K videos with audio and standalone music tracks directly inside YouTube:
 * - Queries https://youtubei.googleapis.com/youtubei/v1/player using verified Innertube
 *   clients (ANDROID_VR Pico -> VISIONOS -> IOS) with cached per-client visitorData and
 *   pcm2=yes A/B rotation, routed through PatchLabHttp (Cronet BoringSSL primary).
 * - Downloads adaptive streams in bounded Range chunks (4 MB), properly handling both
 *   HTTP 200 and HTTP 206 Partial Content with automatic URL refresh on 403/410.
 * - Natively muxes Video + Audio (H.264/AV1 MP4 + AAC M4A, or VP9 WebM + Opus) using
 *   Android's built-in MediaExtractor + MediaMuxer (zero external binaries/dependencies),
 *   so 360p/480p/720p/1080p/1440p/2160p downloads play with full audio everywhere.
 * - Saves cleanly to Download/PatchLab via MediaStore (IS_PENDING lifecycle + clean MIME
 *   type without codec params) with per-download progress notifications.
 */
public final class DownloadsEngine {
    private static final String TAG = "PatchLab-Downloads";
    private static final String CHANNEL_ID = "patchlab_downloads";
    private static final String FOLDER_RELATIVE_PATH = "Download/PatchLab";
    private static final String PLAYER_ENDPOINT =
            "https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false";
    private static final String VISITOR_ENDPOINT =
            "https://youtubei.googleapis.com/youtubei/v1/visitor_id?prettyPrint=false&fields=responseContext.visitorData";

    private static final long CACHE_TTL_MS = 10L * 60L * 1000L; // 10 minutes (stream URLs expire)
    private static final long RANGE_CHUNK_BYTES = 4L * 1024L * 1024L; // 4 MB chunks avoid throttling
    private static final int MUX_BUFFER_BYTES = 2 * 1024 * 1024;
    private static final int PROTO_FIELD_OFFLINE_DOWNLOAD_ACTION = 382320942;
    private static final int PROTO_FIELD_OFFLINE_UPSELL_ENDPOINT = 133724106;
    private static final Pattern HEIGHT_PATTERN = Pattern.compile("(\\d{3,4})p");

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(3);
    private static final AtomicInteger NEXT_NOTIF_ID = new AtomicInteger(0x504C1000);
    private static final AtomicInteger ACTIVE_DOWNLOADS = new AtomicInteger(0);

    private static final ConcurrentHashMap<String, String> VISITOR_CACHE =
            new ConcurrentHashMap<String, String>();

    private static final class CachedPlayer {
        final JSONObject json;
        final ClientProfile client;
        final long fetchedAtElapsedMs;

        CachedPlayer(JSONObject json, ClientProfile client, long fetchedAtElapsedMs) {
            this.json = json;
            this.client = client;
            this.fetchedAtElapsedMs = fetchedAtElapsedMs;
        }
    }

    private static final Map<String, CachedPlayer> RESPONSE_CACHE =
            Collections.synchronizedMap(new LinkedHashMap<String, CachedPlayer>(12, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, CachedPlayer> eldest) {
                    return size() > 8;
                }
            });

    private static final class ClientProfile {
        final String id;
        final String clientName;
        final String headerClientId;
        final String clientVersion;
        final String userAgent;
        final String deviceMake;
        final String deviceModel;
        final String osName;
        final String osVersion;
        final int androidSdkVersion;

        ClientProfile(String id, String clientName, String headerClientId, String clientVersion,
                      String userAgent, String deviceMake, String deviceModel,
                      String osName, String osVersion, int androidSdkVersion) {
            this.id = id;
            this.clientName = clientName;
            this.headerClientId = headerClientId;
            this.clientVersion = clientVersion;
            this.userAgent = userAgent;
            this.deviceMake = deviceMake;
            this.deviceModel = deviceModel;
            this.osName = osName;
            this.osVersion = osVersion;
            this.androidSdkVersion = androidSdkVersion;
        }
    }

    // Verified working December 2026 clients matching SpoofVideoStreamsHelper order
    // (VISIONOS first: avoids SABR/PO-token HTTP 403 on newer 4K/HD videos; ANDROID_VR + IOS fallbacks)
    private static final ClientProfile[] CLIENTS = new ClientProfile[]{
            new ClientProfile(
                    "VISIONOS_1.06", "VISIONOS", "101", "1.06",
                    "com.google.visionosyoutube/1.06 (RealityDevice17,1; U; CPU visionOS 26_6_2 like Mac OS X; en_US) gzip",
                    "Apple", "RealityDevice17,1", "visionOS", "26.6.2", 0),
            new ClientProfile(
                    "ANDROID_VR_PICO", "ANDROID_VR", "28", "1.64.34",
                    "com.google.android.apps.youtube.vr.pico/1.64.34 (Linux; U; Android 10; en_US; A8110 Build/5.13.7) gzip",
                    "Pico", "A8110", "Android", "10", 29),
            new ClientProfile(
                    "IOS_20.10.4", "IOS", "5", "20.10.4",
                    "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X; en_US)",
                    "Apple", "iPhone16,2", "iPhone", "18.3.2.22D82", 0),
    };

    private DownloadsEngine() {}

    // ---- Public API ----

    public static void clearCache() {
        RESPONSE_CACHE.clear();
    }

    public static int getActiveDownloadCount() {
        return ACTIVE_DOWNLOADS.get();
    }

    /**
     * Shows the PatchLab quality sheet for a video.
     *
     * @return true when handled by PatchLab (caller skips native YouTube download flow),
     *         false when disabled or no live Activity is available (native flow runs).
     */
    public static boolean show(final Activity activity, final String videoId) {
        Log.i(TAG, "show(activity=" + (activity != null) + ", videoId=" + videoId
                + ") enabled=" + PatchLabPrefs.isDownloadsEnabled());
        if (!PatchLabPrefs.isDownloadsEnabled()) return false;
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return false;
        if (videoId == null || videoId.trim().isEmpty()) {
            toast(PatchLabPrefs.tr("Abre un video para descargar"));
            return true;
        }
        final String vid = videoId.trim();

        final Dialog[] loadingHolder = new Dialog[1];
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    loadingHolder[0] = showLoadingDialog(activity);
                }
            }
        });

        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                CachedPlayer result = null;
                try {
                    result = fetchPlayerResponse(vid, false);
                } catch (Throwable t) {
                    Log.w(TAG, "fetch failed for " + vid + ": " + t.getMessage());
                }
                final CachedPlayer finalRes = result;
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        dismissQuietly(loadingHolder[0]);
                        try {
                            if (activity.isFinishing() || activity.isDestroyed()) return;
                            if (finalRes == null || finalRes.json == null) {
                                toast(PatchLabPrefs.tr("No se pudo obtener el video. Revisa tu conexión."));
                                return;
                            }
                            JSONObject sd = finalRes.json.optJSONObject("streamingData");
                            int fLen = (sd != null && sd.optJSONArray("formats") != null)
                                    ? sd.optJSONArray("formats").length() : 0;
                            int aLen = (sd != null && sd.optJSONArray("adaptiveFormats") != null)
                                    ? sd.optJSONArray("adaptiveFormats").length() : 0;
                            Log.i(TAG, "fetchPlayerResponse(" + vid + ") via " + finalRes.client.id
                                    + " -> formats=" + fLen + "+" + aLen);
                            showQualitySheet(activity, vid, finalRes);
                        } catch (Throwable t) {
                            Log.w(TAG, "show failed: " + t.getMessage());
                            toast(PatchLabPrefs.tr("No se pudo obtener el video. Revisa tu conexión."));
                        }
                    }
                });
            }
        });
        return true;
    }

    /** Downloads the video currently being watched, if any. */
    public static boolean showForCurrentVideo(Activity activity) {
        String vid = AdvancedPlayerController.getActiveVideoId();
        if (vid == null || vid.isEmpty()) {
            toast(PatchLabPrefs.tr("No hay ningún video en reproducción"));
            return false;
        }
        return show(activity, vid);
    }

    /**
     * Called from YouTube's Command router (`ResolveCommandFingerprint`).
     * Intercepts `OfflineDownloadActionCommand` (field 382320942 — watch-page Download button)
     * and `OfflineUpsellCommand` (field 133724106 — feed/menu Download item for non-Premium accounts)
     * BEFORE YouTube queries the server for a Premium upsell dialog, and opens PatchLab's quality sheet.
     *
     * @return true when handled by PatchLab (caller returns immediately), false to keep native routing.
     */
    public static boolean maybeInterceptCommand(byte[] protoBytes) {
        if (protoBytes == null || protoBytes.length < 6) return false;
        if (!PatchLabPrefs.isDownloadsEnabled()) return false;
        try {
            String videoId = extractDownloadVideoIdFromCommand(protoBytes);
            if (videoId == null || videoId.isEmpty()) return false;
            Activity act = AdvancedPlayerController.getActiveActivity();
            if (act == null || act.isFinishing() || act.isDestroyed()) return false;
            Log.i(TAG, "Intercepted Download command for videoId=" + videoId);
            return show(act, videoId);
        } catch (Throwable t) {
            Log.w(TAG, "maybeInterceptCommand error: " + t.getMessage());
            return false;
        }
    }

    private static String extractDownloadVideoIdFromCommand(byte[] buf) {
        int pos = 0;
        final int end = buf.length;
        while (pos < end) {
            long tag = readVarint(buf, pos, end);
            if (tag < 0) return null;
            pos = advanceVarint(buf, pos, end);
            if (pos < 0) return null;
            long fieldNum = tag >>> 3;
            int wireType = (int) (tag & 7L);
            if (wireType == 0) {
                pos = advanceVarint(buf, pos, end);
                if (pos < 0) return null;
            } else if (wireType == 1) {
                pos += 8;
            } else if (wireType == 5) {
                pos += 4;
            } else if (wireType == 2) {
                long lenL = readVarint(buf, pos, end);
                if (lenL < 0) return null;
                pos = advanceVarint(buf, pos, end);
                if (pos < 0) return null;
                if (lenL > (long) (end - pos)) return null;
                int len = (int) lenL;
                if (fieldNum == PROTO_FIELD_OFFLINE_DOWNLOAD_ACTION
                        || fieldNum == PROTO_FIELD_OFFLINE_UPSELL_ENDPOINT) {
                    String vid = extractVideoIdFromSubMessage(buf, pos, pos + len);
                    if (vid != null && !vid.isEmpty()) return vid;
                }
                pos += len;
            } else {
                return null;
            }
        }
        return null;
    }

    private static String extractVideoIdFromSubMessage(byte[] buf, int start, int end) {
        int pos = start;
        String videoId = null;
        while (pos < end) {
            long tag = readVarint(buf, pos, end);
            if (tag < 0) return null;
            pos = advanceVarint(buf, pos, end);
            if (pos < 0) return null;
            long fieldNum = tag >>> 3;
            int wireType = (int) (tag & 7L);
            if (wireType == 0) {
                pos = advanceVarint(buf, pos, end);
                if (pos < 0) return null;
            } else if (wireType == 1) {
                pos += 8;
            } else if (wireType == 5) {
                pos += 4;
            } else if (wireType == 2) {
                long lenL = readVarint(buf, pos, end);
                if (lenL < 0) return null;
                pos = advanceVarint(buf, pos, end);
                if (pos < 0) return null;
                if (lenL > (long) (end - pos)) return null;
                int len = (int) lenL;
                if (fieldNum == 1 && len > 0 && len <= 64) {
                    videoId = new String(buf, pos, len, StandardCharsets.UTF_8).trim();
                } else if (fieldNum == 2 && len > 0) {
                    // Playlist download command — let YouTube handle playlists natively.
                    return null;
                }
                pos += len;
            } else {
                return null;
            }
        }
        return videoId;
    }

    private static long readVarint(byte[] buf, int pos, int end) {
        long result = 0L;
        int shift = 0;
        while (pos < end && shift < 64) {
            int b = buf[pos++] & 0xFF;
            result |= (long) (b & 0x7F) << shift;
            if ((b & 0x80) == 0) return result;
            shift += 7;
        }
        return -1L;
    }

    private static int advanceVarint(byte[] buf, int pos, int end) {
        int steps = 0;
        while (pos < end && steps < 10) {
            if ((buf[pos++] & 0x80) == 0) return pos;
            steps++;
        }
        return -1;
    }

    // ---- Player response fetching ----

    private static CachedPlayer fetchPlayerResponse(String videoId, boolean bypassCache) {
        return fetchPlayerResponseExcluding(videoId, bypassCache, null);
    }

    private static CachedPlayer fetchPlayerResponseExcluding(String videoId, boolean bypassCache,
                                                             Set<String> excludeClientIds) {
        if (!bypassCache && (excludeClientIds == null || excludeClientIds.isEmpty())) {
            CachedPlayer cached = RESPONSE_CACHE.get(videoId);
            if (cached != null
                    && (SystemClock.elapsedRealtime() - cached.fetchedAtElapsedMs) < CACHE_TTL_MS) {
                return cached;
            }
        }

        String hl = "en";
        String gl = "US";
        try {
            Locale loc = Locale.getDefault();
            if (loc != null) {
                if (loc.getLanguage() != null && !loc.getLanguage().isEmpty()) hl = loc.getLanguage();
                if (loc.getCountry() != null && !loc.getCountry().isEmpty()) gl = loc.getCountry();
            }
        } catch (Throwable ignored) {
        }

        for (ClientProfile client : CLIENTS) {
            if (excludeClientIds != null && excludeClientIds.contains(client.id)) {
                continue;
            }
            CachedPlayer entry = fetchPlayerResponseForClient(videoId, client, hl, gl);
            if (entry != null) {
                RESPONSE_CACHE.put(videoId, entry);
                return entry;
            }
        }
        return null;
    }

    private static CachedPlayer fetchPlayerResponseForClient(String videoId, ClientProfile client,
                                                             String hl, String gl) {
        try {
            int maxAttempts = "VISIONOS".equals(client.clientName) ? 2 : 1;
            for (int attempt = 0; attempt < maxAttempts; attempt++) {
                JSONObject response = requestPlayerResponse(videoId, client, hl, gl);
                if (response != null) {
                    return new CachedPlayer(response, client, SystemClock.elapsedRealtime());
                }
                VISITOR_CACHE.remove(client.id);
            }
        } catch (Throwable t) {
            Log.w(TAG, "client " + client.id + " failed: " + t.getMessage());
        }
        return null;
    }

    private static JSONObject buildClientJson(ClientProfile client, String hl, String gl, String visitorData)
            throws Exception {
        JSONObject c = new JSONObject();
        c.put("clientName", client.clientName);
        c.put("clientVersion", client.clientVersion);
        c.put("deviceMake", client.deviceMake);
        c.put("deviceModel", client.deviceModel);
        c.put("osName", client.osName);
        c.put("osVersion", client.osVersion);
        if (client.androidSdkVersion > 0) {
            c.put("androidSdkVersion", client.androidSdkVersion);
        }
        c.put("hl", hl);
        c.put("gl", gl);
        if (visitorData != null && !visitorData.isEmpty()) {
            c.put("visitorData", visitorData);
        }
        return c;
    }

    private static String ensureVisitorId(ClientProfile client, String hl, String gl) {
        String cached = VISITOR_CACHE.get(client.id);
        if (cached != null && !cached.isEmpty()) return cached;
        HttpURLConnection conn = null;
        try {
            JSONObject context = new JSONObject();
            context.put("client", buildClientJson(client, hl, gl, null));
            JSONObject body = new JSONObject();
            body.put("context", context);

            conn = PatchLabHttp.openConnection(new URL(VISITOR_ENDPOINT));
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("User-Agent", client.userAgent);
            conn.setRequestProperty("X-Youtube-Client-Name", client.headerClientId);
            conn.setRequestProperty("X-Youtube-Client-Version", client.clientVersion);

            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(payload.length);
            OutputStream os = conn.getOutputStream();
            os.write(payload);
            os.flush();
            os.close();

            if (conn.getResponseCode() == 200) {
                String txt = readAllUtf8(conn);
                JSONObject j = new JSONObject(txt);
                JSONObject rc = j.optJSONObject("responseContext");
                String vd = rc != null ? rc.optString("visitorData", "") : "";
                if (!vd.isEmpty()) {
                    VISITOR_CACHE.put(client.id, vd);
                    return vd;
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "visitor_id fetch failed for " + client.id + ": " + t.getMessage());
        } finally {
            disconnectQuietly(conn);
        }
        return null;
    }

    private static JSONObject requestPlayerResponse(String videoId, ClientProfile client, String hl, String gl)
            throws Exception {
        String visitor = ensureVisitorId(client, hl, gl);

        JSONObject context = new JSONObject();
        context.put("client", buildClientJson(client, hl, gl, visitor));
        JSONObject body = new JSONObject();
        body.put("context", context);
        body.put("videoId", videoId);
        body.put("contentCheckOk", true);
        body.put("racyCheckOk", true);

        HttpURLConnection conn = PatchLabHttp.openConnection(new URL(PLAYER_ENDPOINT));
        try {
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("User-Agent", client.userAgent);
            conn.setRequestProperty("X-Youtube-Client-Name", client.headerClientId);
            conn.setRequestProperty("X-Youtube-Client-Version", client.clientVersion);
            if (visitor != null && !visitor.isEmpty()) {
                conn.setRequestProperty("X-Goog-Visitor-Id", visitor);
            }

            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(payload.length);
            OutputStream os = conn.getOutputStream();
            os.write(payload);
            os.flush();
            os.close();

            int code = conn.getResponseCode();
            if (code != 200) return null;
            String rawText = readAllUtf8(conn);
            if (rawText.contains("pcm2=yes")) {
                Log.w(TAG, client.id + " returned pcm2=yes A/B flag, rotating visitor");
                return null;
            }
            JSONObject response = new JSONObject(rawText);
            JSONObject status = response.optJSONObject("playabilityStatus");
            String state = status != null ? status.optString("status", "") : "";
            if (!"OK".equals(state) && !"PLAYABLE".equals(state)) {
                Log.w(TAG, client.id + " playability=" + state);
                return null;
            }
            JSONObject sd = response.optJSONObject("streamingData");
            if (sd == null) return null;
            JSONArray adaptive = sd.optJSONArray("adaptiveFormats");
            JSONArray formats = sd.optJSONArray("formats");
            if ((adaptive == null || adaptive.length() == 0)
                    && (formats == null || formats.length() == 0)) {
                return null;
            }
            return response;
        } finally {
            disconnectQuietly(conn);
        }
    }

    private static String readAllUtf8(HttpURLConnection conn) throws IOException {
        InputStream raw = conn.getInputStream();
        String enc = conn.getContentEncoding();
        InputStream is = (enc != null && enc.toLowerCase(Locale.US).contains("gzip"))
                ? new GZIPInputStream(raw) : raw;
        ByteArrayOutputStream baos = new ByteArrayOutputStream(16384);
        byte[] buf = new byte[8192];
        int n;
        try {
            while ((n = is.read(buf)) > 0) {
                baos.write(buf, 0, n);
            }
        } finally {
            try { is.close(); } catch (Throwable ignored) {}
        }
        return new String(baos.toByteArray(), StandardCharsets.UTF_8);
    }

    // ---- Stream model & option building ----

    private static final class StreamInfo {
        final String itag;
        final String url;
        final String mimeType;      // full mime with codecs
        final String baseMime;      // e.g. "video/mp4", "audio/mp4", "video/webm", "audio/webm"
        final String codec;         // e.g. "H.264", "VP9", "AV1", "AAC", "Opus"
        final int height;
        final int fps;
        final long bitrate;
        final long sizeBytes;
        final boolean isAudio;
        final boolean isDrc;
        final boolean isDefaultAudio;
        final String qualityLabel;

        StreamInfo(String itag, String url, String mimeType, String baseMime, String codec,
                   int height, int fps, long bitrate, long sizeBytes,
                   boolean isAudio, boolean isDrc, boolean isDefaultAudio, String qualityLabel) {
            this.itag = itag;
            this.url = url;
            this.mimeType = mimeType;
            this.baseMime = baseMime;
            this.codec = codec;
            this.height = height;
            this.fps = fps;
            this.bitrate = bitrate;
            this.sizeBytes = sizeBytes;
            this.isAudio = isAudio;
            this.isDrc = isDrc;
            this.isDefaultAudio = isDefaultAudio;
            this.qualityLabel = qualityLabel;
        }
    }

    private static final class DownloadOption {
        final int kind; // 0 = muxed video+audio, 1 = audio only, 2 = video only
        final String title;
        final String subtitle;
        final StreamInfo primary;
        final StreamInfo pairedAudio; // non-null for muxed video+audio
        final String outExtension;
        final String outMime;
        final int height;
        final long totalSizeBytes;

        DownloadOption(int kind, String title, String subtitle, StreamInfo primary,
                       StreamInfo pairedAudio, String outExtension, String outMime,
                       int height, long totalSizeBytes) {
            this.kind = kind;
            this.title = title;
            this.subtitle = subtitle;
            this.primary = primary;
            this.pairedAudio = pairedAudio;
            this.outExtension = outExtension;
            this.outMime = outMime;
            this.height = height;
            this.totalSizeBytes = totalSizeBytes;
        }
    }

    private static List<StreamInfo> parseAdaptiveStreams(JSONObject response) {
        List<StreamInfo> list = new ArrayList<StreamInfo>();
        JSONObject sd = response.optJSONObject("streamingData");
        if (sd == null) return list;
        JSONArray arr = sd.optJSONArray("adaptiveFormats");
        if (arr == null) return list;

        for (int i = 0; i < arr.length(); i++) {
            JSONObject f = arr.optJSONObject(i);
            if (f == null) continue;
            if (f.has("drmFamilies")) continue;
            String url = extractStreamUrl(f);
            if (url.isEmpty()) continue;
            String mime = f.optString("mimeType", "");
            boolean isVideo = mime.startsWith("video/");
            boolean isAudio = mime.startsWith("audio/");
            if (!isVideo && !isAudio) continue;

            String baseMime = stripMimeParams(mime);
            String codec = codecOf(mime);
            int height = f.optInt("height", 0);
            String ql = f.optString("qualityLabel", "");
            if (height <= 0 && !ql.isEmpty()) height = parseHeightFromLabel(ql);
            int fps = f.optInt("fps", 0);
            long bitrate = f.optLong("averageBitrate", f.optLong("bitrate", 0L));
            long size = parseLong(f.optString("contentLength", ""), 0L);
            boolean isDrc = f.optBoolean("isDrc", false);
            JSONObject audioTrack = f.optJSONObject("audioTrack");
            boolean isDefaultAudio = (audioTrack == null)
                    || audioTrack.optBoolean("audioIsDefault", true);

            list.add(new StreamInfo(
                    f.optString("itag", ""), url, mime, baseMime, codec,
                    height, fps, bitrate, size, isAudio, isDrc, isDefaultAudio, ql));
        }
        return list;
    }

    private static List<DownloadOption> buildOptions(JSONObject response) {
        List<StreamInfo> adaptive = parseAdaptiveStreams(response);
        List<StreamInfo> mp4Audio = new ArrayList<StreamInfo>();
        List<StreamInfo> webmAudio = new ArrayList<StreamInfo>();
        List<StreamInfo> videoStreams = new ArrayList<StreamInfo>();

        for (StreamInfo s : adaptive) {
            if (s.isAudio) {
                if ("audio/mp4".equals(s.baseMime)) mp4Audio.add(s);
                else if ("audio/webm".equals(s.baseMime)) webmAudio.add(s);
            } else {
                videoStreams.add(s);
            }
        }

        StreamInfo bestMp4Audio = pickBestAudio(mp4Audio);
        StreamInfo bestWebmAudio = pickBestAudio(webmAudio);

        // Sort videos: highest resolution first, prefer H.264 MP4 > VP9 WebM > AV1 MP4 for compatibility, then higher fps
        Collections.sort(videoStreams, new Comparator<StreamInfo>() {
            @Override
            public int compare(StreamInfo a, StreamInfo b) {
                if (b.height != a.height) return Integer.compare(b.height, a.height);
                int ca = codecPriority(a.codec);
                int cb = codecPriority(b.codec);
                if (cb != ca) return Integer.compare(cb, ca);
                return Integer.compare(b.fps, a.fps);
            }
        });

        List<DownloadOption> options = new ArrayList<DownloadOption>();

        // 1. Muxed Video + Audio options (one best stream per resolution: 2160p, 1440p, 1080p, 720p, 480p, 360p, 240p)
        Map<Integer, StreamInfo> bestByHeight = new LinkedHashMap<Integer, StreamInfo>();
        for (StreamInfo v : videoStreams) {
            if (v.height < 144) continue;
            // Ensure we have a compatible audio partner for Android MediaMuxer
            boolean isMp4Compat = "video/mp4".equals(v.baseMime) && bestMp4Audio != null;
            boolean isWebmCompat = "video/webm".equals(v.baseMime) && bestWebmAudio != null;
            if (!isMp4Compat && !isWebmCompat) continue;

            StreamInfo existing = bestByHeight.get(v.height);
            if (existing == null) {
                bestByHeight.put(v.height, v);
            } else {
                // Prefer MP4 H.264 over WebM VP9 / AV1 at the same resolution for universal gallery playback
                if (codecPriority(v.codec) > codecPriority(existing.codec)) {
                    bestByHeight.put(v.height, v);
                }
            }
        }

        int videoCount = 0;
        for (StreamInfo v : bestByHeight.values()) {
            if (videoCount >= 6) break;
            boolean isMp4 = "video/mp4".equals(v.baseMime) && bestMp4Audio != null;
            StreamInfo aud = isMp4 ? bestMp4Audio : bestWebmAudio;
            String ext = isMp4 ? ".mp4" : ".webm";
            String outMime = isMp4 ? "video/mp4" : "video/webm";
            String container = isMp4 ? "MP4" : "WebM";
            String qLabel = !v.qualityLabel.isEmpty() ? v.qualityLabel : (v.height + "p");
            long totalBytes = (v.sizeBytes > 0 && aud.sizeBytes > 0)
                    ? (v.sizeBytes + aud.sizeBytes)
                    : Math.max(v.sizeBytes, aud.sizeBytes);

            StringBuilder sub = new StringBuilder();
            sub.append(container);
            if (!v.codec.isEmpty()) sub.append(" · ").append(v.codec).append("+").append(aud.codec);
            if (totalBytes > 0) sub.append(" · ").append(formatSize(totalBytes));
            sub.append(" · ").append(PatchLabPrefs.tr("video y audio"));

            options.add(new DownloadOption(
                    0,
                    "Video " + qLabel,
                    sub.toString(),
                    v, aud, ext, outMime, v.height, totalBytes));
            videoCount++;
        }

        // 2. Audio-only options (best M4A AAC + best WebM Opus)
        if (bestMp4Audio != null) {
            options.add(makeAudioOption(bestMp4Audio, ".m4a", "audio/mp4", "M4A"));
        }
        if (bestWebmAudio != null) {
            options.add(makeAudioOption(bestWebmAudio, ".webm", "audio/webm", "WebM"));
        }

        // 3. Fallback: if somehow no muxable options were built, add top standalone video streams
        if (options.isEmpty()) {
            for (int i = 0; i < Math.min(4, videoStreams.size()); i++) {
                StreamInfo v = videoStreams.get(i);
                boolean isMp4 = "video/mp4".equals(v.baseMime);
                String qLabel = !v.qualityLabel.isEmpty() ? v.qualityLabel : (v.height + "p");
                StringBuilder sub = new StringBuilder(isMp4 ? "MP4" : "WebM");
                if (!v.codec.isEmpty()) sub.append(" · ").append(v.codec);
                if (v.sizeBytes > 0) sub.append(" · ").append(formatSize(v.sizeBytes));
                options.add(new DownloadOption(
                        2, "Solo video " + qLabel, sub.toString(),
                        v, null, isMp4 ? ".mp4" : ".webm", v.baseMime, v.height, v.sizeBytes));
            }
        }

        return options;
    }

    private static DownloadOption makeAudioOption(StreamInfo a, String ext, String outMime, String container) {
        long kbps = a.bitrate > 0 ? Math.round(a.bitrate / 1000.0) : 0L;
        String title = PatchLabPrefs.tr("Audio") + " (" + container + ")"
                + (kbps > 0 ? (" · " + kbps + " kbps") : "");
        StringBuilder sub = new StringBuilder();
        sub.append(container);
        if (!a.codec.isEmpty()) sub.append(" · ").append(a.codec);
        if (a.sizeBytes > 0) sub.append(" · ").append(formatSize(a.sizeBytes));
        return new DownloadOption(1, title, sub.toString(), a, null, ext, outMime, 0, a.sizeBytes);
    }

    private static StreamInfo pickBestAudio(List<StreamInfo> list) {
        if (list.isEmpty()) return null;
        StreamInfo best = null;
        for (StreamInfo s : list) {
            if (best == null) {
                best = s;
                continue;
            }
            // Prefer default language track, then non-DRC, then higher bitrate
            if (s.isDefaultAudio != best.isDefaultAudio) {
                if (s.isDefaultAudio) best = s;
                continue;
            }
            if (s.isDrc != best.isDrc) {
                if (!s.isDrc) best = s;
                continue;
            }
            if (s.bitrate > best.bitrate) {
                best = s;
            }
        }
        return best;
    }

    private static int codecPriority(String codec) {
        if ("H.264".equals(codec)) return 3;
        if ("VP9".equals(codec)) return 2;
        if ("AV1".equals(codec)) return 1;
        return 0;
    }

    private static String extractStreamUrl(JSONObject f) {
        String url = f.optString("url", "");
        if (!url.isEmpty()) return url;
        String cipher = f.optString("signatureCipher", f.optString("cipher", ""));
        if (cipher.isEmpty()) return "";
        // Note: if signatureCipher contains "s=" it requires JS signature deciphering; only use plain url if no s=
        if (cipher.contains("&s=") || cipher.startsWith("s=")) return "";
        int idx = cipher.indexOf("url=");
        if (idx < 0) return "";
        String rest = cipher.substring(idx + 4);
        int amp = rest.indexOf('&');
        String raw = amp >= 0 ? rest.substring(0, amp) : rest;
        try {
            return URLDecoder.decode(raw, "UTF-8");
        } catch (Throwable t) {
            return raw;
        }
    }

    private static String stripMimeParams(String mime) {
        if (mime == null) return "application/octet-stream";
        int semi = mime.indexOf(';');
        return (semi >= 0 ? mime.substring(0, semi) : mime).trim().toLowerCase(Locale.US);
    }

    private static String codecOf(String mime) {
        if (mime == null) return "";
        int idx = mime.indexOf("codecs=");
        if (idx < 0) return "";
        String rest = mime.substring(idx + 7).trim();
        if (rest.startsWith("\"")) {
            rest = rest.substring(1);
            int endQuote = rest.indexOf('"');
            if (endQuote >= 0) rest = rest.substring(0, endQuote);
        }
        int comma = rest.indexOf(',');
        if (comma >= 0) rest = rest.substring(0, comma);
        rest = rest.trim().toLowerCase(Locale.US);
        if (rest.startsWith("avc1") || rest.startsWith("avc3")) return "H.264";
        if (rest.startsWith("vp9") || rest.startsWith("vp09")) return "VP9";
        if (rest.startsWith("vp8")) return "VP8";
        if (rest.startsWith("av01")) return "AV1";
        if (rest.startsWith("mp4a")) return "AAC";
        if (rest.startsWith("opus")) return "Opus";
        if (rest.isEmpty()) return "";
        return rest.split("[.,]")[0].toUpperCase(Locale.US);
    }

    private static int parseHeightFromLabel(String qualityLabel) {
        if (qualityLabel == null) return 0;
        Matcher m = HEIGHT_PATTERN.matcher(qualityLabel);
        if (m.find()) {
            try { return Integer.parseInt(m.group(1)); } catch (Throwable ignored) {}
        }
        return 0;
    }

    private static long parseLong(String s, long def) {
        if (s == null || s.isEmpty()) return def;
        try { return Long.parseLong(s.trim()); } catch (Throwable t) { return def; }
    }

    private static String formatSize(long bytes) {
        if (bytes >= 1024L * 1024L * 1024L) {
            return String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
        }
        if (bytes >= 1024L * 1024L) {
            return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
        }
        return String.format(Locale.US, "%.0f KB", bytes / 1024.0);
    }

    // ---- Native PatchLab Quality Sheet UI ----

    private static Dialog showLoadingDialog(Activity activity) {
        try {
            boolean dark = isDarkTheme(activity);
            int bg = dark ? (PatchLabPrefs.isAmoledTheme() ? 0xFF0A0A0A : 0xFF1D1D1D) : 0xFFFFFFFF;
            int fg = dark ? 0xFFF1F1F1 : 0xFF1F1F1F;

            Dialog dlg = new Dialog(activity);
            dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

            LinearLayout box = new LinearLayout(activity);
            box.setOrientation(LinearLayout.HORIZONTAL);
            box.setGravity(Gravity.CENTER_VERTICAL);
            int pad = dp(activity, 20);
            box.setPadding(pad, pad, pad, pad);
            GradientDrawable gd = new GradientDrawable();
            gd.setColor(bg);
            gd.setCornerRadius(dp(activity, 16));
            box.setBackground(gd);

            ProgressBar pb = new ProgressBar(activity);
            LinearLayout.LayoutParams pblp = new LinearLayout.LayoutParams(dp(activity, 28), dp(activity, 28));
            pblp.rightMargin = dp(activity, 16);
            box.addView(pb, pblp);

            TextView tv = new TextView(activity);
            tv.setText(PatchLabPrefs.tr("Obteniendo calidades…"));
            tv.setTextColor(fg);
            tv.setTextSize(15f);
            box.addView(tv);

            dlg.setContentView(box);
            if (dlg.getWindow() != null) {
                dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            }
            dlg.setCancelable(true);
            dlg.show();
            return dlg;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void showQualitySheet(final Activity activity, final String videoId,
                                         final CachedPlayer player) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        final List<DownloadOption> options = buildOptions(player.json);
        if (options.isEmpty()) {
            toast(PatchLabPrefs.tr("Este video no tiene formatos descargables"));
            return;
        }
        JSONObject details = player.json.optJSONObject("videoDetails");
        final String title = details != null ? details.optString("title", "") : "";
        final String author = details != null ? details.optString("author", "") : "";

        final int defaultIdx = preferredIndex(options);
        final boolean dark = isDarkTheme(activity);
        final int surface = dark ? (PatchLabPrefs.isAmoledTheme() ? 0xFF000000 : 0xFF1D1D1D) : 0xFFFFFFFF;
        final int cardBg = dark ? (PatchLabPrefs.isAmoledTheme() ? 0xFF12151C : 0xFF252930) : 0xFFF1F5FB;
        final int textColor = dark ? 0xFFF1F1F1 : 0xFF1F1F1F;
        final int mutedColor = dark ? 0xFFB0B0B0 : 0xFF5F6368;
        final int accent = dark ? PatchLabPrefs.getAccentColor() : 0xFF1A73E8;
        final int lineColor = dark ? 0xFF303030 : 0xFFE0E0E0;

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable rootBg = new GradientDrawable();
        rootBg.setColor(surface);
        rootBg.setCornerRadius(dp(activity, 20));
        rootBg.setStroke(dp(activity, 1), lineColor);
        root.setBackground(rootBg);

        // Header
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(activity, 20), dp(activity, 18), dp(activity, 20), dp(activity, 12));

        TextView titleTv = new TextView(activity);
        titleTv.setText(PatchLabPrefs.tr("Descargar con PatchLab"));
        titleTv.setTextColor(accent);
        titleTv.setTextSize(18f);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        header.addView(titleTv);

        if (!TextUtils.isEmpty(title)) {
            TextView vidTitleTv = new TextView(activity);
            vidTitleTv.setText(title);
            vidTitleTv.setTextColor(textColor);
            vidTitleTv.setTextSize(14f);
            vidTitleTv.setMaxLines(2);
            vidTitleTv.setEllipsize(TextUtils.TruncateAt.END);
            vidTitleTv.setPadding(0, dp(activity, 6), 0, 0);
            header.addView(vidTitleTv);
        }
        if (!TextUtils.isEmpty(author)) {
            TextView authorTv = new TextView(activity);
            authorTv.setText(author + " · Download/PatchLab");
            authorTv.setTextColor(mutedColor);
            authorTv.setTextSize(12f);
            authorTv.setPadding(0, dp(activity, 2), 0, 0);
            header.addView(authorTv);
        }
        root.addView(header);

        View topLine = new View(activity);
        topLine.setBackgroundColor(lineColor);
        root.addView(topLine, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 1)));

        // Scrollable list of quality cards
        ScrollView scroll = new ScrollView(activity);
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 14), dp(activity, 10));

        int lastKind = -1;
        for (int i = 0; i < options.size(); i++) {
            final DownloadOption opt = options.get(i);
            if (opt.kind != lastKind) {
                lastKind = opt.kind;
                TextView sec = new TextView(activity);
                String secLabel = opt.kind == 0 ? PatchLabPrefs.tr("Video con audio")
                        : (opt.kind == 1 ? PatchLabPrefs.tr("Solo audio (música)")
                        : PatchLabPrefs.tr("Solo video"));
                sec.setText(secLabel);
                sec.setTextColor(accent);
                sec.setTextSize(12.5f);
                sec.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                sec.setPadding(dp(activity, 6), dp(activity, i == 0 ? 2 : 12), dp(activity, 6), dp(activity, 6));
                list.addView(sec);
            }

            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(activity, 14), dp(activity, 11), dp(activity, 14), dp(activity, 11));
            GradientDrawable rbg = new GradientDrawable();
            rbg.setColor(cardBg);
            rbg.setCornerRadius(dp(activity, 12));
            if (i == defaultIdx) {
                rbg.setStroke(dp(activity, 1), accent);
            }
            row.setBackground(rbg);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(activity, 8);
            row.setLayoutParams(rlp);

            TextView nameTv = new TextView(activity);
            nameTv.setText((i == defaultIdx ? "★ " : "") + opt.title);
            nameTv.setTextColor(textColor);
            nameTv.setTextSize(15f);
            nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            row.addView(nameTv);

            TextView subTv = new TextView(activity);
            subTv.setText(opt.subtitle);
            subTv.setTextColor(mutedColor);
            subTv.setTextSize(12.5f);
            subTv.setPadding(0, dp(activity, 2), 0, 0);
            row.addView(subTv);

            row.setClickable(true);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    startDownloadWithGate(activity, opt, title, videoId, player.client);
                }
            });
            list.addView(row);
        }

        scroll.addView(list);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(scroll, scLp);

        View botLine = new View(activity);
        botLine.setBackgroundColor(lineColor);
        root.addView(botLine, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 1)));

        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        footer.setPadding(dp(activity, 16), dp(activity, 8), dp(activity, 16), dp(activity, 10));

        TextView cancelBtn = new TextView(activity);
        cancelBtn.setText(PatchLabPrefs.tr("Cancelar").toUpperCase(Locale.ROOT));
        cancelBtn.setTextColor(accent);
        cancelBtn.setTextSize(14f);
        cancelBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        cancelBtn.setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 12), dp(activity, 8));
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { dialog.dismiss(); }
        });
        footer.addView(cancelBtn);
        root.addView(footer);

        dialog.setContentView(root);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenW = activity.getResources().getDisplayMetrics().widthPixels;
            int screenH = activity.getResources().getDisplayMetrics().heightPixels;
            int dlgW = Math.min(screenW - dp(activity, 28), dp(activity, 460));
            int dlgH = Math.min((int) (screenH * 0.78f), dp(activity, 620));
            dialog.getWindow().setLayout(dlgW, dlgH);
        }
        try {
            dialog.show();
        } catch (Throwable t) {
            Log.w(TAG, "sheet show failed: " + t.getMessage());
        }
    }

    private static int preferredIndex(List<DownloadOption> options) {
        int pref = PatchLabPrefs.getDownloadsDefaultQuality();
        if (pref <= 0) return 0;
        for (int i = 0; i < options.size(); i++) {
            DownloadOption o = options.get(i);
            if (o.kind == 0 && o.height > 0 && o.height <= pref) {
                return i;
            }
        }
        return 0;
    }

    private static void startDownloadWithGate(final Activity activity, final DownloadOption option,
                                              final String title, final String videoId,
                                              final ClientProfile client) {
        if (PatchLabPrefs.isDownloadsWifiOnly() && !isWifiConnected(activity)) {
            new AlertDialog.Builder(activity)
                    .setTitle(PatchLabPrefs.tr("¿Descargar con datos móviles?"))
                    .setMessage(PatchLabPrefs.tr("Las descargas están configuradas para solo Wi-Fi."))
                    .setPositiveButton(PatchLabPrefs.tr("Descargar"), new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int w) {
                            enqueueDownload(option, title, videoId, client);
                        }
                    })
                    .setNegativeButton(PatchLabPrefs.tr("Cancelar"), null)
                    .show();
            return;
        }
        enqueueDownload(option, title, videoId, client);
    }

    // ---- Download & Native MediaMuxer Execution ----

    private static void enqueueDownload(final DownloadOption option, final String title,
                                        final String videoId, final ClientProfile client) {
        final int notifId = NEXT_NOTIF_ID.incrementAndGet();
        ACTIVE_DOWNLOADS.incrementAndGet();
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    doDownload(notifId, option, title, videoId, client);
                } catch (Throwable t) {
                    Log.w(TAG, "download failed for " + videoId + ": " + t.getMessage(), t);
                    String msg = t.getMessage();
                    if (msg != null && msg.startsWith("HTTP ")) {
                        toast(PatchLabPrefs.tr("La descarga falló") + " (" + msg + ").");
                    } else {
                        toast(PatchLabPrefs.tr("La descarga falló. Revisa tu conexión."));
                    }
                    notifyFinished(notifId, option.title, false, null);
                } finally {
                    ACTIVE_DOWNLOADS.decrementAndGet();
                }
            }
        });
    }

    private static void doDownload(final int notifId, final DownloadOption option,
                                   final String title, final String videoId,
                                   final ClientProfile initialClient) throws Exception {
        Context ctx = PatchLabPrefs.getAppContext();
        if (ctx == null) return;

        String base = sanitizeFileName(title.isEmpty() ? ("video_" + videoId) : title);
        String qualityTag = option.kind == 1 ? PatchLabPrefs.tr("Audio")
                : (option.height > 0 ? (option.height + "p") : "");
        String fileName = base + (qualityTag.isEmpty() ? "" : (" [" + qualityTag + "]")) + option.outExtension;

        toast(PatchLabPrefs.tr("Descargando") + " " + option.title + "…");
        updateProgressNotification(notifId, 0L, option.totalSizeBytes, option.title);

        if (option.pairedAudio != null) {
            // Muxed Video + Audio flow: download both tracks to temp cache, mux with Android MediaMuxer,
            // then publish cleanly to Download/PatchLab via MediaStore.
            File tmpDir = new File(ctx.getCacheDir(), "patchlab_dl_tmp");
            if (!tmpDir.exists()) tmpDir.mkdirs();
            long stamp = System.currentTimeMillis();
            File tmpVideo = new File(tmpDir, "v_" + videoId + "_" + stamp + ".tmp");
            File tmpAudio = new File(tmpDir, "a_" + videoId + "_" + stamp + ".tmp");
            File tmpMuxed = new File(tmpDir, "m_" + videoId + "_" + stamp + option.outExtension);
            try {
                final long totalEst = Math.max(option.totalSizeBytes,
                        option.primary.sizeBytes + option.pairedAudio.sizeBytes);
                final long[] bytesDone = new long[]{0L};

                downloadStreamToFile(videoId, option.primary, initialClient, tmpVideo, new ProgressCb() {
                    @Override
                    public void onBytes(long delta) {
                        bytesDone[0] += delta;
                        updateProgressNotification(notifId, bytesDone[0], totalEst, option.title);
                    }
                });
                downloadStreamToFile(videoId, option.pairedAudio, initialClient, tmpAudio, new ProgressCb() {
                    @Override
                    public void onBytes(long delta) {
                        bytesDone[0] += delta;
                        updateProgressNotification(notifId, bytesDone[0], totalEst, option.title);
                    }
                });

                updateStatusNotification(notifId, PatchLabPrefs.tr("Combinando video y audio…"), option.title);
                int muxFormat = ".webm".equals(option.outExtension)
                        ? MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
                        : MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4;
                muxVideoAndAudio(tmpVideo, tmpAudio, tmpMuxed, muxFormat);

                publishFileToDownloads(ctx, tmpMuxed, fileName, option.outMime);
                notifyFinished(notifId, fileName, true, null);
                toast(PatchLabPrefs.tr("Descarga completa") + ": " + fileName);
            } finally {
                deleteQuietly(tmpVideo);
                deleteQuietly(tmpAudio);
                deleteQuietly(tmpMuxed);
            }
        } else {
            // Direct single-stream download (Audio-only M4A/WebM or fallback Video-only)
            File tmpDir = new File(ctx.getCacheDir(), "patchlab_dl_tmp");
            if (!tmpDir.exists()) tmpDir.mkdirs();
            File tmpSingle = new File(tmpDir, "s_" + videoId + "_" + System.currentTimeMillis() + ".tmp");
            try {
                final long[] bytesDone = new long[]{0L};
                downloadStreamToFile(videoId, option.primary, initialClient, tmpSingle, new ProgressCb() {
                    @Override
                    public void onBytes(long delta) {
                        bytesDone[0] += delta;
                        updateProgressNotification(notifId, bytesDone[0], option.primary.sizeBytes, option.title);
                    }
                });
                publishFileToDownloads(ctx, tmpSingle, fileName, option.outMime);
                notifyFinished(notifId, fileName, true, null);
                toast(PatchLabPrefs.tr("Descarga completa") + ": " + fileName);
            } finally {
                deleteQuietly(tmpSingle);
            }
        }
    }

    private interface ProgressCb {
        void onBytes(long delta);
    }

    /**
     * Downloads a googlevideo stream in bounded Range chunks (4 MB), accepting BOTH HTTP 200
     * and HTTP 206 Partial Content. On HTTP 403/410, refreshes the player response once and
     * resumes cleanly from the exact byte offset already downloaded.
     */
    private static void downloadStreamToFile(String videoId, StreamInfo stream,
                                             ClientProfile client, File destFile,
                                             ProgressCb cb) throws Exception {
        ClientProfile curClient = client;
        String currentUrl = stream.url;
        String currentUa = curClient.userAgent;
        String currentItag = stream.itag;
        long expectedTotal = stream.sizeBytes;
        long offset = 0L;
        boolean refreshedSameClient = false;
        Set<String> failedClientIds = new HashSet<String>();

        FileOutputStream fos = new FileOutputStream(destFile);
        byte[] buf = new byte[64 * 1024];
        try {
            while (true) {
                long end = (expectedTotal > 0)
                        ? Math.min(expectedTotal - 1L, offset + RANGE_CHUNK_BYTES - 1L)
                        : (offset + RANGE_CHUNK_BYTES - 1L);

                HttpURLConnection conn = openRangeStream(currentUrl, currentUa, offset, end);
                int code = conn.getResponseCode();

                if (code == 403 || code == 410) {
                    disconnectQuietly(conn);
                    RESPONSE_CACHE.remove(videoId);
                    CachedPlayer fresh = null;
                    if (offset > 0 && !refreshedSameClient) {
                        refreshedSameClient = true;
                        Log.w(TAG, "stream HTTP " + code + " for itag=" + currentItag
                                + " at offset=" + offset + " on " + curClient.id + ", refreshing same client");
                        fresh = fetchPlayerResponseForClient(videoId, curClient, "en", "US");
                    } else {
                        failedClientIds.add(curClient.id);
                        Log.w(TAG, "stream HTTP " + code + " for itag=" + currentItag
                                + " on " + curClient.id + ", falling back to next client (excluded=" + failedClientIds + ")");
                        fresh = fetchPlayerResponseExcluding(videoId, true, failedClientIds);
                    }
                    StreamInfo freshStream = fresh != null ? findMatchingStream(fresh.json, stream) : null;
                    if (fresh == null || freshStream == null) {
                        throw new IOException("HTTP " + code);
                    }
                    boolean switchedStream = !fresh.client.id.equals(curClient.id)
                            || !freshStream.itag.equals(currentItag);
                    curClient = fresh.client;
                    currentUrl = freshStream.url;
                    currentUa = curClient.userAgent;
                    currentItag = freshStream.itag;
                    expectedTotal = freshStream.sizeBytes;
                    if (switchedStream && offset > 0) {
                        // Stream/client changed mid-download: restart cleanly from byte 0
                        fos.flush();
                        fos.getChannel().truncate(0L);
                        fos.getChannel().position(0L);
                        offset = 0L;
                    }
                    Log.i(TAG, "Retrying stream via " + curClient.id + " itag=" + currentItag);
                    continue;
                }

                if (code == 416 && offset > 0) {
                    // Requested range past EOF -> stream already complete
                    disconnectQuietly(conn);
                    break;
                }

                if (code != 200 && code != 206) {
                    disconnectQuietly(conn);
                    throw new IOException("HTTP " + code);
                }

                // Discover exact total length from Content-Range ("bytes 0-65535/123456") or Content-Length
                long crTotal = parseContentRangeTotal(conn.getHeaderField("Content-Range"));
                if (crTotal > 0) {
                    expectedTotal = crTotal;
                } else if (code == 200 && conn.getContentLengthLong() > 0) {
                    expectedTotal = conn.getContentLengthLong();
                }

                long chunkRead = 0L;
                InputStream is = conn.getInputStream();
                try {
                    int n;
                    while ((n = is.read(buf)) > 0) {
                        fos.write(buf, 0, n);
                        offset += n;
                        chunkRead += n;
                        if (cb != null) cb.onBytes(n);
                    }
                } finally {
                    try { is.close(); } catch (Throwable ignored) {}
                    disconnectQuietly(conn);
                }

                if (code == 200) {
                    // Server ignored Range and returned the full body in one shot
                    break;
                }
                if (expectedTotal > 0 && offset >= expectedTotal) {
                    break;
                }
                if (chunkRead <= 0) {
                    break;
                }
            }
            fos.flush();
        } finally {
            try { fos.close(); } catch (Throwable ignored) {}
        }

        if (destFile.length() <= 0L) {
            throw new IOException("Empty downloaded stream for itag=" + stream.itag);
        }
    }

    private static HttpURLConnection openRangeStream(String url, String userAgent,
                                                     long start, long end) throws Exception {
        HttpURLConnection c = PatchLabHttp.openConnection(new URL(url));
        c.setRequestMethod("GET");
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        c.setRequestProperty("User-Agent", userAgent);
        c.setRequestProperty("Range", "bytes=" + start + "-" + end);
        return c;
    }

    private static long parseContentRangeTotal(String cr) {
        if (cr == null) return -1L;
        int slash = cr.lastIndexOf('/');
        if (slash < 0 || slash + 1 >= cr.length()) return -1L;
        String tail = cr.substring(slash + 1).trim();
        if ("*".equals(tail)) return -1L;
        return parseLong(tail, -1L);
    }

    private static StreamInfo findMatchingStream(JSONObject response, StreamInfo target) {
        if (target == null) return null;
        List<StreamInfo> all = parseAdaptiveStreams(response);
        // 1. Exact itag match
        if (target.itag != null && !target.itag.isEmpty()) {
            for (StreamInfo s : all) {
                if (target.itag.equals(s.itag)) return s;
            }
        }
        // 2. Fallback: best stream with same isAudio + compatible container MIME + closest height
        List<StreamInfo> sameContainer = new ArrayList<StreamInfo>();
        for (StreamInfo s : all) {
            if (s.isAudio == target.isAudio && target.baseMime.equals(s.baseMime)) {
                sameContainer.add(s);
            }
        }
        if (sameContainer.isEmpty()) return null;
        if (target.isAudio) return pickBestAudio(sameContainer);
        StreamInfo best = null;
        int bestDiff = Integer.MAX_VALUE;
        for (StreamInfo s : sameContainer) {
            int diff = Math.abs(s.height - target.height);
            if (best == null || diff < bestDiff || (diff == bestDiff && codecPriority(s.codec) > codecPriority(best.codec))) {
                best = s;
                bestDiff = diff;
            }
        }
        return best;
    }

    /**
     * Remuxes separate video and audio files into one container using Android's native
     * MediaExtractor + MediaMuxer (no re-encoding, lossless, ~100 MB/s).
     */
    private static void muxVideoAndAudio(File videoFile, File audioFile,
                                         File outFile, int muxFormat) throws Exception {
        MediaExtractor vExt = new MediaExtractor();
        MediaExtractor aExt = new MediaExtractor();
        MediaMuxer muxer = null;
        boolean started = false;
        try {
            vExt.setDataSource(videoFile.getAbsolutePath());
            aExt.setDataSource(audioFile.getAbsolutePath());

            int vSrcTrack = findTrackByPrefix(vExt, "video/");
            int aSrcTrack = findTrackByPrefix(aExt, "audio/");
            if (vSrcTrack < 0) throw new IOException("No video track found in stream");
            if (aSrcTrack < 0) throw new IOException("No audio track found in stream");

            vExt.selectTrack(vSrcTrack);
            aExt.selectTrack(aSrcTrack);

            MediaFormat vFmt = vExt.getTrackFormat(vSrcTrack);
            MediaFormat aFmt = aExt.getTrackFormat(aSrcTrack);

            muxer = new MediaMuxer(outFile.getAbsolutePath(), muxFormat);
            int vDstTrack = muxer.addTrack(vFmt);
            int aDstTrack = muxer.addTrack(aFmt);
            muxer.start();
            started = true;

            ByteBuffer buffer = ByteBuffer.allocate(MUX_BUFFER_BYTES);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

            copySamples(vExt, muxer, vDstTrack, buffer, info);
            copySamples(aExt, muxer, aDstTrack, buffer, info);
        } finally {
            try { vExt.release(); } catch (Throwable ignored) {}
            try { aExt.release(); } catch (Throwable ignored) {}
            if (muxer != null) {
                if (started) {
                    try { muxer.stop(); } catch (Throwable ignored) {}
                }
                try { muxer.release(); } catch (Throwable ignored) {}
            }
        }
    }

    private static int findTrackByPrefix(MediaExtractor ext, String prefix) {
        int count = ext.getTrackCount();
        for (int i = 0; i < count; i++) {
            MediaFormat fmt = ext.getTrackFormat(i);
            String mime = fmt.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith(prefix)) return i;
        }
        return -1;
    }

    private static void copySamples(MediaExtractor ext, MediaMuxer muxer, int dstTrack,
                                    ByteBuffer buffer, MediaCodec.BufferInfo info) {
        long lastPts = -1L;
        while (true) {
            buffer.clear();
            int size = ext.readSampleData(buffer, 0);
            if (size < 0) break;
            long pts = ext.getSampleTime();
            if (pts < 0) pts = lastPts >= 0 ? (lastPts + 1L) : 0L;
            if (pts < lastPts) pts = lastPts;
            lastPts = pts;

            info.offset = 0;
            info.size = size;
            info.presentationTimeUs = pts;
            info.flags = mapSampleFlags(ext.getSampleFlags());
            muxer.writeSampleData(dstTrack, buffer, info);
            ext.advance();
        }
    }

    private static int mapSampleFlags(int extractorFlags) {
        int flags = 0;
        if ((extractorFlags & MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
            flags |= MediaCodec.BUFFER_FLAG_KEY_FRAME;
        }
        if ((extractorFlags & MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
            flags |= MediaCodec.BUFFER_FLAG_PARTIAL_FRAME;
        }
        return flags;
    }

    /**
     * Publishes a finished file into Download/PatchLab via MediaStore (API 29+ with IS_PENDING)
     * or falls back cleanly to external app Movies/PatchLab storage.
     */
    private static void publishFileToDownloads(Context ctx, File srcFile,
                                               String fileName, String cleanMime) throws Exception {
        ContentResolver resolver = ctx.getContentResolver();
        Uri target = null;
        OutputStream os = null;
        boolean published = false;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                values.put(MediaStore.Downloads.MIME_TYPE, cleanMime);
                values.put(MediaStore.Downloads.RELATIVE_PATH, FOLDER_RELATIVE_PATH);
                values.put(MediaStore.Downloads.IS_PENDING, 1);
                target = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (target != null) {
                    os = resolver.openOutputStream(target);
                }
            }
            if (os == null) {
                target = null;
                File dir = new File(ctx.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "PatchLab");
                if (!dir.exists()) dir.mkdirs();
                File file = uniqueFile(dir, fileName);
                os = new FileOutputStream(file);
            }

            InputStream is = new FileInputStream(srcFile);
            byte[] buf = new byte[64 * 1024];
            int n;
            try {
                while ((n = is.read(buf)) > 0) {
                    os.write(buf, 0, n);
                }
            } finally {
                try { is.close(); } catch (Throwable ignored) {}
            }
            os.flush();
            os.close();
            os = null;

            if (target != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues done = new ContentValues();
                done.put(MediaStore.Downloads.IS_PENDING, 0);
                resolver.update(target, done, null, null);
            }
            published = true;
            Log.i(TAG, "Published download: " + fileName + " (" + srcFile.length() + " bytes)");
        } finally {
            try { if (os != null) os.close(); } catch (Throwable ignored) {}
            if (!published && target != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try { resolver.delete(target, null, null); } catch (Throwable ignored) {}
            }
        }
    }

    private static File uniqueFile(File dir, String name) {
        File f = new File(dir, name);
        int i = 1;
        String base = name;
        String ext = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            base = name.substring(0, dot);
            ext = name.substring(dot);
        }
        while (f.exists()) {
            f = new File(dir, base + " (" + i + ")" + ext);
            i++;
        }
        return f;
    }

    private static String sanitizeFileName(String title) {
        String s = title.replaceAll("[^A-Za-z0-9 .\\-_\\[\\]()áéíóúñÁÉÍÓÚÜü]", "_")
                .replaceAll("\\s+", " ").trim();
        if (s.length() > 80) s = s.substring(0, 80).trim();
        return s.isEmpty() ? "video" : s;
    }

    // ---- Connectivity, Notifications & Helpers ----

    private static boolean isWifiConnected(Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager)
                    ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            Network net = cm.getActiveNetwork();
            if (net == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(net);
            return caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
        } catch (Throwable t) {
            return true;
        }
    }

    private static volatile long lastNotifUpdateMs = 0L;

    private static NotificationManager notificationManager() {
        try {
            Context ctx = PatchLabPrefs.getAppContext();
            if (ctx == null) return null;
            NotificationManager nm = (NotificationManager)
                    ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID,
                        PatchLabPrefs.tr("Descargas de PatchLab"),
                        NotificationManager.IMPORTANCE_LOW);
                nm.createNotificationChannel(channel);
            }
            return nm;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void updateProgressNotification(int notifId, long written, long total, String label) {
        long now = SystemClock.uptimeMillis();
        if (written > 0 && now - lastNotifUpdateMs < 400L) return;
        lastNotifUpdateMs = now;
        NotificationManager nm = notificationManager();
        Context ctx = PatchLabPrefs.getAppContext();
        if (nm == null || ctx == null) return;
        int pct = total > 0 ? (int) Math.min(100L, written * 100L / total) : 0;
        String text = label + " · " + formatSize(written)
                + (total > 0 ? (" / " + formatSize(total)) : "");
        Notification.Builder b = new Notification.Builder(ctx, CHANNEL_ID)
                .setContentTitle(total > 0
                        ? (PatchLabPrefs.tr("Descargando") + " " + pct + "%")
                        : PatchLabPrefs.tr("Descargando…"))
                .setContentText(text)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setProgress(100, pct, total <= 0)
                .setOngoing(true);
        try { nm.notify(notifId, b.build()); } catch (Throwable ignored) {}
    }

    private static void updateStatusNotification(int notifId, String title, String text) {
        NotificationManager nm = notificationManager();
        Context ctx = PatchLabPrefs.getAppContext();
        if (nm == null || ctx == null) return;
        Notification n = new Notification.Builder(ctx, CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(text)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setProgress(0, 0, true)
                .setOngoing(true)
                .build();
        try { nm.notify(notifId, n); } catch (Throwable ignored) {}
    }

    private static void notifyFinished(int notifId, String name, boolean ok, String detail) {
        NotificationManager nm = notificationManager();
        Context ctx = PatchLabPrefs.getAppContext();
        if (nm == null || ctx == null) return;
        Notification n = new Notification.Builder(ctx, CHANNEL_ID)
                .setContentTitle(ok ? PatchLabPrefs.tr("Descarga completa")
                        : PatchLabPrefs.tr("La descarga falló"))
                .setContentText(detail != null ? detail : name)
                .setSmallIcon(ok ? android.R.drawable.stat_sys_download_done
                        : android.R.drawable.stat_notify_error)
                .setAutoCancel(true)
                .setOngoing(false)
                .build();
        try { nm.notify(notifId, n); } catch (Throwable ignored) {}
    }

    private static void toast(final String msg) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                Context ctx = PatchLabPrefs.getAppContext();
                if (ctx != null) Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private static boolean isDarkTheme(Context ctx) {
        String mode = PatchLabPrefs.getThemeMode();
        if ("light".equals(mode)) return false;
        if ("dark".equals(mode) || "amoled".equals(mode) || PatchLabPrefs.isAmoledTheme()) return true;
        int ui = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return ui == Configuration.UI_MODE_NIGHT_YES;
    }

    private static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }

    private static void dismissQuietly(Dialog d) {
        if (d != null) {
            try { d.dismiss(); } catch (Throwable ignored) {}
        }
    }

    private static void disconnectQuietly(HttpURLConnection c) {
        if (c != null) {
            try { c.disconnect(); } catch (Throwable ignored) {}
        }
    }

    private static void deleteQuietly(File f) {
        if (f != null && f.exists()) {
            try { f.delete(); } catch (Throwable ignored) {}
        }
    }
}
