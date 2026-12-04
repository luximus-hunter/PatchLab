package app.morphe.patches.youtube.sponsorblock

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.patches.youtube.settings.patchLabSettingsPatch
import app.morphe.util.addCatchAllToMoveException
import app.morphe.util.addInstructions
import app.morphe.util.addInstructionsWithLabels
import app.morphe.util.getReference
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter

internal object LocalDirectorBroadcastProgressFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("L", "J", "J", "J", "J", "Z", "I", "I"),
    strings = listOf(
        "LocalDirector.java",
        "broadcastCurrentProgress",
        "Media progress reported outside media playback: %s",
    ),
)

@Suppress("unused")
val sponsorBlockPatch = patch(
    name = "SponsorBlock",
    description = "Automatically skips sponsored segments, self-promotions, and optional intro/outro sections using SponsorBlock, configurable in PatchLab settings.",
    default = true,
) {
    category("Player")
    compatibleWith(*AppCompatibilities.youtube())
    dependsOn(patchLabSettingsPatch)
    extendWith(::sponsorBlockHelperDex)

    execute {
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
            } ?: throw PatchException("Could not find active videoId getter on ${cls.type}")

            val seekCandidates = cls.methods.filter { m ->
                !AccessFlags.STATIC.isSet(m.accessFlags) &&
                    m.returnType == "Z" &&
                    m.parameterTypes.size == 2 &&
                    m.parameterTypes[0].toString() == "J" &&
                    m.parameterTypes[1].toString().startsWith("L")
            }
            val seekMethod = seekCandidates.firstOrNull { cand ->
                seekCandidates.any { other ->
                    other != cand &&
                        other.parameterTypes[1].toString() == cand.parameterTypes[1].toString() &&
                        other.implementation?.instructions?.any { insn ->
                            val mr = insn.getReference<MethodReference>()
                            mr != null && mr.definingClass == cls.type && mr.name == cand.name
                        } == true
                }
            } ?: throw PatchException("Could not find absolute seek(J, Reason) on ${cls.type}")

            val reasonType = seekMethod.parameterTypes[1].toString()
            val reasonField = cls.methods.firstNotNullOfOrNull { m ->
                if (m.returnType != "V" || m.parameterTypes.isNotEmpty()) return@firstNotNullOfOrNull null
                val insns = m.implementation?.instructions?.toList() ?: return@firstNotNullOfOrNull null
                val hasSeekReason = insns.any {
                    it.opcode == Opcode.SGET_OBJECT &&
                        it.getReference<FieldReference>()?.type == reasonType
                }
                val hasMedialibSeek = insns.any { insn ->
                    insn.getReference<MethodReference>()?.let { mr ->
                        mr.parameterTypes.size == 2 &&
                            mr.parameterTypes[0].toString() == "J" &&
                            mr.parameterTypes[1].toString() == reasonType
                    } == true
                }
                if (hasSeekReason && hasMedialibSeek) {
                    insns.firstNotNullOfOrNull { insn ->
                        if (insn.opcode == Opcode.SGET_OBJECT) {
                            insn.getReference<FieldReference>()?.takeIf { it.type == reasonType }
                        } else null
                    }
                } else null
            } ?: throw PatchException("Could not resolve seek reason enum field of type $reasonType on ${cls.type}")

            val helperName = "patchlab_checkSponsorBlock"
            cls.methods.add(
                ImmutableMethod(
                    cls.type,
                    helperName,
                    listOf(ImmutableMethodParameter("J", null, null)),
                    "V",
                    AccessFlags.PRIVATE.value,
                    null,
                    null,
                    MutableMethodImplementation(8),
                ).toMutable().apply {
                    addInstructionsWithLabels(
                        0,
                        """
                            :try_start
                            invoke-virtual { p0 }, ${cls.type}->${videoIdMethod.name}()Ljava/lang/String;
                            move-result-object v0
                            if-eqz v0, :done
                            invoke-static { v0, p1, p2 }, $SPONSORBLOCK_HELPER_DESCRIPTOR->checkSkipMs(Ljava/lang/String;J)J
                            move-result-wide v0
                            const-wide/16 v2, 0x0
                            cmp-long v4, v0, v2
                            if-ltz v4, :done
                            sget-object v2, ${reasonField.definingClass}->${reasonField.name}:$reasonType
                            invoke-virtual { p0, v0, v1, v2 }, ${cls.type}->${seekMethod.name}(J$reasonType)Z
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

            progressMethod.addInstructions(
                0,
                """
                    move-object/from16 v0, p0
                    move-wide/from16 v1, p4
                    invoke-direct { v0, v1, v2 }, ${cls.type}->$helperName(J)V
                """.trimIndent(),
            )
        }
    }
}
