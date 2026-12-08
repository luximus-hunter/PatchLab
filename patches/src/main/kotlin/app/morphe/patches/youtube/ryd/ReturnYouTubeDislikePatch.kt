package app.morphe.patches.youtube.ryd

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.patches.youtube.settings.patchLabSettingsPatch
import app.morphe.patches.youtube.settings.registerInstalledPatchKey
import app.morphe.patches.youtube.sponsorblock.LocalDirectorBroadcastProgressFingerprint
import app.morphe.util.addCatchAllToMoveException
import app.morphe.util.addInstructions
import app.morphe.util.addInstructionsWithLabels
import app.morphe.util.getReference
import app.morphe.util.indexOfFirstInstructionOrThrow
import app.morphe.util.requireLocalRegisters
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod

private const val RYD_ENGINE_DESCRIPTOR = "Lapp/patchlab/youtube/ryd/RydEngine;"

@Suppress("unused")
val returnYouTubeDislikePatch = patch(
    name = "Return YouTube Dislike — Advanced Counters",
    description = "Displays full or abbreviated like counts, estimated dislike counts, approval percentage, " +
        "and an optional rating ratio bar powered by Return YouTube Dislike (https://returnyoutubedislikeapi.com). " +
        "Updates automatically on video change with local caching, rate-limit backoff, and zero Google account telemetry.",
    default = true,
) {
    category("Ratings")
    compatibleWith(*AppCompatibilities.youtube())
    dependsOn(patchLabSettingsPatch)

    execute {
        registerInstalledPatchKey("ryd")

        // Hook LocalDirector.broadcastCurrentProgress so RYD updates immediately whenever the active videoId changes.
        LocalDirectorBroadcastProgressFingerprint.let { match ->
            val cls = match.classDef
            val progressMethod = match.method
            val playbackStateType = progressMethod.parameterTypes.first().toString()

            val videoIdMethod = cls.methods.firstOrNull { m ->
                !AccessFlags.STATIC.isSet(m.accessFlags) &&
                    m.returnType == "Ljava/lang/String;" &&
                    m.parameterTypes.isEmpty() &&
                    m.implementation?.instructions?.any { it.opcode == Opcode.IF_EQZ } == true &&
                    m.implementation?.instructions?.any {
                        it.getReference<MethodReference>()?.returnType == playbackStateType
                    } == true
            } ?: throw PatchException("Could not find active videoId getter on ${cls.type} for RYD")

            val helperName = "patchlab_notifyRydVideo"
            if (cls.methods.none { it.name == helperName }) {
                cls.methods.add(
                    ImmutableMethod(
                        cls.type,
                        helperName,
                        emptyList(),
                        "V",
                        AccessFlags.PRIVATE.value,
                        null,
                        null,
                        MutableMethodImplementation(3),
                    ).toMutable().apply {
                        addInstructionsWithLabels(
                            0,
                            """
                                :try_start
                                invoke-virtual { p0 }, ${cls.type}->${videoIdMethod.name}()Ljava/lang/String;
                                move-result-object v0
                                if-eqz v0, :done
                                invoke-static { v0 }, $RYD_ENGINE_DESCRIPTOR->onVideoChanged(Ljava/lang/String;)V
                                goto :done
                                :catch_all
                                move-exception v0
                                :done
                                return-void
                            """.trimIndent(),
                        )
                        addCatchAllToMoveException()
                    },
                )
            }

            progressMethod.addInstructions(
                0,
                "invoke-direct/range { p0 .. p0 }, ${cls.type}->$helperName()V",
            )
        }
    }
}
