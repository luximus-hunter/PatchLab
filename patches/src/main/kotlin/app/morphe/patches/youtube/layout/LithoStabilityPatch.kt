package app.morphe.patches.youtube.layout

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.util.getReference
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference

internal object ComponentTreeStateLoopFingerprint : Fingerprint(
    definingClass = "Lcom/facebook/litho/ComponentTree;",
    returnType = "V",
    strings = listOf("State update loop during layout detected. Most recent attribution: "),
)

@Suppress("unused")
val fixLithoLayoutLoopPatch = patch(
    name = "Fix Litho layout loop crash",
    description = "Prevents ComponentTree from throwing a fatal RuntimeException when rapid state updates (such as animated 2026 Recap or Shorts cards) hit the 50-iteration layout warning.",
    default = true,
) {
    category("Layout")
    compatibleWith(*AppCompatibilities.youtube())

    execute {
        ComponentTreeStateLoopFingerprint.let { match ->
            val m = match.method
            val insns = m.instructions.toList()
            val msgIdx = insns.indexOfFirst {
                it.opcode == Opcode.CONST_STRING &&
                    (it as? com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction)
                        ?.reference?.toString()?.startsWith("State update loop during layout detected.") == true
            }
            if (msgIdx < 0) throw PatchException("Missing state loop attribution string")
            val sgetIdx = (msgIdx + 1 until insns.size).firstOrNull {
                insns[it].opcode == Opcode.SGET_BOOLEAN &&
                    insns[it].getReference<FieldReference>()?.type == "Z"
            } ?: throw PatchException("Missing state loop debug flag read")
            val flagReg = (insns[sgetIdx] as OneRegisterInstruction).registerA
            // Force flag false (`vReg = 0`) so `if-nez` logs safely instead of throwing RuntimeException.
            m.replaceInstruction(sgetIdx, "const/4 v$flagReg, 0x0")
        }
    }
}
