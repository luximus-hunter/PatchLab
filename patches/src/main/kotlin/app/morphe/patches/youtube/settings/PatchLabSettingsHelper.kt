package app.morphe.patches.youtube.settings

import app.morphe.util.assembleSmaliClassesToDex
import java.io.InputStream

internal const val PATCHLAB_PREFS_DESCRIPTOR = "Lapp/patchlab/settings/PatchLabPrefs;"
internal const val PATCHLAB_MENU_DESCRIPTOR = "Lapp/patchlab/settings/PatchLabMenu;"

private val PATCHLAB_PREFS_SMALI = """
.class public final Lapp/patchlab/settings/PatchLabPrefs;
.super Ljava/lang/Object;
.source "PatchLabPrefs.java"


# static fields
.field private static volatile appContext:Landroid/content/Context;

.field private static volatile prefs:Landroid/content/SharedPreferences;


# direct methods
.method private constructor <init>()V
    .registers 1

    .line 12
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    return-void
.end method

.method private static ensurePrefs()Landroid/content/SharedPreferences;
    .registers 5

    .line 31
    sget-object v0, Lapp/patchlab/settings/PatchLabPrefs;->prefs:Landroid/content/SharedPreferences;

    .line 32
    if-eqz v0, :cond_5

    return-object v0

    .line 34
    :cond_5
    const/4 v0, 0x0

    :try_start_6
    const-string v1, "android.app.ActivityThread"

    invoke-static {v1}, Ljava/lang/Class;->forName(Ljava/lang/String;)Ljava/lang/Class;

    move-result-object v1

    .line 35
    const-string v2, "currentApplication"

    const/4 v3, 0x0

    new-array v4, v3, [Ljava/lang/Class;

    invoke-virtual {v1, v2, v4}, Ljava/lang/Class;->getMethod(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;

    move-result-object v1

    new-array v2, v3, [Ljava/lang/Object;

    invoke-virtual {v1, v0, v2}, Ljava/lang/reflect/Method;->invoke(Ljava/lang/Object;[Ljava/lang/Object;)Ljava/lang/Object;

    move-result-object v1

    check-cast v1, Landroid/app/Application;

    .line 36
    if-eqz v1, :cond_26

    .line 37
    invoke-static {v1}, Lapp/patchlab/settings/PatchLabPrefs;->init(Landroid/content/Context;)V

    .line 38
    sget-object v0, Lapp/patchlab/settings/PatchLabPrefs;->prefs:Landroid/content/SharedPreferences;
    :try_end_24
    .catchall {:try_start_6 .. :try_end_24} :catchall_25

    return-object v0

    .line 40
    :catchall_25
    move-exception v1

    :cond_26
    nop

    .line 41
    return-object v0
.end method

.method public static getAppContext()Landroid/content/Context;
    .registers 1

    .line 25
    sget-object v0, Lapp/patchlab/settings/PatchLabPrefs;->appContext:Landroid/content/Context;

    if-eqz v0, :cond_7

    sget-object v0, Lapp/patchlab/settings/PatchLabPrefs;->appContext:Landroid/content/Context;

    return-object v0

    .line 26
    :cond_7
    invoke-static {}, Lapp/patchlab/settings/PatchLabPrefs;->ensurePrefs()Landroid/content/SharedPreferences;

    .line 27
    sget-object v0, Lapp/patchlab/settings/PatchLabPrefs;->appContext:Landroid/content/Context;

    return-object v0
.end method

.method public static init(Landroid/content/Context;)V
    .registers 3

    .line 15
    if-nez p0, :cond_3

    return-void

    .line 16
    :cond_3
    invoke-virtual {p0}, Landroid/content/Context;->getApplicationContext()Landroid/content/Context;

    move-result-object v0

    .line 17
    if-nez v0, :cond_a

    goto :goto_b

    :cond_a
    move-object p0, v0

    .line 18
    :goto_b
    sput-object p0, Lapp/patchlab/settings/PatchLabPrefs;->appContext:Landroid/content/Context;

    .line 19
    sget-object v0, Lapp/patchlab/settings/PatchLabPrefs;->prefs:Landroid/content/SharedPreferences;

    if-nez v0, :cond_1a

    .line 20
    const-string v0, "patchlab_prefs"

    const/4 v1, 0x0

    invoke-virtual {p0, v0, v1}, Landroid/content/Context;->getSharedPreferences(Ljava/lang/String;I)Landroid/content/SharedPreferences;

    move-result-object p0

    sput-object p0, Lapp/patchlab/settings/PatchLabPrefs;->prefs:Landroid/content/SharedPreferences;

    .line 22
    :cond_1a
    return-void
.end method

.method public static isBlockAds()Z
    .registers 2

    .line 56
    const-string v0, "block_ads"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/settings/PatchLabPrefs;->isEnabled(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static isCleanShareLinks()Z
    .registers 2

    .line 63
    const-string v0, "clean_share_links"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/settings/PatchLabPrefs;->isEnabled(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static isEnabled(Ljava/lang/String;Z)Z
    .registers 3

    .line 45
    invoke-static {}, Lapp/patchlab/settings/PatchLabPrefs;->ensurePrefs()Landroid/content/SharedPreferences;

    move-result-object v0

    .line 46
    if-nez v0, :cond_7

    goto :goto_b

    :cond_7
    invoke-interface {v0, p0, p1}, Landroid/content/SharedPreferences;->getBoolean(Ljava/lang/String;Z)Z

    move-result p1

    :goto_b
    return p1
.end method

.method public static isHideCast()Z
    .registers 2

    .line 60
    const-string v0, "hide_cast"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/settings/PatchLabPrefs;->isEnabled(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static isHideCinematic()Z
    .registers 2

    .line 61
    const-string v0, "hide_cinematic"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/settings/PatchLabPrefs;->isEnabled(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static isHideLiveChat()Z
    .registers 2

    .line 59
    const-string v0, "hide_live_chat"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/settings/PatchLabPrefs;->isEnabled(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static isHidePromos()Z
    .registers 2

    .line 58
    const-string v0, "hide_promos"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/settings/PatchLabPrefs;->isEnabled(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static isHideShorts()Z
    .registers 2

    .line 57
    const-string v0, "hide_shorts"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/settings/PatchLabPrefs;->isEnabled(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static isSpoofStreams()Z
    .registers 2

    .line 62
    const-string v0, "spoof_streams"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/settings/PatchLabPrefs;->isEnabled(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static setEnabled(Ljava/lang/String;Z)V
    .registers 3

    .line 50
    invoke-static {}, Lapp/patchlab/settings/PatchLabPrefs;->ensurePrefs()Landroid/content/SharedPreferences;

    move-result-object v0

    .line 51
    if-eqz v0, :cond_11

    .line 52
    invoke-interface {v0}, Landroid/content/SharedPreferences;->edit()Landroid/content/SharedPreferences${'$'}Editor;

    move-result-object v0

    invoke-interface {v0, p0, p1}, Landroid/content/SharedPreferences${'$'}Editor;->putBoolean(Ljava/lang/String;Z)Landroid/content/SharedPreferences${'$'}Editor;

    move-result-object p0

    invoke-interface {p0}, Landroid/content/SharedPreferences${'$'}Editor;->apply()V

    .line 54
    :cond_11
    return-void
.end method

.method public static visBlockAds(I)I
    .registers 2

    .line 65
    invoke-static {}, Lapp/patchlab/settings/PatchLabPrefs;->isBlockAds()Z

    move-result v0

    if-eqz v0, :cond_8

    const/16 p0, 0x8

    :cond_8
    return p0
.end method

.method public static visHideCast(I)I
    .registers 2

    .line 69
    invoke-static {}, Lapp/patchlab/settings/PatchLabPrefs;->isHideCast()Z

    move-result v0

    if-eqz v0, :cond_8

    const/16 p0, 0x8

    :cond_8
    return p0
.end method

.method public static visHideCinematic(I)I
    .registers 2

    .line 70
    invoke-static {}, Lapp/patchlab/settings/PatchLabPrefs;->isHideCinematic()Z

    move-result v0

    if-eqz v0, :cond_8

    const/16 p0, 0x8

    :cond_8
    return p0
.end method

.method public static visHideLiveChat(I)I
    .registers 2

    .line 68
    invoke-static {}, Lapp/patchlab/settings/PatchLabPrefs;->isHideLiveChat()Z

    move-result v0

    if-eqz v0, :cond_8

    const/16 p0, 0x8

    :cond_8
    return p0
.end method

.method public static visHidePromos(I)I
    .registers 2

    .line 67
    invoke-static {}, Lapp/patchlab/settings/PatchLabPrefs;->isHidePromos()Z

    move-result v0

    if-eqz v0, :cond_8

    const/16 p0, 0x8

    :cond_8
    return p0
.end method

.method public static visHideShorts(I)I
    .registers 2

    .line 66
    invoke-static {}, Lapp/patchlab/settings/PatchLabPrefs;->isHideShorts()Z

    move-result v0

    if-eqz v0, :cond_8

    const/16 p0, 0x8

    :cond_8
    return p0
.end method
""".trimIndent()

