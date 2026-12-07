package app.patchlab.music.aidj;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Private user preferences for PatchLab AI DJ Signature Experience.
 * AI DJ starts DISABLED by default so YouTube Music behaves identically to Phase 1 until enabled.
 */
public final class DjSettings {
    private static final String PREFS_NAME = "patchlab_aidj_prefs";

    public enum Frequency {
        MINIMAL("Mínima", 6, 900_000L),
        LOW("Baja", 4, 480_000L),
        NORMAL("Normal", 2, 180_000L),
        HIGH("Alta", 1, 90_000L),
        EVERY_SONG("Cada canción", 1, 30_000L),
        SMART("Inteligente", 2, 150_000L);

        public final String labelEs;
        public final int everyNTracks;
        public final long minIntervalMs;

        Frequency(String labelEs, int everyNTracks, long minIntervalMs) {
            this.labelEs = labelEs;
            this.everyNTracks = everyNTracks;
            this.minIntervalMs = minIntervalMs;
        }

        public static Frequency fromName(String name) {
            if (name != null) {
                for (Frequency f : values()) {
                    if (f.name().equalsIgnoreCase(name)) return f;
                }
            }
            return NORMAL;
        }
    }

    public enum CommentLength {
        SHORT("Breve (5–8 s)", 18),
        NORMAL("Normal (8–14 s)", 32),
        RICH("Detallada (14–20 s)", 48);

        public final String labelEs;
        public final int maxWords;

        CommentLength(String labelEs, int maxWords) {
            this.labelEs = labelEs;
            this.maxWords = maxWords;
        }

        public static CommentLength fromName(String name) {
            if (name != null) {
                for (CommentLength l : values()) {
                    if (l.name().equalsIgnoreCase(name)) return l;
                }
            }
            return NORMAL;
        }
    }

    public enum Language {
        AUTO("Automático"),
        ES("Español"),
        EN("Inglés");

        public final String labelEs;
        Language(String labelEs) { this.labelEs = labelEs; }

        public static Language fromName(String name) {
            if (name != null) {
                for (Language l : values()) {
                    if (l.name().equalsIgnoreCase(name)) return l;
                }
            }
            return AUTO;
        }
    }

    public enum ScriptMode {
        LOCAL("Local dinámico ($0 texto)"),
        HYBRID("Híbrido inteligente (Recomendado)"),
        GEMINI_TEXT("Gemini Flash texto");

        public final String labelEs;
        ScriptMode(String labelEs) { this.labelEs = labelEs; }

        public static ScriptMode fromName(String name) {
            if (name != null) {
                for (ScriptMode m : values()) {
                    if (m.name().equalsIgnoreCase(name)) return m;
                }
            }
            return HYBRID;
        }
    }

    public static final String DEFAULT_TTS_MODEL = "gemini-3.8-flash-tts";
    public static final String DEFAULT_TEXT_MODEL = "gemini-3.5-flash-lite";
    public static final String DEFAULT_VOICE = "Charon";
    public static final String DEFAULT_STYLE_PROFILE = "Signature_DJ_V4.1";

    private static volatile SharedPreferences prefs;

    private DjSettings() {}

    public static synchronized void init(Context ctx) {
        if (ctx == null) return;
        Context app = ctx.getApplicationContext();
        if (app == null) app = ctx;
        if (prefs == null) {
            prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        }
    }

    private static boolean getBool(String key, boolean def) {
        return prefs != null ? prefs.getBoolean(key, def) : def;
    }

    private static int getInt(String key, int def) {
        return prefs != null ? prefs.getInt(key, def) : def;
    }

    private static String getStr(String key, String def) {
        return prefs != null ? prefs.getString(key, def) : def;
    }

    public static boolean isEnabled() { return getBool("enabled", false); }
    public static void setEnabled(boolean v) { if (prefs != null) prefs.edit().putBoolean("enabled", v).apply(); }

    public static boolean isShowPlayerButton() { return getBool("show_player_button", true); }
    public static void setShowPlayerButton(boolean v) { if (prefs != null) prefs.edit().putBoolean("show_player_button", v).apply(); }

    public static boolean isAllowLocalTime() { return getBool("allow_local_time", true); }
    public static void setAllowLocalTime(boolean v) { if (prefs != null) prefs.edit().putBoolean("allow_local_time", v).apply(); }

