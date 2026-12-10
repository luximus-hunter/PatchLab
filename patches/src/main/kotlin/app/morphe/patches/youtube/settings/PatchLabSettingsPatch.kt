package app.morphe.patches.youtube.settings

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import app.morphe.patches.youtube.shared.Constants
import app.morphe.util.addInstructions
import app.morphe.util.indexOfFirstInstructionOrThrow
import app.morphe.util.getReference
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod

private const val SETTINGS_ACTIVITY_DESCRIPTOR =
    "Lcom/google/android/apps/youtube/app/settings/SettingsActivity;"
private const val MAIN_ACTIVITY_DESCRIPTOR =
    "Lcom/google/android/apps/youtube/app/watchwhile/MainActivity;"

internal object MainActivityOnCreateBootstrapFingerprint : Fingerprint(
    definingClass = MAIN_ACTIVITY_DESCRIPTOR,
    name = "onCreate",
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;"),
)

internal object MainActivityOnResumeBootstrapFingerprint : Fingerprint(
    definingClass = MAIN_ACTIVITY_DESCRIPTOR,
    name = "onResume",
    returnType = "V",
    parameters = emptyList(),
)

/**
 * Registers an installed PatchLab feature key on MainActivity.onCreate using a zero-register
 * private static helper so MainActivity's local register frame is never clobbered.
 */
internal fun registerInstalledPatchKey(patchKey: String) {
    val cls = MainActivityOnCreateBootstrapFingerprint.classDef
    val helperName = "patchlab_reg_$patchKey"
    if (cls.methods.none { it.name == helperName }) {
        cls.methods.add(
            ImmutableMethod(
                cls.type,
                helperName,
                emptyList(),
                "V",
                AccessFlags.PRIVATE.value or AccessFlags.STATIC.value,
                null,
                null,
                MutableMethodImplementation(1),
            ).toMutable().apply {
                addInstructions(
                    0,
                    """
                        const-string v0, "$patchKey"
                        invoke-static { v0 }, $PATCHLAB_PREFS_DESCRIPTOR->registerPatch(Ljava/lang/String;)V
                        return-void
                    """.trimIndent(),
                )
            },
        )
        MainActivityOnCreateBootstrapFingerprint.method.addInstructions(
            0,
            "invoke-static {}, ${cls.type}->$helperName()V",
        )
    }
}

internal object SettingsActivityOnCreateFingerprint : Fingerprint(
    definingClass = SETTINGS_ACTIVITY_DESCRIPTOR,
    name = "onCreate",
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;"),
)

/**
 * Runtime support for PatchLab's YouTube patches. It adds no menu of its own: the switches of
 * the Optimisations patch are shown inside Morphe's settings, and the patches read them here.
 */
@Suppress("unused")
val patchLabSettingsPatch = patch(
    name = "PatchLab runtime",
    description = "Runtime support for PatchLab's YouTube patches. Required by Optimisations.",
    default = true,
) {
    category("Misc")
    compatibleWith(Constants.COMPATIBILITY_YOUTUBE)
    extendWith(::patchLabSettingsDex)

    execute {
        // Initialize PatchLabBootstrap in MainActivity (onCreate/onResume) and SettingsActivity.
        MainActivityOnCreateBootstrapFingerprint.method.apply {
            val superIdx = indexOfFirstInstructionOrThrow {
                (opcode == Opcode.INVOKE_SUPER || opcode == Opcode.INVOKE_SUPER_RANGE) &&
                    getReference<MethodReference>()?.name == "onCreate"
            }
            addInstructions(
                superIdx + 1,
                "invoke-static/range { p0 .. p0 }, $PATCHLAB_BOOTSTRAP_DESCRIPTOR->onMainActivityCreate(Landroid/app/Activity;)V",
            )
        }
        MainActivityOnResumeBootstrapFingerprint.method.apply {
            addInstructions(
                0,
                "invoke-static/range { p0 .. p0 }, $PATCHLAB_BOOTSTRAP_DESCRIPTOR->onMainActivityResume(Landroid/app/Activity;)V",
            )
        }
        SettingsActivityOnCreateFingerprint.method.apply {
            val superIdx = indexOfFirstInstructionOrThrow {
                (opcode == Opcode.INVOKE_SUPER || opcode == Opcode.INVOKE_SUPER_RANGE) &&
                    getReference<MethodReference>()?.name == "onCreate"
            }
            addInstructions(
                superIdx + 1,
                "invoke-static/range { p0 .. p0 }, $PATCHLAB_BOOTSTRAP_DESCRIPTOR->onSettingsActivityCreate(Landroid/app/Activity;)V",
            )
        }
    }
}
