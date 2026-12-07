package app.morphe.patches.music.settings

import app.morphe.util.assembleSmaliClassesToDex
import java.io.InputStream

internal const val PATCHLAB_MUSIC_PREFS_DESCRIPTOR = "Lapp/patchlab/music/PatchLabMusicPrefs;"
internal const val PATCHLAB_MUSIC_MENU_DESCRIPTOR = "Lapp/patchlab/music/PatchLabMusicMenu;"

private val SMALI_CLASS_0 = """
.class Lapp/patchlab/music/PatchLabMusicMenu${'$'}1;
.super Ljava/lang/Object;
.source "PatchLabMusicMenu.java"

# interfaces
.implements Landroid/content/DialogInterface${'$'}OnClickListener;


# annotations
.annotation system Ldalvik/annotation/EnclosingMethod;
    value = Lapp/patchlab/music/PatchLabMusicMenu;->show(Landroid/content/Context;)V
.end annotation

.annotation system Ldalvik/annotation/InnerClass;
    accessFlags = 0x0
    name = null
.end annotation


# instance fields
.field final synthetic val${'$'}context:Landroid/content/Context;


# direct methods
.method constructor <init>(Landroid/content/Context;)V
    .locals 0
    .annotation system Ldalvik/annotation/Signature;
        value = {
            "()V"
        }
    .end annotation

    .line 61
    iput-object p1, p0, Lapp/patchlab/music/PatchLabMusicMenu${'$'}1;->val${'$'}context:Landroid/content/Context;

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    return-void
.end method


# virtual methods
.method public onClick(Landroid/content/DialogInterface;I)V
    .locals 1

    .line 64
    iget-object p1, p0, Lapp/patchlab/music/PatchLabMusicMenu${'$'}1;->val${'$'}context:Landroid/content/Context;

    const-string p2, "PatchLab: reinicia la app para aplicar cambios de inicio/cach\u00e9"

    const/4 v0, 0x0

    invoke-static {p1, p2, v0}, Landroid/widget/Toast;->makeText(Landroid/content/Context;Ljava/lang/CharSequence;I)Landroid/widget/Toast;

    move-result-object p1

    invoke-virtual {p1}, Landroid/widget/Toast;->show()V

    .line 65
    return-void
.end method
""".trimIndent()

private val SMALI_CLASS_1 = """
.class Lapp/patchlab/music/PatchLabMusicMenu${'$'}2;
.super Ljava/lang/Object;
.source "PatchLabMusicMenu.java"

# interfaces
.implements Landroid/content/DialogInterface${'$'}OnMultiChoiceClickListener;


# annotations
.annotation system Ldalvik/annotation/EnclosingMethod;
    value = Lapp/patchlab/music/PatchLabMusicMenu;->show(Landroid/content/Context;)V
.end annotation

.annotation system Ldalvik/annotation/InnerClass;
    accessFlags = 0x0
    name = null
.end annotation


# direct methods
.method constructor <init>()V
    .locals 0

    .line 53
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    return-void
.end method


# virtual methods
.method public onClick(Landroid/content/DialogInterface;IZ)V
    .locals 0

    .line 56
    if-ltz p2, :cond_0

    invoke-static {}, Lapp/patchlab/music/PatchLabMusicMenu;->-${'$'}${'$'}Nest${'$'}sfgetKEYS()[Ljava/lang/String;

    move-result-object p1

    array-length p1, p1

    if-ge p2, p1, :cond_0

    .line 57
    invoke-static {}, Lapp/patchlab/music/PatchLabMusicMenu;->-${'$'}${'$'}Nest${'$'}sfgetKEYS()[Ljava/lang/String;

    move-result-object p1

    aget-object p1, p1, p2

    invoke-static {p1, p3}, Lapp/patchlab/music/PatchLabMusicPrefs;->setBool(Ljava/lang/String;Z)V

    .line 59
    :cond_0
    return-void
.end method
""".trimIndent()

