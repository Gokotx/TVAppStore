<p align="center"><a href="../README.md">简体中文</a> &nbsp;·&nbsp; <a href="README.en.md">English</a> &nbsp;·&nbsp; <a href="README.zh-TW.md">繁體中文</a> &nbsp;·&nbsp; <a href="README.ja.md">日本語</a> &nbsp;·&nbsp; <a href="README.ko.md">한국어</a> &nbsp;·&nbsp; <strong>Español</strong> &nbsp;·&nbsp; <a href="README.pt-BR.md">Português (BR)</a> &nbsp;·&nbsp; <a href="README.ru.md">Русский</a></p>

<p align="center"><a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="100%" alt="Inicio de TVAppStore: carrusel destacado y filas de apps"></a></p>

<p align="center">
  <a href="https://github.com/Gokotx/TVAppStore/releases/latest"><img src="https://img.shields.io/badge/versión-0.2.1-0969da?style=flat" alt="Versión 0.2.1"></a>
  <a href="https://github.com/Gokotx/TVAppStore/stargazers"><img src="https://img.shields.io/github/stars/Gokotx/TVAppStore?style=flat&amp;label=Stars&amp;color=bf8700&amp;cacheSeconds=3600" alt="GitHub Stars"></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-0969da?style=flat" alt="Licencia GPL-3.0"></a>
  <a href="../android-app/app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-8.0%2B-087e9f?style=flat" alt="Compatible con Android 8.0+"></a>
</p>

<p align="center"><strong>TVAppStore es una tienda de apps de código abierto para Android TV / Google TV.</strong><br>Recopila automáticamente apps de código abierto de GitHub adaptadas para TV, para descargarlas y usarlas directamente en tu televisor: navegación pensada para el mando, catálogo sin conexión y verificación tras la descarga.</p>

<p align="center"><strong><a href="#download">Descargar</a></strong> &nbsp;·&nbsp; <a href="#features">Funciones</a> &nbsp;·&nbsp; <a href="#screenshots">Capturas</a> &nbsp;·&nbsp; <a href="#install-and-use">Instalación y uso</a> &nbsp;·&nbsp; <a href="#development">Desarrollo</a></p>

> **Aviso legal**: El código de este proyecto se distribuye bajo [GPL-3.0](../LICENSE). Las apps de terceros mostradas o descargadas a través de este proyecto son propiedad de sus respectivos autores; este proyecto solo ofrece un índice. Elimina cualquier app descargada a través de este proyecto en un plazo de 24 horas.

<a name="download"></a>

## Descargar

Compatible con **Android TV / Google TV (Android 8.0+)**.

