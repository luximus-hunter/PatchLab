package app.morphe.patches.youtube.ads

import app.morphe.util.assembleSmaliClassesToDex
import java.io.InputStream

internal const val ADS_BLOCK_HELPER_DESCRIPTOR = "Lapp/patchlab/ads/AdsBlockHelper;"

private val ADS_BLOCK_HELPER_SMALI = """
.class public final Lapp/patchlab/ads/AdsBlockHelper;
.super Ljava/lang/Object;


# static fields
.field private static final AD_IDENTIFIERS:[Ljava/lang/String;

.field private static final AD_PATHS:[Ljava/lang/String;


# direct methods
.method static constructor <clinit>()V
    .locals 30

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
    .locals 0

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    return-void
.end method

.method public static isFullscreenInterstitialAd([B)Z
    .locals 8

    const/4 v0, 0x0

    if-nez p0, :cond_0

    return v0

    :cond_0
    nop

    const-string v1, "_interstitial"

    invoke-virtual {v1}, Ljava/lang/String;->length()I

    move-result v2

    array-length v3, p0

    sub-int/2addr v3, v2

    move v4, v0

    :goto_0
    if-gt v4, v3, :cond_3

    move v5, v0

    :goto_1
    if-ge v5, v2, :cond_1

    add-int v6, v4, v5

    aget-byte v6, p0, v6

    and-int/lit16 v6, v6, 0xff

    invoke-virtual {v1, v5}, Ljava/lang/String;->charAt(I)C

    move-result v7

    if-ne v6, v7, :cond_1

    add-int/lit8 v5, v5, 0x1

    goto :goto_1

    :cond_1
    if-ne v5, v2, :cond_2

    const/4 p0, 0x1

    return p0

    :cond_2
    add-int/lit8 v4, v4, 0x1

    goto :goto_0

    :cond_3
    return v0
.end method

.method public static isSponsoredLithoComponent(Ljava/lang/String;Ljava/lang/StringBuilder;)Z
    .locals 6

    const/16 v0, 0x8

    const/4 v1, 0x0

    const/4 v2, 0x1

    if-eqz p0, :cond_1

    invoke-virtual {p0}, Ljava/lang/String;->length()I

    move-result v3

    if-lt v3, v0, :cond_1

    sget-object v3, Lapp/patchlab/ads/AdsBlockHelper;->AD_IDENTIFIERS:[Ljava/lang/String;

    move v4, v1

    :goto_0
    array-length v5, v3

    if-ge v4, v5, :cond_1

    aget-object v5, v3, v4

    invoke-virtual {p0, v5}, Ljava/lang/String;->indexOf(Ljava/lang/String;)I

    move-result v5

    if-ltz v5, :cond_0

    return v2

    :cond_0
    add-int/lit8 v4, v4, 0x1

    goto :goto_0

    :cond_1
    if-eqz p1, :cond_3

    invoke-virtual {p1}, Ljava/lang/StringBuilder;->length()I

    move-result p0

    if-lt p0, v0, :cond_3

    sget-object p0, Lapp/patchlab/ads/AdsBlockHelper;->AD_PATHS:[Ljava/lang/String;

    move v0, v1

    :goto_1
    array-length v3, p0

    if-ge v0, v3, :cond_3

    aget-object v3, p0, v0

    invoke-virtual {p1, v3}, Ljava/lang/StringBuilder;->indexOf(Ljava/lang/String;)I

    move-result v3

    if-ltz v3, :cond_2

    return v2

    :cond_2
    add-int/lit8 v0, v0, 0x1

    goto :goto_1

    :cond_3
    return v1
.end method

.method public static shouldHideEngagementPanel(Ljava/lang/String;)Z
    .locals 2

    const/4 v0, 0x0

    if-nez p0, :cond_0

    return v0

    :cond_0
    const-string v1, "PAproduct"

    invoke-virtual {p0, v1}, Ljava/lang/String;->startsWith(Ljava/lang/String;)Z

    move-result v1

    if-nez v1, :cond_1

    const-string v1, "PAshopping"

    invoke-virtual {p0, v1}, Ljava/lang/String;->startsWith(Ljava/lang/String;)Z

    move-result v1

    if-nez v1, :cond_1

    const-string v1, "shopping_panel_for_entry_point"

    invoke-virtual {p0, v1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result p0

    if-eqz p0, :cond_2

    :cond_1
    const/4 v0, 0x1

    :cond_2
    return v0
.end method
""".trimIndent()

internal fun adsBlockHelperDex(): InputStream =
    assembleSmaliClassesToDex(ADS_BLOCK_HELPER_SMALI)
