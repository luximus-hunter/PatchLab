package app.morphe.patches.youtube.sponsorblock

import app.morphe.util.assembleSmaliClassesToDex
import java.io.InputStream

internal const val SPONSORBLOCK_HELPER_DESCRIPTOR = "Lapp/patchlab/sponsorblock/SponsorBlockHelper;"

private val SPONSORBLOCK_HELPER_SMALI = """
.class public final Lapp/patchlab/sponsorblock/SponsorBlockHelper;
.super Ljava/lang/Object;
.source "SponsorBlockHelper.java"

# interfaces
.implements Ljava/lang/Runnable;


# static fields
.field private static final CACHE:Ljava/util/concurrent/ConcurrentHashMap;
    .annotation system Ldalvik/annotation/Signature;
        value = {
            "Ljava/util/concurrent/ConcurrentHashMap<",
            "Ljava/lang/String;",
            "[J>;"
        }
    .end annotation
.end field

.field private static final EXECUTOR:Ljava/util/concurrent/ExecutorService;

.field private static final IN_FLIGHT:Ljava/util/concurrent/ConcurrentHashMap;
    .annotation system Ldalvik/annotation/Signature;
        value = {
            "Ljava/util/concurrent/ConcurrentHashMap<",
            "Ljava/lang/String;",
            "Ljava/lang/Boolean;",
            ">;"
        }
    .end annotation
.end field

.field private static final TAG:Ljava/lang/String; = "PatchLab-SB"

.field private static volatile lastSkipElapsed:J

.field private static volatile lastSkipEndMs:J

.field private static volatile lastVideoId:Ljava/lang/String;


# instance fields
.field private final mode:I

.field private final videoId:Ljava/lang/String;


# direct methods
.method static constructor <clinit>()V
    .registers 2

    .line 23
    new-instance v0, Ljava/util/concurrent/ConcurrentHashMap;

    invoke-direct {v0}, Ljava/util/concurrent/ConcurrentHashMap;-><init>()V

    sput-object v0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->CACHE:Ljava/util/concurrent/ConcurrentHashMap;

    .line 24
    new-instance v0, Ljava/util/concurrent/ConcurrentHashMap;

    invoke-direct {v0}, Ljava/util/concurrent/ConcurrentHashMap;-><init>()V

    sput-object v0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->IN_FLIGHT:Ljava/util/concurrent/ConcurrentHashMap;

    .line 25
    invoke-static {}, Ljava/util/concurrent/Executors;->newCachedThreadPool()Ljava/util/concurrent/ExecutorService;

    move-result-object v0

    sput-object v0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->EXECUTOR:Ljava/util/concurrent/ExecutorService;

    .line 28
    const-wide/16 v0, -0x1

    sput-wide v0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->lastSkipEndMs:J

    .line 29
    const-wide/16 v0, 0x0

    sput-wide v0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->lastSkipElapsed:J

    return-void
.end method

.method private constructor <init>(ILjava/lang/String;)V
    .registers 3

    .line 34
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    .line 35
    iput p1, p0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->mode:I

    .line 36
    iput-object p2, p0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->videoId:Ljava/lang/String;

    .line 37
    return-void
.end method

.method public static checkSkipMs(Ljava/lang/String;J)J
    .registers 19

    .line 120
    move-object/from16 v0, p0

    const-wide/16 v1, -0x1

    if-eqz v0, :cond_b6

    invoke-virtual/range {p0 .. p0}, Ljava/lang/String;->isEmpty()Z

    move-result v3

    if-nez v3, :cond_b6

    const-wide/16 v3, 0x0

    cmp-long v3, p1, v3

    if-gez v3, :cond_14

    goto/16 :goto_b6

    .line 121
    :cond_14
    const-string v3, "sb_enabled"

    const/4 v4, 0x1

    invoke-static {v3, v4}, Lapp/patchlab/settings/PatchLabPrefs;->isEnabled(Ljava/lang/String;Z)Z

    move-result v3

    if-nez v3, :cond_1e

    return-wide v1

    .line 122
    :cond_1e
    sget-object v3, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->CACHE:Ljava/util/concurrent/ConcurrentHashMap;

    invoke-virtual {v3, v0}, Ljava/util/concurrent/ConcurrentHashMap;->get(Ljava/lang/Object;)Ljava/lang/Object;

    move-result-object v3

    check-cast v3, [J

    .line 123
    if-nez v3, :cond_2c

    .line 124
    invoke-static/range {p0 .. p0}, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->prefetch(Ljava/lang/String;)V

    .line 125
    return-wide v1

    .line 127
    :cond_2c
    const/4 v5, 0x0

    move v6, v5

    :goto_2e
    add-int/lit8 v7, v6, 0x2

    array-length v8, v3

    if-ge v7, v8, :cond_b5

    .line 128
    aget-wide v8, v3, v6

    .line 129
    add-int/lit8 v10, v6, 0x1

    aget-wide v10, v3, v10

    .line 130
    aget-wide v12, v3, v7

    .line 131
    const-wide/16 v14, 0x1

    cmp-long v7, v12, v14

    if-eqz v7, :cond_57

    const-wide/16 v14, 0x2

    cmp-long v7, v12, v14

    if-nez v7, :cond_48

    goto :goto_57

    .line 133
    :cond_48
    const-wide/16 v14, 0x3

    cmp-long v7, v12, v14

    if-ltz v7, :cond_60

    .line 134
    const-string v7, "sb_intro_outro"

    invoke-static {v7, v5}, Lapp/patchlab/settings/PatchLabPrefs;->isEnabled(Ljava/lang/String;Z)Z

    move-result v7

    if-nez v7, :cond_60

    goto :goto_b1

    .line 132
    :cond_57
    :goto_57
    const-string v7, "sb_selfpromo"

    invoke-static {v7, v4}, Lapp/patchlab/settings/PatchLabPrefs;->isEnabled(Ljava/lang/String;Z)Z

    move-result v7

    if-nez v7, :cond_60

    goto :goto_b1

    .line 136
    :cond_60
    cmp-long v7, p1, v8

    if-ltz v7, :cond_b1

    const-wide/16 v7, 0x190

    sub-long v7, v10, v7

    cmp-long v7, p1, v7

    if-gez v7, :cond_b1

    .line 137
    invoke-static {}, Landroid/os/SystemClock;->elapsedRealtime()J

    move-result-wide v5

    .line 138
    sget-object v3, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->lastVideoId:Ljava/lang/String;

    invoke-virtual {v0, v3}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v3

    if-eqz v3, :cond_91

    sget-wide v7, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->lastSkipEndMs:J

    sub-long v7, v10, v7

    .line 139
    invoke-static {v7, v8}, Ljava/lang/Math;->abs(J)J

    move-result-wide v7

    const-wide/16 v12, 0x1f4

    cmp-long v3, v7, v12

    if-gez v3, :cond_91

    sget-wide v7, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->lastSkipElapsed:J

    sub-long v7, v5, v7

    const-wide/16 v12, 0x5dc

    cmp-long v3, v7, v12

    if-gez v3, :cond_91

    .line 141
    return-wide v1

    .line 143
    :cond_91
    sput-object v0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->lastVideoId:Ljava/lang/String;

    .line 144
    sput-wide v10, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->lastSkipEndMs:J

    .line 145
    sput-wide v5, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->lastSkipElapsed:J

    .line 146
    const-string v1, "sb_toast"

    invoke-static {v1, v4}, Lapp/patchlab/settings/PatchLabPrefs;->isEnabled(Ljava/lang/String;Z)Z

    move-result v1

    if-eqz v1, :cond_b0

    .line 147
    new-instance v1, Landroid/os/Handler;

    invoke-static {}, Landroid/os/Looper;->getMainLooper()Landroid/os/Looper;

    move-result-object v2

    invoke-direct {v1, v2}, Landroid/os/Handler;-><init>(Landroid/os/Looper;)V

    new-instance v2, Lapp/patchlab/sponsorblock/SponsorBlockHelper;

    invoke-direct {v2, v4, v0}, Lapp/patchlab/sponsorblock/SponsorBlockHelper;-><init>(ILjava/lang/String;)V

    invoke-virtual {v1, v2}, Landroid/os/Handler;->post(Ljava/lang/Runnable;)Z

    .line 149
    :cond_b0
    return-wide v10

    .line 127
    :cond_b1
    :goto_b1
    add-int/lit8 v6, v6, 0x3

    goto/16 :goto_2e

    .line 152
    :cond_b5
    return-wide v1

    .line 120
    :cond_b6
    :goto_b6
    return-wide v1
.end method

.method private static fetchBlocking(Ljava/lang/String;)V
    .registers 19

    .line 62
    move-object/from16 v1, p0

    const-string v0, "sponsor"

    const-string v2, "PatchLab-SB"

    .line 64
    const/4 v3, 0x0

    :try_start_7
    new-instance v4, Ljava/lang/StringBuilder;

    invoke-direct {v4}, Ljava/lang/StringBuilder;-><init>()V

    const-string v5, "https://sponsor.ajay.app/api/skipSegments?videoID="

    invoke-virtual {v4, v5}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v4

    invoke-virtual {v4, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v4

    const-string v5, "&categories=%5B%22sponsor%22,%22selfpromo%22,%22interaction%22,%22intro%22,%22outro%22,%22preview%22,%22music_offtopic%22%5D"

    invoke-virtual {v4, v5}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v4

    invoke-virtual {v4}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v4

    .line 66
    new-instance v5, Ljava/net/URL;

    invoke-direct {v5, v4}, Ljava/net/URL;-><init>(Ljava/lang/String;)V

    invoke-virtual {v5}, Ljava/net/URL;->openConnection()Ljava/net/URLConnection;

    move-result-object v4

    check-cast v4, Ljava/net/HttpURLConnection;
    :try_end_2b
    .catchall {:try_start_7 .. :try_end_2b} :catchall_147

    .line 67
    const/16 v3, 0xdac

    :try_start_2d
    invoke-virtual {v4, v3}, Ljava/net/HttpURLConnection;->setConnectTimeout(I)V

    .line 68
    const/16 v3, 0x1194

    invoke-virtual {v4, v3}, Ljava/net/HttpURLConnection;->setReadTimeout(I)V

    .line 69
    const-string v3, "User-Agent"

    const-string v5, "PatchLab/1.0"

    invoke-virtual {v4, v3, v5}, Ljava/net/HttpURLConnection;->setRequestProperty(Ljava/lang/String;Ljava/lang/String;)V

    .line 70
    invoke-virtual {v4}, Ljava/net/HttpURLConnection;->getResponseCode()I

    move-result v3

    .line 71
    const/16 v5, 0x194

    const/4 v6, 0x0

    if-ne v3, v5, :cond_57

    .line 72
    sget-object v0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->CACHE:Ljava/util/concurrent/ConcurrentHashMap;

    new-array v3, v6, [J

    invoke-virtual {v0, v1, v3}, Ljava/util/concurrent/ConcurrentHashMap;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
    :try_end_4c
    .catchall {:try_start_2d .. :try_end_4c} :catchall_144

    .line 114
    sget-object v0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->IN_FLIGHT:Ljava/util/concurrent/ConcurrentHashMap;

    invoke-virtual {v0, v1}, Ljava/util/concurrent/ConcurrentHashMap;->remove(Ljava/lang/Object;)Ljava/lang/Object;

    .line 115
    if-eqz v4, :cond_56

    invoke-virtual {v4}, Ljava/net/HttpURLConnection;->disconnect()V

    .line 73
    :cond_56
    return-void

    .line 75
    :cond_57
    const/16 v5, 0xc8

    if-eq v3, v5, :cond_86

    .line 76
    :try_start_5b
    new-instance v0, Ljava/lang/StringBuilder;

    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V

    const-string v5, "HTTP "

    invoke-virtual {v0, v5}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v0

    invoke-virtual {v0, v3}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    move-result-object v0

    const-string v3, " for "

    invoke-virtual {v0, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v0

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v0

    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v0

    invoke-static {v2, v0}, Landroid/util/Log;->w(Ljava/lang/String;Ljava/lang/String;)I
    :try_end_7b
    .catchall {:try_start_5b .. :try_end_7b} :catchall_144

    .line 114
    sget-object v0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->IN_FLIGHT:Ljava/util/concurrent/ConcurrentHashMap;

    invoke-virtual {v0, v1}, Ljava/util/concurrent/ConcurrentHashMap;->remove(Ljava/lang/Object;)Ljava/lang/Object;

    .line 115
    if-eqz v4, :cond_85

    invoke-virtual {v4}, Ljava/net/HttpURLConnection;->disconnect()V

    .line 77
    :cond_85
    return-void

    .line 79
    :cond_86
    :try_start_86
    new-instance v3, Ljava/io/BufferedReader;

    new-instance v5, Ljava/io/InputStreamReader;

    invoke-virtual {v4}, Ljava/net/HttpURLConnection;->getInputStream()Ljava/io/InputStream;

    move-result-object v7

    const-string v8, "UTF-8"

    invoke-direct {v5, v7, v8}, Ljava/io/InputStreamReader;-><init>(Ljava/io/InputStream;Ljava/lang/String;)V

    invoke-direct {v3, v5}, Ljava/io/BufferedReader;-><init>(Ljava/io/Reader;)V

    .line 80
    new-instance v5, Ljava/lang/StringBuilder;

    invoke-direct {v5}, Ljava/lang/StringBuilder;-><init>()V

    .line 82
    :goto_9b
    invoke-virtual {v3}, Ljava/io/BufferedReader;->readLine()Ljava/lang/String;

    move-result-object v7

    if-eqz v7, :cond_a5

    .line 83
    invoke-virtual {v5, v7}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    goto :goto_9b

    .line 85
    :cond_a5
    invoke-virtual {v3}, Ljava/io/BufferedReader;->close()V

    .line 86
    new-instance v3, Lorg/json/JSONArray;

    invoke-virtual {v5}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v5

    invoke-direct {v3, v5}, Lorg/json/JSONArray;-><init>(Ljava/lang/String;)V

    .line 87
    invoke-virtual {v3}, Lorg/json/JSONArray;->length()I

    move-result v5

    mul-int/lit8 v5, v5, 0x3

    new-array v7, v5, [J

    .line 88
    nop

    .line 89
    move v8, v6

    move v9, v8

    :goto_bc
    invoke-virtual {v3}, Lorg/json/JSONArray;->length()I

    move-result v10

    if-ge v8, v10, :cond_12b

    .line 90
    invoke-virtual {v3, v8}, Lorg/json/JSONArray;->getJSONObject(I)Lorg/json/JSONObject;

    move-result-object v10

    .line 91
    const-string v11, "segment"

    invoke-virtual {v10, v11}, Lorg/json/JSONObject;->optJSONArray(Ljava/lang/String;)Lorg/json/JSONArray;

    move-result-object v11

    .line 92
    if-eqz v11, :cond_127

    invoke-virtual {v11}, Lorg/json/JSONArray;->length()I

    move-result v12

    const/4 v13, 0x2

    if-ge v12, v13, :cond_d6

    goto :goto_127

    .line 93
    :cond_d6
    invoke-virtual {v11, v6}, Lorg/json/JSONArray;->getDouble(I)D

    move-result-wide v12

    const-wide v14, 0x408f400000000000L    # 1000.0

    mul-double/2addr v12, v14

    double-to-long v12, v12

    .line 94
    const/4 v6, 0x1

    invoke-virtual {v11, v6}, Lorg/json/JSONArray;->getDouble(I)D

    move-result-wide v16

    mul-double v14, v14, v16

    double-to-long v14, v14

    .line 95
    const-wide/16 v16, 0x1f4

    add-long v16, v12, v16

    cmp-long v6, v14, v16

    if-gtz v6, :cond_f2

    goto :goto_127

    .line 96
    :cond_f2
    const-string v6, "category"

    invoke-virtual {v10, v6, v0}, Lorg/json/JSONObject;->optString(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;

    move-result-object v6

    .line 97
    nop

    .line 98
    const-string v10, "selfpromo"

    invoke-virtual {v10, v6}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v10

    if-eqz v10, :cond_104

    const-wide/16 v10, 0x1

    goto :goto_11a

    .line 99
    :cond_104
    const-string v10, "interaction"

    invoke-virtual {v10, v6}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v10

    if-eqz v10, :cond_10f

    const-wide/16 v10, 0x2

    goto :goto_11a

    .line 100
    :cond_10f
    invoke-virtual {v0, v6}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v6

    if-nez v6, :cond_118

    const-wide/16 v10, 0x3

    goto :goto_11a

    :cond_118
    const-wide/16 v10, 0x0

    .line 101
    :goto_11a
    add-int/lit8 v6, v9, 0x1

    aput-wide v12, v7, v9

    .line 102
    add-int/lit8 v9, v6, 0x1

    aput-wide v14, v7, v6

    .line 103
    add-int/lit8 v6, v9, 0x1

    aput-wide v10, v7, v9

    move v9, v6

    .line 89
    :cond_127
    :goto_127
    add-int/lit8 v8, v8, 0x1

    const/4 v6, 0x0

    goto :goto_bc

    .line 105
    :cond_12b
    if-eq v9, v5, :cond_134

    .line 106
    new-array v0, v9, [J

    .line 107
    const/4 v3, 0x0

    invoke-static {v7, v3, v0, v3, v9}, Ljava/lang/System;->arraycopy(Ljava/lang/Object;ILjava/lang/Object;II)V

    .line 108
    move-object v7, v0

    .line 110
    :cond_134
    sget-object v0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->CACHE:Ljava/util/concurrent/ConcurrentHashMap;

    invoke-virtual {v0, v1, v7}, Ljava/util/concurrent/ConcurrentHashMap;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
    :try_end_139
    .catchall {:try_start_86 .. :try_end_139} :catchall_144

    .line 114
    sget-object v0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->IN_FLIGHT:Ljava/util/concurrent/ConcurrentHashMap;

    invoke-virtual {v0, v1}, Ljava/util/concurrent/ConcurrentHashMap;->remove(Ljava/lang/Object;)Ljava/lang/Object;

    .line 115
    if-eqz v4, :cond_176

    invoke-virtual {v4}, Ljava/net/HttpURLConnection;->disconnect()V

    goto :goto_176

    .line 111
    :catchall_144
    move-exception v0

    move-object v3, v4

    goto :goto_148

    :catchall_147
    move-exception v0

    .line 112
    :goto_148
    :try_start_148
    invoke-static {v0}, Ljava/lang/String;->valueOf(Ljava/lang/Object;)Ljava/lang/String;

    move-result-object v0

    new-instance v4, Ljava/lang/StringBuilder;

    invoke-direct {v4}, Ljava/lang/StringBuilder;-><init>()V

    const-string v5, "err for "

    invoke-virtual {v4, v5}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v4

    invoke-virtual {v4, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v4

    const-string v5, ": "

    invoke-virtual {v4, v5}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v4

    invoke-virtual {v4, v0}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v0

    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v0

    invoke-static {v2, v0}, Landroid/util/Log;->w(Ljava/lang/String;Ljava/lang/String;)I
    :try_end_16c
    .catchall {:try_start_148 .. :try_end_16c} :catchall_177

    .line 114
    sget-object v0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->IN_FLIGHT:Ljava/util/concurrent/ConcurrentHashMap;

    invoke-virtual {v0, v1}, Ljava/util/concurrent/ConcurrentHashMap;->remove(Ljava/lang/Object;)Ljava/lang/Object;

    .line 115
    if-eqz v3, :cond_176

    invoke-virtual {v3}, Ljava/net/HttpURLConnection;->disconnect()V

    .line 117
    :cond_176
    :goto_176
    return-void

    .line 114
    :catchall_177
    move-exception v0

    sget-object v2, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->IN_FLIGHT:Ljava/util/concurrent/ConcurrentHashMap;

    invoke-virtual {v2, v1}, Ljava/util/concurrent/ConcurrentHashMap;->remove(Ljava/lang/Object;)Ljava/lang/Object;

    .line 115
    if-eqz v3, :cond_182

    invoke-virtual {v3}, Ljava/net/HttpURLConnection;->disconnect()V

    .line 116
    :cond_182
    throw v0
.end method

.method public static prefetch(Ljava/lang/String;)V
    .registers 4

    .line 52
    if-eqz p0, :cond_3d

    invoke-virtual {p0}, Ljava/lang/String;->isEmpty()Z

    move-result v0

    if-eqz v0, :cond_9

    goto :goto_3d

    .line 53
    :cond_9
    const-string v0, "sb_enabled"

    const/4 v1, 0x1

    invoke-static {v0, v1}, Lapp/patchlab/settings/PatchLabPrefs;->isEnabled(Ljava/lang/String;Z)Z

    move-result v0

    if-nez v0, :cond_13

    return-void

    .line 54
    :cond_13
    sget-object v0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->CACHE:Ljava/util/concurrent/ConcurrentHashMap;

    invoke-virtual {v0, p0}, Ljava/util/concurrent/ConcurrentHashMap;->containsKey(Ljava/lang/Object;)Z

    move-result v1

    if-eqz v1, :cond_1c

    return-void

    .line 55
    :cond_1c
    invoke-virtual {v0}, Ljava/util/concurrent/ConcurrentHashMap;->size()I

    move-result v1

    const/16 v2, 0x40

    if-le v1, v2, :cond_27

    invoke-virtual {v0}, Ljava/util/concurrent/ConcurrentHashMap;->clear()V

    .line 56
    :cond_27
    sget-object v0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->IN_FLIGHT:Ljava/util/concurrent/ConcurrentHashMap;

    sget-object v1, Ljava/lang/Boolean;->TRUE:Ljava/lang/Boolean;

    invoke-virtual {v0, p0, v1}, Ljava/util/concurrent/ConcurrentHashMap;->putIfAbsent(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

    move-result-object v0

    if-nez v0, :cond_3c

    .line 57
    sget-object v0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->EXECUTOR:Ljava/util/concurrent/ExecutorService;

    new-instance v1, Lapp/patchlab/sponsorblock/SponsorBlockHelper;

    const/4 v2, 0x0

    invoke-direct {v1, v2, p0}, Lapp/patchlab/sponsorblock/SponsorBlockHelper;-><init>(ILjava/lang/String;)V

    invoke-interface {v0, v1}, Ljava/util/concurrent/ExecutorService;->execute(Ljava/lang/Runnable;)V

    .line 59
    :cond_3c
    return-void

    .line 52
    :cond_3d
    :goto_3d
    return-void
.end method


# virtual methods
.method public run()V
    .registers 4

    .line 41
    iget v0, p0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->mode:I

    const/4 v1, 0x1

    if-ne v0, v1, :cond_16

    .line 42
    invoke-static {}, Lapp/patchlab/settings/PatchLabPrefs;->getAppContext()Landroid/content/Context;

    move-result-object v0

    .line 43
    if-eqz v0, :cond_15

    .line 44
    const-string v1, "SponsorBlock: segmento omitido"

    const/4 v2, 0x0

    invoke-static {v0, v1, v2}, Landroid/widget/Toast;->makeText(Landroid/content/Context;Ljava/lang/CharSequence;I)Landroid/widget/Toast;

    move-result-object v0

    invoke-virtual {v0}, Landroid/widget/Toast;->show()V

    .line 46
    :cond_15
    return-void

    .line 48
    :cond_16
    iget-object v0, p0, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->videoId:Ljava/lang/String;

    invoke-static {v0}, Lapp/patchlab/sponsorblock/SponsorBlockHelper;->fetchBlocking(Ljava/lang/String;)V

    .line 49
    return-void
.end method
""".trimIndent()

internal fun sponsorBlockHelperDex(): InputStream =
    assembleSmaliClassesToDex(SPONSORBLOCK_HELPER_SMALI)
