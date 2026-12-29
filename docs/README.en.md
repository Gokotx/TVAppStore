<p align="center"><a href="../README.md">简体中文</a> &nbsp;·&nbsp; <a href="README.en.md">English</a> &nbsp;·&nbsp; <strong>繁體中文</strong> &nbsp;·&nbsp; <a href="README.ja.md">日本語</a> &nbsp;·&nbsp; <a href="README.ko.md">한국어</a> &nbsp;·&nbsp; <a href="README.es.md">Español</a> &nbsp;·&nbsp; <a href="README.pt-BR.md">Português (BR)</a> &nbsp;·&nbsp; <a href="README.ru.md">Русский</a></p>

<p align="center"><a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="100%" alt="TVAppStore Discover home: editors' pick hero carousel and app shelves"></a></p>

<p align="center">
  <a href="https://github.com/Gokotx/TVAppStore/releases/latest"><img src="https://img.shields.io/badge/version-0.2.0-0969da?style=flat" alt="Version 0.2.0"></a>
  <a href="https://github.com/Gokotx/TVAppStore/stargazers"><img src="https://img.shields.io/github/stars/Gokotx/TVAppStore?style=flat&amp;label=Stars&amp;color=bf8700&amp;cacheSeconds=3600" alt="GitHub Stars"></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-MIT-0969da?style=flat" alt="MIT License"></a>
  <a href="../android-app/app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-8.0%2B-087e9f?style=flat" alt="Supports Android 8.0+"></a>
</p>

<p align="center"><strong>TVAppStore is a third-party open-source app store for Android TV and Google TV.</strong><br>583 open-source TV apps, remote-first navigation, offline catalog, verified APK installs.</p>

<p align="center"><strong><a href="#download">Download</a></strong> &nbsp;·&nbsp; <a href="#features">Features</a> &nbsp;·&nbsp; <a href="#screenshots">Screenshots</a> &nbsp;·&nbsp; <a href="#install-and-use">Install &amp; Use</a> &nbsp;·&nbsp; <a href="#development">Development</a> &nbsp;·&nbsp; <a href="#project-layout">Project Layout</a></p>

<a name="download"></a>

## Download

Current version **TVAppStore 0.2.0** for **Android TV / Google TV (Android 8.0+, minSdk 26)**.

