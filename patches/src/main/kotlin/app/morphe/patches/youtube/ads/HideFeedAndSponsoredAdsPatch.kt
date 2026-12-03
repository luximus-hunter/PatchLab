package app.morphe.patches.youtube.ads

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.literal
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.util.addInstructions
import app.morphe.util.addInstructionsWithLabels
import app.morphe.util.getReference
import app.morphe.util.keepViewHidden
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter

private const val COMPACT_YPC_OFFER_DESCRIPTOR =
    "Lcom/google/android/apps/youtube/app/red/presenter/CompactYpcOfferModuleView;"

internal object EmptyComponentCtorFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PRIVATE, AccessFlags.CONSTRUCTOR),
    returnType = "V",
    parameters = emptyList(),
    strings = listOf("EmptyComponent"),
)

internal object LithoComponentCreateFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    custom = { method, _ ->
        method.parameterTypes.size == 6 &&
            method.parameterTypes[3] == "Ljava/util/List;" &&
            method.parameterTypes[5] == "Z" &&
            method.returnType.startsWith("L")
    },
    filters = listOf(
        methodCall(name = "d", returnType = "Ljava/lang/String;"),
        methodCall(name = "c"),
    ),
)

internal object CompactYpcOfferViewCtorFingerprint : Fingerprint(
    definingClass = COMPACT_YPC_OFFER_DESCRIPTOR,
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
    returnType = "V",
    parameters = listOf("Landroid/content/Context;"),
)

internal object EngagementPanelShowFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PRIVATE, AccessFlags.FINAL),
    custom = { method, _ -> method.parameterTypes.size == 4 },
    strings = listOf("EngagementPanelController: cannot show EngagementPanel before EngagementPanelController.init() has been called."),
)

internal object AdAttributionBadgeFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = emptyList(),
    filters = listOf(
        literal(0x7f0b00bfL),
    ),
)

internal object MiniplayerSubtitlePromoFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    parameters = emptyList(),
    filters = listOf(
        literal(0x7f0b0cc6L),
    ),
)

internal object EndScreenStoreBannerFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = emptyList(),
    filters = listOf(
        literal(0x7f0b089bL),
    ),
)

