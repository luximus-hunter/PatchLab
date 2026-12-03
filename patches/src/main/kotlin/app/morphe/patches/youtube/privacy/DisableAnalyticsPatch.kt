package app.morphe.patches.youtube.privacy

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.patch
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.patches.youtube.misc.FirebaseCollectionToggleFingerprint
import app.morphe.util.returnEarly
import com.android.tools.smali.dexlib2.AccessFlags
import org.w3c.dom.Element

private const val AD_ID_PERMISSION = "com.google.android.gms.permission.AD_ID"
private const val AD_ID_NOTIFICATION_PERMISSION = "com.google.android.gms.permission.AD_ID_NOTIFICATION"
private const val ADSERVICES_AD_ID_PERMISSION = "android.permission.ACCESS_ADSERVICES_AD_ID"
private const val ADSERVICES_ATTRIBUTION_PERMISSION = "android.permission.ACCESS_ADSERVICES_ATTRIBUTION"

internal object LogSamplerEnabledFingerprint : Fingerprint(
    definingClass = "Lcom/google/android/libraries/youtube/logging/sampling/LogSamplerImpl;",
    name = "a",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Z",
    parameters = emptyList(),
)

@Suppress("unused")
val disableAnalyticsPatch = patch(
    name = "Disable analytics and telemetry",
    description = "Stops YouTube from enabling Firebase Analytics collection, disables server-configured " +
        "native log sampling, and strips Advertising ID permissions from `AndroidManifest.xml`.",
    default = true,
) {
    category("Privacy")
    compatibleWith(*AppCompatibilities.youtube())

    execute {
        FirebaseCollectionToggleFingerprint.method.returnEarly()
        LogSamplerEnabledFingerprint.method.returnEarly(false)

        document("AndroidManifest.xml").use { xml ->
            val manifest = xml.documentElement
            val permissions = manifest.getElementsByTagName("uses-permission")
            val toRemove = mutableListOf<Element>()
            for (i in 0 until permissions.length) {
                val elem = permissions.item(i) as? Element ?: continue
                if (elem.getAttribute("android:name") in setOf(
                        AD_ID_PERMISSION,
                        AD_ID_NOTIFICATION_PERMISSION,
                        ADSERVICES_AD_ID_PERMISSION,
                        ADSERVICES_ATTRIBUTION_PERMISSION,
                    )
                ) {
                    toRemove += elem
                }
            }
            toRemove.forEach { manifest.removeChild(it) }
        }
    }
}
