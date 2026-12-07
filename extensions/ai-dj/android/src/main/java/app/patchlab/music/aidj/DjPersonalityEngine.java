package app.patchlab.music.aidj;

/**
 * Manages the Signature DJ V4.1 personality profile and Charon voice delivery metadata.
 * IMPORTANT: Never invents or overwrites the user's original Style Instructions V4.1 Signature DJ.
 * Style instructions are passed exclusively in Gemini 3.8 TTS `speech_metadata.style` annotations
 * and NEVER concatenated into the spoken transcript.
 */
public final class DjPersonalityEngine {
    public static final String PROFILE_ID = "Signature_DJ_V4.1";
    public static final String DEFAULT_VOICE = "Charon";

    private DjPersonalityEngine() {}

    public static boolean hasOriginalStyleV41() {
        String s = DjSettings.getStyleInstructionsV41();
        return s != null && !s.trim().isEmpty();
    }

    /**
     * Returns the turn-level `speech_metadata.style` string for Gemini 3.8 Flash TTS.
     * Returns empty string when the user has not yet loaded their original V4.1 instructions
     * (never fabricates fake V4.1 text).
     */
    public static String resolveSpeechMetadataStyle() {
        String custom = DjSettings.getStyleInstructionsV41();
        if (custom != null && !custom.trim().isEmpty()) {
            return custom.trim();
        }
        return "";
    }

    public static String getActiveVoice() {
        String v = DjSettings.getVoiceName();
        return (v != null && !v.trim().isEmpty()) ? v.trim() : DEFAULT_VOICE;
    }

    public static String getProfileSummary() {
        if (hasOriginalStyleV41()) {
            int chars = DjSettings.getStyleInstructionsV41().length();
            return PROFILE_ID + " (cargado: " + chars + " chars) · Voz " + getActiveVoice();
        }
        return PROFILE_ID + " (pendiente de pegar V4.1 original) · Voz " + getActiveVoice();
    }

    public static String getStyleHash() {
        return DjSecurity.sha256Hex(PROFILE_ID + "|" + getActiveVoice() + "|" + resolveSpeechMetadataStyle()).substring(0, 12);
    }
}