| I want to... | Start here |
| :--- | :--- |
| Get the TV APK | [GitHub Releases](https://github.com/Gokotx/TVAppStore/releases/latest) (no official release published yet; once published, in-app **Settings → Check Update** will find it too) |
| Build it myself | See [Development](#development): `gradle :app:assembleDebug` |
| Install on my TV | [Install & Use](#install-and-use) · USB drive · ADB |
| Add or fix an app entry | [Catalog data](#project-layout) · `catalog-builder/` · GitHub Issues |
| Read the source and license | [android-app](../android-app) · [catalog-builder](../catalog-builder) · [MIT](../LICENSE) |

<a name="features"></a>

## Features

**Discover home**: editors' pick hero carousel (D-pad left/right to switch) plus Editorial Picks, Top Charts, Media & Entertainment, Launchers & Tools, and All Apps shelves, ranked by rating, freshness, and metadata completeness.

**Categories**: 9 categories across 583 apps — System Tools 126, Launchers 104, IPTV 103, Streaming 87, Media Center 66, Video Player 42, TV Browser 24, File Manager 21, Games 10.

**Search**: Chinese, English, pinyin, initials, and package name — for example type `tv` to find TV-related apps.

**App details**: GitHub stars and downloads, category, package size and version, open-source license, last updated date, multiple real screenshots with a fullscreen lightbox (D-pad left/right), about text, source QR code, and requested permissions.

**Download & install**: automatic mirror selection in mainland China, HTTP Range resume, size + SHA-256 verification before handing off to the system installer, with tailored hints for Huawei Pure Mode, TCL, Skyworth, YunOS, and other TV firmware that restricts third-party installs.

**App updates**: checks TVAppStore's own version via GitHub Releases, downloads, verifies, and installs it.

**TV experience**: full D-pad focus handling with focus memory, offline-first local cache, English and Simplified Chinese UI (follows the system language, switchable in Settings), press `MENU` / `M` to open Settings anytime.

<a name="screenshots"></a>

## Screenshots

<p align="center">
  <a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="49%" alt="Discover home"></a>
  <a href="screenshots/en/categories.jpg"><img src="screenshots/en/categories.jpg" width="49%" alt="Categories"></a>
</p>
<p align="center"><sub>Discover: editors' pick and app shelves</sub> &nbsp;&nbsp;&nbsp; <sub>Categories: filter all apps by category</sub></p>

<p align="center">
  <a href="screenshots/en/search.jpg"><img src="screenshots/en/search.jpg" width="49%" alt="Search"></a>
  <a href="screenshots/en/detail-top.jpg"><img src="screenshots/en/detail-top.jpg" width="49%" alt="App details"></a>
</p>
<p align="center"><sub>Search: Chinese / English / pinyin / initials / package</sub> &nbsp;&nbsp;&nbsp; <sub>Details: stars, downloads, license, last updated</sub></p>

<p align="center">
  <a href="screenshots/en/detail-preview.jpg"><img src="screenshots/en/detail-preview.jpg" width="49%" alt="Previews, about, and permissions"></a>
  <a href="screenshots/en/lightbox.jpg"><img src="screenshots/en/lightbox.jpg" width="49%" alt="Screenshot lightbox"></a>
</p>
<p align="center"><sub>Previews, about, and requested permissions</sub> &nbsp;&nbsp;&nbsp; <sub>Lightbox: switch screenshots with the D-pad</sub></p>

<p align="center">
  <a href="screenshots/en/settings.jpg"><img src="screenshots/en/settings.jpg" width="49%" alt="Settings"></a>
  <a href="screenshots/en/update.jpg"><img src="screenshots/en/update.jpg" width="49%" alt="Software update"></a>
</p>
<p align="center"><sub>Settings: language and version</sub> &nbsp;&nbsp;&nbsp; <sub>Software update: checks GitHub Releases</sub></p>

[简体中文截图](../README.md#截图)

> The app UI currently ships in **English** and **简体中文**. Locale READMEs for other languages use the English UI screenshots and note this in the language section.

<a name="install-and-use"></a>

## Install & Use

<details>
<summary>Install from a USB drive</summary>

Copy the built APK (or an APK downloaded from Releases) to a USB drive, plug it into the TV, open it with the TV's file manager, and allow installation when prompted. The app then appears in the TV's app list.
</details>

<details>
<summary>Install with ADB</summary>

Enable developer mode and USB debugging on the TV, then from a computer terminal:

```bash
adb connect <TV IP>:5555
adb install -r TVAppStore.apk
adb shell monkey -p com.tvappstore.tv -c android.intent.category.LEANBACK_LAUNCHER 1
```

The repository's `scripts/start-tv-emulator.ps1` starts an Android TV emulator and installs the debug build so you can try it on a computer first.
</details>

<details>
<summary>"Unknown sources" prompt on first install</summary>

TVAppStore installs apps through the system installer, which needs permission to install unknown apps. Follow the prompt to enable "Install unknown apps" for TVAppStore, then return and installation continues. On Huawei / Honor (Pure Mode, Enhanced protection), TCL / FFALCON, Skyworth / Coocaa, and YunOS boxes, the app shows specific hints for unlocking installs.
</details>

<details>
<summary>Why do previews take a while in mainland China?</summary>

GitHub and F-Droid are often throttled or unreachable there. TVAppStore probes available mirrors in the background at startup, prefers the fastest mirror for icons and screenshots, and routes APK downloads through mirrors with HTTP Range resume. Mirror bandwidth is limited, so the first previews on a detail page may still take a few seconds.
</details>

<details>
<summary>Are downloads verified?</summary>

After download, the APK's size and SHA-256 (when the catalog provides one) are verified, and a failed check is never installed. Only open-source apps are listed; the detail page shows the data source (GitHub / F-Droid), open-source license, and a QR code for the source repository.
</details>

<details>
<summary>Change UI language or check for updates</summary>

Press the remote's `MENU` key (or `M` on a keyboard) on any screen to open Settings: the UI language supports English and 简体中文 and follows the TV's system language by default. "Check Update" checks GitHub Releases for a newer TVAppStore version.
</details>

<details>
<summary>Is the app list available offline?</summary>

On first launch the catalog bundled in the APK is imported into a local database. Browsing, search, and detail pages then work without a network; only icons, screenshots, and APKs need connectivity.
</details>

<a name="development"></a>

## Development

**Catalog builder (Python 3.12+)**: discovery, triage, metadata and APK analysis, deduplication, verification, and normalized catalog generation.

```powershell
cd catalog-builder
pip install -r requirements.txt
python main.py init-db
python main.py run            # full pipeline: discover -> analyze -> verify -> collect-assets -> build
python -m unittest discover -s tests -v
```

**TV app (Kotlin + Jetpack Compose for TV)**:

```powershell
cd android-app
gradle :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Requires JDK 17, Android SDK 35, and Gradle 8.11. CI lives in [.github/workflows](../.github/workflows): `build-and-publish.yml` runs unit tests and validates the catalog schema, and `discover-incremental.yml` discovers new apps incrementally.

More design docs: [Architecture and data flow](ARCHITECTURE.md) · [Python ↔ Schema ↔ Kotlin field mapping](DATA_MODEL_MAPPING.md) · [ADR 001](ADR/001-core-architecture.md)

<a name="project-layout"></a>

## Project Layout

TVAppStore consists of two independent but cooperating parts:

- **`catalog-builder/`** (Python 3.12+): automated discovery, triage, metadata and APK analysis, TV compatibility scoring, deduplication, manual review, normalized catalog generation, schema validation, and catalog signing.
- **`android-app/`** (Kotlin + Jetpack Compose for TV): a local-first, cache-first, offline-friendly app store client built for D-pad remotes.

```text
TVAppStore/
├── android-app/              # Android TV client (Kotlin + Compose for TV)
├── catalog-builder/          # Python catalog builder and discovery engine
│   ├── discovery/            # Data source adapters (GitHub / F-Droid / ...)
│   ├── analyzer/             # Triage, APK/manifest/hardware and TV compatibility analysis
│   ├── metadata/             # README / release parsing, image collection and classifiers
│   ├── scoring/              # Configurable TV compatibility scoring
│   ├── deduplication/        # Multi-source deduplication
│   ├── verification/         # APK and source trust verification
│   ├── storage/              # SQLite database and migrations
│   ├── generator/            # Catalog generation, validation and asset optimization
│   ├── config/               # keywords / categories / sources / scoring config
│   └── tests/                # Unit and contract tests
├── schema/
│   └── catalog.schema.json   # Single catalog contract shared by Python and Kotlin
├── docs/                     # Architecture docs, field mapping, ADRs and localized READMEs
├── scripts/                  # Local dev scripts such as the emulator launcher
└── .github/workflows/        # Catalog build and incremental discovery CI
```

Current catalog snapshot: 583 apps (GitHub 567, F-Droid 22), 2,250 screenshots, 732,734 stars and 35,623,152 downloads in total.

<a name="license"></a>

## License & Credits

This project is licensed under the [MIT License](../LICENSE). Every app in the catalog is an open-source project; copyrights and licenses belong to their respective authors. TVAppStore only discovers, organizes, and installs them without modifying any app content. Thanks to the open-source work of [Jellyfin](https://github.com/jellyfin/jellyfin-androidtv), [SmartTube](https://github.com/yuliskov/SmartTube), [Moonlight](https://github.com/moonlight-stream), [HaloTV](https://github.com/Null9797/halo-tv), and others, and to F-Droid for app metadata.

Feedback and issues: [GitHub Issues](https://github.com/Gokotx/TVAppStore/issues)