@Suppress("unused")
val hideFeedAndSponsoredAdsPatch = patch(
    name = "Hide feed and sponsored ads",
    description = "Filters sponsored cards, Shorts/product carousels, paid promotions, upsell banners, shopping engagement panels, and end-screen store banners cleanly.",
    default = true,
) {
    category("Ads")
    compatibleWith(*AppCompatibilities.youtube())
    extendWith(::adsBlockHelperDex)

    execute {
        // 1. Litho sponsored component blocker returning EmptyComponent for ads (never touching Recap).
        val emptyCreatorMethod: MethodReference
        val emptyBuildMethod: MethodReference
        EmptyComponentCtorFingerprint.classDef.let { emptyCls ->
            emptyCreatorMethod = emptyCls.methods.firstOrNull {
                AccessFlags.PUBLIC.isSet(it.accessFlags) &&
                    AccessFlags.STATIC.isSet(it.accessFlags) &&
                    it.parameterTypes.size == 1 &&
                    it.returnType.startsWith("L")
            } ?: throw PatchException("No static EmptyComponent builder method on ${emptyCls.type}")

            val builderClass = (classDefByOrNull(emptyCreatorMethod.returnType) ?: throw PatchException("Class not found: " + emptyCreatorMethod.returnType))
            emptyBuildMethod = builderClass.methods.firstOrNull {
                it.parameterTypes.isEmpty() && it.returnType.startsWith("L")
            } ?: throw PatchException("No EmptyComponent build() method on ${builderClass.type}")
        }

        LithoComponentCreateFingerprint.let { match ->
            val cls = match.classDef
            val m = match.method
            val componentRetType = emptyBuildMethod.returnType
            val hmmType = emptyCreatorMethod.parameterTypes.first().toString()
            val ctxType = m.parameterTypes[1].toString()
            val elType = m.parameterTypes[2].toString()

            val ctxClass = (classDefByOrNull(ctxType) ?: throw PatchException("Class not found: " + ctxType))
            val pathBuilderField = ctxClass.fields.firstOrNull {
                !AccessFlags.STATIC.isSet(it.accessFlags) && it.type == "Ljava/lang/StringBuilder;"
            } ?: throw PatchException("Could not find path StringBuilder on $ctxType")

            val idCall = m.instructions.firstOrNull {
                (it.opcode == Opcode.INVOKE_INTERFACE || it.opcode == Opcode.INVOKE_INTERFACE_RANGE) &&
                    it.getReference<MethodReference>()?.definingClass == elType &&
                    it.getReference<MethodReference>()?.returnType == "Ljava/lang/String;" &&
                    it.getReference<MethodReference>()?.parameterTypes?.isEmpty() == true
            }?.getReference<MethodReference>()
                ?: throw PatchException("Could not find element identifier getter on $elType")

            val helperName = "patchlab_filterSponsoredComponent"
            cls.methods.add(
                ImmutableMethod(
                    cls.type,
                    helperName,
                    listOf(
                        ImmutableMethodParameter(componentRetType, null, null),
                        ImmutableMethodParameter(hmmType, null, null),
                        ImmutableMethodParameter(ctxType, null, null),
                        ImmutableMethodParameter(elType, null, null),
                    ),
                    componentRetType,
                    AccessFlags.PRIVATE.value or AccessFlags.STATIC.value,
                    null,
                    null,
                    MutableMethodImplementation(6),
                ).toMutable().apply {
                    addInstructionsWithLabels(
                        0,
                        """
                            :try_start
                            if-eqz p3, :pass
                            invoke-interface { p3 }, ${idCall.definingClass}->${idCall.name}()Ljava/lang/String;
                            move-result-object v0
                            if-eqz p2, :no_sb
                            iget-object v1, p2, $ctxType->${pathBuilderField.name}:Ljava/lang/StringBuilder;
                            goto :check_ad
                            :no_sb
                            const/4 v1, 0x0
                            :check_ad
                            invoke-static { v0, v1 }, $ADS_BLOCK_HELPER_DESCRIPTOR->isSponsoredLithoComponent(Ljava/lang/String;Ljava/lang/StringBuilder;)Z
                            move-result v0
                            if-eqz v0, :pass
                            invoke-static { p1 }, ${emptyCreatorMethod.definingClass}->${emptyCreatorMethod.name}($hmmType)${emptyCreatorMethod.returnType}
                            move-result-object v0
                            invoke-virtual { v0 }, ${emptyBuildMethod.definingClass}->${emptyBuildMethod.name}()$componentRetType
                            move-result-object v0
                            return-object v0
                            :try_end
                            .catchall { :try_start .. :try_end } :pass
                            :pass
                            return-object p0
                        """.trimIndent(),
                    )
                },
            )

            val retInsns = m.instructions.withIndex()
                .filter { (_, i) -> i.opcode == Opcode.RETURN_OBJECT }
                .asReversed()
            for ((retIdx, retInsn) in retInsns) {
                val reg = (retInsn as OneRegisterInstruction).registerA
                val moveOrig = if (reg != 0) "move-object v0, v$reg\n" else ""
                m.addInstructions(
                    retIdx,
                    """
                        ${moveOrig}move-object/from16 v1, p1
                        move-object/from16 v2, p2
                        move-object/from16 v3, p3
                        invoke-static { v0, v1, v2, v3 }, ${cls.type}->$helperName($componentRetType$hmmType$ctxType$elType)$componentRetType
                        move-result-object v$reg
                    """.trimIndent(),
                )
            }
        }

        // 2. Hide CompactYpcOfferModuleView upsell cards.
        CompactYpcOfferViewCtorFingerprint.classDef.keepViewHidden()

        // 3. Block shopping/product engagement panels (PAproduct/PAshopping).
        EngagementPanelShowFingerprint.let { match ->
            val insns = match.method.instructions.toList()
            val initCallIdx = insns.indexOfFirst { insn ->
                (insn.opcode == Opcode.INVOKE_DIRECT || insn.opcode == Opcode.INVOKE_DIRECT_RANGE) &&
                    insn.getReference<MethodReference>()?.let { mr ->
                        mr.name == "<init>" &&
                            mr.parameterTypes.size == 3 &&
                            mr.parameterTypes[1].toString() == "Ljava/lang/String;"
                    } == true
            }
            if (initCallIdx > 0) {
                val initRef = insns[initCallIdx].getReference<MethodReference>()!!
                val newInstIdx = (initCallIdx - 1 downTo 0).firstOrNull { idx ->
                    insns[idx].opcode == Opcode.NEW_INSTANCE &&
                        insns[idx].getReference<TypeReference>()?.type == initRef.definingClass
                } ?: throw PatchException("Missing NEW_INSTANCE for ${initRef.definingClass}")
                // Use the destination register of `new-instance` right before `new-instance` itself;
                // it is guaranteed dead there and immediately overwritten on `:allow_panel`.
                val scratchReg = (insns[newInstIdx] as OneRegisterInstruction).registerA
                val idReg = (insns[initCallIdx] as FiveRegisterInstruction).registerE
                val moveCmd = if (scratchReg <= 15 && idReg <= 15) {
                    "move-object v$scratchReg, v$idReg"
                } else {
                    "move-object/from16 v$scratchReg, v$idReg"
                }
                match.method.addInstructionsWithLabels(
                    newInstIdx,
                    """
                        $moveCmd
                        check-cast v$scratchReg, Ljava/lang/String;
                        invoke-static/range { v$scratchReg .. v$scratchReg }, $ADS_BLOCK_HELPER_DESCRIPTOR->shouldHideEngagementPanel(Ljava/lang/String;)Z
                        move-result v$scratchReg
                        if-eqz v$scratchReg, :allow_panel
                        const/4 v0, 0x0
                        return-object v0
                        :allow_panel
                        nop
                    """.trimIndent(),
                )
            }
        }

        // 4. Hide paid promotion / ad attribution badge inside players (`id/ad_attribution`).
        AdAttributionBadgeFingerprint.let { match ->
            val insns = match.method.instructions.toList()
            val visIdx = insns.indexOfLast { insn ->
                insn.opcode == Opcode.INVOKE_STATIC &&
                    insn.getReference<MethodReference>()?.parameterTypes?.let {
                        it.size == 2 && it[0].toString() == "Landroid/view/View;" && it[1].toString() == "Z"
                    } == true
            }
            if (visIdx < 0) throw PatchException("Missing visibility call in ${match.method.name}")
            val call = insns[visIdx] as FiveRegisterInstruction
            match.method.addInstructions(visIdx, "const/4 v${call.registerD}, 0x0")
        }

        // 5. Hide miniplayer promo subtitle TextView (must remain non-null for getResources()).
        MiniplayerSubtitlePromoFingerprint.let { match ->
            val idMatchIdx = match.instructionMatches.first().index
            val insns = match.method.instructions.toList()
            val castIdx = (idMatchIdx + 1 until insns.size).firstOrNull {
                insns[it].opcode == Opcode.CHECK_CAST &&
                    insns[it].getReference<TypeReference>()?.type == "Landroid/widget/TextView;"
            } ?: throw PatchException("Could not find TextView cast in ${match.method.name}")
            val tvReg = (insns[castIdx] as OneRegisterInstruction).registerA
            val scratchReg = if (tvReg == 1) 2 else 1
            match.method.addInstructions(
                castIdx + 1,
                """
                    const/16 v$scratchReg, 0x8
                    invoke-virtual { v$tvReg, v$scratchReg }, Landroid/widget/TextView;->setVisibility(I)V
                """.trimIndent(),
            )
        }

        // 6. Skip populating end-screen ad / store banner container right after clearing old views.
        EndScreenStoreBannerFingerprint.let { match ->
            val clearIdx = match.method.instructions.indexOfFirst {
                it.opcode == Opcode.INVOKE_VIRTUAL && it.getReference<MethodReference>()?.name == "clear"
            }
            if (clearIdx >= 0) {
                match.method.addInstructions(clearIdx + 1, "return-void")
            }
        }
    }
}
