# Matrices de Compatibilidad, Dependencias y Conflictos — PatchLab YouTube Music (`v0.20`)

## 1. Matriz de Compatibilidad
- **Aplicación:** YouTube Music (`com.google.android.apps.youtube.music`)
- **Versión objetivo verificada:** `9.47.53` (`versionCode = 94753240`, `minSdk = 32`, `arm64-v8a`)
- **Firmas oficiales admitidas:** `6a2f65ec694a6a632acdcb5080912a565f903d4b8d83f0eb8e44fbdf2660d8e1` (API 33+) y `a2a1ad7ba7f41dfca4514e2afeb90691719af6d0fdbed4b09bbf0ed897701ceb` (API 24–32)
- **Soporte MicroG-RE (GmsCore):** Requerido en instalaciones sin root (`app.revanced.android.gms`, SHA-1 spoofed `afb0fed5eeaebdd86f56a97742f4b6b33ef59875`)
- **Compatibilidad Morphe:** `morphe-patcher 2.4.0`, `Morphe Manager >= 2.6.0`, `morphe-desktop 2.6.3`
- **Impacto sobre apps previas de PatchLab (Ditu, Obsidian, TV Colombia Play, ViX, YouTube):** **0 regresiones** (`ExtensionSmaliCheckKt` pasa `10/10` extensiones; YouTube Music extension `12,948 B`).

## 2. Matriz de Parches (`13`), Dependencias y Estado de Pruebas

| Parche | Categoría | Default | Dependencias | Prueba Individual | Prueba Combinada + Limrun MicroG-RE |
|---|---|---:|---|---|---|
| **GmsCore support** | Misc | `True` *(REQUIRED non-root)* | None | **PASS** | **PASS (`MicroG-RE 7.5.0` OK 3/3, `GOOGLE_AUTH_AANG` + `CAST_API` + `GmsGcmRegister` activos)** |
| **Stability and startup fixes** | Misc | `True` | None | **PASS** | **PASS (`ContentProviderPutAll` null-map + Litho loop; 0 crashes en 3/3 arranques)** |
| **Change package name** | Misc | `True` | None | **PASS** | **PASS (paquete paralelo + fallback `.fileprovider` corregido)** |
| **PatchLab Music settings** | Misc | `True` | None | **PASS** | **PASS (`onCreate` init seguro + extensión DEX 12,948 B)** |
| **AI DJ MediaSession bridge** | Interaction | `True` *(toggle off por defecto)* | PatchLab Music settings | **PASS** | **PASS (`Lfg;->k/l` `setMetadata`/`setPlaybackState` + `AudioFocus` ducking, 0 red)** |
| **Optimize memory and image cache** | Performance | `True` | PatchLab Music settings | **PASS** | **PASS (SDK verified + live boot)** |
| **Optimize startup, CPU, and battery** | Performance | `True` | PatchLab Music settings | **PASS** | **PASS (`resourceXml` binary AXML + Primes sidecar omitido)** |
| **Disable analytics and telemetry** | Privacy | `True` | PatchLab Music settings | **PASS** | **PASS (`resourceXml` binary AXML, `AD_ID` eliminado)** |
| **Optimize network and QUIC** | Network | `True` | PatchLab Music settings | **PASS** | **PASS (HTTP/2 preservado al desactivar QUIC)** |
| **Hide ads and promotional UI** | Ads | `True` | PatchLab Music settings | **PASS** | **PASS (`AdCountdownTextView` register clobber corregido, 0 cambios DRM/auth)** |
| **Disable DRC audio compression** | Audio | `True` | PatchLab Music settings | **PASS** | **PASS (SDK verified + live boot)** |
| **Disable audio ducking pause** | Audio | `False` | PatchLab Music settings | **PASS** | **PASS (standalone + all-13 SDK verified)** |
| **Allow screenshots and screen recording** | Interaction | `True` | PatchLab Music settings | **PASS** | **PASS (live screencap verified)** |

## 3. Matriz de Conflictos
- **Conflictos internos entre los 13 parches PatchLab Music:** **Ninguno** (`13/13` verificados con `--validate --verify-with-sdk`, `37,493` clases en `8` DEX).
- **Conflictos conocidos si se combina con `MorpheApp/morphe-patches`:** No activar duplicados de `GmsCore support`, `Change package name`, `Disable DRC audio`, `Disable QUIC protocol` ni `Disable audio ducking`.
