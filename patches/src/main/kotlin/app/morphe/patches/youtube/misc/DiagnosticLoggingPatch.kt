package app.morphe.patches.youtube.misc

import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.util.addInstruction
import app.morphe.util.addInstructions
import app.morphe.util.getReference
import app.morphe.util.indexOfFirstInstructionOrThrow
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

/** Logcat tag of every message of this patch: `adb logcat -s PatchLab StrictMode`. */
internal const val DIAGNOSTIC_LOG_TAG = "PatchLab"

/** The `android:name` of `<application>` in the manifest of 21.46.523 and 21.46.524. */
private const val APPLICATION_CLASS = "Lcom/google/android/apps/youtube/app/YouTubeTikTokRoot_Application;"
private const val MAIN_ACTIVITY_CLASS = "Lcom/google/android/apps/youtube/app/watchwhile/MainActivity;"

/**
 * Adds a static method without parameters that logs [message] with [DIAGNOSTIC_LOG_TAG].
 * Calling a method without parameters needs no register, so it can be inserted anywhere.
 */
private fun MutableClass.addLogMethod(name: String, message: String) {
    val method = ImmutableMethod(
        type,
        name,
        emptyList(),
        "V",
        AccessFlags.PRIVATE.value or AccessFlags.STATIC.value,
        null,
        null,
        MutableMethodImplementation(2),
    ).toMutable()
    method.addInstructions(
        0,
        """
            const-string v0, "$DIAGNOSTIC_LOG_TAG"
            const-string v1, "$message"
            invoke-static { v0, v1 }, Landroid/util/Log;->i(Ljava/lang/String;Ljava/lang/String;)I
            return-void
        """.trimIndent(),
    )
    methods.add(method)
}

