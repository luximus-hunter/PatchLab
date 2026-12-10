package app.morphe.patches.youtube.settings

import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import app.morphe.patches.youtube.shared.Constants
import app.morphe.patches.youtube.performance.cpuAndBatteryOptimizationPatch
import app.morphe.patches.youtube.performance.memoryOptimizationPatch
import app.morphe.patches.youtube.performance.networkOptimizationPatch
import app.morphe.patches.youtube.performance.smartBufferPatch

/**
 * Path Morphe's settings patch reads add-on preference declarations from. Morphe merges the file
 * into its settings and then deletes it. This must match Morphe's name for that file.
 */
private const val ADD_ON_PREFERENCES_FILE_PATH = "morphe_addon_prefs.xml"

/**
 * Chip icon for the Optimisations screen, drawn like Morphe's own settings icons (24dp, theme text colour).
 */
private const val PATCHLAB_CPU_ICON_XML = """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="?android:attr/textColorPrimary"
        android:pathData="M15,9H9v6h6V9zM13,13h-2v-2h2v2zM21,11V9h-2V7c0,-1.1 -0.9,-2 -2,-2h-2V3h-2v2h-2V3H9v2H7C5.9,5 5,5.9 5,7v2H3v2h2v2H3v2h2v2c0,1.1 0.9,2 2,2h2v2h2v-2h2v2h2v-2h2c1.1,0 2,-0.9 2,-2v-2h2v-2h-2v-2h2zM17,17H7V7h10v10z" />
</vector>
"""

/**
 * Declarations of the Optimisations screen, merged by Morphe into its YouTube settings.
 *
 * The screen uses Morphe's own "advanced" icon, which the Morphe settings patch already bundles, so
 * it matches the other entries. Each switch is a PatchLabSwitchPreference, which stores its value in
 * PatchLab's own preferences, the same store the Performance patches read.
 */
private const val OPTIMISATIONS_ADD_ON_XML = """<?xml version="1.0" encoding="utf-8"?>
<morphe-add-on-preferences>
    <screen>
        <PreferenceScreen
            android:key="patchlab_optimisations_screen"
            android:title="Optimisations"
            android:icon="@drawable/patchlab_cpu"
            android:layout="@layout/preference_with_icon">
            <app.patchlab.settings.PatchLabSwitchPreference
                android:key="perf_cpu_battery_opt"
                android:title="CPU and battery optimization"
                android:summary="Reduces startup work, rendering overhead and background wakeups."
                android:defaultValue="true" />
            <app.patchlab.settings.PatchLabSwitchPreference
                android:key="perf_memory_opt"
                android:title="Memory optimization"
                android:summary="Scales image cache and bitmap pool sizes to the device."
                android:defaultValue="true" />
            <app.patchlab.settings.PatchLabSwitchPreference
                android:key="perf_network_opt"
                android:title="Network optimization"
                android:summary="Controls QUIC on the network engine and strips ad and telemetry preconnects."
                android:defaultValue="true" />
            <app.patchlab.settings.PatchLabSwitchPreference
                android:key="perf_smart_buffer"
                android:title="Smart Buffer"
                android:summary="Adjusts video buffer size separately for Wi-Fi and mobile data."
                android:defaultValue="true" />
        </PreferenceScreen>
    </screen>
</morphe-add-on-preferences>
"""

@Suppress("unused")
val optimisationsPatch = patch(
    name = "Optimisations",
    description = "Adds an Optimisations screen to Morphe's YouTube settings, with switches for CPU and battery, memory, network and Smart Buffer. Requires Morphe's settings patch.",
    default = true,
) {
    category("Performance")
    compatibleWith(Constants.COMPATIBILITY_YOUTUBE)
    dependsOn(
        patchLabSettingsPatch,
        cpuAndBatteryOptimizationPatch,
        memoryOptimizationPatch,
        networkOptimizationPatch,
        smartBufferPatch,
    )

    execute {
        // The icon is not one of Morphe's bundled icons, so it is written into the app here.
        resourceFile("res/drawable/patchlab_cpu.xml")
            .writeBytes(PATCHLAB_CPU_ICON_XML.toByteArray(Charsets.UTF_8))

        // Morphe's settings patch merges this file into its preferences and then removes it.
        resourceFile(ADD_ON_PREFERENCES_FILE_PATH, false)
            .writeBytes(OPTIMISATIONS_ADD_ON_XML.toByteArray(Charsets.UTF_8))
    }
}
