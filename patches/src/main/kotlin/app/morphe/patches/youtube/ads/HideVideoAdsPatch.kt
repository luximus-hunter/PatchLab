package app.morphe.patches.youtube.ads

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.fieldAccess
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.util.addInstructions
import app.morphe.util.addInstructionsWithLabels
import app.morphe.util.getReference
import app.morphe.util.returnEarly
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter

private const val INNERTUBE_CONTEXT_DESCRIPTOR =
    "Lcom/google/protos/youtube/api/innertube/InnertubeContext\$InnerTubeContext;"
private const val CLIENT_INFO_DESCRIPTOR =
    "Lcom/google/protos/youtube/api/innertube/InnertubeContext\$ClientInfo;"

internal object VideoAdTriggerFilterFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf("Ljava/util/List;"),
    strings = listOf("TriggerBundle doesn't have the required metadata specified by the trigger "),
)

internal object AdBreakSlotLayoutFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC),
    returnType = "Lj\$/util/Optional;",
    custom = { method, classDef ->
        method.parameterTypes.size == 3 &&
            classDef.methods.any { m ->
                m.implementation?.instructions?.any { insn ->
                    insn.opcode == Opcode.CONST_STRING &&
                        (insn as? com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction)
                            ?.reference?.toString()?.contains("unsupported layout type") == true
                } == true
            }
    },
)

internal object TimelyShelfAllowAdsFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Z",
    parameters = emptyList(),
    strings = listOf("player_overlay_timely_shelf"),
)

internal object AutomotiveStringInitFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
    returnType = "V",
    strings = listOf("Android Automotive"),
)

internal object InnerTubeContextBuilderFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Lbcbu;",
    parameters = emptyList(),
    custom = { method, classDef ->
        AccessFlags.ABSTRACT.isSet(classDef.accessFlags) &&
            classDef.methods.any { it.name == "<init>" && it.parameterTypes.firstOrNull() == "Ljava/lang/String;" } &&
            method.implementation?.instructions?.any { it.opcode == Opcode.MONITOR_ENTER } == true &&
            method.implementation?.instructions?.any {
                it.opcode == Opcode.INVOKE_VIRTUAL &&
                    it.getReference<MethodReference>()?.returnType == "Lbcbu;"
            } == true
    },
)

internal object InterstitialOverlayShowFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC),
    returnType = "V",
    parameters = listOf("Ljava/lang/Object;", "Landroid/util/Pair;"),
    strings = listOf("overlay_controller_param"),
)

internal object FullscreenInterstitialDialogFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    custom = { method, classDef ->
        method.parameterTypes.size == 2 &&
            method.parameterTypes[0] == "[B" &&
            classDef.fields.any { it.type == "Landroid/app/Activity;" }
    },
    filters = listOf(
        methodCall(
            definingClass = "Landroid/app/Activity;",
            name = "isDestroyed",
        ),
    ),
)

