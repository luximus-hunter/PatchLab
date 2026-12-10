# Patches

> Generated from `patches-list.json` — **v1.0.0-dev.1** (`dev`) · **6 patches** across **1 apps** · back to [README](README.md)

---

## YouTube (com.google.android.youtube)

**Supported versions:** `experimental 21.47.483` `experimental 21.46.524` `experimental 21.45.90` `21.35.448` `21.30.216` `21.28.208` `21.23.492` `20.26.46`

| Patch | Details |
|---|---|
| **CPU and battery optimization** | Optimizes YouTube startup, rendering overhead, and background wakeups via the centralized PatchLab Performance Engine profiles while preserving notifications and playback stability. |
| **Memory optimization** | Scales YouTube's Glide image memory cache and bitmap pool budgets according to the active PatchLab performance profile (Balanced default) and handles Android onTrimMemory events to lower RAM usage. |
| **Network optimization** | Adds configurable QUIC control on YouTube's CronetEngine, strips ad/telemetry QUIC preconnect hints, and monitors connectivity transitions via PatchLab Performance Engine. |
| **Optimisations** | Adds an Optimisations screen to Morphe's YouTube settings, with switches for CPU and battery, memory, network and Smart Buffer. Requires Morphe's settings patch. |
| **PatchLab runtime** | Runtime support for PatchLab's YouTube patches. Required by Optimisations. |
| **Smart Buffer** | Configures adaptive ExoPlayer LoadControl buffer budgets independently for Wi-Fi and Mobile Data to reduce rebuffering on unstable connections while bounding memory usage. |

---
