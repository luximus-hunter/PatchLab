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

### Validación

- Todo el smali de las extensiones (11 clases) se extrajo y se ensambló con smali; los 107 métodos pasaron el
  `MethodAnalyzer` de dexlib2 y un verificador de tipos propio, y D8 aceptó el DEX: 0 errores.
- No se pudo compilar con Gradle aquí: el plugin `app.morphe.patches` 2.1.1 está en GitHub Packages y pide
  autenticación. El workflow `build.yml` lo compila en GitHub con `GITHUB_TOKEN`.
- **No probado en un dispositivo.** Antes de publicar: descargar el `.mpp` del workflow, parchear 21.46.523 y probar
  reproducción normal, volver a un vídeo tras >1 h, cambio de cuenta / incógnito y SponsorBlock sin conexión.

## 2. Riesgos encontrados que no se cambiaron (necesitan el APK para verificar)

**Alta prioridad**

1. **Nombres ofuscados y IDs de recursos fijos.** Cada actualización de YouTube los cambia, y el parche falla o,
   peor, engancha otra clase:
   - `misc/Fingerprints.kt:9-13`: `Lito;`, `Laldk;`, `Laqbl;`.
   - `video/SpoofVideoStreamsPatch.kt:236` y `:391`: `Lbcax;`.
   - `ads/RemoveAdsPatch.kt:120,129`: `0x7f0b00bf`, `0x7f0b089b`.
   - `layout/PremiumHeaderLogoPatch.kt:32-33,161`: `0x7f040b44`, `0x7f040b85`.

   Propuesta: buscar los IDs por nombre con `resourceLiteral(ResourceType.ID, "nombre")`, que ya trae
   morphe-patcher desde la 1.14.0 y que Morphe usa en sus fingerprints, y sustituir los descriptores por
   fingerprints de strings, literales o estructura.
2. **Registro temporal del hook UMP** (`video/SpoofVideoStreamsPatch.kt:609`): `tmpReg` es v0 o v1 sin comprobar que
   no esté vivo después del `iget-boolean`. Si YouTube usa ese registro más adelante, el método queda corrupto
   (VerifyError o comportamiento erróneo). Propuesta: buscar un registro libre (o los registros temporales de
   morphe-patcher ≥ 2.7, ver §4).
3. **Hooks insertados antes de un destino de salto.** Con dexlib2, al insertar en el índice de una instrucción que es
   destino de un salto, la etiqueta se queda en la instrucción original y el salto se salta el hook. En
   `LithoFilterHelper.kt` (antes de cada `return-object`) algunos caminos de retorno pueden no filtrarse.
   Propuesta: insertar con etiquetas externas o mover las etiquetas al principio del hook.

**Media prioridad**

4. `ads/RemoveAdsPatch.kt:228-245`: el método de registro del slot de anuncio se elige con
   `firstOrNull { V, 1 parámetro, no estático }`; en otra versión puede elegir otro método. Mejor un fingerprint
   propio. El hook en el índice 0 de `AdBreakSlotLayoutFingerprint` usa `v0` sin comprobar que haya registros locales.
5. `SpoofVideoStreamsHelper.getStreamingData` espera el fetch hasta 5 s / 12 s (`FutureTask.get`). Si se llama
   desde el hilo principal puede causar tirones o ANR con red lenta. Propuesta: medir desde qué hilo se llama y,
   si es el principal, reducir la espera o lanzar el fetch antes (como ya hace `fetchFromRequest`).
6. SponsorBlock consulta `skipSegments?videoID=` (`SponsorBlockHelper.kt:956`), que revela al servidor cada vídeo
   visto (Morphe hace lo mismo). La API ofrece `/api/skipSegments/{prefijo SHA-256}` (k-anonimato), que usa PipePipe
   y que Morphe usa para DeArrow. Sería una mejora de privacidad opcional.

## 3. Comparación con Morphe Patches (funciones que faltan)

Morphe Patches tiene para YouTube, entre otros: Return YouTube Dislike, DeArrow, títulos originales, calidad y
velocidad por defecto, controles por gestos, filtro Litho personalizable, más opciones de ocultar (feed, barra de
búsqueda, Shorts, miniplayer, barra de progreso), tema y fuente. Ideas ordenadas por valor/esfuerzo para PatchLab:

1. Calidad de vídeo y velocidad por defecto (alto uso, poco código).
2. Filtro Litho personalizable por el usuario (reutiliza `installLithoComponentFilter`).
3. Return YouTube Dislike.
4. Elección del cliente de spoofing en ajustes (VISIONOS / ANDROID_VR / ANDROID_CREATOR), útil cuando YouTube
   bloquea uno: hoy el orden está fijo.

## 4. Mantenimiento y arquitectura

1. **Actualizar morphe-patcher 2.4.0 → 2.8.x.** Según su CHANGELOG aporta registros temporales declarados sin
   buscarlos (#307), etiquetas externas en `addInstructions()` (#308, que deja obsoleto `addInstructionsWithLabels()`),
   `MutableClass.addMethod()` desde smali, verificación con D8 y escritura del APK más rápida. Los puntos 2 y 3 de §2 se resuelven mejor con esto. Revisar el `smali` fijado en `libs.versions.toml`
   y el `manager-floor` al actualizar.
2. **Extensiones en Java/Kotlin compiladas** (módulo `extensions/` como en Morphe) en vez de ~7 500 líneas de smali
   escrito a mano en strings: comprobación de tipos al compilar, depuración y revisiones más fáciles.
3. **Traducciones:** la pantalla de ajustes solo está en español; pasar los textos a recursos `strings` (ES + EN).
4. **URL del repositorio inconsistente:** `README.md` y `about {}` en `patches/build.gradle.kts` apuntan a
   `stivencop414-bot/PatchLab`, mientras que `origin`, `patches-bundle.json` y `CHANGELOG.md` usan
   `stivencop-lab/PatchLab`. El botón «Add to Morphe» y la fuente que ve Morphe Manager pueden apuntar a la cuenta
   equivocada. Unificar en la cuenta correcta.

## Fuentes

- [yt-dlp #17456](https://github.com/yt-dlp/yt-dlp/issues/17456), [guía 403/SABR](https://ytdlp.org/guides/fix-403-sabr),
  [plugin.video.youtube #1481](https://github.com/anxdpanic/plugin.video.youtube/issues/1481): clientes, SABR y caducidad de URLs.
- [Morphe Patches v2.3.0](https://github.com/MorpheApp/morphe-patches/releases/tag/v2.3.0),
  PRs [#2094](https://github.com/MorpheApp/morphe-patches/pull/2094), [#2208](https://github.com/MorpheApp/morphe-patches/pull/2208),
  [#2309](https://github.com/MorpheApp/morphe-patches/pull/2309), [canal MorpheUpdates](https://t.me/s/MorpheUpdates).
- [API de SponsorBlock](https://wiki.sponsor.ajay.app/w/API_Docs),
  [SponsorBlock en PipePipe](https://priveetee.github.io/Docs-PipePipe/extractor/sponsorblock.html).
- [youtube-thread-ripper](https://github.com/bennytsai1234/youtube-thread-ripper).