@Suppress("unused")
val hideVideoAdsPatch = patch(
    name = "Hide video ads",
    description = "Blocks pre-roll, mid-roll, post-roll, Shorts, and fullscreen interstitial video ads at the stream, ad-break slot, and InnerTube request level.",
    default = true,
) {
    category("Ads")
    compatibleWith(*AppCompatibilities.youtube())
    extendWith(::adsBlockHelperDex)

    execute {
        // 1. Strip non-6 (ad) triggers from incoming trigger lists before ad slot scheduling.
        VideoAdTriggerFilterFingerprint.let { match ->
            val cls = match.classDef
            val insns = match.method.instructions.toList()
            val castIdx = insns.indexOfFirst { insn ->
                insn.opcode == Opcode.CHECK_CAST &&
                    insn.getReference<TypeReference>()?.type?.let { t ->
                        t != "Ljava/util/List;" && !t.startsWith("Ljava/")
                    } == true
            }
            if (castIdx < 0) throw PatchException("Could not find trigger item cast in ${cls.type}")
            val triggerType = insns[castIdx].getReference<TypeReference>()!!.type
            val kindField = insns.drop(castIdx + 1)
                .firstOrNull { it.opcode == Opcode.IGET && it.getReference<FieldReference>()?.definingClass == triggerType && it.getReference<FieldReference>()?.type == "I" }
                ?.getReference<FieldReference>()
                ?: throw PatchException("Could not find trigger kind int field on $triggerType")

            val helperName = "patchlab_filterNonAdTriggers"
            cls.methods.add(
                ImmutableMethod(
                    cls.type,
                    helperName,
                    listOf(ImmutableMethodParameter("Ljava/util/List;", null, null)),
                    "V",
                    AccessFlags.PRIVATE.value or AccessFlags.STATIC.value,
                    null,
                    null,
                    MutableMethodImplementation(5),
                ).toMutable().apply {
                    addInstructionsWithLabels(
                        0,
                        """
                            :try_start
                            if-nez p0, :loop_setup
                            return-void
                            :loop_setup
                            invoke-interface { p0 }, Ljava/util/List;->iterator()Ljava/util/Iterator;
                            move-result-object v0
                            :loop
                            invoke-interface { v0 }, Ljava/util/Iterator;->hasNext()Z
                            move-result v1
                            if-eqz v1, :done
                            invoke-interface { v0 }, Ljava/util/Iterator;->next()Ljava/lang/Object;
                            move-result-object v1
                            instance-of v2, v1, $triggerType
                            if-eqz v2, :loop
                            check-cast v1, $triggerType
                            iget v2, v1, $triggerType->${kindField.name}:I
                            const/4 v3, 0x6
                            if-eq v2, v3, :loop
                            invoke-interface { v0 }, Ljava/util/Iterator;->remove()V
                            goto :loop
                            :try_end
                            .catchall { :try_start .. :try_end } :done
                            :done
                            return-void
                        """.trimIndent(),
                    )
                },
            )
            match.method.addInstructions(
                0,
                "invoke-static/range { p1 .. p1 }, ${cls.type}->$helperName(Ljava/util/List;)V",
            )
        }

        // 2. Skip registering and entering ad-break slots cleanly.
        AdBreakSlotLayoutFingerprint.let { match ->
            match.method.addInstructions(
                0,
                """
                    invoke-static {}, Lj$/util/Optional;->empty()Lj$/util/Optional;
                    move-result-object v0
                    return-object v0
                """.trimIndent(),
            )
            match.classDef.methods.firstOrNull {
                it.returnType == "V" && it.parameterTypes.size == 1 && !AccessFlags.STATIC.isSet(it.accessFlags) && it.name != "<init>"
            }?.returnEarly()
        }

        // 3. Disable ad timely-shelf / overlay ad prompts.
        TimelyShelfAllowAdsFingerprint.method.returnEarly(false)

        // 4. Spoof InnerTube ClientInfo.osName to "Android Automotive" on content/video/feed/Shorts
        // requests (explicitly keeping "guide" & logging untouched).
        val osNameFieldName: String = run {
            val initMatch = AutomotiveStringInitFingerprint
            val initInsns = initMatch.method.instructions.toList()
            val autoIdx = initInsns.indexOfFirst {
                (it as? com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction)
                    ?.reference?.toString() == "Android Automotive"
            }
            val osFieldOnHelper = initInsns.drop(autoIdx)
                .firstOrNull {
                    it.opcode == Opcode.IPUT_OBJECT &&
                        it.getReference<FieldReference>()?.type == "Ljava/lang/String;"
                }
                ?.getReference<FieldReference>()
                ?: throw PatchException("Could not find osName field on ${initMatch.classDef.type}")

            var resolvedField: String? = null
            for (m in initMatch.classDef.methods) {
                val ins = m.implementation?.instructions?.toList() ?: continue
                for (i in ins.indices) {
                    val f = ins[i].getReference<FieldReference>() ?: continue
                    if (ins[i].opcode == Opcode.IGET_OBJECT && f.definingClass == initMatch.classDef.type && f.name == osFieldOnHelper.name) {
                        val put = ins.drop(i + 1).take(6).firstOrNull {
                            it.opcode == Opcode.IPUT_OBJECT &&
                                it.getReference<FieldReference>()?.definingClass == CLIENT_INFO_DESCRIPTOR
                        }
                        if (put != null) {
                            resolvedField = put.getReference<FieldReference>()!!.name
                            break
                        }
                    }
                }
                if (resolvedField != null) break
            }
            resolvedField ?: "z"
        }

        InnerTubeContextBuilderFingerprint.let { match ->
            val cls = match.classDef
            val methodInsns = match.method.instructions.toList()
            val buildCallIdx = methodInsns.indexOfFirst {
                it.opcode == Opcode.INVOKE_VIRTUAL &&
                    it.getReference<MethodReference>()?.returnType == "Lbcbu;"
            }
            val endpointField = (buildCallIdx - 1 downTo 0).firstNotNullOfOrNull { idx ->
                val insn = methodInsns[idx]
                if (insn.opcode == Opcode.IGET_OBJECT) {
                    val f = insn.getReference<FieldReference>()
                    if (f != null && f.definingClass == cls.type && f.type == "Ljava/lang/String;") f else null
                } else null
            } ?: throw PatchException("Could not find InnerTube endpoint String field on ${cls.type}")
            val builderField = cls.fields.firstOrNull {
                !AccessFlags.STATIC.isSet(it.accessFlags) && it.type == "Lbcbu;"
            } ?: throw PatchException("Could not find Lbcbu builder field on ${cls.type}")

            val ctxClass = (classDefByOrNull(INNERTUBE_CONTEXT_DESCRIPTOR) ?: throw PatchException("Class not found: " + INNERTUBE_CONTEXT_DESCRIPTOR))
            val clientInfoField = ctxClass.fields.firstOrNull {
                !AccessFlags.STATIC.isSet(it.accessFlags) && it.type == CLIENT_INFO_DESCRIPTOR
            } ?: throw PatchException("Could not find ClientInfo field on InnerTubeContext")

            val clientInfoClass = (classDefByOrNull(CLIENT_INFO_DESCRIPTOR) ?: throw PatchException("Class not found: " + CLIENT_INFO_DESCRIPTOR))
            var protoBase = clientInfoClass.superclass
            var toBuilderType = protoBase
            var copyOnWriteProto: String? = null
            var buildProto: String? = null
            var instanceFieldProto: String? = null
            while (protoBase != null) {
                val bd = classDefByOrNull(protoBase) ?: break
                val tb = bd.methods.firstOrNull { it.name == "toBuilder" && it.returnType == "Lbcbu;" }
                if (tb != null) {
                    toBuilderType = protoBase
                    break
                }
                protoBase = bd.superclass
            }
            val builderClass = (classDefByOrNull("Lbcbu;") ?: throw PatchException("Class not found: " + "Lbcbu;"))
            copyOnWriteProto = builderClass.methods.first { it.name == "copyOnWrite" && it.parameterTypes.isEmpty() }.definingClass
            buildProto = builderClass.methods.first { it.name == "build" && it.parameterTypes.isEmpty() }.returnType
            instanceFieldProto = builderClass.fields.first { it.name == "instance" }.type

            val helperName = "patchlab_prepareAutomotiveContext"
            cls.methods.add(
                ImmutableMethod(
                    cls.type,
                    helperName,
                    emptyList(),
                    "V",
                    AccessFlags.PRIVATE.value,
                    null,
                    null,
                    MutableMethodImplementation(7),
                ).toMutable().apply {
                    addInstructionsWithLabels(
                        0,
                        """
                            :try_start
                            iget-object v5, p0, ${cls.type}->${builderField.name}:Lbcbu;
                            if-nez v5, :chk_endpoint
                            return-void
                            :chk_endpoint
                            iget-object v0, p0, ${cls.type}->${endpointField.name}:Ljava/lang/String;
                            invoke-static { v0 }, $ADS_BLOCK_HELPER_DESCRIPTOR->shouldSpoofAutomotiveOs(Ljava/lang/String;)Z
                            move-result v0
                            if-eqz v0, :done
                            invoke-virtual { v5 }, Lbcbu;->copyOnWrite()V
                            iget-object v0, v5, Lbcbu;->instance:$instanceFieldProto
                            check-cast v0, $INNERTUBE_CONTEXT_DESCRIPTOR
                            iget-object v1, v0, $INNERTUBE_CONTEXT_DESCRIPTOR->${clientInfoField.name}:$CLIENT_INFO_DESCRIPTOR
                            if-eqz v1, :done
                            invoke-virtual { v1 }, $toBuilderType->toBuilder()Lbcbu;
                            move-result-object v2
                            invoke-virtual { v2 }, $copyOnWriteProto->copyOnWrite()V
                            iget-object v3, v2, Lbcbu;->instance:$instanceFieldProto
                            check-cast v3, $CLIENT_INFO_DESCRIPTOR
                            const-string v4, "Android Automotive"
                            iput-object v4, v3, $CLIENT_INFO_DESCRIPTOR->$osNameFieldName:Ljava/lang/String;
                            invoke-virtual { v2 }, Lbcbu;->build()$buildProto
                            move-result-object v2
                            check-cast v2, $CLIENT_INFO_DESCRIPTOR
                            iput-object v2, v0, $INNERTUBE_CONTEXT_DESCRIPTOR->${clientInfoField.name}:$CLIENT_INFO_DESCRIPTOR
                            :try_end
                            .catchall { :try_start .. :try_end } :done
                            :done
                            return-void
                        """.trimIndent(),
                    )
                },
            )

            // Inject right before the final `iget-object vP0, vP0, Lalqy;->g:Lbcbu;` prior to `monitor-exit`
            // while p0 still holds `Lalqy;` (not overwritten by `Lbcbu;` yet).
            val finalLoadIdx = (methodInsns.indices).lastOrNull { idx ->
                val insn = methodInsns[idx]
                insn.opcode == Opcode.IGET_OBJECT &&
                    insn.getReference<FieldReference>()?.definingClass == cls.type &&
                    insn.getReference<FieldReference>()?.type == "Lbcbu;"
            } ?: throw PatchException("Could not find final Lbcbu load in ${cls.type}->${match.method.name}")
            match.method.addInstructions(
                finalLoadIdx,
                "invoke-direct { p0 }, ${cls.type}->$helperName()V",
            )
        }

        // 5. Block fullscreen interstitial overlay container & popup dialogs.
        InterstitialOverlayShowFingerprint.method.returnEarly()
        val dialogMatches = FullscreenInterstitialDialogFingerprint.matchAll()
        if (dialogMatches.isEmpty()) throw PatchException("FullscreenInterstitialDialogFingerprint matched no methods")
        dialogMatches.forEach { dialogMatch ->
            dialogMatch.method.addInstructionsWithLabels(
                0,
                """
                    invoke-static/range { p1 .. p1 }, $ADS_BLOCK_HELPER_DESCRIPTOR->isFullscreenInterstitialAd([B)Z
                    move-result v0
                    if-eqz v0, :allow_dialog
                    return-void
                    :allow_dialog
                    nop
                """.trimIndent(),
            )
        }
    }
}