private val SMALI_CLASS_2 = """
.class public final Lapp/patchlab/music/PatchLabMusicMenu;
.super Ljava/lang/Object;
.source "PatchLabMusicMenu.java"


# static fields
.field private static final DEFAULTS:[Z

.field private static final KEYS:[Ljava/lang/String;

.field private static final LABELS:[Ljava/lang/String;


# direct methods
.method static bridge synthetic -${'$'}${'$'}Nest${'$'}sfgetKEYS()[Ljava/lang/String;
    .locals 1

    sget-object v0, Lapp/patchlab/music/PatchLabMusicMenu;->KEYS:[Ljava/lang/String;

    return-object v0
.end method

.method static constructor <clinit>()V
    .locals 12

    .line 9
    const-string v9, "disable_audio_ducking"

    const-string v10, "allow_screenshots"

    const-string v0, "opt_ram_cache"

    const-string v1, "opt_startup_battery"

    const-string v2, "disable_telemetry"

    const-string v3, "sanitize_shares"

    const-string v4, "opt_network_quic"

    const-string v5, "disable_quic"

    const-string v6, "hide_ad_ui"

    const-string v7, "hide_mealbar_promos"

    const-string v8, "disable_drc"

    filled-new-array/range {v0 .. v10}, [Ljava/lang/String;

    move-result-object v0

    sput-object v0, Lapp/patchlab/music/PatchLabMusicMenu;->KEYS:[Ljava/lang/String;

    .line 23
    const/16 v0, 0xb

    new-array v0, v0, [Z

    fill-array-data v0, :array_0

    sput-object v0, Lapp/patchlab/music/PatchLabMusicMenu;->DEFAULTS:[Z

    .line 27
    const-string v10, "Desactivar pausa/ducking por alertas"

    const-string v11, "Permitir capturas de pantalla"

    const-string v1, "Optimizar RAM y cach\u00e9 Glide (0.5x)"

    const-string v2, "Optimizar inicio, CPU y bater\u00eda"

    const-string v3, "Desactivar anal\u00edtica y telemetr\u00eda"

    const-string v4, "Limpiar enlaces compartidos (si/utm)"

    const-string v5, "Optimizar red (sin hints ads / NQE)"

    const-string v6, "Desactivar protocolo QUIC (UDP)"

    const-string v7, "Ocultar UI de anuncios en reproductor"

    const-string v8, "Ocultar banners promocionales (Mealbar)"

    const-string v9, "Desactivar compresi\u00f3n de audio DRC"

    filled-new-array/range {v1 .. v11}, [Ljava/lang/String;

    move-result-object v0

    sput-object v0, Lapp/patchlab/music/PatchLabMusicMenu;->LABELS:[Ljava/lang/String;

    return-void

    :array_0
    .array-data 1
        0x1t
        0x1t
        0x1t
        0x1t
        0x1t
        0x0t
        0x1t
        0x1t
        0x1t
        0x0t
        0x1t
    .end array-data
.end method

.method private constructor <init>()V
    .locals 0

    .line 41
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    return-void
.end method

.method public static show(Landroid/content/Context;)V
    .locals 4

    .line 44
    if-nez p0, :cond_0

    return-void

    .line 45
    :cond_0
    invoke-static {p0}, Lapp/patchlab/music/PatchLabMusicPrefs;->init(Landroid/content/Context;)V

    .line 46
    sget-object v0, Lapp/patchlab/music/PatchLabMusicMenu;->KEYS:[Ljava/lang/String;

    array-length v0, v0

    new-array v0, v0, [Z

    .line 47
    const/4 v1, 0x0

    :goto_0
    sget-object v2, Lapp/patchlab/music/PatchLabMusicMenu;->KEYS:[Ljava/lang/String;

    array-length v2, v2

    if-ge v1, v2, :cond_1

    .line 48
    sget-object v2, Lapp/patchlab/music/PatchLabMusicMenu;->KEYS:[Ljava/lang/String;

    aget-object v2, v2, v1

    sget-object v3, Lapp/patchlab/music/PatchLabMusicMenu;->DEFAULTS:[Z

    aget-boolean v3, v3, v1

    invoke-static {v2, v3}, Lapp/patchlab/music/PatchLabMusicPrefs;->getBool(Ljava/lang/String;Z)Z

    move-result v2

    aput-boolean v2, v0, v1

    .line 47
    add-int/lit8 v1, v1, 0x1

    goto :goto_0

    .line 51
    :cond_1
    :try_start_0
    new-instance v1, Landroid/app/AlertDialog${'$'}Builder;

    invoke-direct {v1, p0}, Landroid/app/AlertDialog${'$'}Builder;-><init>(Landroid/content/Context;)V

    const-string v2, "PatchLab Music"

    .line 52
    invoke-virtual {v1, v2}, Landroid/app/AlertDialog${'$'}Builder;->setTitle(Ljava/lang/CharSequence;)Landroid/app/AlertDialog${'$'}Builder;

    move-result-object v1

    sget-object v2, Lapp/patchlab/music/PatchLabMusicMenu;->LABELS:[Ljava/lang/String;

    new-instance v3, Lapp/patchlab/music/PatchLabMusicMenu${'$'}2;

    invoke-direct {v3}, Lapp/patchlab/music/PatchLabMusicMenu${'$'}2;-><init>()V

    .line 53
    invoke-virtual {v1, v2, v0, v3}, Landroid/app/AlertDialog${'$'}Builder;->setMultiChoiceItems([Ljava/lang/CharSequence;[ZLandroid/content/DialogInterface${'$'}OnMultiChoiceClickListener;)Landroid/app/AlertDialog${'$'}Builder;

    move-result-object v0

    const-string v1, "Guardar"

    new-instance v2, Lapp/patchlab/music/PatchLabMusicMenu${'$'}1;

    invoke-direct {v2, p0}, Lapp/patchlab/music/PatchLabMusicMenu${'$'}1;-><init>(Landroid/content/Context;)V

    .line 61
    invoke-virtual {v0, v1, v2}, Landroid/app/AlertDialog${'$'}Builder;->setPositiveButton(Ljava/lang/CharSequence;Landroid/content/DialogInterface${'$'}OnClickListener;)Landroid/app/AlertDialog${'$'}Builder;

    move-result-object p0

    .line 67
    invoke-virtual {p0}, Landroid/app/AlertDialog${'$'}Builder;->show()Landroid/app/AlertDialog;
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    goto :goto_1

    .line 68
    :catchall_0
    move-exception p0

    :goto_1
    nop

    .line 69
    return-void
.end method
""".trimIndent()

