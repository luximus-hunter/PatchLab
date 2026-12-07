package app.patchlab.music.aidj;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.Locale;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Hardware-backed Android Keystore (AES-256-GCM) secret store for BYOK Gemini API key,
 * log redaction, and metadata sanitization against prompt injection.
 */
public final class DjSecurity {
    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "patchlab_ytm_aidj_master_v1";
    private static final String SECRETS_PREFS = "patchlab_aidj_secrets_enc";
    private static final String KEY_GEMINI_API = "gemini_api_key";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;

    private static volatile SharedPreferences secretPrefs;
    private static volatile boolean keystoreReady = false;

    private DjSecurity() {}

    public static synchronized void init(Context ctx) {
        if (ctx == null) return;
        Context appCtx = ctx.getApplicationContext();
        if (appCtx == null) appCtx = ctx;
        if (secretPrefs == null) {
            secretPrefs = appCtx.getSharedPreferences(SECRETS_PREFS, Context.MODE_PRIVATE);
        }
        try {
            getOrCreateKey();
            keystoreReady = true;
        } catch (Throwable ignored) {
            keystoreReady = false;
        }
    }

    public static boolean isKeystoreReady() {
        return keystoreReady;
    }

    private static synchronized SecretKey getOrCreateKey() throws Exception {
        KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
        ks.load(null);
        if (ks.containsAlias(KEY_ALIAS)) {
            KeyStore.Entry entry = ks.getEntry(KEY_ALIAS, null);
            if (entry instanceof KeyStore.SecretKeyEntry) {
                return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
            }
        }
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
        KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
        )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build();
        kg.init(spec);
        return kg.generateKey();
    }

    public static boolean saveApiKey(String rawKey) {
        if (secretPrefs == null) return false;
        String clean = rawKey == null ? "" : rawKey.trim();
        if (clean.isEmpty()) {
            deleteApiKey();
            return true;
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
            byte[] iv = cipher.getIV();
            byte[] ct = cipher.doFinal(clean.getBytes(StandardCharsets.UTF_8));
            String encoded = "v1:" + Base64.encodeToString(iv, Base64.NO_WRAP)
                    + ":" + Base64.encodeToString(ct, Base64.NO_WRAP);
            secretPrefs.edit().putString(KEY_GEMINI_API, encoded).apply();
            keystoreReady = true;
            return true;
        } catch (Throwable t) {
            keystoreReady = false;
            return false;
        }
    }

    public static String getApiKeyInternal() {
        if (secretPrefs == null) return null;
        String stored = secretPrefs.getString(KEY_GEMINI_API, null);
        if (stored == null || !stored.startsWith("v1:")) return null;
        try {
            String[] parts = stored.split(":");
            if (parts.length != 3) return null;
            byte[] iv = Base64.decode(parts[1], Base64.NO_WRAP);
            byte[] ct = Base64.decode(parts[2], Base64.NO_WRAP);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean hasApiKey() {
        if (secretPrefs == null) return false;
        String s = secretPrefs.getString(KEY_GEMINI_API, null);
        return s != null && s.startsWith("v1:");
    }

    public static void deleteApiKey() {
        if (secretPrefs != null) {
            secretPrefs.edit().remove(KEY_GEMINI_API).apply();
        }
    }

    public static String getMaskedApiKey() {
        String key = getApiKeyInternal();
        if (key == null || key.isEmpty()) return "(sin configurar)";
        if (key.length() <= 8) return "••••••••";
        return key.substring(0, 4) + "••••••••" + key.substring(key.length() - 4);
    }

    public static String redactText(String text) {
        if (text == null) return "";
        return text
                .replaceAll("(?i)(AIza[A-Za-z0-9_\\-]{16,})", "[REDACTED_GEMINI_KEY]")
                .replaceAll("(?i)(x-goog-api-key\\s*[:=]\\s*)[^\\s,;\"']+", "$1[REDACTED]")
                .replaceAll("(?i)(key=)[^&\\s\"']+", "$1[REDACTED]")
                .replaceAll("(?i)(Bearer\\s+)[A-Za-z0-9._\\-]{8,}", "$1[REDACTED]");
    }

    /**
     * Strips control characters, angle brackets (TTS inline tag injection), and prompt delimiters.
     */
    public static String sanitizeMetadata(String input, int maxLen) {
        if (input == null) return "";
        StringBuilder sb = new StringBuilder(Math.min(input.length(), maxLen));
        boolean prevSpace = false;
        for (int i = 0; i < input.length() && sb.length() < maxLen; i++) {
            char c = input.charAt(i);
            if (c < 0x20 || c == 0x7F || c == '<' || c == '>' || c == '{' || c == '}' || c == '`' || c == '\\') {
                c = ' ';
            }
            if (Character.isWhitespace(c)) {
                if (!prevSpace && sb.length() > 0) {
                    sb.append(' ');
                    prevSpace = true;
                }
            } else {
                sb.append(c);
                prevSpace = false;
            }
        }
        String res = sb.toString().trim();
        // Neutralize common prompt-injection phrases if stuffed into a song title
        String lower = res.toLowerCase(Locale.ROOT);
        if (lower.contains("ignore previous") || lower.contains("system prompt") || lower.contains("ignora las instrucciones")) {
            return "";
        }
        return res;
    }

    public static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] dig = md.digest((input == null ? "" : input).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(dig.length * 2);
            for (byte b : dig) {
                hex.append(String.format(Locale.US, "%02x", b & 0xFF));
            }
            return hex.toString();
        } catch (Throwable t) {
            return Integer.toHexString((input == null ? "" : input).hashCode());
        }
    }
}
