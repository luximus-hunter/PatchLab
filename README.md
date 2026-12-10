<p align="center">
  <img src=".github/assets/patchlab-banner.svg" alt="PatchLab — community patches for a more personal app experience" width="100%">
</p>

<p align="center">
  <a href="https://github.com/luximus-hunter/PatchLab/releases/latest"><img src="https://img.shields.io/github/v/release/luximus-hunter/PatchLab?label=release&color=746bff" alt="Latest release"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-4388c7" alt="License: GPL-3.0"></a>
  <img src="https://img.shields.io/badge/platform-Android-3bba81" alt="Platform: Android">
  <img src="https://img.shields.io/badge/works%20with-Morphe-26a99b" alt="Works with Morphe">
</p>

<p align="center">
  <strong>One collection. More ways to make your apps your own.</strong><br>
  Community patches for privacy, personalization, and a less cluttered experience.
</p>

<p align="center">
  <a href="https://morphe.software/add-source?github=luximus-hunter%2FPatchLab"><img src="https://img.shields.io/badge/Add%20to-Morphe-7769ff?style=for-the-badge" alt="Add PatchLab to Morphe"></a>
  &nbsp;
  <a href="https://github.com/luximus-hunter/PatchLab/releases/latest"><img src="https://img.shields.io/badge/View%20latest-release-26364e?style=for-the-badge" alt="View the latest release"></a>
</p>

## What is PatchLab?

PatchLab brings community patches for different Android apps together in a single bundle. Depending on the app, patches can reduce ads and tracking, adjust the interface, or add convenient options. Choose the patches you want in Morphe Manager.

PatchLab is an independent community project. It is not affiliated with Morphe or the developers of the supported apps.

## Supported apps

The list below is generated from the current release and will grow as new apps and patches are added.

<!-- PATCHES_START -->
> **[v1.0.0-dev.2](https://github.com/luximus-hunter/PatchLab/releases/tag/v1.0.0-dev.2)**&nbsp;&nbsp;&middot;&nbsp;&nbsp;`dev`&nbsp;&nbsp;&middot;&nbsp;&nbsp;**6 patches** across **1 apps**&nbsp;&nbsp;&middot;&nbsp;&nbsp;[Full details](PATCHES.md)

| # | App | Patches | Version | Package |
|---|---|---|---|---|
| 1 | [**YouTube**](PATCHES.md#youtube-comgoogleandroidyoutube) | 6 | `experimental 21.47.483`, `experimental 21.46.524`, `experimental 21.45.90`, `21.35.448`, `21.30.216`, `21.28.208`, `21.23.492`, `20.26.46` | [`com.google.android.youtube`](https://play.google.com/store/apps/details?id=com.google.android.youtube) |
<!-- PATCHES_END -->

Each patch is intended for the versions and original signing certificates listed in its compatibility details. Other versions or distributions may not work.

## Get started

1. Install **Morphe Manager 2.6.0 or newer**.
2. Tap **Add to Morphe** above, or add this repository under **Sources**:

   `https://github.com/luximus-hunter/PatchLab`

3. Choose a compatible, original APK or XAPK obtained through authorized means.
4. Select your patches and build the patched app on your device.

[Browse all patches and compatibility details](PATCHES.md) · [Download the latest bundle](https://github.com/luximus-hunter/PatchLab/releases/latest)

> Patches change app behavior on the client; they do not grant paid subscriptions or DRM licenses. Ads embedded in a broadcast may remain, and protected video surfaces can still block screenshots.

## Build from source

You need JDK 21, the Android SDK, and the Morphe dependencies used by this project, including `morphe-patcher` 2.4.0.

```bash
./gradlew :patches:buildAndroid :patches:generatePatchesList --no-daemon
```

The Android build produces the `.mpp` bundle. Releases and the patch list are generated automatically through GitHub Actions.

## License

[GPL-3.0](LICENSE), with the additional terms and upstream notices in [NOTICE](NOTICE). PatchLab does not distribute app APKs or XAPKs.
