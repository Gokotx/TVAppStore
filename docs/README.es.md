<p align="center"><a href="../README.md">简体中文</a> &nbsp;·&nbsp; <a href="README.en.md">English</a> &nbsp;·&nbsp; <a href="README.zh-TW.md">繁體中文</a> &nbsp;·&nbsp; <a href="README.ja.md">日本語</a> &nbsp;·&nbsp; <a href="README.ko.md">한국어</a> &nbsp;·&nbsp; <strong>Español</strong> &nbsp;·&nbsp; <a href="README.pt-BR.md">Português (BR)</a> &nbsp;·&nbsp; <a href="README.ru.md">Русский</a></p>

<p align="center"><a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="100%" alt="Inicio de TVAppStore: carrusel destacado y filas de apps"></a></p>

<p align="center">
  <a href="https://github.com/Gokotx/TVAppStore/releases/latest"><img src="https://img.shields.io/badge/versión-0.2.0-0969da?style=flat" alt="Versión 0.2.0"></a>
  <a href="https://github.com/Gokotx/TVAppStore/stargazers"><img src="https://img.shields.io/github/stars/Gokotx/TVAppStore?style=flat&amp;label=Stars&amp;color=bf8700&amp;cacheSeconds=3600" alt="GitHub Stars"></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-MIT-0969da?style=flat" alt="Licencia MIT"></a>
  <a href="../android-app/app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-8.0%2B-087e9f?style=flat" alt="Compatible con Android 8.0+"></a>
</p>

<p align="center"><strong>TVAppStore es una tienda de apps de código abierto para Android TV / Google TV.</strong><br>583 apps de TV de código abierto, navegación pensada para el mando, catálogo sin conexión y verificación tras la descarga.</p>

<p align="center"><strong><a href="#download">Descargar</a></strong> &nbsp;·&nbsp; <a href="#features">Funciones</a> &nbsp;·&nbsp; <a href="#screenshots">Capturas</a> &nbsp;·&nbsp; <a href="#install-and-use">Instalación y uso</a> &nbsp;·&nbsp; <a href="#development">Desarrollo</a> &nbsp;·&nbsp; <a href="#project-layout">Estructura</a></p>

<a name="download"></a>

## Descargar

Versión actual **TVAppStore 0.2.0** para **Android TV / Google TV (Android 8.0+, minSdk 26)**.

