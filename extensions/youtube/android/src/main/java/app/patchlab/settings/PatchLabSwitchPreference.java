package app.patchlab.settings;

import android.content.Context;
import android.preference.SwitchPreference;
import android.util.AttributeSet;

/**
 * A switch declared in Morphe's settings by the Optimisations patch.
 * <p>
 * Morphe's settings use the Android framework preference classes, so this extends
 * {@link android.preference.SwitchPreference}, the same base as Morphe's own switches.
 * Morphe's own switches only save to settings that Morphe registers, so this class keeps its value
 * in {@link PatchLabPrefs} instead, which is where the PatchLab Performance patches read it.
 * The switch is on when the key has never been set.
 */
public class PatchLabSwitchPreference extends SwitchPreference {

    public PatchLabSwitchPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
        // Saved by PatchLabPrefs, not by the Android preference storage.
        setPersistent(false);

        final String key = getKey();
        if (key == null) {
            return;
        }
        setChecked(PatchLabPrefs.isEnabled(key, true));
        setOnPreferenceChangeListener((preference, newValue) -> {
            PatchLabPrefs.setEnabled(key, (Boolean) newValue);
            return true;
        });
    }
}