private val SMALI_CLASS_3 = """
.class public final Lapp/patchlab/music/PatchLabMusicPrefs;
.super Ljava/lang/Object;
.source "PatchLabMusicPrefs.java"


# static fields
.field public static final KEY_ALLOW_SCREENSHOTS:Ljava/lang/String; = "allow_screenshots"

.field public static final KEY_DISABLE_AUDIO_DUCKING:Ljava/lang/String; = "disable_audio_ducking"

.field public static final KEY_DISABLE_DRC:Ljava/lang/String; = "disable_drc"

.field public static final KEY_DISABLE_QUIC:Ljava/lang/String; = "disable_quic"

.field public static final KEY_DISABLE_TELEMETRY:Ljava/lang/String; = "disable_telemetry"

.field public static final KEY_HIDE_AD_UI:Ljava/lang/String; = "hide_ad_ui"

.field public static final KEY_HIDE_MEALBAR_PROMOS:Ljava/lang/String; = "hide_mealbar_promos"

.field public static final KEY_OPT_NETWORK_QUIC:Ljava/lang/String; = "opt_network_quic"

.field public static final KEY_OPT_RAM_CACHE:Ljava/lang/String; = "opt_ram_cache"

.field public static final KEY_OPT_STARTUP_BATTERY:Ljava/lang/String; = "opt_startup_battery"

.field public static final KEY_SANITIZE_SHARES:Ljava/lang/String; = "sanitize_shares"

.field private static final PREFS_NAME:Ljava/lang/String; = "patchlab_music_prefs"

.field private static final TAG:Ljava/lang/String; = "PatchLabMusic"

.field private static volatile sLoggedInit:Z

.field private static volatile sPrefs:Landroid/content/SharedPreferences;


# direct methods
.method private constructor <init>()V
    .locals 0

    .line 28
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    return-void
.end method

.method public static effectiveDrcEnabled(Z)Z
    .locals 1

    .line 101
    invoke-static {}, Lapp/patchlab/music/PatchLabMusicPrefs;->isDisableDrc()Z

    move-result v0

    if-eqz v0, :cond_0

    const/4 p0, 0x0

    return p0

    .line 102
    :cond_0
    return p0
.end method

.method public static effectiveEnableQuic(Z)Z
    .locals 1

    .line 83
    invoke-static {}, Lapp/patchlab/music/PatchLabMusicPrefs;->isDisableQuic()Z

    move-result v0

    if-eqz v0, :cond_0

    const/4 p0, 0x0

    return p0

    .line 84
    :cond_0
    return p0
.end method

.method public static effectiveNetworkQualityEstimator(Z)Z
    .locals 1

    .line 88
    invoke-static {}, Lapp/patchlab/music/PatchLabMusicPrefs;->isOptNetworkQuic()Z

    move-result v0

    if-eqz v0, :cond_0

    const/4 p0, 0x0

    return p0

    .line 89
    :cond_0
    return p0
.end method

.method public static effectiveSurfaceSecure(Z)Z
    .locals 1

    .line 111
    invoke-static {}, Lapp/patchlab/music/PatchLabMusicPrefs;->isAllowScreenshots()Z

    move-result v0

    if-eqz v0, :cond_0

    const/4 p0, 0x0

    return p0

    .line 112
    :cond_0
    return p0
.end method

.method public static effectiveWillPauseWhenDucked(Z)Z
    .locals 1

    .line 106
    invoke-static {}, Lapp/patchlab/music/PatchLabMusicPrefs;->isDisableAudioDucking()Z

    move-result v0

    if-eqz v0, :cond_0

    const/4 p0, 0x0

    return p0

    .line 107
    :cond_0
    return p0
.end method

.method public static getBool(Ljava/lang/String;Z)Z
    .locals 1

    .line 53
    sget-object v0, Lapp/patchlab/music/PatchLabMusicPrefs;->sPrefs:Landroid/content/SharedPreferences;

    .line 54
    if-eqz v0, :cond_0

    invoke-interface {v0, p0, p1}, Landroid/content/SharedPreferences;->getBoolean(Ljava/lang/String;Z)Z

    move-result p1

    :cond_0
    return p1
.end method

.method public static hideAdView(Landroid/view/View;)V
    .locals 1

    .line 116
    if-eqz p0, :cond_0

    invoke-static {}, Lapp/patchlab/music/PatchLabMusicPrefs;->isHideAdUi()Z

    move-result v0

    if-eqz v0, :cond_0

    .line 117
    const/16 v0, 0x8

    invoke-virtual {p0, v0}, Landroid/view/View;->setVisibility(I)V

    .line 119
    :cond_0
    return-void
.end method

.method public static hideMealbarView(Landroid/view/View;)V
    .locals 1

    .line 122
    if-eqz p0, :cond_0

    invoke-static {}, Lapp/patchlab/music/PatchLabMusicPrefs;->isHideMealbarPromos()Z

    move-result v0

    if-eqz v0, :cond_0

    .line 123
    const/16 v0, 0x8

    invoke-virtual {p0, v0}, Landroid/view/View;->setVisibility(I)V

    .line 125
    :cond_0
    return-void
.end method

.method public static init(Landroid/content/Context;)V
    .locals 8

    .line 31
    if-nez p0, :cond_0

    return-void

    .line 32
    :cond_0
    sget-object v0, Lapp/patchlab/music/PatchLabMusicPrefs;->sPrefs:Landroid/content/SharedPreferences;

    if-nez v0, :cond_3

    .line 33
    const-class v0, Lapp/patchlab/music/PatchLabMusicPrefs;

    monitor-enter v0

    .line 34
    :try_start_0
    sget-object v1, Lapp/patchlab/music/PatchLabMusicPrefs;->sPrefs:Landroid/content/SharedPreferences;

    if-nez v1, :cond_2

    .line 35
    invoke-virtual {p0}, Landroid/content/Context;->getApplicationContext()Landroid/content/Context;

    move-result-object v1

    .line 36
    if-nez v1, :cond_1

    goto :goto_0

    :cond_1
    move-object p0, v1

    .line 37
    :goto_0
    const-string v1, "patchlab_music_prefs"

    const/4 v2, 0x0

    invoke-virtual {p0, v1, v2}, Landroid/content/Context;->getSharedPreferences(Ljava/lang/String;I)Landroid/content/SharedPreferences;

    move-result-object p0

    sput-object p0, Lapp/patchlab/music/PatchLabMusicPrefs;->sPrefs:Landroid/content/SharedPreferences;

    .line 39
    :cond_2
    monitor-exit v0

    goto :goto_1

    :catchall_0
    move-exception p0

    monitor-exit v0
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    throw p0

    .line 41
    :cond_3
    :goto_1
    sget-boolean p0, Lapp/patchlab/music/PatchLabMusicPrefs;->sLoggedInit:Z

    if-nez p0, :cond_4

    .line 42
    const/4 p0, 0x1

    sput-boolean p0, Lapp/patchlab/music/PatchLabMusicPrefs;->sLoggedInit:Z

    .line 43
    const-string p0, "PatchLabMusic"

    invoke-static {}, Lapp/patchlab/music/PatchLabMusicPrefs;->isOptRamCache()Z

    move-result v0

    .line 44
    invoke-static {}, Lapp/patchlab/music/PatchLabMusicPrefs;->isOptStartupBattery()Z

    move-result v1

    .line 45
    invoke-static {}, Lapp/patchlab/music/PatchLabMusicPrefs;->isDisableTelemetry()Z

    move-result v2

    .line 46
    invoke-static {}, Lapp/patchlab/music/PatchLabMusicPrefs;->isOptNetworkQuic()Z

    move-result v3

    .line 47
    invoke-static {}, Lapp/patchlab/music/PatchLabMusicPrefs;->isHideAdUi()Z

    move-result v4

    .line 48
    invoke-static {}, Lapp/patchlab/music/PatchLabMusicPrefs;->isDisableDrc()Z

    move-result v5

    new-instance v6, Ljava/lang/StringBuilder;

    invoke-direct {v6}, Ljava/lang/StringBuilder;-><init>()V

    const-string v7, "PatchLab Music runtime initialized (ramOpt="

    invoke-virtual {v6, v7}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v6

    invoke-virtual {v6, v0}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    move-result-object v0

    const-string v6, ", startupOpt="

    invoke-virtual {v0, v6}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v0

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    move-result-object v0

    const-string v1, ", noTelemetry="

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v0

    invoke-virtual {v0, v2}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    move-result-object v0

    const-string v1, ", netOpt="

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v0

    invoke-virtual {v0, v3}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    move-result-object v0

    const-string v1, ", hideAdUi="

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v0

    invoke-virtual {v0, v4}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    move-result-object v0

    const-string v1, ", noDrc="

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v0

    invoke-virtual {v0, v5}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    move-result-object v0

    const-string v1, ")"

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v0

    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v0

    .line 43
    invoke-static {p0, v0}, Landroid/util/Log;->i(Ljava/lang/String;Ljava/lang/String;)I

    .line 50
    :cond_4
    return-void
.end method

.method public static isAllowScreenshots()Z
    .locals 2

    .line 74
    const-string v0, "allow_screenshots"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/music/PatchLabMusicPrefs;->getBool(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static isBlockedQuicHintHost(Ljava/lang/String;)Z
    .locals 2

    .line 93
    const/4 v0, 0x0

    if-eqz p0, :cond_3

    invoke-static {}, Lapp/patchlab/music/PatchLabMusicPrefs;->isOptNetworkQuic()Z

    move-result v1

    if-nez v1, :cond_0

    goto :goto_0

    .line 94
    :cond_0
    sget-object v1, Ljava/util/Locale;->US:Ljava/util/Locale;

    invoke-virtual {p0, v1}, Ljava/lang/String;->toLowerCase(Ljava/util/Locale;)Ljava/lang/String;

    move-result-object p0

    .line 95
    const-string v1, "googleadservices.com"

    invoke-virtual {p0, v1}, Ljava/lang/String;->contains(Ljava/lang/CharSequence;)Z

    move-result v1

    if-nez v1, :cond_1

    .line 96
    const-string v1, "doubleclick.net"

    invoke-virtual {p0, v1}, Ljava/lang/String;->contains(Ljava/lang/CharSequence;)Z

    move-result v1

    if-nez v1, :cond_1

    .line 97
    const-string v1, "csi.gstatic.com"

    invoke-virtual {p0, v1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result p0

    if-eqz p0, :cond_2

    :cond_1
    const/4 v0, 0x1

    .line 95
    :cond_2
    return v0

    .line 93
    :cond_3
    :goto_0
    return v0
.end method

.method public static isDisableAudioDucking()Z
    .locals 2

    .line 73
    const-string v0, "disable_audio_ducking"

    const/4 v1, 0x0

    invoke-static {v0, v1}, Lapp/patchlab/music/PatchLabMusicPrefs;->getBool(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static isDisableDrc()Z
    .locals 2

    .line 72
    const-string v0, "disable_drc"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/music/PatchLabMusicPrefs;->getBool(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static isDisableQuic()Z
    .locals 2

    .line 69
    const-string v0, "disable_quic"

    const/4 v1, 0x0

    invoke-static {v0, v1}, Lapp/patchlab/music/PatchLabMusicPrefs;->getBool(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static isDisableTelemetry()Z
    .locals 2

    .line 66
    const-string v0, "disable_telemetry"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/music/PatchLabMusicPrefs;->getBool(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static isHideAdUi()Z
    .locals 2

    .line 70
    const-string v0, "hide_ad_ui"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/music/PatchLabMusicPrefs;->getBool(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static isHideMealbarPromos()Z
    .locals 2

    .line 71
    const-string v0, "hide_mealbar_promos"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/music/PatchLabMusicPrefs;->getBool(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static isOptNetworkQuic()Z
    .locals 2

    .line 68
    const-string v0, "opt_network_quic"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/music/PatchLabMusicPrefs;->getBool(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static isOptRamCache()Z
    .locals 2

    .line 64
    const-string v0, "opt_ram_cache"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/music/PatchLabMusicPrefs;->getBool(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static isOptStartupBattery()Z
    .locals 2

    .line 65
    const-string v0, "opt_startup_battery"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/music/PatchLabMusicPrefs;->getBool(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static isSanitizeShares()Z
    .locals 2

    .line 67
    const-string v0, "sanitize_shares"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/music/PatchLabMusicPrefs;->getBool(Ljava/lang/String;Z)Z

    move-result v0

    return v0
.end method

.method public static sanitizeCharSequence(Ljava/lang/CharSequence;)Ljava/lang/CharSequence;
    .locals 2

    .line 128
    if-nez p0, :cond_0

    const/4 p0, 0x0

    return-object p0

    .line 129
    :cond_0
    invoke-interface {p0}, Ljava/lang/CharSequence;->toString()Ljava/lang/String;

    move-result-object v0

    .line 130
    invoke-static {v0}, Lapp/patchlab/music/PatchLabMusicPrefs;->sanitizeShareText(Ljava/lang/String;)Ljava/lang/String;

    move-result-object v1

    .line 131
    invoke-virtual {v1, v0}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v0

    if-eqz v0, :cond_1

    goto :goto_0

    :cond_1
    move-object p0, v1

    :goto_0
    return-object p0
.end method

.method public static sanitizeShareText(Ljava/lang/String;)Ljava/lang/String;
    .locals 14

    .line 135
    invoke-static {}, Lapp/patchlab/music/PatchLabMusicPrefs;->isSanitizeShares()Z

    move-result v0

    if-eqz v0, :cond_d

    if-eqz p0, :cond_d

    invoke-virtual {p0}, Ljava/lang/String;->isEmpty()Z

    move-result v0

    if-eqz v0, :cond_0

    goto/16 :goto_9

    .line 136
    :cond_0
    const-string v0, "youtube.com/"

    invoke-virtual {p0, v0}, Ljava/lang/String;->contains(Ljava/lang/CharSequence;)Z

    move-result v1

    const-string v2, "youtu.be/"

    if-nez v1, :cond_1

    invoke-virtual {p0, v2}, Ljava/lang/String;->contains(Ljava/lang/CharSequence;)Z

    move-result v1

    if-nez v1, :cond_1

    return-object p0

    .line 137
    :cond_1
    new-instance v1, Ljava/lang/StringBuilder;

    invoke-virtual {p0}, Ljava/lang/String;->length()I

    move-result v3

    invoke-direct {v1, v3}, Ljava/lang/StringBuilder;-><init>(I)V

    .line 138
    invoke-virtual {p0}, Ljava/lang/String;->length()I

    move-result v3

    .line 139
    const/4 v4, 0x0

    move v5, v4

    .line 140
    :goto_0
    if-ge v5, v3, :cond_c

    .line 141
    const/16 v6, 0x3f

    invoke-virtual {p0, v6, v5}, Ljava/lang/String;->indexOf(II)I

    move-result v7

    .line 142
    if-gez v7, :cond_2

    .line 143
    invoke-virtual {v1, p0, v5, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/CharSequence;II)Ljava/lang/StringBuilder;

    .line 144
    goto/16 :goto_8

    .line 146
    :cond_2
    add-int/lit8 v8, v7, 0x1

    move v9, v8

    .line 147
    :goto_1
    if-ge v9, v3, :cond_3

    invoke-virtual {p0, v9}, Ljava/lang/String;->charAt(I)C

    move-result v10

    invoke-static {v10}, Ljava/lang/Character;->isWhitespace(C)Z

    move-result v10

    if-nez v10, :cond_3

    .line 148
    add-int/lit8 v9, v9, 0x1

    goto :goto_1

    .line 150
    :cond_3
    const-string v10, "http"

    invoke-virtual {p0, v10, v5}, Ljava/lang/String;->indexOf(Ljava/lang/String;I)I

    move-result v10

    .line 151
    if-lt v10, v5, :cond_4

    if-ge v10, v7, :cond_4

    goto :goto_2

    :cond_4
    move v10, v5

    .line 152
    :goto_2
    invoke-virtual {p0, v10, v7}, Ljava/lang/String;->substring(II)Ljava/lang/String;

    move-result-object v10

    .line 153
    invoke-virtual {v10, v0}, Ljava/lang/String;->contains(Ljava/lang/CharSequence;)Z

    move-result v11

    if-nez v11, :cond_5

    invoke-virtual {v10, v2}, Ljava/lang/String;->contains(Ljava/lang/CharSequence;)Z

    move-result v10

    if-nez v10, :cond_5

    .line 154
    invoke-virtual {v1, p0, v5, v9}, Ljava/lang/StringBuilder;->append(Ljava/lang/CharSequence;II)Ljava/lang/StringBuilder;

    .line 155
    nop

    .line 156
    goto :goto_7

    .line 158
    :cond_5
    invoke-virtual {v1, p0, v5, v7}, Ljava/lang/StringBuilder;->append(Ljava/lang/CharSequence;II)Ljava/lang/StringBuilder;

    .line 159
    invoke-virtual {p0, v8, v9}, Ljava/lang/String;->substring(II)Ljava/lang/String;

    move-result-object v5

    .line 160
    const-string v7, "&"

    invoke-virtual {v5, v7}, Ljava/lang/String;->split(Ljava/lang/String;)[Ljava/lang/String;

    move-result-object v5

    .line 161
    nop

    .line 162
    array-length v7, v5

    const/4 v8, 0x1

    move v10, v4

    :goto_3
    if-ge v10, v7, :cond_b

    aget-object v11, v5, v10

    .line 163
    invoke-virtual {v11}, Ljava/lang/String;->isEmpty()Z

    move-result v12

    if-eqz v12, :cond_6

    goto :goto_6

    .line 164
    :cond_6
    const/16 v12, 0x3d

    invoke-virtual {v11, v12}, Ljava/lang/String;->indexOf(I)I

    move-result v12

    .line 165
    if-ltz v12, :cond_7

    invoke-virtual {v11, v4, v12}, Ljava/lang/String;->substring(II)Ljava/lang/String;

    move-result-object v12

    goto :goto_4

    :cond_7
    move-object v12, v11

    .line 166
    :goto_4
    const-string v13, "si"

    invoke-virtual {v13, v12}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v13

    if-nez v13, :cond_a

    const-string v13, "pp"

    invoke-virtual {v13, v12}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v13

    if-nez v13, :cond_a

    const-string v13, "feature"

    invoke-virtual {v13, v12}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v13

    if-nez v13, :cond_a

    const-string v13, "utm_"

    invoke-virtual {v12, v13}, Ljava/lang/String;->startsWith(Ljava/lang/String;)Z

    move-result v12

    if-eqz v12, :cond_8

    .line 167
    goto :goto_6

    .line 169
    :cond_8
    if-eqz v8, :cond_9

    move v8, v6

    goto :goto_5

    :cond_9
    const/16 v8, 0x26

    :goto_5
    invoke-virtual {v1, v8}, Ljava/lang/StringBuilder;->append(C)Ljava/lang/StringBuilder;

    move-result-object v8

    invoke-virtual {v8, v11}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    .line 170
    move v8, v4

    .line 162
    :cond_a
    :goto_6
    add-int/lit8 v10, v10, 0x1

    goto :goto_3

    .line 172
    :cond_b
    nop

    .line 173
    nop

    .line 140
    :goto_7
    move v5, v9

    goto/16 :goto_0

    .line 174
    :cond_c
    :goto_8
    invoke-virtual {v1}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object p0

    return-object p0

    .line 135
    :cond_d
    :goto_9
    return-object p0
.end method

.method public static scaleGlideScreens(F)F
    .locals 2

    .line 77
    invoke-static {}, Lapp/patchlab/music/PatchLabMusicPrefs;->isOptRamCache()Z

    move-result v0

    if-nez v0, :cond_0

    return p0

    .line 78
    :cond_0
    const/high16 v0, 0x3f000000    # 0.5f

    mul-float/2addr p0, v0

    .line 79
    const/high16 v0, 0x3e800000    # 0.25f

    cmpg-float v1, p0, v0

    if-gez v1, :cond_1

    move p0, v0

    :cond_1
    return p0
.end method

.method public static setBool(Ljava/lang/String;Z)V
    .locals 1

    .line 58
    sget-object v0, Lapp/patchlab/music/PatchLabMusicPrefs;->sPrefs:Landroid/content/SharedPreferences;

    .line 59
    if-eqz v0, :cond_0

    .line 60
    invoke-interface {v0}, Landroid/content/SharedPreferences;->edit()Landroid/content/SharedPreferences${'$'}Editor;

    move-result-object v0

    invoke-interface {v0, p0, p1}, Landroid/content/SharedPreferences${'$'}Editor;->putBoolean(Ljava/lang/String;Z)Landroid/content/SharedPreferences${'$'}Editor;

    move-result-object p0

    invoke-interface {p0}, Landroid/content/SharedPreferences${'$'}Editor;->apply()V

    .line 62
    :cond_0
    return-void
.end method

.method public static unwrapRedirectUri(Landroid/net/Uri;)Landroid/net/Uri;
    .locals 3

    .line 178
    if-eqz p0, :cond_4

    invoke-static {}, Lapp/patchlab/music/PatchLabMusicPrefs;->isSanitizeShares()Z

    move-result v0

    if-nez v0, :cond_0

    goto :goto_0

    .line 180
    :cond_0
    :try_start_0
    invoke-virtual {p0}, Landroid/net/Uri;->getHost()Ljava/lang/String;

    move-result-object v0

    .line 181
    invoke-virtual {p0}, Landroid/net/Uri;->getPath()Ljava/lang/String;

    move-result-object v1

    .line 182
    if-eqz v0, :cond_3

    const-string v2, "/redirect"

    invoke-virtual {v2, v1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v1

    if-eqz v1, :cond_3

    .line 183
    sget-object v1, Ljava/util/Locale;->US:Ljava/util/Locale;

    invoke-virtual {v0, v1}, Ljava/lang/String;->toLowerCase(Ljava/util/Locale;)Ljava/lang/String;

    move-result-object v0

    .line 184
    const-string v1, "youtube.com"

    invoke-virtual {v0, v1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v1

    if-nez v1, :cond_1

    const-string v1, ".youtube.com"

    invoke-virtual {v0, v1}, Ljava/lang/String;->endsWith(Ljava/lang/String;)Z

    move-result v1

    if-nez v1, :cond_1

    const-string v1, "youtu.be"

    invoke-virtual {v0, v1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v1

    if-nez v1, :cond_1

    const-string v1, ".youtu.be"

    invoke-virtual {v0, v1}, Ljava/lang/String;->endsWith(Ljava/lang/String;)Z

    move-result v0

    if-eqz v0, :cond_3

    .line 185
    :cond_1
    const-string v0, "q"

    invoke-virtual {p0, v0}, Landroid/net/Uri;->getQueryParameter(Ljava/lang/String;)Ljava/lang/String;

    move-result-object v0

    .line 186
    if-eqz v0, :cond_3

    const-string v1, "http://"

    invoke-virtual {v0, v1}, Ljava/lang/String;->startsWith(Ljava/lang/String;)Z

    move-result v1

    if-nez v1, :cond_2

    const-string v1, "https://"

    invoke-virtual {v0, v1}, Ljava/lang/String;->startsWith(Ljava/lang/String;)Z

    move-result v1

    if-eqz v1, :cond_3

    .line 187
    :cond_2
    invoke-static {v0}, Landroid/net/Uri;->parse(Ljava/lang/String;)Landroid/net/Uri;

    move-result-object p0
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    return-object p0

    .line 191
    :catchall_0
    move-exception v0

    :cond_3
    nop

    .line 192
    return-object p0

    .line 178
    :cond_4
    :goto_0
    return-object p0
.end method
""".trimIndent()

internal fun patchLabMusicSettingsDex(): InputStream =
    assembleSmaliClassesToDex(SMALI_CLASS_0, SMALI_CLASS_1, SMALI_CLASS_2, SMALI_CLASS_3)