| Quiero... | Empieza aquí |
| :--- | :--- |
| Obtener el APK para TV | [GitHub Releases](https://github.com/Gokotx/TVAppStore/releases/latest) (aún no hay lanzamiento oficial; cuando lo haya, la app también lo detectará en **Ajustes → Buscar actualización**) |
| Compilarlo yo mismo | Consulta [Desarrollo](#development): `gradle :app:assembleDebug` |
| Instalarlo en mi TV | [Instalación y uso](#install-and-use) · USB · ADB |
| Añadir o corregir una app | [Datos del catálogo](#project-layout) · `catalog-builder/` · GitHub Issues |
| Ver el código y la licencia | [android-app](../android-app) · [catalog-builder](../catalog-builder) · [MIT](../LICENSE) |

<a name="features"></a>

## Funciones

**Inicio (Descubrir)**: carrusel «Selección del editor» (izquierda/derecha para cambiar) y filas: Selección editorial, Más populares, Medios y entretenimiento, Lanzadores y herramientas y Todas las apps, ordenadas por valoración, frescura y completitud de datos.

**Categorías**: 9 categorías, 583 apps — Herramientas del sistema 126, Lanzadores 104, IPTV 103, Streaming 87, Centro multimedia 66, Reproductores de vídeo 42, Navegadores para TV 24, Gestores de archivos 21, Juegos 10.

**Búsqueda**: chino, inglés, pinyin, iniciales y nombre de paquete; escribe `tv` para encontrar apps relacionadas con TV.

**Detalle de app**: estrellas y descargas de GitHub, categoría, tamaño y versión del paquete, licencia de código abierto, fecha de última actualización, varias capturas reales con lightbox a pantalla completa (izquierda/derecha con el mando), descripción, QR del código fuente y permisos solicitados.

**Descarga e instalación**: selección automática de espejos en China continental, reanudación HTTP Range; al terminar se verifica el tamaño y el SHA-256 antes de entregar el APK al instalador del sistema, con avisos específicos para firmware de Huawei (Pure Mode), TCL, Skyworth y YunOS.

**Actualización de la app**: comprueba la versión de TVAppStore en GitHub Releases, descarga, verifica e instala.

**Experiencia en TV**: navegación completa con D-pad y memoria de foco, caché local offline-first, interfaz en inglés y chino simplificado (sigue el idioma del sistema y es configurable), pulsa `MENU` / `M` para abrir Ajustes en cualquier pantalla.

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

Tras descargar se verifica el tamaño y el SHA-256 (cuando el catálogo lo aporta) y un paquete que falla nunca se instala. Solo se incluyen apps de código abierto; en el detalle se ve la fuente de datos (GitHub / F-Droid), la licencia y un QR al repositorio.
</details>

<details>
<summary>Cambiar el idioma o buscar actualización</summary>

Pulsa `MENU` en el mando (o `M` en teclado) en cualquier pantalla para abrir Ajustes: la interfaz está en English y 简体中文 y sigue el idioma del sistema por defecto. «Buscar actualización» consulta GitHub Releases.
</details>

<details>
<summary>¿La lista de apps funciona sin conexión?</summary>

En el primer inicio el catálogo incluido en el APK se importa a la base de datos local. Después, explorar, buscar y ver detalles funcionan sin red; solo iconos, capturas y APK necesitan conexión.
</details>

<a name="development"></a>

## Desarrollo

**Constructor de catálogo (Python 3.12+)**: descubrimiento, selección, análisis de metadatos y APK, deduplicación, verificación y generación de catálogo normalizado.

```powershell
cd catalog-builder
pip install -r requirements.txt
python main.py init-db
python main.py run            # pipeline completo: discover -> analyze -> verify -> collect-assets -> build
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

<a name="project-layout"></a>

## Estructura del proyecto

TVAppStore tiene dos partes independientes pero cooperativas:

- **`catalog-builder/`** (Python 3.12+): descubrimiento automático, selección, análisis de metadatos y APK, puntuación de compatibilidad TV, deduplicación, revisión manual, generación de catálogo normalizado, validación de esquema y firma.
- **`android-app/`** (Kotlin + Jetpack Compose for TV): cliente de tienda local-first, cache-first, tolerante a la falta de red y pensado para el D-pad.

```text
TVAppStore/
├── android-app/              # Cliente Android TV (Kotlin + Compose for TV)
├── catalog-builder/          # Motor de descubrimiento y constructor de catálogo en Python
│   ├── discovery/            # Adaptadores de fuentes (GitHub / F-Droid / ...)
│   ├── analyzer/             # Selección, análisis de APK/manifest/hardware y compatibilidad TV
│   ├── metadata/             # Análisis de README/releases, recopilación de imágenes y clasificadores
│   ├── scoring/              # Motor de puntuación de compatibilidad TV
│   ├── deduplication/        # Deduplicación entre fuentes
│   ├── verification/         # Verificación de APK y confianza de la fuente
│   ├── storage/              # Base de datos SQLite y migraciones
│   ├── generator/            # Generación, validación y optimización de recursos
│   ├── config/               # Configuración: keywords / categories / sources / scoring
│   └── tests/                # Pruebas unitarias y de contrato
├── schema/
│   └── catalog.schema.json   # Único contrato de catálogo compartido por Python y Kotlin
├── docs/                     # Arquitectura, mapeo de campos, ADR y README localizados
├── scripts/                  # Scripts locales como el lanzador de emulador
└── .github/workflows/        # CI de construcción del catálogo y descubrimiento incremental
```

Catálogo actual: 583 apps (GitHub 567, F-Droid 22), 2.250 capturas, 732.734 estrellas y 35.623.152 descargas en total.

<a name="license"></a>

## Licencia y créditos

Este proyecto se distribuye bajo la [licencia MIT](../LICENSE). Todas las apps del catálogo son proyectos de código abierto; los derechos y licencias pertenecen a sus autores. TVAppStore solo las descubre, organiza e instala sin modificar su contenido. Gracias al trabajo de código abierto de [Jellyfin](https://github.com/jellyfin/jellyfin-androidtv), [SmartTube](https://github.com/yuliskov/SmartTube), [Moonlight](https://github.com/moonlight-stream), [HaloTV](https://github.com/Null9797/halo-tv) y otros, y a F-Droid por los metadatos.

Comentarios e incidencias: [GitHub Issues](https://github.com/Gokotx/TVAppStore/issues)