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
 * Declarations of the Optimisations screen, merged by Morphe into its YouTube settings.
 *
 * The screen has no icon, because Morphe does not support icons for add-on preferences. Each switch
 * is a PatchLabSwitchPreference, which stores its value in PatchLab's own preferences, the same
 * store the Performance patches read.
 */
private const val OPTIMISATIONS_ADD_ON_XML = """<?xml version="1.0" encoding="utf-8"?>
<morphe-add-on-preferences>
    <screen>
        <app.morphe.extension.youtube.settings.preference.YouTubeSettingsGroupCategory
            android:key="patchlab_group"
            android:title="PatchLab">
        <PreferenceScreen
            android:key="patchlab_optimisations_screen"
            android:title="Optimisations"
            android:summary="CPU, memory, network and buffering">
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
        </app.morphe.extension.youtube.settings.preference.YouTubeSettingsGroupCategory>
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
        // Morphe's settings patch merges this file into its preferences and then removes it.
        resourceFile(ADD_ON_PREFERENCES_FILE_PATH, false)
            .writeBytes(OPTIMISATIONS_ADD_ON_XML.toByteArray(Charsets.UTF_8))
    }
}
