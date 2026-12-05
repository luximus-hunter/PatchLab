# Revisión de PatchLab (parches de YouTube) — diciembre 2026

Revisión del repositorio con foco en los parches de YouTube 21.46.523 / 21.46.524, comparado con
[Morphe Patches](https://github.com/MorpheApp/morphe-patches) y [morphe-patcher](https://github.com/MorpheApp/morphe-patcher) v2.8.2.

> La carpeta de Google Drive indicada no se pudo abrir: no está compartida con la cuenta conectada y el enlace
> público pide iniciar sesión. Esta revisión no usa su contenido.

## 1. Correcciones hechas en esta rama

| # | Archivo | Problema | Corrección |
|---|---------|----------|------------|
| 1 | `youtube/video/SpoofVideoStreamsHelper.kt` | Un fetch de streams terminado se reutilizaba siempre: si fallaba, o si sus URLs habían caducado, el vídeo seguía usando ese resultado hasta que la caché se vaciaba entera (posibles 403 al volver a un vídeo horas después). | En cada nueva petición del reproductor, un fetch ya terminado se sustituye por uno nuevo (`replace` atómico); `getStreamingData` descarta un resultado terminado de más de 1 h (`dropIfStale`), como hace Morphe en `StreamingDataRequest`. |
| 2 | Ídem | Al superar el tamaño, la caché se vaciaba entera, incluidos los fetch en curso, que se lanzaban otra vez. | `trimCache()` quita primero solo los fetch terminados; vacía todo solo por encima de 64 entradas. |
| 3 | Ídem | `lastAuth` guardaba el último token `Authorization` y lo enviaba en peticiones posteriores sin sesión (modo incógnito, cambio o cierre de cuenta). | `clearAuthIfMissing()` borra el token guardado cuando la petición del reproductor no lleva `Authorization`. |
| 4 | `youtube/sponsorblock/SponsorBlockHelper.kt` | Si la API de SponsorBlock fallaba, cada `prefetch` del mismo vídeo volvía a lanzar la petición (varias por segundo durante la reproducción). | `shouldThrottleFetch()`: como mucho un intento cada 30 s por vídeo; el mapa se limita a 128 entradas. |
| 5 | `youtube/ads/LithoFilterHelper.kt` | `move-object v0, vN` solo admite registros v0–v15; si una versión de YouTube devuelve el componente desde un registro ≥ v16, el parche falla al aplicarse. | Se usa `move-object/from16`. |
| 6 | `.github/workflows/build.yml` (nuevo) | `release.yml` solo corre en `main`: los cambios de una rama o PR no se compilaban ni se podían probar. | Compila el bundle en PR y ramas ≠ `main` y lo sube como artefacto `.mpp` descargable. |
| 7 | `patches/build.gradle.kts`, `util/smalicheck/ExtensionSmaliCheck.kt` (nuevo) | Las extensiones son smali dentro de strings de Kotlin: un error de smali solo aparecía en el móvil, al parchear. | Tarea `./gradlew :patches:checkExtensionSmali` que ensambla las 8 extensiones; la ejecuta el workflow de build. |

## 2. Propuestas implementadas (segunda ronda)

| # | Archivo | Cambio |
|---|---------|--------|
| 8 | `ads/LithoFilterHelper.kt`, `util/CheckedInstructions.kt` | Un `return-object` puede ser destino de un salto, y el código añadido con `addInstructions()` queda detrás de su etiqueta: esos caminos no se filtraban. Ahora el hook se añade con `addInstructionsAtControlFlowLabel()` (del propio morphe-patcher 2.4.0), pero solo si el método nunca reescribe p1–p3, los registros que lee el hook; si no, se mantiene el comportamiento anterior, para no provocar un VerifyError. |
| 9 | `video/SpoofVideoStreamsPatch.kt` (hook UMP) | El registro temporal ya no es v0/v1 a ciegas: `findFreeRegister()` (morphe-patcher 2.4.0) busca uno que el código original escriba antes de leer. |
| 10 | `util/BytecodeUtils.kt` y 13 hooks de YouTube | `requireLocalRegisters(n)`: los hooks que escriben v0–v3 al inicio de un método y luego siguen con el código original fallan al parchear si el método no tiene esos registros locales, en vez de sobrescribir un parámetro. Solo cambia el resultado en casos que ya estaban rotos. |
| 11 | `layout/PremiumHeaderLogoPatch.kt` | Los atributos se buscan por nombre (`ytPremiumWordmarkHeader`, `ytWordmarkHeader`) con `resourceLiteral`/`resourceId`, la misma huella que usa Morphe, en vez de `0x7f040b44`/`0x7f040b85`. |
| 12 | `misc/Fingerprints.kt` | `Lito;`, `Laldk;` y `Laqbl;` eran constantes **sin uso** (corrijo la ronda 1, que las contaba como riesgo): eliminadas. |
| 13 | `sponsorblock/SponsorBlockHelper.kt` | SponsorBlock se consulta por prefijo hash: `/api/skipSegments/{4 primeros hex del SHA-256}` y se elige el vídeo de la respuesta, así el servidor no sabe qué vídeo se ve. Respuesta ~15 KB comprimida por vídeo (probado contra la API real). |
| 14 | `settings/PatchLabSettingsHelper.kt`, `SponsorBlockHelper.kt`, `misc/GmsCoreSupportPatch.kt` | Ajustes, avisos de SponsorBlock y el aviso de MicroG-RE en inglés si el idioma del dispositivo no es español (`PatchLabPrefs.tr()` con un mapa español→inglés). |
| 15 | `video/SpoofVideoStreamsHelper.kt`, ajustes | **Cliente preferido** (Automático, VisionOS, Android Creator, Android VR, iOS): se prueba primero, y después el resto en el orden por defecto. Se cambia tocando la fila en los ajustes de PatchLab. |
| 16 | `layout/CustomFilterPatch.kt` (nuevo), ajustes | Parche **Custom filter**: oculta los componentes Litho cuyo identificador o ruta contiene un texto escrito en *Filtros personalizados* (uno por línea). Sin textos no oculta nada. |
| 17 | `README.md`, `patches/build.gradle.kts` | URL del repo unificada en `stivencop-lab/PatchLab`: la antigua `stivencop414-bot/PatchLab` solo funciona por redirección de GitHub. El CHANGELOG histórico no se toca. |

### Validación

- Todo el smali de las extensiones (12 clases) se extrajo y se ensambló con smali; los 128 métodos pasaron el
  `MethodAnalyzer` de dexlib2 y un verificador de tipos propio, y D8 aceptó el DEX: 0 errores. Cada texto en español
  visible tiene su traducción en el mapa.
- El workflow `build.yml` compila el bundle y ensambla las extensiones en GitHub (en local el plugin
  `app.morphe.patches` 2.1.1 pide autenticación de GitHub Packages).
- **No probado en un dispositivo, ni parcheando un APK real**: no se pudo descargar el APK de YouTube desde aquí
  (APKMirror y Uptodown protegen la descarga con un desafío anti-bot). Antes de publicar, parchear 21.46.523/524 con el
  `.mpp` del workflow y probar: arranque y feed (filtros Litho), reproducción y volver a un vídeo tras >1 h,
  cambio de cuenta e incógnito, cada cliente preferido, SponsorBlock (con y sin conexión), filtros personalizados,
  logo Premium, y los ajustes con el móvil en inglés.

## 3. Lo que no se hizo, y por qué

1. **Sin el APK no se pueden verificar** (dejarlo para cuando se tenga el APK):
   - `ads/RemoveAdsPatch.kt`: `0x7f0b00bf` y `0x7f0b089b`, cuyo nombre de recurso no se conoce; y el método de
     registro del slot de anuncio, elegido con `firstOrNull { V, 1 parámetro, no estático }` (mejor un fingerprint).
   - `video/SpoofVideoStreamsPatch.kt:236,391`: `Lbcax;`, que solo se usa para excluir un campo al buscar
     VideoDetails/PlayabilityStatus. El parche está fijado a 21.46.523/524, así que solo importa al subir de versión.
   - Calidad y velocidad por defecto, y Return YouTube Dislike: necesitan fingerprints nuevos en el código del
     reproductor de YouTube.
2. **Necesita un dispositivo:** `getStreamingData` espera el fetch hasta 5 s / 12 s (`FutureTask.get`). Hay que medir
   desde qué hilo se llama antes de cambiar la espera.
3. **Actualizar morphe-patcher 2.4.0 → 2.8.x:** ya no hace falta para los arreglos de §2, que usan funciones que la
   2.4.0 ya tiene. Actualizar obligaría a los usuarios a tener un Morphe Manager con el patcher nuevo; conviene
   hacerlo junto con el `manager-floor` en una versión aparte.
4. **Pasar las extensiones a Java/Kotlin compilado** (módulo `extensions/` como Morphe): sigue recomendado, pero
   reescribir ~7 500 líneas de smali es un proyecto propio con alto riesgo de regresión, que debe ir con pruebas en
   dispositivo.

## Fuentes

- [yt-dlp #17456](https://github.com/yt-dlp/yt-dlp/issues/17456), [guía 403/SABR](https://ytdlp.org/guides/fix-403-sabr),
  [plugin.video.youtube #1481](https://github.com/anxdpanic/plugin.video.youtube/issues/1481): clientes, SABR y caducidad de URLs.
- [Morphe Patches v2.3.0](https://github.com/MorpheApp/morphe-patches/releases/tag/v2.3.0),
  PRs [#2094](https://github.com/MorpheApp/morphe-patches/pull/2094), [#2208](https://github.com/MorpheApp/morphe-patches/pull/2208),
  [#2309](https://github.com/MorpheApp/morphe-patches/pull/2309), [canal MorpheUpdates](https://t.me/s/MorpheUpdates).
- [API de SponsorBlock](https://wiki.sponsor.ajay.app/w/API_Docs),
  [SponsorBlock en PipePipe](https://priveetee.github.io/Docs-PipePipe/extractor/sponsorblock.html).
- [youtube-thread-ripper](https://github.com/bennytsai1234/youtube-thread-ripper).
