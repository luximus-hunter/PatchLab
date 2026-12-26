package app.morphe.patches.youtubetv.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.util.addInstructionsWithLabels
import app.morphe.util.getReference
import app.morphe.util.localRegisterCount
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val SECURITY_EXCEPTION_TYPE = "Ljava/lang/SecurityException;"
private const val GMS_SERVICE_BROKER_DESCRIPTOR = "com.google.android.gms.common.internal.IGmsServiceBroker"
private const val GMS_CLIENT_LOG_TAG = "GmsClient"
private const val GMS_GET_SERVICE_FAILED_MESSAGE = "IGmsServiceBroker.getService failed"
private const val SUPPRESSED_LOG_MESSAGE = "$GMS_GET_SERVICE_FAILED_MESSAGE (SecurityException suppressed by PatchLab)"
private const val HANDLER_TYPE = "Landroid/os/Handler;"
private const val LOG_TAG_REGISTER = 2
private const val LOG_MESSAGE_REGISTER = 3
private const val RETURN_LABEL = "patchlab_tv_security_exception_return"

/**
 * Matches the GmsClient method that requests a service from IGmsServiceBroker and catches
 * SecurityException with a bare rethrow, plus the no-arg callback method of the same class that
 * posts a message through its Handler.
 */
internal object TvGmsServiceBrokerSecurityExceptionFingerprint : Fingerprint(
    returnType = "V",
    strings = listOf(
        GMS_SERVICE_BROKER_DESCRIPTOR,
        GMS_CLIENT_LOG_TAG,
        GMS_GET_SERVICE_FAILED_MESSAGE,
    ),
    custom = { method, classDef ->
        val implementation = method.implementation
        implementation != null &&
            implementation.tryBlocks.any { tryBlock ->
                tryBlock.exceptionHandlers.any { it.exceptionType == SECURITY_EXCEPTION_TYPE }
            } &&
            implementation.instructions.zipWithNext().any { (instruction, next) ->
                instruction.opcode == Opcode.MOVE_EXCEPTION && next.opcode == Opcode.THROW
            } &&
            classDef.findHandlerMessageSender() != null
    },
)

private fun Method.isHandlerMessageSender(): Boolean {
    if (returnType != "V" || parameterTypes.isNotEmpty()) return false
    val body = implementation?.instructions ?: return false
    var sendsMessage = false
    var obtainsThreeIntMessage = false
    for (instruction in body) {
        val reference = instruction.getReference<MethodReference>() ?: continue
        if (reference.definingClass != HANDLER_TYPE) continue
        when (reference.name) {
            "sendMessage" -> sendsMessage = true
            "obtainMessage" -> if (reference.parameterTypes.size == 3) obtainsThreeIntMessage = true
        }
    }
    return sendsMessage && obtainsThreeIntMessage
}

private fun ClassDef.findHandlerMessageSender(): Method? = methods.firstOrNull { it.isHandlerMessageSender() }

@Suppress("unused")
val suppressTvGmsSecurityExceptionPatch = patch(
    name = "Prevent GMS SecurityException crash",
    description = "[Experimental] Replaces the SecurityException rethrow in GmsClient's " +
        "IGmsServiceBroker.getService call with a warning log and the same connection-failure notification " +
        "used for DeadObjectException, so a failed GMS package verification no longer crashes YouTube TV. " +
        "Does nothing when the GmsClient handler pattern is not found.",
    default = true,
) {
    category("Misc")
    compatibleWith(*AppCompatibilities.youtubeTv())

    execute {
        TvGmsServiceBrokerSecurityExceptionFingerprint.methodOrNull?.apply {
            if (AccessFlags.STATIC.isSet(accessFlags)) return@apply
            if (localRegisterCount() < LOG_MESSAGE_REGISTER + 1) return@apply

            val impl = implementation ?: return@apply
            val methodInstructions = impl.instructions.toList()
            val exceptionHandlerIndex = impl.tryBlocks
                .asSequence()
                .flatMap { it.exceptionHandlers.asSequence() }
                .filter { it.exceptionType == SECURITY_EXCEPTION_TYPE }
                .map { it.handler.location.index }
                .distinct()
                .firstOrNull { index ->
                    index + 1 < methodInstructions.size &&
                        methodInstructions[index].opcode == Opcode.MOVE_EXCEPTION &&
                        methodInstructions[index + 1].opcode == Opcode.THROW
                } ?: return@apply

            val exceptionRegister = (methodInstructions[exceptionHandlerIndex] as? OneRegisterInstruction)?.registerA
                ?: return@apply
            val throwRegister = (methodInstructions[exceptionHandlerIndex + 1] as? OneRegisterInstruction)?.registerA
                ?: return@apply
            if (exceptionRegister != throwRegister) return@apply
            if (exceptionRegister == LOG_TAG_REGISTER || exceptionRegister == LOG_MESSAGE_REGISTER) return@apply

            val returnVoidInstruction = methodInstructions.lastOrNull { it.opcode == Opcode.RETURN_VOID } ?: return@apply
            val callbackName = mutableClassDefBy(definingClass).methods
                .firstOrNull { it.isHandlerMessageSender() }?.name
                ?: throw PatchException("No GmsClient handler-message callback found in $definingClass")

            val throwIndex = exceptionHandlerIndex + 1
            replaceInstruction(throwIndex, "const-string v$LOG_TAG_REGISTER, \"$GMS_CLIENT_LOG_TAG\"")
            addInstructionsWithLabels(
                throwIndex + 1,
                """
                    const-string v$LOG_MESSAGE_REGISTER, "$SUPPRESSED_LOG_MESSAGE"
                    invoke-static {v$LOG_TAG_REGISTER, v$LOG_MESSAGE_REGISTER, v$exceptionRegister}, Landroid/util/Log;->w(Ljava/lang/String;Ljava/lang/String;Ljava/lang/Throwable;)I
                    invoke-virtual {p0}, $definingClass->$callbackName()V
                    goto :$RETURN_LABEL
                """.trimIndent(),
                ExternalLabel(RETURN_LABEL, returnVoidInstruction),
            )
        }
    }
}
