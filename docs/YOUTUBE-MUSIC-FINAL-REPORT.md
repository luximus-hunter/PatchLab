# PatchLab YouTube Music — Informe Final de Entrega y Guía de Instalación

- **Estado de versión:** **CANDIDATA VERIFICADA (`v0.19.0-ytm` / rama `feature/youtube-music-optimization`)**
  > Se clasifica honestamente como **Candidata** (y no Estable definitiva) hasta completar en dispositivo físico con cuenta de prueba autorizada las pruebas de reproducción streaming prolongada (15m–8h), Bluetooth y acceso autenticado a la pantalla de Ajustes.

## Artefactos Entregados y Hashes SHA-256

| Artefacto | Ubicación en Google Drive | Tamaño (bytes) | SHA-256 |
|---|---|---:|---|
| **APKM Original (intacto)** | `YT music 9.47.53.apkm` | `42,111,191` | `364a683bf2bb245be646df7794c9375aea0eba3dbaa84952deb378f655e3da6d` |
| **`base.apk` Original** | Dentro de `YT music 9.47.53.apkm` | `82,065,537` | `a83939f26db271e156a0d32ecbbdd8c6938c08a5a58a4239f88327d610794b3e` |
| **Bundle Morphe `.mpp`** | `07_Builds/patches-0.19.0-ytm.mpp` | `1,447,310` | `daaf771b67bf15412e5e9533e4e58a46b9dbc1d8cc472ff08ee357abe7dc32b6` |
| **APK Parcheado (pruebas privadas)** | `07_Builds/ytm_9.47.53_patchlab_all.apk` | `68,671,702` | `5d89b73bf476bc230944beecc957c0b97765abaad833c35f70c0fd8bbf2b0f2c` |

## Guía de Instalación y Uso
1. **Con Morphe Manager (`>= 2.6.0`):** Añadir fuente `https://github.com/stivencop-lab/PatchLab` (o cargar `07_Builds/patches-0.19.0-ytm.mpp`), seleccionar el APK fusionado de YouTube Music `9.47.53`, elegir los parches deseados y compilar en dispositivo.
2. **Con Morphe Desktop / CLI (`2.6.3`):**
   ```bash
   java -Xmx6g -jar morphe-desktop-2.6.3-all.jar patch \
     -p patches-0.19.0-ytm.mpp \
     --validate -o ytm_patched.apk ytm_9.47.53_merged.apk
   ```
3. **Configuración in-app:** Abrir YouTube Music → **Ajustes** → **PatchLab Music** para activar o desactivar individualmente cada optimización en tiempo de ejecución.

## Limitaciones Conocidas (Honestas)
1. **Cuenta no autenticada en emulador Limrun:** En el emulador sin cuenta Google, YouTube Music muestra la pantalla de bienvenida (`Sign in` / `Device files only`) y oculta el acceso de perfil/ajustes completo hasta iniciar sesión con una cuenta de prueba autorizada o microG RE; por ello las pruebas de streaming autenticado, cambio de canciones online, reproducción prolongada (15m–8h), Bluetooth y el tap visual directo en `SettingsHeadersFragment` quedan clasificadas como `BLOCKED / NOT TESTED` en emulador sin cuenta (el hook XML y `PreferenceTreeClickFingerprint` sí pasaron `--validate --verify-with-sdk`).
2. **Entrada APKM:** `YT music 9.47.53.apkm` requiere fusión previa a APK (realizada con `APKEditor.jar m`) porque `AppCompatibilities.youtubeMusic()` declara `ApkFileType.APK_REQUIRED` (igual que `MorpheApp/morphe-patches` para YouTube Music).
3. **Plugin Gradle `app.morphe.patches:2.1.1`:** Requiere credenciales de GitHub Packages (`GITHUB_TOKEN`) — por ello en Colab se compila y empaqueta con `kotlinc + d8`, mientras GitHub Actions (`build.yml`) ejecuta `./gradlew :patches:buildAndroid :patches:checkExtensionSmali` automáticamente al subir la rama.
4. **Publicidad servida por backend:** No se alteran mecanismos DRM, autenticación ni suscripciones; anuncios insertados en servidor en cuentas gratuitas pueden permanecer.

## Recomendaciones Futuras
1. Validar en dispositivo físico con cuenta de prueba autorizada + microG RE (si se requiere login sin root) y ejecutar pruebas prolongadas de 15m → 8h con Perfetto.
2. Añadir parche `GmsCore support` específico para YouTube Music `9.47.53` si el usuario desea login con microG RE sin depender del bundle oficial de Morphe.
3. Una vez aprobada la línea base en dispositivo físico, iniciar Etapa 2 (`AI DJ` con `gemini-3.8-flash-tts`, voz `Charon`, BYOK en Android Keystore) usando los puntos documentados en `15_AI_DJ_Research/AI_DJ_ARCHITECTURE_RESEARCH.md`.