    public static Frequency getFrequency() { return Frequency.fromName(getStr("frequency", Frequency.NORMAL.name())); }
    public static void setFrequency(Frequency f) { if (prefs != null && f != null) prefs.edit().putString("frequency", f.name()).apply(); }

    public static CommentLength getCommentLength() { return CommentLength.fromName(getStr("comment_length", CommentLength.NORMAL.name())); }
    public static void setCommentLength(CommentLength l) { if (prefs != null && l != null) prefs.edit().putString("comment_length", l.name()).apply(); }

    public static Language getLanguage() { return Language.fromName(getStr("language", Language.AUTO.name())); }
    public static void setLanguage(Language l) { if (prefs != null && l != null) prefs.edit().putString("language", l.name()).apply(); }

    public static ScriptMode getScriptMode() { return ScriptMode.fromName(getStr("script_mode", ScriptMode.HYBRID.name())); }
    public static void setScriptMode(ScriptMode m) { if (prefs != null && m != null) prefs.edit().putString("script_mode", m.name()).apply(); }

    public static String getTtsModel() { return getStr("tts_model", DEFAULT_TTS_MODEL); }
    public static String getTextModel() { return getStr("text_model", DEFAULT_TEXT_MODEL); }
    public static String getVoiceName() { return getStr("voice_name", DEFAULT_VOICE); }
    public static String getStyleProfile() { return getStr("style_profile", DEFAULT_STYLE_PROFILE); }

    public static String getStyleInstructionsV41() {
        return getStr("style_instructions_v4_1", "");
    }

    public static void setStyleInstructionsV41(String text) {
        if (prefs != null) {
            prefs.edit().putString("style_instructions_v4_1", text == null ? "" : text.trim()).apply();
        }
    }

    public static int getMusicDuckPercent() { return clamp(getInt("music_duck_pct", 25), 10, 70); }
    public static float getMusicDuckLevel() { return getMusicDuckPercent() / 100.0f; }
    public static void setMusicDuckPercent(int pct) { if (prefs != null) prefs.edit().putInt("music_duck_pct", clamp(pct, 10, 70)).apply(); }

    public static int getDuckFadeInMs() { return clamp(getInt("duck_fade_in_ms", 700), 150, 2500); }
    public static void setDuckFadeInMs(int ms) { if (prefs != null) prefs.edit().putInt("duck_fade_in_ms", clamp(ms, 150, 2500)).apply(); }

    public static int getDuckFadeOutMs() { return clamp(getInt("duck_fade_out_ms", 900), 150, 3000); }
    public static void setDuckFadeOutMs(int ms) { if (prefs != null) prefs.edit().putInt("duck_fade_out_ms", clamp(ms, 150, 3000)).apply(); }

    public static int getDjVoicePercent() { return clamp(getInt("dj_voice_pct", 100), 20, 100); }
    public static float getDjVoiceVolume() { return getDjVoicePercent() / 100.0f; }
    public static void setDjVoicePercent(int pct) { if (prefs != null) prefs.edit().putInt("dj_voice_pct", clamp(pct, 20, 100)).apply(); }

    public static int getCacheMaxMb() { return clamp(getInt("cache_max_mb", 25), 5, 150); }
    public static void setCacheMaxMb(int mb) { if (prefs != null) prefs.edit().putInt("cache_max_mb", clamp(mb, 5, 150)).apply(); }

    public static int getDailyRequestLimit() { return clamp(getInt("daily_req_limit", 60), 5, 500); }
    public static void setDailyRequestLimit(int limit) { if (prefs != null) prefs.edit().putInt("daily_req_limit", clamp(limit, 5, 500)).apply(); }

    public static synchronized int getDailyRequestsUsed() {
        if (prefs == null) return 0;
        String today = todayStamp();
        String savedDay = prefs.getString("daily_req_day", "");
        if (!today.equals(savedDay)) {
            prefs.edit().putString("daily_req_day", today).putInt("daily_req_count", 0).apply();
            return 0;
        }
        return prefs.getInt("daily_req_count", 0);
    }

    public static synchronized boolean consumeDailyRequestBudget() {
        int used = getDailyRequestsUsed();
        if (used >= getDailyRequestLimit()) return false;
        if (prefs != null) {
            prefs.edit().putString("daily_req_day", todayStamp()).putInt("daily_req_count", used + 1).apply();
        }
        return true;
    }

    private static String todayStamp() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