| Quiero... | Empieza aquí |
| :--- | :--- |
| Obtener el APK para TV | [GitHub Releases](https://github.com/Gokotx/TVAppStore/releases/latest) (la app comprueba nuevas versiones en **Ajustes → Buscar actualización**) |
| Compilarlo yo mismo | Consulta [Desarrollo](#development): `gradle :app:assembleDebug` |
| Instalarlo en mi TV | [Instalación y uso](#install-and-use) · USB · ADB |
| Añadir o corregir una app | [Incluye tu app y guía de información](#submit) · GitHub Issues |
| Ver el código y la licencia | [android-app](../android-app) · [catalog-builder](../catalog-builder) · [GPL-3.0](../LICENSE) |

<a name="features"></a>

## Funciones

**Inicio (Descubrir)**: carrusel «Selección del editor» (izquierda/derecha para cambiar) y filas: Selección editorial, Más populares, Medios y entretenimiento, Lanzadores y herramientas y Todas las apps, ordenadas por valoración, frescura y completitud de datos.

**Categorías**: explora apps por categoría — Herramientas del sistema, Lanzadores, IPTV, Streaming, Centro multimedia, Reproductores de vídeo, Navegadores para TV, Gestores de archivos y Juegos.

**Búsqueda**: chino, inglés, pinyin, iniciales y nombre de paquete; escribe `tv` para encontrar apps relacionadas con TV. La pantalla de búsqueda incluye un teclado alfabético al estilo Apple TV con respaldo de pinyin.

**Detalle de app**: estrellas y descargas de GitHub, categoría, tamaño y versión del paquete, licencia de código abierto, fecha de última actualización, varias capturas reales con lightbox a pantalla completa (izquierda/derecha con el mando), descripción, QR del código fuente y permisos solicitados.

**Instaladas**: una nueva pestaña Instaladas lista las apps del dispositivo y permite abrirlas, desinstalarlas y actualizarlas; se actualiza automáticamente al entrar, filtra entradas del sistema como los ajustes del sistema y mantiene una caché local. Las apps instaladas desde «Instalar por QR» registran su página de origen, URL del APK, versión y firma, y la página original se vuelve a analizar en segundo plano para buscar actualizaciones.

**Instalar por QR**: pulsa «Instalar por QR» en Ajustes para mostrar un QR de la red local y la página H5 de envío; tras escanear con el móvil, confirma en la página el enlace APK detectado automáticamente o un paquete candidato para enviarlo a la TV. Puedes reintentar tras cancelar, y la página H5 usa modales al estilo Apple con zoom y desplazamiento horizontal bloqueados.

**Descarga e instalación**: selección automática de espejos en China continental, reanudación HTTP Range; al terminar se verifica el tamaño y el SHA-256 antes de entregar el APK al instalador del sistema, con avisos específicos para firmware de Huawei (Pure Mode), TCL, Skyworth y YunOS. El resultado de la instalación se verifica de forma estricta: una instalación cancelada o interrumpida por el instalador del fabricante nunca se informa como éxito, y se admite reinstalar la misma versión; los APK descargados o enviados por la app se limpian automáticamente tras usarse o cancelarse.

**Actualización de la app**: comprueba la versión de TVAppStore en GitHub Releases, descarga, verifica e instala; las apps instaladas desde enlaces enviados también buscan nuevas versiones en segundo plano en la pestaña Instaladas.

**Experiencia en TV**: navegación completa con D-pad y memoria de foco, caché local offline-first, interfaz en inglés y chino simplificado (sigue el idioma del sistema y es configurable), abre Ajustes en cualquier momento con `MENU` / `M` o el botón de ajustes arriba a la derecha de cada pestaña, con apariencia Oscuro / Claro / Automático.

<a name="screenshots"></a>

## Capturas

<p align="center">
  <a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="49%" alt="Inicio"></a>
  <a href="screenshots/en/categories.jpg"><img src="screenshots/en/categories.jpg" width="49%" alt="Categorías"></a>
</p>
<p align="center"><sub>Descubrir: selección del editor y filas de apps</sub> &nbsp;&nbsp;&nbsp; <sub>Categorías: filtrar por categoría</sub></p>

<p align="center">
  <a href="screenshots/en/search.jpg"><img src="screenshots/en/search.jpg" width="49%" alt="Búsqueda"></a>
  <a href="screenshots/en/detail-top.jpg"><img src="screenshots/en/detail-top.jpg" width="49%" alt="Detalle de app"></a>
</p>
<p align="center"><sub>Búsqueda: chino / inglés / pinyin / iniciales / paquete</sub> &nbsp;&nbsp;&nbsp; <sub>Detalle: estrellas, descargas, licencia y actualización</sub></p>

<p align="center">
  <a href="screenshots/en/detail-preview.jpg"><img src="screenshots/en/detail-preview.jpg" width="49%" alt="Vista previa, descripción y permisos"></a>
  <a href="screenshots/en/lightbox.jpg"><img src="screenshots/en/lightbox.jpg" width="49%" alt="Lightbox de capturas"></a>
</p>
<p align="center"><sub>Vista previa, descripción y permisos</sub> &nbsp;&nbsp;&nbsp; <sub>Lightbox: izquierda/derecha con el mando</sub></p>

<p align="center">
  <a href="screenshots/en/settings.jpg"><img src="screenshots/en/settings.jpg" width="49%" alt="Ajustes"></a>
  <a href="screenshots/en/update.jpg"><img src="screenshots/en/update.jpg" width="49%" alt="Actualización de software"></a>
</p>
<p align="center"><sub>Ajustes: idioma y versión</sub> &nbsp;&nbsp;&nbsp; <sub>Actualización: comprueba GitHub Releases</sub></p>

<p align="center">
  <a href="screenshots/en/scan-install.jpg"><img src="screenshots/en/scan-install.jpg" width="49%" alt="Instalar por QR"></a>
  <a href="screenshots/en/scan-install-phone.jpg"><img src="screenshots/en/scan-install-phone.jpg" width="49%" alt="Página de instalación por QR en el móvil"></a>
</p>
<p align="center"><sub>Instalar por QR: código QR en la TV (red local)</sub> &nbsp;&nbsp;&nbsp; <sub>H5 en el móvil: sube un APK o pega un enlace, elige el paquete y envíalo a la TV</sub></p>

[Capturas en chino simplificado](../README.md#截图) · [Capturas en japonés](README.ja.md#スクリーンショット)

> La interfaz de la app hoy solo está en **English** y **简体中文**; las capturas son de la interfaz en inglés.

<a name="install-and-use"></a>

## Instalación y uso

<details>
<summary>Instalar desde un USB</summary>

Copia el APK compilado (o el descargado de Releases) a una memoria USB, conéctala a la TV, ábrelo con el explorador de archivos de la TV y permite la instalación cuando se te pida. Después la app aparecerá en la lista de aplicaciones.
</details>

<details>
<summary>Instalar con ADB</summary>

Activa el modo desarrollador y la depuración USB en la TV y ejecuta en el ordenador:

```bash
adb connect <IP de la TV>:5555
adb install -r TVAppStore.apk
adb shell monkey -p com.tvappstore.tv -c android.intent.category.LEANBACK_LAUNCHER 1
```

`scripts/start-tv-emulator.ps1` del repositorio arranca un emulador Android TV e instala la compilación de depuración para probarla primero en el ordenador.
</details>

<details>
<summary>Aviso de «origen desconocido» en la primera instalación</summary>

TVAppStore instala a través del instalador del sistema, que necesita permiso para orígenes desconocidos. Sigue el aviso para permitir instalar apps desconocidas a TVAppStore y vuelve; la instalación continúa. En Huawei/Honor (Pure Mode, protección mejorada), TCL/FFALCON, Skyworth/Coocaa y YunOS la app muestra avisos específicos para desbloquearlo.
</details>

<details>
<summary>Por qué tarda un poco en China continental</summary>

GitHub y F-Droid suelen estar limitados o inaccesibles allí. TVAppStore sondea espejos disponibles en segundo plano al inicio, prefiere el más rápido para iconos y capturas, y las descargas APK usan espejos con reanudación. El ancho de banda de los espejos es limitado, así que las primeras vistas previas pueden tardar unos segundos.
</details>

<details>
<summary>¿Son seguras las descargas? ¿Se verifica algo?</summary>

Tras descargar se verifica el tamaño y el SHA-256 (cuando el catálogo lo aporta) y un paquete que falla nunca se instala. Se incluyen apps de código abierto y apps oficiales cuyo fabricante publica una versión de Android TV en su sitio web oficial; en el detalle se ve la fuente de datos (GitHub / F-Droid / Sitio oficial), la licencia y un QR a la fuente.
</details>

<details>
<summary>Cambiar el idioma o buscar actualización</summary>

Pulsa `MENU` en el mando (o `M` en teclado) o toca el botón de ajustes arriba a la derecha de cada pestaña para abrir Ajustes: la interfaz está en English y 简体中文 y sigue el idioma del sistema por defecto; la apariencia puede ser Oscuro, Claro o Automático; «Buscar actualización» consulta GitHub Releases.
</details>

<details>
<summary>¿Cómo instalo apps en la TV escaneando un QR con el móvil?</summary>

Asegúrate de que la TV y el móvil están en la misma red local, abre Ajustes → «Instalar por QR» arriba a la derecha y escanea el QR de la TV con el móvil para abrir la página H5 de envío. La página detecta el APK del enlace actual o muestra paquetes candidatos; confirma para enviarlo a la TV e instalarlo. Puedes volver a intentarlo tras cancelar o si falla, y los envíos quedan en la pestaña Instaladas.
</details>

<details>
<summary>¿Cómo se gestionan las apps instaladas y dónde va el APK descargado?</summary>

La pestaña Instaladas se actualiza automáticamente al entrar, permite abrir, desinstalar y avisar de actualizaciones, y filtra entradas del sistema como los ajustes; las apps instaladas desde un envío por QR guardan su página de origen y buscan nuevas versiones en segundo plano. Los APK descargados o enviados por la app se eliminan automáticamente tras instalarse o al cancelar el usuario, sin dejar archivos en la caché interna ni en Downloads.
</details>

<details>
<summary>¿La lista de apps funciona sin conexión?</summary>

En el primer inicio el catálogo incluido en el APK se importa a la base de datos local. Después, explorar, buscar y ver detalles funcionan sin red; solo iconos, capturas y APK necesitan conexión.
</details>

<a name="submit"></a>

## Incluye tu app y guía de información

TVAppStore incluye apps Android públicas de código abierto y apps oficiales cuyo fabricante publica una versión de Android TV en su sitio web oficial; todas deben funcionar realmente en Android TV / Google TV. Además del descubrimiento automático, los autores pueden pedir que su repositorio se rastree.

### Apps oficiales de Android TV desde el sitio web

Algunas apps no están en las tiendas oficiales de TV, pero el fabricante distribuye el APK de Android TV en su sitio web oficial. Se recopilan en `catalog-builder/config/official_sites.yaml`: el build extrae los enlaces APK reales de la página oficial y verifica cada Manifest del APK con peticiones HTTP Range.

- El nombre de paquete debe coincidir con la configuración; el Manifest debe declarar `LEANBACK_LAUNCHER` y pruebas de TV como `android.software.leanback`, pantalla táctil no requerida o banner de Android TV;
- Versión, minSdk/targetSdk, ABIs, permisos y tamaño del archivo provienen del APK real y de las respuestas HTTP, sin adivinar ni inventar; el SHA-256 queda vacío si el sitio oficial no lo publica;
- Los APK divididos por ABI se agrupan en una misma versión; las descargas y otras estadísticas que el sitio no ofrece quedan vacías en lugar de cero;
- El catálogo solo enlaza las URLs oficiales de descarga y nunca aloja ni replica APKs; si un paquete ya está listado desde GitHub / F-Droid, se conserva la entrada existente.

El detalle muestra la fuente de datos como "Sitio oficial" para estas apps.

### Inclusión voluntaria (GitHub Topic)

1. En tu repositorio de GitHub, abre **About → Topics** y añade `tvappstore` (puedes añadir también temas de TV como `android-tv`, `leanback` o `google-tv`).
2. Comprueba que el repositorio cumple estos requisitos:
   - público, no archivado y actualizado en los últimos 3 años;
   - un total de al menos 100 descargas (`downloads ≥ 100`) en los recursos APK de sus GitHub Releases;
   - el `AndroidManifest.xml` del código o el Manifest dentro de un APK de Release declara al menos una marca de TV: entrada `LEANBACK_LAUNCHER`, `<uses-feature android:name="android.software.leanback" .../>` o `android:banner`;
   - al menos un GitHub Release incluye recursos `.apk` (no hace falta subir APK al código fuente);
   - el repositorio debe declarar una licencia de código abierto (LICENSE); el catálogo muestra la licencia SPDX que detecta GitHub y muestra «sin declarar» si no la reconoce.
3. El generador del catálogo busca `topic:tvappstore` con paginación completa, sin depender de palabras clave ni posición en la búsqueda; todo repositorio de GitHub debe cumplir el umbral de descargas (total de descargas de los APK en sus GitHub Releases ≥ 100) para validarse y aparecer en el catálogo. Añadir el tema solo pone el repositorio al frente de la cola de validación: el nombre del paquete, la versión, los permisos y la compatibilidad con TV se verifican con el Manifest / APK real, y los repositorios sin APK usable o sin pruebas de TV no se incluyen.

### Guía de información

Todo lo que se muestra en la tienda se lee automáticamente del repositorio y sus Releases. Si sigues estas convenciones evitarás iconos ausentes, capturas vacías o descripciones en blanco:

| Campo | Cómo se lee y qué debes aportar |
| :--- | :--- |
| Nombre de la app | Se toma del nombre del repositorio de GitHub (`-` y `_` pasan a espacios, máximo 48 caracteres); conviene usar un nombre corto como nombre del repositorio |
| Frase corta | La Description de About del repositorio, usada en listas y resultados de búsqueda |
| Introducción | Los 3 primeros párrafos de texto plano del README (unos 520 caracteres). Conviene ofrecer chino e inglés por separado: `README.md` en inglés y `README.zh.md` / `README.zh-CN.md` / `README_zh.md`, etc. en chino (un README en chino nunca se usa como inglés); `README_EN.md` / `README.en.md` también se leen como fuente en inglés |
| Icono | Recomendado: `fastlane/metadata/android/en-US/images/icon.png`; también valen PNG/JPG/WebP llamados `icon` / `logo` / `ic_launcher` en el árbol del repositorio. Debe ser casi cuadrado (relación 0.8–1.25, lado ≥ 96 px, 512×512 recomendado); nunca se usa el avatar de GitHub |
| Banner / hero | Recomendado: `fastlane/metadata/android/en-US/images/tvBanner.png`, `featureGraphic.png` (o `tvBanner/1.png`, `featureGraphic/1.png` en la misma carpeta); también imágenes citadas en el README cuyo nombre contenga `banner` / `feature` / `cover` / `hero` / `header` / `backdrop` / `promo` / `poster`. Horizontal, ≥ 480×240 y relación ≥ 1.25, ideal 16:9 (1920×1080 o 1280×720); si falta, se usa la primera captura |
| Capturas de TV | Horizontales, ≥ 480×240 y relación ≥ 1.05, máximo 6 visibles. Prioriza `fastlane/metadata/android/en-US/images/tvScreenshots/1.png`–`4.png` (`phoneScreenshots/1.png`–`4.png` como respaldo), luego imágenes del README (Markdown, HTML y rutas relativas) y de carpetas como `screenshots/`, `previews/`, `images/`, `docs/`, etc. Los nombres con `tv` / `leanback` van primero y `phone` / `tablet` al final; insignias, códigos QR, SVG y enlaces de vídeo se ignoran. Se recomienda 16:9 |
| Categoría | Se asigna automáticamente desde el nombre del repositorio, la Description, los Topics y palabras clave del README. Categorías disponibles: `media-center`, `video-player`, `streaming`, `iptv`, `launcher`, `browser`, `file-manager`, `games`, `system-tools`. Describe el tipo de app en About y añade Topics relacionados |
| Versiones y APK | Se leen los GitHub Releases con recursos `.apk`, de más nuevo a más antiguo, conservando hasta 10 versiones; el nombre de versión es el tag del Release. Para APK separados por ABI incluye `arm64-v8a`, `armeabi-v7a`, `x86_64` o `x86` en el nombre; usa `universal` / `all` / `fat` para un APK universal |
| Fecha y descargas | La fecha de actualización es la publicación del Release más reciente con APK (o el último push del repositorio si no hay Release); las descargas son la suma de descargas de los recursos de Release registrados; si un recurso trae un digest SHA-256, el cliente lo verifica tras descargar |
| Permisos y paquete | Los `uses-permission` y el nombre del paquete se leen del Manifest (incluidos módulos de dependencias o el Manifest dentro del APK); no hace falta repetirlos en el README |

<a name="development"></a>

## Desarrollo

**Constructor de catálogo (Python 3.12+)**: descubrimiento, selección, análisis de metadatos y APK, deduplicación, verificación y generación de catálogo normalizado.

```powershell
cd catalog-builder
pip install -r requirements.txt
python main.py init-db
python main.py run            # pipeline completo: discover -> analyze -> verify -> collect-assets -> build
python official_discovery.py  # allowlisted official-site discovery report
python official_site_apps.py --discover --dry-run  # verify official TV entries (drop --dry-run to write)
python -m unittest discover -s tests -v
```

**App para TV (Kotlin + Jetpack Compose for TV)**:

```powershell
cd android-app
gradle :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Necesita JDK 17, Android SDK 35 y Gradle 8.11. La CI está en [.github/workflows](../.github/workflows): `build-and-publish.yml` ejecuta pruebas unitarias y valida el esquema; `discover-incremental.yml` descubre apps nuevas de forma incremental.

Más documentación: [Arquitectura y flujo de datos](ARCHITECTURE.md) · [Mapeo Python ↔ Schema ↔ Kotlin](DATA_MODEL_MAPPING.md) · [ADR 001](ADR/001-core-architecture.md)
