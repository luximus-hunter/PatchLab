# PatchLab YouTube Music — Informe de Entrega (`v0.20` GmsCore + Estabilidad + Puente AI DJ)

- **Rama / Estado:** `fix/youtube-music-gmscore-stability` — **Candidata verificada con MicroG-RE 7.5.0 en Limrun Android 15 (SDK 35)**
- **Correcciones críticas frente a `v0.19.0` (que se cerraba en dispositivos reales sin root):**
  1. **Implementado `GmsCore support` (MicroG-RE):** Redirección completa de `com.google.android.gms` / `gsf` / `c2dm` hacia `app.revanced.android.gms`, spoof de paquete y certificado SHA-1 (`afb0fed5eeaebdd86f56a97742f4b6b33ef59875`), bypass de `GooglePlayUtility`/`ServiceCheck`/`AccountHasCapabilities`, verificación activa de MicroG-RE al abrir `MusicActivity.onCreate` y headers GNP.
  2. **Implementado `Stability and startup fixes`:** Protección contra `NullPointerException` en `ConcurrentMap.putAll` al cargar flags de `ContentProvider` (`Llsn;->e`, crítico con MicroG-RE) y protección contra bucles de layout Litho (`ComponentTree`).
  3. **Corregido clobber de registro en `Hide ads and promotional UI`:** `AdCountdownTextView.<init>` sobrescribía `v0` (`this`) con `0` antes de `return-void`; ahora el hook se inyecta justo tras `super.<init>`.
  4. **Corregido clobber de `enableHttp2` en `Optimize network and QUIC`:** Se preserva `const/4 v5, 0x1` tras `enableQuic` para que desactivar QUIC nunca desactive HTTP/2.
  5. **Corregido fallback de `FileProvider` en `Change package name`:** Actualizado el fallback `com.google.android.youtube.fileprovider` en `Laeja;.u` y `Lnnl;.g`.
  6. **Unificado `AndroidManifest.xml` a `resourceXml(...)`:** Eliminada la mezcla de `document("AndroidManifest.xml")` con `resourceXml("AndroidManifest.xml")` e inicialización de `PatchLabMusicPrefs` movida de `attachBaseContext` a `onCreate`.
  7. **Preparado `AI DJ MediaSession bridge`:** Puente pasivo y seguro (con `try/catch` total, 0 llamadas de red, desactivado por defecto en **Ajustes → PatchLab Music**) que captura `MediaSession.setMetadata`/`setPlaybackState` (`Lfg;->k/l`) y ofrece helper de `AudioFocus` (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`) listo para Etapa 2.

## Artefactos Verificados (`v0.20`) y Hashes SHA-256

| Artefacto | Ubicación en Google Drive (`MUSIC PRO`) | Tamaño | SHA-256 |
|---|---|---:|---|
| **APKM Original (intacto)** | `YT music 9.47.53.apkm` | `42,111,191 B` | `364a683bf2bb245be646df7794c9375aea0eba3dbaa84952deb378f655e3da6d` |
| **Bundle Morphe `.mpp` (`v0.20`)** | `07_Builds/patches-0.20.0-ytm.mpp` | `1,390,576 B` | `a882d295c4787c9e5ea2b89f81b6eaf4edb34227fc46f8d94d6d062f612572f5` |
| **APK Parcheado con MicroG-RE (`v0.20`)** | `07_Builds/ytm_9.47.53_patchlab_v20_gmscore.apk` | Ver Drive | `852496f0b705422722330c92796dfaefa64ef2d79686b1a05ea8722ddb3d963d` |

## Verificación Real en Vivo (Limrun Android 15 + MicroG-RE 7.5.0)
- **Instancia:** `android_assa_01m98vzkyqenh937dj1sth7ag9` (eliminada al concluir; `0` activas).
- **Instalación:** `MicroG-RE 7.5.0` + `ytm_9.47.53_patchlab_v20_gmscore.apk` instalados limpiamente.
- **Arranque en frío (x3, 12s cada corrida):** `572 ms`, `153 ms`, `590 ms`; proceso vivo `3/3` + vivo tras tocar `Device files only`.
- **Integración MicroG-RE comprobada en logcat real:** `MicroG-RE OK: el provider gservices responde` (`3/3`), `GOOGLE_AUTH_AANG`, `CAST_API`, `GmsGcmRegister` y `MOBSTORE_FILE` enlazados a `app.revanced.android.gms`.
- **Estabilidad:** `0` `FATAL EXCEPTION`, `0` ANR, `0` `VerifyError`.

## Requisitos para Instalar en Dispositivo Físico (Sin Root)
1. Instalar **MicroG-RE** (`https://github.com/MorpheApp/MicroG-RE/releases/latest`), añadir tu cuenta Google y desactivar la optimización de batería para MicroG-RE.
2. Parchear `YT music 9.47.53.apkm` en **Morphe Manager (`>= 2.6.0`)** usando el nuevo `.mpp` (asegurando **GmsCore support** y **Stability and startup fixes** activos) o instalar `07_Builds/ytm_9.47.53_patchlab_v20_gmscore.apk`.