@Suppress("unused")
val diagnosticLoggingPatch = patch(
    name = "Diagnostic logging (temporary)",
    description = "Writes diagnostic messages to logcat with the tag `$DIAGNOSTIC_LOG_TAG`, to find why the app " +
        "hangs: launch milestones, every message handled by the main thread (the last \"Dispatching\" without " +
        "\"Finished\" is what blocks it), and StrictMode warnings for slow work on the main thread. Read them " +
        "with `adb logcat -s $DIAGNOSTIC_LOG_TAG StrictMode`. Slows the app down; only for troubleshooting.",
    default = true,
) {
    category("Misc")
    compatibleWith(*AppCompatibilities.youtube())

    execute {
        // 1. As early as possible: Application.onCreate(). The manifest's application class inherits a
        // final onCreate() from an obfuscated superclass, so walk up to the class that declares it.
        var applicationType: String? = APPLICATION_CLASS
        var onCreateClass: MutableClass? = null
        while (applicationType != null && applicationType != "Landroid/app/Application;") {
            val classDef = classDefByOrNull(applicationType)
                ?: throw PatchException("Application class $applicationType not found")
            if (classDef.methods.any { it.name == "onCreate" && it.returnType == "V" && it.parameterTypes.isEmpty() }) {
                onCreateClass = mutableClassDefBy(classDef)
                break
            }
            applicationType = classDef.superclass
        }
        val applicationClass = onCreateClass
            ?: throw PatchException("No onCreate() found in the superclasses of $APPLICATION_CLASS")

        val startMethod = ImmutableMethod(
            applicationClass.type,
            "patchlab_startDiagnostics",
            listOf(ImmutableMethodParameter("Landroid/content/Context;", null, null)),
            "V",
            AccessFlags.PRIVATE.value or AccessFlags.STATIC.value,
            null,
            null,
            MutableMethodImplementation(5),
        ).toMutable()
        startMethod.addInstructions(
            0,
            """
                const-string v0, "$DIAGNOSTIC_LOG_TAG"
                const-string v1, "Diagnostico activo. Application.onCreate() empieza. Paquete:"
                invoke-static { v0, v1 }, Landroid/util/Log;->i(Ljava/lang/String;Ljava/lang/String;)I
                invoke-virtual { p0 }, Landroid/content/Context;->getPackageName()Ljava/lang/String;
                move-result-object v1
                invoke-static { v0, v1 }, Landroid/util/Log;->i(Ljava/lang/String;Ljava/lang/String;)I
                invoke-static { }, Landroid/os/Looper;->getMainLooper()Landroid/os/Looper;
                move-result-object v1
                new-instance v2, Landroid/util/LogPrinter;
                const/4 v3, 0x4
                invoke-direct { v2, v3, v0 }, Landroid/util/LogPrinter;-><init>(ILjava/lang/String;)V
                invoke-virtual { v1, v2 }, Landroid/os/Looper;->setMessageLogging(Landroid/util/Printer;)V
                new-instance v1, Landroid/os/StrictMode${'$'}ThreadPolicy${'$'}Builder;
                invoke-direct { v1 }, Landroid/os/StrictMode${'$'}ThreadPolicy${'$'}Builder;-><init>()V
                invoke-virtual { v1 }, Landroid/os/StrictMode${'$'}ThreadPolicy${'$'}Builder;->detectAll()Landroid/os/StrictMode${'$'}ThreadPolicy${'$'}Builder;
                move-result-object v1
                invoke-virtual { v1 }, Landroid/os/StrictMode${'$'}ThreadPolicy${'$'}Builder;->penaltyLog()Landroid/os/StrictMode${'$'}ThreadPolicy${'$'}Builder;
                move-result-object v1
                invoke-virtual { v1 }, Landroid/os/StrictMode${'$'}ThreadPolicy${'$'}Builder;->build()Landroid/os/StrictMode${'$'}ThreadPolicy;
                move-result-object v1
                invoke-static { v1 }, Landroid/os/StrictMode;->setThreadPolicy(Landroid/os/StrictMode${'$'}ThreadPolicy;)V
                return-void
            """.trimIndent(),
        )
        applicationClass.methods.add(startMethod)
        applicationClass.addLogMethod("patchlab_logApplicationCreated", "Application.onCreate() terminado")

        val applicationOnCreate = applicationClass.methods.first {
            it.name == "onCreate" && it.returnType == "V" && it.parameterTypes.isEmpty()
        }
        applicationOnCreate.addInstruction(
            0,
            "invoke-static/range { p0 .. p0 }, ${applicationClass.type}->patchlab_startDiagnostics(Landroid/content/Context;)V",
        )
        applicationOnCreate.instructions.withIndex()
            .filter { (_, instruction) -> instruction.opcode == Opcode.RETURN_VOID }
            .map { (index, _) -> index }
            .asReversed()
            .forEach { index ->
                applicationOnCreate.addInstruction(
                    index,
                    "invoke-static { }, ${applicationClass.type}->patchlab_logApplicationCreated()V",
                )
            }

        // 2. MainActivity.onCreate(): start, after super.onCreate(), and end.
        val mainActivityOnCreate = MainActivityOnCreateFingerprint.method
        val mainActivity = MainActivityOnCreateFingerprint.classDef
        if (mainActivity.type != MAIN_ACTIVITY_CLASS) throw PatchException("Unexpected main activity ${mainActivity.type}")
        mainActivity.addLogMethod("patchlab_logOnCreateStart", "MainActivity.onCreate() empieza")
        mainActivity.addLogMethod("patchlab_logSuperOnCreateDone", "MainActivity: super.onCreate() terminado")
        mainActivity.addLogMethod("patchlab_logOnCreateEnd", "MainActivity.onCreate() terminado")

        mainActivityOnCreate.instructions.withIndex()
            .filter { (_, instruction) -> instruction.opcode == Opcode.RETURN_VOID }
            .map { (index, _) -> index }
            .asReversed()
            .forEach { index ->
                mainActivityOnCreate.addInstruction(index, "invoke-static { }, $MAIN_ACTIVITY_CLASS->patchlab_logOnCreateEnd()V")
            }
        val superOnCreateIndex = mainActivityOnCreate.indexOfFirstInstructionOrThrow {
            (opcode == Opcode.INVOKE_SUPER || opcode == Opcode.INVOKE_SUPER_RANGE) &&
                getReference<MethodReference>()?.name == "onCreate"
        }
        mainActivityOnCreate.addInstruction(
            superOnCreateIndex + 1,
            "invoke-static { }, $MAIN_ACTIVITY_CLASS->patchlab_logSuperOnCreateDone()V",
        )
        mainActivityOnCreate.addInstruction(0, "invoke-static { }, $MAIN_ACTIVITY_CLASS->patchlab_logOnCreateStart()V")
    }
}
