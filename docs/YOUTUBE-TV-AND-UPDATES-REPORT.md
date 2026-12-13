# PatchLab App Updates & YouTube for Android TV 8.05.300 — Verification Report

- **Date:** 2026-12-13
- **Build Environment:** Local VPS (Ubuntu 24.04 x86_64, OpenJDK 21, Android SDK 35 / build-tools 35.0.0, Kotlin 2.5.0, Morphe CLI 2.7.0)
- **Active Limrun Instances After Runs:** **0**

## 1. Updated Target Compatibility & Fixes

| App | Package | Target Version | Version Code | Min SDK | Patches Applied | Signature (`apksigner`) |
|---|---|---|---:|---:|---:|---|
| **YouTube** | `com.google.android.youtube` | `21.49.128` | `1561319616` | 29 | 25/25 default (29/29 all) | Verified (minSdk 29) |
| **YouTube Music** | `com.google.android.apps.youtube.music` | `9.50.51` | `95051240` | 29 | 15/15 default (16/16 all) | Verified (minSdk 29) |
| **YouTube for Android TV** | `com.google.android.youtube.tv` | `8.05.300` | `805300320` | 29 | 12/12 default | Verified (minSdk 29) |

### Key Compatibility Fix (YouTube Music 9.50.51)
- In YouTube Music `9.50.51`, `LogSamplerImpl` added `c()Z`, shifting the coordinated-sampling trigger method from `c()V` to `d()V`.
- Updated `MusicLogSamplerTriggerFingerprint` in `DisableAnalyticsAndTelemetryPatch.kt` to match by `methodCall(definingClass = "...LogSamplerImpl;", name = "nativeTriggerCoordination")` with `returnType = "V"` and `parameters = emptyList()`, ensuring compatibility across `9.47.53`, `9.50.51`, and future versions.

## 2. New App Support: YouTube for Android TV 8.05.300 (`com.google.android.youtube.tv`)

YouTube for Android TV `8.05.300` runs **Chrobalt** (`libchrobalt.so`, Chromium Content Shell + Starboard JNI) loading `https://www.youtube.com/tv`.

### Implemented Patches (12)
1. **PatchLab TV core & settings** (`Settings`) — Native DEX extension (`patchlab-youtubetv-ext.dex`), `window.PatchLabTV` bridge registered via `JavascriptInjectorImpl`, `WebContentsObserverProxy` lifecycle injection hooks, and native D-Pad `PatchLabTvSettingsDialog` bound to `MENU`/`SETTINGS`/`INFO`/`PROG_BLUE`/`F12` keys.
2. **Remove ads** (`Ads`) — Innertube JSON ad stripping (`adPlacements`, `playerAds`, `adSlots`, `tvMastheadRenderer`, `adSlotRenderer`, etc.) + active video ad-skip failsafe.
3. **SponsorBlock** (`SponsorBlock`) — Native CORS-free HTTPS lookups to `sponsor.ajay.app` with LRU cache, automatic segment skipping, and TV HUD toast notifications.
4. **Return YouTube Dislike** (`Interaction`) — Native CORS-free HTTPS lookups to `returnyoutubedislikeapi.com` injecting formatted dislike counts onto TV Dislike buttons.
5. **Hide Shorts and promos** (`Layout`) — Strips YouTube Premium upsells, mealbars, and surveys; adds toggle to hide Shorts shelves and navigation entry.
6. **Background playback** (`Playback`) — Prevents Chrobalt `shouldFreezeOnBackground`, `CobaltActivity.onPause` blur dispatch, and `Shell.onActivityVisible(false)` hidden visibility transitions.
7. **Skip startup splash screen** (`Performance`) — Removes `Shell_loadSplashScreenWebContents` invocation and sets `cobalt.ENABLE_SPLASH_SCREEN=false`.
8. **Optimize performance and memory** (`Performance`) — Hooks `MainActivity.getJavaSwitches()` to enable QUIC, mmap font cache, 64 MB HTTP cache, faster resource loading, and aggressive memory eviction.
9. **Disable analytics and telemetry** (`Privacy`) — Blocks `AdvertisingId.refresh()`, suppresses `CrashAnnotatorImplFirstParty` native annotations, strips `AD_ID`, sets `android.net.http.EnableTelemetry=false`, and disables `LifeboatReceiver` & `PhenotypeUpdateBackgroundBroadcastReceiver`.
10. **Allow screenshots and screen recording** (`Interaction`) — Clears secure mode on `VideoSurfaceView`.
11. **Allow install on phones and tablets** (`Misc`) — Sets `android.software.leanback` `required="false"`.
12. **Change package name** (`Misc`) — Side-by-side install under `app.patchlab.android.youtube.tv` with updated permissions, `taskAffinity`, and process names.

## 3. Verification Results (Limrun Android 15 + Bytecode + V8)

### YouTube 21.49.128 (`app.patchlab.android.youtube`) — Limrun Android 15 (SDK 35)
- **Install:** PASS (`Success`, `AD_ID` stripped)
- **Cold Start:** `516 ms` · **PSS Memory:** `471,537 KB`
- **Live Video Watch (`jNQXAC9IVRw`):** PASS — Zero ads, Return YouTube Dislike live (`20,182,629` likes / `453,551` dislikes), MicroG-RE + SpoofVideoStreams working, **0 fatal crashes**.

### YouTube Music 9.50.51 (`app.patchlab.android.apps.youtube.music`) — Limrun Android 15 (SDK 35)
- **Install:** PASS (`Success`, `AD_ID` stripped)
- **Cold Start:** `341 ms` · **PSS Memory:** `296,171 KB`
- **Live Verification:** PASS — MicroG-RE `gservices` OK, `PatchLabMusic` runtime initialized, floating **AI DJ** pill rendered and interactive AI DJ console sheet opened cleanly, **0 fatal crashes**.

### YouTube for Android TV 8.05.300 (`app.patchlab.android.youtube.tv`)
- **Morphe Patching & Bytecode Audit:** PASS — 12/12 patches applied, `apksigner` verified, all 9 `PatchLabTvPrefs` feature gates confirmed `const/4 v0, 1`, all Chrobalt hooks (`Shell`, `WebContentsObserverProxy`, `CobaltActivity`, `MainActivity`, `AdvertisingId`, `VideoSurfaceView`) verified via `dexdump`, `AD_ID` removed, `leanback` marked optional.
- **V8 Runtime Integration Test (`PatchLabTvScript`):** PASS — Idempotent injection, `adPlacements`/`playerAds`/`adSlots`/`tvMastheadRenderer`/`mealbarPromoRenderer`/`reelShelfRenderer` stripped (`6` ads blocked), SponsorBlock auto-skip (`15s -> 45s`), playback rate (`1.5x`), RYD badge (`453.6K`), TV HUD toast verified.
- **Limrun Android 15 Live Extension Harness:** PASS — `PatchLabTvSettingsDialog` rendered on Android 15 via `KEYCODE_MENU`, D-Pad toggle verified (`ON -> OFF -> ON`), Chrobalt switches applied, live Android 15 HTTPS calls to SponsorBlock & RYD succeeded with **0 HTTP errors** and **0 fatal crashes**.
- **Emulator ABI Limitation:** Google distributes YouTube for Android TV `8.05.300` as 32-bit `armeabi-v7a` only, while Limrun cloud Android 14/15 instances are 64-bit-only (`limdroid_x86_64_only`, `abilist=x86_64,arm64-v8a`, `abilist32=""`). Full native `libchrobalt.so` runtime execution therefore requires a physical Android TV or `armeabi-v7a`-capable Android device.