private val PATCHLAB_MENU_SMALI = """
.class public final Lapp/patchlab/settings/PatchLabMenu;
.super Ljava/lang/Object;
.source "PatchLabMenu.java"

# interfaces
.implements Landroid/widget/CompoundButton${'$'}OnCheckedChangeListener;


# static fields
.field private static final INSTANCE:Lapp/patchlab/settings/PatchLabMenu;


# direct methods
.method static constructor <clinit>()V
    .registers 1

    .line 17
    new-instance v0, Lapp/patchlab/settings/PatchLabMenu;

    invoke-direct {v0}, Lapp/patchlab/settings/PatchLabMenu;-><init>()V

    sput-object v0, Lapp/patchlab/settings/PatchLabMenu;->INSTANCE:Lapp/patchlab/settings/PatchLabMenu;

    return-void
.end method

.method private constructor <init>()V
    .registers 1

    .line 19
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    return-void
.end method

.method private static addHeader(Landroid/content/Context;Landroid/widget/LinearLayout;Ljava/lang/String;Z)V
    .registers 6

    .line 35
    new-instance v0, Landroid/widget/TextView;

    invoke-direct {v0, p0}, Landroid/widget/TextView;-><init>(Landroid/content/Context;)V

    .line 36
    invoke-virtual {v0, p2}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V

    .line 37
    const/high16 p2, 0x41500000    # 13.0f

    invoke-virtual {v0, p2}, Landroid/widget/TextView;->setTextSize(F)V

    .line 38
    const/4 p2, 0x0

    const/4 v1, 0x1

    invoke-virtual {v0, p2, v1}, Landroid/widget/TextView;->setTypeface(Landroid/graphics/Typeface;I)V

    .line 39
    if-eqz p3, :cond_17

    const-string p2, "#3EA6FF"

    goto :goto_19

    :cond_17
    const-string p2, "#065FD4"

    :goto_19
    invoke-static {p2}, Landroid/graphics/Color;->parseColor(Ljava/lang/String;)I

    move-result p2

    invoke-virtual {v0, p2}, Landroid/widget/TextView;->setTextColor(I)V

    .line 40
    const/16 p2, 0xe

    invoke-static {p0, p2}, Lapp/patchlab/settings/PatchLabMenu;->dp(Landroid/content/Context;I)I

    move-result p2

    const/4 p3, 0x4

    invoke-static {p0, p3}, Lapp/patchlab/settings/PatchLabMenu;->dp(Landroid/content/Context;I)I

    move-result p0

    const/4 p3, 0x0

    invoke-virtual {v0, p3, p2, p3, p0}, Landroid/widget/TextView;->setPadding(IIII)V

    .line 41
    invoke-virtual {p1, v0}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    .line 42
    return-void
.end method

.method private static addToggle(Landroid/content/Context;Landroid/widget/LinearLayout;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZZ)V
    .registers 13

    .line 53
    new-instance v0, Landroid/widget/LinearLayout;

    invoke-direct {v0, p0}, Landroid/widget/LinearLayout;-><init>(Landroid/content/Context;)V

    .line 54
    const/4 v1, 0x0

    invoke-virtual {v0, v1}, Landroid/widget/LinearLayout;->setOrientation(I)V

    .line 55
    const/16 v2, 0x10

    invoke-virtual {v0, v2}, Landroid/widget/LinearLayout;->setGravity(I)V

    .line 56
    const/16 v2, 0x8

    invoke-static {p0, v2}, Lapp/patchlab/settings/PatchLabMenu;->dp(Landroid/content/Context;I)I

    move-result v3

    invoke-static {p0, v2}, Lapp/patchlab/settings/PatchLabMenu;->dp(Landroid/content/Context;I)I

    move-result v2

    invoke-virtual {v0, v1, v3, v1, v2}, Landroid/widget/LinearLayout;->setPadding(IIII)V

    .line 58
    new-instance v2, Landroid/widget/LinearLayout;

    invoke-direct {v2, p0}, Landroid/widget/LinearLayout;-><init>(Landroid/content/Context;)V

    .line 59
    const/4 v3, 0x1

    invoke-virtual {v2, v3}, Landroid/widget/LinearLayout;->setOrientation(I)V

    .line 60
    new-instance v3, Landroid/widget/LinearLayout${'$'}LayoutParams;

    const/4 v4, -0x2

    const/high16 v5, 0x3f800000    # 1.0f

    invoke-direct {v3, v1, v4, v5}, Landroid/widget/LinearLayout${'$'}LayoutParams;-><init>(IIF)V

    .line 62
    const/16 v1, 0xc

    invoke-static {p0, v1}, Lapp/patchlab/settings/PatchLabMenu;->dp(Landroid/content/Context;I)I

    move-result v1

    iput v1, v3, Landroid/widget/LinearLayout${'$'}LayoutParams;->rightMargin:I

    .line 63
    invoke-virtual {v2, v3}, Landroid/widget/LinearLayout;->setLayoutParams(Landroid/view/ViewGroup${'$'}LayoutParams;)V

    .line 65
    new-instance v1, Landroid/widget/TextView;

    invoke-direct {v1, p0}, Landroid/widget/TextView;-><init>(Landroid/content/Context;)V

    .line 66
    invoke-virtual {v1, p3}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V

    .line 67
    const/high16 p3, 0x41700000    # 15.0f

    invoke-virtual {v1, p3}, Landroid/widget/TextView;->setTextSize(F)V

    .line 68
    if-eqz p6, :cond_49

    const-string p3, "#F1F1F1"

    goto :goto_4b

    :cond_49
    const-string p3, "#0F0F0F"

    :goto_4b
    invoke-static {p3}, Landroid/graphics/Color;->parseColor(Ljava/lang/String;)I

    move-result p3

    invoke-virtual {v1, p3}, Landroid/widget/TextView;->setTextColor(I)V

    .line 69
    invoke-virtual {v2, v1}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    .line 71
    new-instance p3, Landroid/widget/TextView;

    invoke-direct {p3, p0}, Landroid/widget/TextView;-><init>(Landroid/content/Context;)V

    .line 72
    invoke-virtual {p3, p4}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V

    .line 73
    const/high16 p4, 0x41400000    # 12.0f

    invoke-virtual {p3, p4}, Landroid/widget/TextView;->setTextSize(F)V

    .line 74
    if-eqz p6, :cond_67

    const-string p4, "#AAAAAA"

    goto :goto_69

    :cond_67
    const-string p4, "#606060"

    :goto_69
    invoke-static {p4}, Landroid/graphics/Color;->parseColor(Ljava/lang/String;)I

    move-result p4

    invoke-virtual {p3, p4}, Landroid/widget/TextView;->setTextColor(I)V

    .line 75
    invoke-virtual {v2, p3}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    .line 77
    new-instance p3, Landroid/widget/Switch;

    invoke-direct {p3, p0}, Landroid/widget/Switch;-><init>(Landroid/content/Context;)V

    .line 78
    invoke-static {p2, p5}, Lapp/patchlab/settings/PatchLabPrefs;->isEnabled(Ljava/lang/String;Z)Z

    move-result p0

    invoke-virtual {p3, p0}, Landroid/widget/Switch;->setChecked(Z)V

    .line 79
    invoke-virtual {p3, p2}, Landroid/widget/Switch;->setTag(Ljava/lang/Object;)V

    .line 80
    sget-object p0, Lapp/patchlab/settings/PatchLabMenu;->INSTANCE:Lapp/patchlab/settings/PatchLabMenu;

    invoke-virtual {p3, p0}, Landroid/widget/Switch;->setOnCheckedChangeListener(Landroid/widget/CompoundButton${'$'}OnCheckedChangeListener;)V

    .line 82
    invoke-virtual {v0, v2}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    .line 83
    invoke-virtual {v0, p3}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    .line 84
    invoke-virtual {p1, v0}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    .line 85
    return-void
.end method

.method private static dp(Landroid/content/Context;I)I
    .registers 2

    .line 30
    invoke-virtual {p0}, Landroid/content/Context;->getResources()Landroid/content/res/Resources;

    move-result-object p0

    invoke-virtual {p0}, Landroid/content/res/Resources;->getDisplayMetrics()Landroid/util/DisplayMetrics;

    move-result-object p0

    iget p0, p0, Landroid/util/DisplayMetrics;->density:F

    .line 31
    int-to-float p1, p1

    mul-float/2addr p1, p0

    const/high16 p0, 0x3f000000    # 0.5f

    add-float/2addr p1, p0

    float-to-int p0, p1

    return p0
.end method

.method public static show(Landroid/content/Context;)V
    .registers 13

    .line 88
    if-nez p0, :cond_3

    return-void

    .line 89
    :cond_3
    invoke-static {p0}, Lapp/patchlab/settings/PatchLabPrefs;->init(Landroid/content/Context;)V

    .line 90
    invoke-virtual {p0}, Landroid/content/Context;->getResources()Landroid/content/res/Resources;

    move-result-object v0

    invoke-virtual {v0}, Landroid/content/res/Resources;->getConfiguration()Landroid/content/res/Configuration;

    move-result-object v0

    iget v0, v0, Landroid/content/res/Configuration;->uiMode:I

    and-int/lit8 v0, v0, 0x30

    const/16 v1, 0x20

    const/4 v2, 0x1

    const/4 v3, 0x0

    if-ne v0, v1, :cond_1a

    move v0, v2

    goto :goto_1b

    :cond_1a
    move v0, v3

    .line 93
    :goto_1b
    new-instance v1, Landroid/widget/ScrollView;

    invoke-direct {v1, p0}, Landroid/widget/ScrollView;-><init>(Landroid/content/Context;)V

    .line 94
    new-instance v11, Landroid/widget/LinearLayout;

    invoke-direct {v11, p0}, Landroid/widget/LinearLayout;-><init>(Landroid/content/Context;)V

    .line 95
    invoke-virtual {v11, v2}, Landroid/widget/LinearLayout;->setOrientation(I)V

    .line 96
    const/16 v2, 0x14

    invoke-static {p0, v2}, Lapp/patchlab/settings/PatchLabMenu;->dp(Landroid/content/Context;I)I

    move-result v2

    .line 97
    const/16 v4, 0x8

    invoke-static {p0, v4}, Lapp/patchlab/settings/PatchLabMenu;->dp(Landroid/content/Context;I)I

    move-result v4

    .line 98
    invoke-virtual {v11, v2, v4, v2, v4}, Landroid/widget/LinearLayout;->setPadding(IIII)V

    .line 100
    const-string v2, "SponsorBlock"

    invoke-static {p0, v11, v2, v0}, Lapp/patchlab/settings/PatchLabMenu;->addHeader(Landroid/content/Context;Landroid/widget/LinearLayout;Ljava/lang/String;Z)V

    .line 101
    const-string v6, "sb_enabled"

    const-string v7, "Saltar patrocinadores"

    const-string v8, "Omite autom\u00e1ticamente segmentos patrocinados en v\u00eddeos"

    const/4 v9, 0x1

    move-object v4, p0

    move-object v5, v11

    move v10, v0

    invoke-static/range {v4 .. v10}, Lapp/patchlab/settings/PatchLabMenu;->addToggle(Landroid/content/Context;Landroid/widget/LinearLayout;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZZ)V

    .line 103
    const-string v6, "sb_selfpromo"

    const-string v7, "Saltar autopromoci\u00f3n y recordatorios"

    const-string v8, "Omite autopromo y recordatorios de suscripci\u00f3n o like"

    invoke-static/range {v4 .. v10}, Lapp/patchlab/settings/PatchLabMenu;->addToggle(Landroid/content/Context;Landroid/widget/LinearLayout;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZZ)V

    .line 105
    const-string v6, "sb_intro_outro"

    const-string v7, "Saltar intros, outros y avances"

    const-string v8, "Omite introducciones, finales y vistas previas"

    const/4 v9, 0x0

    invoke-static/range {v4 .. v10}, Lapp/patchlab/settings/PatchLabMenu;->addToggle(Landroid/content/Context;Landroid/widget/LinearLayout;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZZ)V

    .line 107
    const-string v6, "sb_toast"

    const-string v7, "Mostrar aviso al saltar"

    const-string v8, "Muestra un breve aviso cuando SponsorBlock omite un segmento"

    const/4 v9, 0x1

    invoke-static/range {v4 .. v10}, Lapp/patchlab/settings/PatchLabMenu;->addToggle(Landroid/content/Context;Landroid/widget/LinearLayout;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZZ)V

    .line 110
    const-string v2, "Interfaz y bloqueo"

    invoke-static {p0, v11, v2, v0}, Lapp/patchlab/settings/PatchLabMenu;->addHeader(Landroid/content/Context;Landroid/widget/LinearLayout;Ljava/lang/String;Z)V

    .line 111
    const-string v6, "block_ads"

    const-string v7, "Bloquear anuncios"

    const-string v8, "Oculta anuncios en v\u00eddeo, feed, paneles de compras y banners"

    invoke-static/range {v4 .. v10}, Lapp/patchlab/settings/PatchLabMenu;->addToggle(Landroid/content/Context;Landroid/widget/LinearLayout;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZZ)V

    .line 113
    const-string v6, "hide_shorts"

    const-string v7, "Ocultar Shorts"

    const-string v8, "Oculta estantes de Shorts en el feed y bot\u00f3n en Shorts"

    invoke-static/range {v4 .. v10}, Lapp/patchlab/settings/PatchLabMenu;->addToggle(Landroid/content/Context;Landroid/widget/LinearLayout;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZZ)V

    .line 115
    const-string v6, "hide_promos"

    const-string v7, "Ocultar promos y encuestas"

    const-string v8, "Oculta banners de Premium, tutoriales y encuestas"

    invoke-static/range {v4 .. v10}, Lapp/patchlab/settings/PatchLabMenu;->addToggle(Landroid/content/Context;Landroid/widget/LinearLayout;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZZ)V

    .line 117
    const-string v6, "hide_live_chat"

    const-string v7, "Ocultar chat en vivo"

    const-string v8, "Oculta la lista y banners del chat en directos"

    invoke-static/range {v4 .. v10}, Lapp/patchlab/settings/PatchLabMenu;->addToggle(Landroid/content/Context;Landroid/widget/LinearLayout;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZZ)V

    .line 119
    const-string v6, "hide_cast"

    const-string v7, "Ocultar bot\u00f3n de Cast"

    const-string v8, "Oculta el bot\u00f3n de enviar a TV o Chromecast"

    invoke-static/range {v4 .. v10}, Lapp/patchlab/settings/PatchLabMenu;->addToggle(Landroid/content/Context;Landroid/widget/LinearLayout;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZZ)V

    .line 121
    const-string v6, "hide_cinematic"

    const-string v7, "Ocultar fondo cinem\u00e1tico"

    const-string v8, "Oculta el desenfoque ambiental detr\u00e1s del reproductor"

    invoke-static/range {v4 .. v10}, Lapp/patchlab/settings/PatchLabMenu;->addToggle(Landroid/content/Context;Landroid/widget/LinearLayout;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZZ)V

    .line 124
    const-string v2, "Reproductor y privacidad"

    invoke-static {p0, v11, v2, v0}, Lapp/patchlab/settings/PatchLabMenu;->addHeader(Landroid/content/Context;Landroid/widget/LinearLayout;Ljava/lang/String;Z)V

    .line 125
    const-string v6, "spoof_streams"

    const-string v7, "Spoof de transmisi\u00f3n"

    const-string v8, "Usa clientes alternativos para evitar bloqueos y errores de stream"

    invoke-static/range {v4 .. v10}, Lapp/patchlab/settings/PatchLabMenu;->addToggle(Landroid/content/Context;Landroid/widget/LinearLayout;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZZ)V

    .line 127
    const-string v6, "clean_share_links"

    const-string v7, "Limpiar enlaces al compartir"

    const-string v8, "Elimina par\u00e1metros de rastreo (si, pp, feature, utm_*) al compartir"

    invoke-static/range {v4 .. v10}, Lapp/patchlab/settings/PatchLabMenu;->addToggle(Landroid/content/Context;Landroid/widget/LinearLayout;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZZ)V

    .line 130
    new-instance v2, Landroid/widget/TextView;

    invoke-direct {v2, p0}, Landroid/widget/TextView;-><init>(Landroid/content/Context;)V

    .line 131
    const-string v4, "SponsorBlock, anuncios y enlaces aplican al instante. Shorts, chat o Cast aplican al recargar."

    invoke-virtual {v2, v4}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V

    .line 132
    const/high16 v4, 0x41380000    # 11.5f

    invoke-virtual {v2, v4}, Landroid/widget/TextView;->setTextSize(F)V

    .line 133
    if-eqz v0, :cond_cc

    const-string v0, "#888888"

    goto :goto_ce

    :cond_cc
    const-string v0, "#707070"

    :goto_ce
    invoke-static {v0}, Landroid/graphics/Color;->parseColor(Ljava/lang/String;)I

    move-result v0

    invoke-virtual {v2, v0}, Landroid/widget/TextView;->setTextColor(I)V

    .line 134
    const/16 v0, 0xc

    invoke-static {p0, v0}, Lapp/patchlab/settings/PatchLabMenu;->dp(Landroid/content/Context;I)I

    move-result v0

    const/4 v4, 0x4

    invoke-static {p0, v4}, Lapp/patchlab/settings/PatchLabMenu;->dp(Landroid/content/Context;I)I

    move-result v4

    invoke-virtual {v2, v3, v0, v3, v4}, Landroid/widget/TextView;->setPadding(IIII)V

    .line 135
    invoke-virtual {v11, v2}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    .line 137
    invoke-virtual {v1, v11}, Landroid/widget/ScrollView;->addView(Landroid/view/View;)V

    .line 138
    new-instance v0, Landroid/app/AlertDialog${'$'}Builder;

    invoke-direct {v0, p0}, Landroid/app/AlertDialog${'$'}Builder;-><init>(Landroid/content/Context;)V

    .line 139
    const-string p0, "PatchLab"

    invoke-virtual {v0, p0}, Landroid/app/AlertDialog${'$'}Builder;->setTitle(Ljava/lang/CharSequence;)Landroid/app/AlertDialog${'$'}Builder;

    move-result-object p0

    .line 140
    invoke-virtual {p0, v1}, Landroid/app/AlertDialog${'$'}Builder;->setView(Landroid/view/View;)Landroid/app/AlertDialog${'$'}Builder;

    move-result-object p0

    .line 141
    const-string v0, "Cerrar"

    const/4 v1, 0x0

    invoke-virtual {p0, v0, v1}, Landroid/app/AlertDialog${'$'}Builder;->setPositiveButton(Ljava/lang/CharSequence;Landroid/content/DialogInterface${'$'}OnClickListener;)Landroid/app/AlertDialog${'$'}Builder;

    move-result-object p0

    .line 142
    invoke-virtual {p0}, Landroid/app/AlertDialog${'$'}Builder;->show()Landroid/app/AlertDialog;

    .line 143
    return-void
.end method


# virtual methods
.method public onCheckedChanged(Landroid/widget/CompoundButton;Z)V
    .registers 4

    .line 23
    invoke-virtual {p1}, Landroid/widget/CompoundButton;->getTag()Ljava/lang/Object;

    move-result-object p1

    .line 24
    instance-of v0, p1, Ljava/lang/String;

    if-eqz v0, :cond_d

    .line 25
    check-cast p1, Ljava/lang/String;

    invoke-static {p1, p2}, Lapp/patchlab/settings/PatchLabPrefs;->setEnabled(Ljava/lang/String;Z)V

    .line 27
    :cond_d
    return-void
.end method
""".trimIndent()

internal fun patchLabSettingsDex(): InputStream =
    assembleSmaliClassesToDex(PATCHLAB_PREFS_SMALI, PATCHLAB_MENU_SMALI)
