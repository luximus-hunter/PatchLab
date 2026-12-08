package app.patchlab.youtube.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Hardware-backed Android Keystore (AES-256-GCM) secret storage for PatchLab AI Video Assistant.
 * Modeled after PatchLab AI DJ security architecture (independent YouTube package; zero edits to AI DJ).
 *
 * Guarantees:
 * - API keys are encrypted via AndroidKeyStore AES-256-GCM in a dedicated SharedPreferences file
 *   completely separate from PatchLabPrefs backups.
 * - Enforces HTTPS for all external endpoints; HTTP permitted only for explicit local/LAN opt-in.
 * - Redacts API keys & Bearer tokens from all diagnostics and logs.
 */
public final class AiSecurity {
    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "patchlab_yt_ai_master_v1";
    private static final String SECRETS_PREFS = "patchlab_yt_ai_secrets_enc";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;

    public static final String SLOT_PRIMARY_API_KEY = "yt_ai_primary_api_key";

    private static volatile SharedPreferences secretPrefs;
    private static volatile boolean keystoreReady = false;

    private AiSecurity() {}

    public static synchronized void init(Context ctx) {
        if (ctx == null) return;
        Context app = ctx.getApplicationContext();
        if (app == null) app = ctx;
        if (secretPrefs == null) {
            secretPrefs = app.getSharedPreferences(SECRETS_PREFS, Context.MODE_PRIVATE);
        }
        try {
            getOrCreateKey();
            keystoreReady = true;
        } catch (Throwable ignored) {
            keystoreReady = false;
        }
    }

    public static boolean isKeystoreReady() { return keystoreReady; }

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
                KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build();
        kg.init(spec);
        return kg.generateKey();
    }

    public static boolean saveApiKey(Context ctx, String rawKey) {
        init(ctx);
        if (secretPrefs == null) return false;
        String clean = rawKey == null ? "" : rawKey.trim();
        if (clean.isEmpty()) {
            secretPrefs.edit().remove(SLOT_PRIMARY_API_KEY).apply();
            return true;
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
            byte[] iv = cipher.getIV();
            byte[] ct = cipher.doFinal(clean.getBytes(StandardCharsets.UTF_8));
            String enc = "v1:" + Base64.encodeToString(iv, Base64.NO_WRAP)
                    + ":" + Base64.encodeToString(ct, Base64.NO_WRAP);
            secretPrefs.edit().putString(SLOT_PRIMARY_API_KEY, enc).apply();
            keystoreReady = true;
            return true;
        } catch (Throwable t) {
            keystoreReady = false;
            return false;
        }
    }

    public static String getApiKey(Context ctx) {
        init(ctx);
        if (secretPrefs == null) return null;
        String stored = secretPrefs.getString(SLOT_PRIMARY_API_KEY, null);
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

    public static boolean hasApiKey(Context ctx) {
        init(ctx);
        if (secretPrefs == null) return false;
        String s = secretPrefs.getString(SLOT_PRIMARY_API_KEY, null);
        return s != null && s.startsWith("v1:");
    }

    public static String getMaskedApiKey(Context ctx) {
        String key = getApiKey(ctx);
        if (key == null || key.isEmpty()) return "(sin configurar)";
        if (key.length() <= 8) return "••••••••";
        return key.substring(0, 4) + "••••••••" + key.substring(key.length() - 4);
    }

    public static void deleteApiKey(Context ctx) {
        init(ctx);
        if (secretPrefs != null) secretPrefs.edit().clear().apply();
    }

    public static String validateEndpointUrl(String rawUrl, boolean allowLocalHttp) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) return "URL vacía";
        try {
            URI uri = new URI(rawUrl.trim());
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            if (host.isEmpty()) return "Host inválido";
            if (uri.getUserInfo() != null || uri.getFragment() != null) {
                return "La URL no debe contener credenciales ni fragmentos";
            }
            if ("https".equals(scheme)) return null;
            if ("http".equals(scheme)) {
                if (!allowLocalHttp) return "Se requiere HTTPS (o habilita HTTP local para servidores LAN)";
                if ("localhost".equals(host) || "127.0.0.1".equals(host) || host.startsWith("192.168.")
                        || host.startsWith("10.") || host.endsWith(".local")) {
                    return null;
                }
                return "HTTP solo permitido en hosts locales/LAN";
            }
            return "Esquema no soportado: " + scheme;
        } catch (Throwable t) {
            return "URL inválida";
        }
    }

    public static String redactSecrets(String text) {
        if (text == null) return "";
        return text
                .replaceAll("(?i)(AIza[A-Za-z0-9_\\-]{16,})", "[REDACTED_GEMINI_KEY]")
                .replaceAll("(?i)(sk-ant-[A-Za-z0-9_\\-]{12,})", "[REDACTED_KEY]")
                .replaceAll("(?i)(sk-[A-Za-z0-9_\\-]{12,})", "[REDACTED_API_KEY]")
                .replaceAll("(?i)(Bearer\\s+)[A-Za-z0-9._\\-]{8,}", "$1[REDACTED]")
                .replaceAll("(?i)(key=)[^&\\s\"']+", "$1[REDACTED]");
    }
}
