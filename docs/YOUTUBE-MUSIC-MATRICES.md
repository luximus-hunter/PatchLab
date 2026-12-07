# Matrices de Compatibilidad, Dependencias y Conflictos — PatchLab YouTube Music

## 1. Matriz de Compatibilidad
- **Aplicación:** YouTube Music (`com.google.android.apps.youtube.music`)
- **Versión objetivo verificada:** `9.47.53` (`versionCode = 94753240`, `minSdk = 32`, `arm64-v8a`)
- **Firmas oficiales admitidas:** `6a2f65ec694a6a632acdcb5080912a565f903d4b8d83f0eb8e44fbdf2660d8e1` (API 33+) y `a2a1ad7ba7f41dfca4514e2afeb90691719af6d0fdbed4b09bbf0ed897701ceb` (API 24–32)
- **Compatibilidad Morphe:** `morphe-patcher 2.4.0`, `Morphe Manager >= 2.6.0`, `morphe-desktop 2.6.3`
- **Impacto sobre apps previas de PatchLab (Ditu, Obsidian, TV Colombia Play, ViX, YouTube):** **0 regresiones** (`ExtensionSmaliCheckKt` pasa `10/10` extensiones).

## 2. Matriz de Dependencias y Estado de Pruebas

| ID | Parche | Categoría | Default | Dependencias | Prueba Individual | Prueba Combinada |
|---|---|---|---:|---|---|---|
| `patchlab-music-settings` | **PatchLab Music settings** | Misc | `True` | None | **PASS** | **PASS (standalone + combined + live init 3/3)** |
| `optimize-memory-cache` | **Optimize memory and image cache** | Performance | `True` | PatchLab Music settings | **PASS** | **PASS (-2.7 MB PSS / -5.6 MB RSS in A/B)** |
| `optimize-startup-battery` | **Optimize startup, CPU, and battery** | Performance | `True` | PatchLab Music settings | **PASS** | **PASS (-67 ms / -9.4% cold start median)** |
| `disable-analytics-telemetry` | **Disable analytics and telemetry** | Privacy | `True` | PatchLab Music settings | **PASS** | **PASS (AD_ID stripped, -38.7%..80% telemetry logs)** |
| `optimize-network-quic` | **Optimize network and QUIC** | Network | `True` | PatchLab Music settings | **PASS** | **PASS (SDK verified + live boot)** |
| `hide-ads-promo-ui` | **Hide ads and promotional UI** | Ads | `True` | PatchLab Music settings | **PASS** | **PASS (SDK verified, 0 DRM/auth changes)** |
| `disable-drc-audio` | **Disable DRC audio compression** | Audio | `True` | PatchLab Music settings | **PASS** | **PASS (SDK verified + live boot)** |
| `disable-audio-ducking` | **Disable audio ducking pause** | Audio | `False` | PatchLab Music settings | **PASS** | **PASS (standalone + combined)** |
| `allow-screenshots` | **Allow screenshots and screen recording** | Interaction | `True` | PatchLab Music settings | **PASS** | **PASS (live screencap verified)** |
| `change-package-name` | **Change package name** | Misc | `True` | None | **PASS** | **PASS (coexistence with official YTM verified)** |

## 3. Matriz de Conflictos
- **Conflictos internos entre los 10 parches PatchLab Music:** **Ninguno** (`10/10` aplicados simultáneamente con `--validate --verify-with-sdk`, `37,492` clases verificadas en `8` archivos DEX).
- **Conflictos conocidos con `MorpheApp/morphe-patches` si se combinan ambos bundles:**
  - `Change package name` ↔ Morphe `GmsCore support` (ambos renombran el paquete; usar solo uno).
  - `Disable DRC audio compression` ↔ Morphe `Disable DRC audio` (mismo campo `isDrcEnabled`; evitar activar ambos).
  - `Optimize network and QUIC` ↔ Morphe `Disable QUIC protocol` (ambos tocan `enableQuic`; elegir uno).
  - `Disable audio ducking pause` ↔ Morphe `Disable audio ducking` (ambos modifican `AudioFocusRequest`; elegir uno).
