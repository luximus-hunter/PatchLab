package app.morphe.patches.youtube.ads

import app.morphe.util.assembleSmaliClassesToDex
import java.io.InputStream

internal const val ADS_BLOCK_HELPER_DESCRIPTOR = "Lapp/patchlab/ads/AdsBlockHelper;"

private val ADS_BLOCK_HELPER_SMALI = """
.class public final Lapp/patchlab/ads/AdsBlockHelper;
.super Ljava/lang/Object;

.field private static final AD_IDENTIFIERS:[Ljava/lang/String;
.field private static final AD_PATHS:[Ljava/lang/String;

.method static constructor <clinit>()V
    .registers 30
    const-string v0, "ads_video_with_context"
    const-string v1, "carousel_ad"
    const-string v2, "brand_video_shelf"
    const-string v3, "brand_video_singleton"
    const-string v4, "watch_metadata_app_promo"
    const-string v5, "product_carousel"
    const-string v6, "shopping_carousel.e"
    const-string v7, "statement_banner"
    const-string v8, "paid_content_overlay"
    const-string v9, "offer_module_root"
    const-string v10, "browsy_bar"
    const-string v11, "reel_player_disclosure.e"
    const-string v12, "shorts_disclosures.e"
    const-string v13, "full_width_portrait_image_layout"
    const-string v14, "square_image_layout"
    const-string v15, "landscape_image_wide_button_layout"
    const-string v16, "text_search_ad"
    const-string v17, "video_display_full_layout"
    const-string v18, "video_display_button_group_layout"
    const-string v19, "video_display_carousel_button_group_layout"
    const-string v20, "ad_badge"
    const-string v21, "EgliaWd5b29kbGU"
    const-string v22, "inline_injection_entrypoint_layout"
    const-string v23, "compact_ypc_offer"
    const-string v24, "premium_upsell"
    const-string v25, "mealbar_promo"
    const-string v26, "search_ads_"
    const-string v27, "brand_interaction"
    const-string v28, "_ad_with_"
    const-string v29, "_ad_slot"
    filled-new-array/range {v0 .. v29}, [Ljava/lang/String;
    move-result-object v0
    sput-object v0, Lapp/patchlab/ads/AdsBlockHelper;->AD_IDENTIFIERS:[Ljava/lang/String;
    const-string v1, "ads_video_with_context"
    const-string v2, "carousel_ad"
    const-string v3, "brand_video_"
    const-string v4, "product_carousel"
    const-string v5, "statement_banner"
    const-string v6, "browsy_bar"
    const-string v7, "paid_content_overlay"
    const-string v8, "offer_module_root"
    const-string v9, "_ad_slot"
    filled-new-array/range {v1 .. v9}, [Ljava/lang/String;
    move-result-object v0
    sput-object v0, Lapp/patchlab/ads/AdsBlockHelper;->AD_PATHS:[Ljava/lang/String;
    return-void
.end method

.method public constructor <init>()V
    .registers 1
    invoke-direct {v0}, Ljava/lang/Object;-><init>()V
    return-void
.end method

.method public static isFullscreenInterstitialAd([B)Z
    .registers 9
    const/4 v0, 0
    if-nez v8, :cond_0004
    return v0
    :cond_0004
    nop
    const-string v1, "_interstitial"
    invoke-virtual {v1}, Ljava/lang/String;->length()I
    move-result v2
    array-length v3, v8
    sub-int/2addr v3, v2
    move v4, v0
    :cond_000e
    if-gt v4, v3, :cond_0029
    move v5, v0
    :cond_0011
    if-ge v5, v2, :cond_0022
    add-int v6, v4, v5
    aget-byte v6, v8, v6
    and-int/lit16 v6, v6, 255
    invoke-virtual {v1, v5}, Ljava/lang/String;->charAt(I)C
    move-result v7
    if-ne v6, v7, :cond_0022
    add-int/lit8 v5, v5, 1
    goto :cond_0011
    :cond_0022
    if-ne v5, v2, :cond_0026
    const/4 v8, 1
    return v8
    :cond_0026
    add-int/lit8 v4, v4, 1
    goto :cond_000e
    :cond_0029
    return v0
.end method

.method public static isSponsoredLithoComponent(Ljava/lang/String;Ljava/lang/StringBuilder;)Z
    .registers 8
    if-eqz v7, :cond_0007
    invoke-virtual {v7}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;
    move-result-object v7
    goto :cond_0009
    :cond_0007
    const-string v7, ""
    :cond_0009
    const-string v0, "recap"
    invoke-virtual {v7, v0}, Ljava/lang/String;->contains(Ljava/lang/CharSequence;)Z
    move-result v1
    const/4 v2, 0
    if-nez v1, :cond_0049
    if-eqz v6, :cond_001b
    invoke-virtual {v6, v0}, Ljava/lang/String;->contains(Ljava/lang/CharSequence;)Z
    move-result v0
    if-eqz v0, :cond_001b
    goto :cond_0049
    :cond_001b
    const/4 v0, 1
    if-eqz v6, :cond_0030
    sget-object v1, Lapp/patchlab/ads/AdsBlockHelper;->AD_IDENTIFIERS:[Ljava/lang/String;
    array-length v3, v1
    move v4, v2
    :cond_0022
    if-ge v4, v3, :cond_0030
    aget-object v5, v1, v4
    invoke-virtual {v6, v5}, Ljava/lang/String;->contains(Ljava/lang/CharSequence;)Z
    move-result v5
    if-eqz v5, :cond_002d
    return v0
    :cond_002d
    add-int/lit8 v4, v4, 1
    goto :cond_0022
    :cond_0030
    invoke-virtual {v7}, Ljava/lang/String;->isEmpty()Z
    move-result v6
    if-nez v6, :cond_0048
    sget-object v6, Lapp/patchlab/ads/AdsBlockHelper;->AD_PATHS:[Ljava/lang/String;
    array-length v1, v6
    move v3, v2
    :cond_003a
    if-ge v3, v1, :cond_0048
    aget-object v4, v6, v3
    invoke-virtual {v7, v4}, Ljava/lang/String;->contains(Ljava/lang/CharSequence;)Z
    move-result v4
    if-eqz v4, :cond_0045
    return v0
    :cond_0045
    add-int/lit8 v3, v3, 1
    goto :cond_003a
    :cond_0048
    return v2
    :cond_0049
    return v2
.end method

.method public static shouldHideEngagementPanel(Ljava/lang/String;)Z
    .registers 3
    const/4 v0, 0
    if-nez v2, :cond_0004
    return v0
    :cond_0004
    const-string v1, "PAproduct"
    invoke-virtual {v2, v1}, Ljava/lang/String;->startsWith(Ljava/lang/String;)Z
    move-result v1
    if-nez v1, :cond_001c
    const-string v1, "PAshopping"
    invoke-virtual {v2, v1}, Ljava/lang/String;->startsWith(Ljava/lang/String;)Z
    move-result v1
    if-nez v1, :cond_001c
    const-string v1, "shopping_panel"
    invoke-virtual {v2, v1}, Ljava/lang/String;->startsWith(Ljava/lang/String;)Z
    move-result v2
    if-eqz v2, :cond_001d
    :cond_001c
    const/4 v0, 1
    :cond_001d
    return v0
.end method

.method public static shouldSpoofAutomotiveOs(Ljava/lang/String;)Z
    .registers 2
    if-nez v1, :cond_0004
    const/4 v1, 0
    return v1
    :cond_0004
    const-string v0, "player"
    invoke-virtual {v0, v1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0
    if-nez v0, :cond_0034
    const-string v0, "next"
    invoke-virtual {v0, v1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0
    if-nez v0, :cond_0034
    const-string v0, "browse"
    invoke-virtual {v0, v1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0
    if-nez v0, :cond_0034
    const-string v0, "search"
    invoke-virtual {v0, v1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0
    if-nez v0, :cond_0034
    const-string v0, "get_watch"
    invoke-virtual {v0, v1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v0
    if-eqz v0, :cond_002d
    goto :cond_0034
    :cond_002d
    const-string v0, "reel/"
    invoke-virtual {v1, v0}, Ljava/lang/String;->startsWith(Ljava/lang/String;)Z
    move-result v1
    return v1
    :cond_0034
    const/4 v1, 1
    return v1
.end method
"""

/**
 * Generates the helper DEX used by YouTube ad-blocking patches (`isSponsoredLithoComponent`,
 * `shouldSpoofAutomotiveOs`, `isFullscreenInterstitialAd`, `shouldHideEngagementPanel`).
 */
internal fun adsBlockHelperDex(): InputStream =
    assembleSmaliClassesToDex(ADS_BLOCK_HELPER_SMALI)
