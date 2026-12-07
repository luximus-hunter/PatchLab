package app.morphe.patches.music.ads

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.patch
import app.morphe.patches.music.settings.PATCHLAB_MUSIC_PREFS_DESCRIPTOR
import app.morphe.patches.music.settings.patchLabMusicSettingsPatch
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.util.addInstructions
import app.morphe.util.indexOfFirstInstructionReversedOrThrow
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode

internal object AdDisclosureBannerCtorFingerprint : Fingerprint(
    definingClass = "Lcom/google/android/libraries/youtube/ads/player/ui/AdDisclosureBannerView;",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
    returnType = "V",
    parameters = listOf("Landroid/content/Context;", "Landroid/util/AttributeSet;"),
)

internal object AdProgressTextViewCtorFingerprint : Fingerprint(
    definingClass = "Lcom/google/android/libraries/youtube/ads/player/ui/AdProgressTextView;",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
    returnType = "V",
    parameters = listOf("Landroid/content/Context;", "Landroid/util/AttributeSet;"),
)

internal object AdCountdownTextViewCtorFingerprint : Fingerprint(
    definingClass = "Lcom/google/android/libraries/youtube/ads/player/ui/AdCountdownTextView;",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
    returnType = "V",
    parameters = listOf("Landroid/content/Context;", "Landroid/util/AttributeSet;"),
)

internal object MusicMealbarOnFinishInflateFingerprint : Fingerprint(
    definingClass = "Lcom/google/android/apps/youtube/music/ui/components/mealbar/MusicMealbar\$MealbarLayout;",
    name = "onFinishInflate",
    returnType = "V",
    parameters = emptyList(),
)

@Suppress("unused")
val hideMusicAdsAndPromoUiPatch = patch(
    name = "Hide ads and promotional UI",
    description = "Client-side hiding of ad player UI overlays (AdDisclosureBannerView, AdProgressTextView, " +
        "AdCountdownTextView) and promotional MusicMealbar upsell banners without altering DRM, " +
        "authentication, or subscription verification.",
    default = true,
) {
    category("Ads")
    compatibleWith(*AppCompatibilities.youtubeMusic())
    dependsOn(patchLabMusicSettingsPatch)

    execute {
        listOf(
            AdDisclosureBannerCtorFingerprint,
            AdProgressTextViewCtorFingerprint,
            AdCountdownTextViewCtorFingerprint,
        ).forEach { fp ->
            fp.methodOrNull?.apply {
                val retIdx = indexOfFirstInstructionReversedOrThrow { opcode == Opcode.RETURN_VOID }
                addInstructions(
                    retIdx,
                    "invoke-static/range { p0 .. p0 }, $PATCHLAB_MUSIC_PREFS_DESCRIPTOR->hideAdView(Landroid/view/View;)V",
                )
            }
        }

        MusicMealbarOnFinishInflateFingerprint.method.apply {
            val retIdx = indexOfFirstInstructionReversedOrThrow { opcode == Opcode.RETURN_VOID }
            addInstructions(
                retIdx,
                "invoke-static/range { p0 .. p0 }, $PATCHLAB_MUSIC_PREFS_DESCRIPTOR->hideMealbarView(Landroid/view/View;)V",
            )
        }
    }
}
