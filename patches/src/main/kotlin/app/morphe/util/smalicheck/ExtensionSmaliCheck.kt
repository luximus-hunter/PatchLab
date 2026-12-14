package app.morphe.util.smalicheck

import app.morphe.patches.youtube.settings.patchLabSettingsDex
import java.io.InputStream

/**
 * Assembles the smali of every extension, the same way it is assembled when an app is patched.
 *
 * The extensions are smali sources in Kotlin strings, so a smali error is otherwise only found on the
 * device, when Morphe Manager patches the app. Run by the `checkExtensionSmali` Gradle task.
 */
internal fun main(@Suppress("UNUSED_PARAMETER") args: Array<String>) {
    val extensions: Map<String, () -> InputStream> = mapOf(
        "settings" to ::patchLabSettingsDex,
    )
    extensions.forEach { (name, assemble) ->
        val size = assemble().use { it.readBytes().size }
        check(size > 0) { "The $name extension assembled to an empty DEX file" }
        println("Assembled the $name extension: $size bytes")
    }
}
