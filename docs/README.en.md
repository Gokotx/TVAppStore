<p align="center"><a href="../README.md">简体中文</a> &nbsp;·&nbsp; <a href="README.en.md">English</a> &nbsp;·&nbsp; <a href="README.zh-TW.md">繁體中文</a> &nbsp;·&nbsp; <a href="README.ja.md">日本語</a> &nbsp;·&nbsp; <a href="README.ko.md">한국어</a> &nbsp;·&nbsp; <a href="README.es.md">Español</a> &nbsp;·&nbsp; <a href="README.pt-BR.md">Português (BR)</a> &nbsp;·&nbsp; <a href="README.ru.md">Русский</a></p>

<p align="center"><a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="100%" alt="TVAppStore Discover home: editors' pick hero carousel and app shelves"></a></p>

<p align="center">
  <a href="https://github.com/Gokotx/TVAppStore/releases/latest"><img src="https://img.shields.io/badge/version-0.2.0-0969da?style=flat" alt="Version 0.2.0"></a>
  <a href="https://github.com/Gokotx/TVAppStore/stargazers"><img src="https://img.shields.io/github/stars/Gokotx/TVAppStore?style=flat&amp;label=Stars&amp;color=bf8700&amp;cacheSeconds=3600" alt="GitHub Stars"></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-0969da?style=flat" alt="GPL-3.0 License"></a>
  <a href="../android-app/app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-8.0%2B-087e9f?style=flat" alt="Supports Android 8.0+"></a>
</p>

<p align="center"><strong>TVAppStore is a third-party open-source app store for Android TV and Google TV.</strong><br>Automatically collects open-source apps from GitHub and official apps offered as Android TV versions on vendor websites, so you can download and use them directly on your TV — remote-first, offline catalog, verified APK installs.</p>

<p align="center"><strong><a href="#download">Download</a></strong> &nbsp;·&nbsp; <a href="#features">Features</a> &nbsp;·&nbsp; <a href="#screenshots">Screenshots</a> &nbsp;·&nbsp; <a href="#install-and-use">Install &amp; Use</a> &nbsp;·&nbsp; <a href="#development">Development</a></p>

> **Disclaimer**: This project's code is licensed under [GPL-3.0](../LICENSE). Third-party apps listed or downloaded through this project remain the property of their respective authors; this project only provides an index. Please delete any app downloaded through this project within 24 hours.

<a name="download"></a>

## Download

Works on **Android TV / Google TV (Android 8.0+)**.

| I want to... | Start here |
| :--- | :--- |
| Get the TV APK | [GitHub Releases](https://github.com/Gokotx/TVAppStore/releases/latest) (in-app **Settings → Check Update** checks for new versions automatically) |
| Build it myself | See [Development](#development): `gradle :app:assembleDebug` |
| Install on my TV | [Install & Use](#install-and-use) · USB drive · ADB |
| Add or fix an app entry | [Include Your App & Information Guidelines](#submit) · GitHub Issues |
| Read the source and license | [android-app](../android-app) · [catalog-builder](../catalog-builder) · [GPL-3.0](../LICENSE) |

<a name="features"></a>

## Features

**Discover home**: editors' pick hero carousel (D-pad left/right to switch) plus Editorial Picks, Top Charts, Media & Entertainment, Launchers & Tools, and All Apps shelves, ranked by rating, freshness, and metadata completeness.

**Categories**: browse apps by category — System Tools, Launchers, IPTV, Streaming, Media Center, Video Player, TV Browser, File Manager, Games.

**Search**: Chinese, English, pinyin, initials, and package name — for example type `tv` to find TV-related apps; the search screen includes an Apple TV-style alphabet keyboard with pinyin fallback.

**App details**: GitHub stars and downloads, category, package size and version, open-source license, last updated date, multiple real screenshots with a fullscreen lightbox (D-pad left/right), about text, source QR code, and requested permissions.

**Installed**: a new Installed tab lists apps on the device with launch, uninstall, and update actions; it refreshes automatically on entry, filters out system entries such as system settings, and keeps a local cache. Apps installed through Scan to Install record their source page, APK URL, version, and signature, and the original page is re-resolved in the background to check for updates.

**Scan to Install**: tap Scan to Install in Settings to show a LAN QR code and H5 push page; after scanning with a phone, confirm the smart-detected APK link or a candidate package on the page to push it to the TV. You can retry after cancelling, and the H5 page uses Apple-style modals with zoom and horizontal scrolling locked.

**Download & install**: automatic mirror selection in mainland China, HTTP Range resume, size + SHA-256 verification before handing off to the system installer, with tailored hints for Huawei Pure Mode, TCL, Skyworth, YunOS, and other TV firmware that restricts third-party installs. Install results are verified strictly — cancelled installs or vendor-installer aborts are never reported as success, and same-version reinstalls are supported; APKs downloaded or pushed by the app are cleaned up automatically after use or cancellation.

**App updates**: checks TVAppStore's own version via GitHub Releases, downloads, verifies, and installs it; apps installed from pushed links also check for new versions in the background on the Installed tab.

**TV experience**: full D-pad focus handling with focus memory, offline-first local cache, English and Simplified Chinese UI (follows the system language, switchable in Settings), open Settings anytime with `MENU` / `M` or the settings button at the top right of every tab, with Dark / Light / Auto appearance.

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

<p align="center">
  <a href="screenshots/en/scan-install.jpg"><img src="screenshots/en/scan-install.jpg" width="49%" alt="Scan to Install"></a>
  <a href="screenshots/en/scan-install-phone.jpg"><img src="screenshots/en/scan-install-phone.jpg" width="49%" alt="Phone scan-to-install page"></a>
</p>
<p align="center"><sub>Scan to install: LAN QR code on the TV</sub> &nbsp;&nbsp;&nbsp; <sub>Phone H5: upload an APK or paste a link, pick a package to push to the TV</sub></p>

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

After download, the APK's size and SHA-256 (when the catalog provides one) are verified, and a failed check is never installed. The store lists open-source apps plus official apps whose vendors publish an Android TV version on their official website; the detail page shows the data source (GitHub / F-Droid / Official Site), license, and a QR code for the source.
</details>

<details>
<summary>Change UI language or check for updates</summary>

Press the remote's `MENU` key (or `M` on a keyboard), or tap the settings button at the top right of every tab, to open Settings: the UI language supports English and 简体中文 and follows the TV's system language by default; Appearance can be Dark, Light, or Auto; "Check Update" checks GitHub Releases for a newer TVAppStore version.
</details>

<details>
<summary>How do I install apps on the TV by scanning a QR code with my phone?</summary>

Make sure the TV and phone are on the same LAN, open Settings → Scan to Install at the top right, and scan the QR code with your phone to open the H5 push page. The page detects the APK in the current link or lists candidate packages; confirm to push it to the TV for installation. You can start again after cancelling or a failure, and pushed installs are kept on the Installed tab.
</details>

<details>
<summary>How are installed apps managed, and where do downloaded APKs go?</summary>

The Installed tab refreshes automatically on entry, supports launching, uninstalling, and update prompts, and filters out system entries such as system settings; apps installed via pushed links keep their source page and check for new versions in the background. APKs downloaded or pushed by the app are deleted automatically after installation or when the user cancels, leaving no files in internal cache or Downloads.
</details>

<details>
<summary>Is the app list available offline?</summary>

On first launch the catalog bundled in the APK is imported into a local database. Browsing, search, and detail pages then work without a network; only icons, screenshots, and APKs need connectivity.
</details>

<a name="submit"></a>

## Include Your App & Information Guidelines

TVAppStore lists public, open-source Android apps and official apps whose vendors publish an Android TV version on their official website; apps must actually run on Android TV / Google TV. Beyond automatic discovery, project owners can ask for their repository to be crawled.

### Official website Android TV apps

Some apps are not listed in official TV app stores, but the vendor distributes the Android TV APK on its official website. These are curated in `catalog-builder/config/official_sites.yaml`: the build extracts real APK links from the official page and verifies each APK Manifest over HTTP Range requests.

- Discovery only visits the mainstream internet-company sites allowlisted in `catalog-builder/config/official_companies.yaml`; pages, same-site JS bundles and APK/media assets must stay on that company's official domains (including redirect targets), so the whole internet is never crawled;
- When the HTML has no direct link, the crawler scans a bounded set of allowlisted JS bundles for literal `.apk` URLs and follows explicitly configured official download endpoints that do not end in `.apk`; every candidate is still verified against the real APK Manifest;
- The package name must match the config; the Manifest must declare `LEANBACK_LAUNCHER` or `android.hardware.type.television` (some TV clients rely on the OEM launcher), plus TV evidence such as `android.software.leanback`, touchscreen not required or an Android TV banner; APKs with weak TV evidence, a wrong package name or an unreadable Manifest are rejected;
- Version, minSdk/targetSdk, ABIs, permissions and file size come from the real APK and HTTP responses — nothing is guessed or fabricated; SHA-256 stays empty when the official site does not publish one;
- Split APKs for different ABIs are grouped under one version release; download counts and other stats the site does not provide stay empty instead of zero;
- The catalog only links to the official download URLs and never hosts or mirrors APKs; if a package is already listed from GitHub / F-Droid, the existing entry is kept.

The detail page shows the data source as "Official Site" for these apps.

### Opt-in inclusion (GitHub Topic)

1. In your GitHub repository, open **About → Topics** and add `tvappstore` (you may also add TV-related topics such as `android-tv`, `leanback` or `google-tv`).
2. Make sure the repository meets these requirements:
   - public, not archived, and updated within the last 3 years;
   - a combined GitHub Releases download count of at least 100 for its APK assets (`downloads ≥ 100`);
   - the source `AndroidManifest.xml` or the Manifest inside a release APK declares at least one TV marker: a `LEANBACK_LAUNCHER` entry, `<uses-feature android:name="android.software.leanback" .../>`, or `android:banner`;
   - at least one GitHub Release carries `.apk` assets (do not commit APKs into the source tree);
   - the repository should declare an open-source license (LICENSE); the catalog shows the SPDX license GitHub detects and displays "undeclared" when none is recognized.
3. The catalog builder searches `topic:tvappstore` with full pagination, independent of keywords or search ranking; every GitHub repository must meet the download threshold (combined GitHub Releases downloads of its APK assets ≥ 100) to be validated and listed. Adding the topic only puts the repository at the front of the validation queue: package name, version, permissions and TV support are still verified against the real Manifest / APK, and repositories without usable APKs or TV evidence are not listed.

### Information guidelines

Everything shown in the store is read automatically from the repository and its Releases. Following these conventions avoids missing icons, empty screenshots or blank intros:

| Field | How it is read and what to provide |
| :--- | :--- |
| App name | Taken from the GitHub repository name (`-` and `_` become spaces, max 48 characters); a short app name works best as the repo name |
| Tagline | The repository About Description, used in lists and search results |
| Intro | The first 3 plain-text paragraphs of the README (about 520 characters). Provide Chinese and English separately when possible: `README.md` in English and `README.zh.md` / `README.zh-CN.md` / `README_zh.md` etc. in Chinese (a Chinese README is never used as English); `README_EN.md` / `README.en.md` are also read as English sources |
| Icon | Recommended: `fastlane/metadata/android/en-US/images/icon.png`; PNG/JPG/WebP files named `icon` / `logo` / `ic_launcher` in the repo tree also work. Must be roughly square (aspect ratio 0.8–1.25, side ≥ 96 px, 512×512 recommended); the GitHub avatar is never used |
| Banner / hero | Recommended: `fastlane/metadata/android/en-US/images/tvBanner.png`, `featureGraphic.png` (or `tvBanner/1.png`, `featureGraphic/1.png` in the same folder); images referenced from the README whose file name contains `banner` / `feature` / `cover` / `hero` / `header` / `backdrop` / `promo` / `poster` also work. Landscape, ≥ 480×240 and aspect ratio ≥ 1.25, ideally 16:9 (1920×1080 or 1280×720); falls back to the first screenshot |
| TV screenshots | Landscape, ≥ 480×240 and aspect ratio ≥ 1.05, at most 6 shown. Prefers `fastlane/metadata/android/en-US/images/tvScreenshots/1.png`–`4.png` (`phoneScreenshots/1.png`–`4.png` as fallback), then images referenced by the README (Markdown, HTML and relative paths) and images under `screenshots/`, `previews/`, `images/`, `docs/`, etc. Names containing `tv` / `leanback` rank first, `phone` / `tablet` rank last; badges, QR codes, SVG and video links are ignored. 16:9 recommended |
| Category | Assigned automatically from the repository name, Description, Topics and README keywords. Available categories: `media-center`, `video-player`, `streaming`, `iptv`, `launcher`, `browser`, `file-manager`, `games`, `system-tools`. Describe the app type in About and add relevant Topics |
| Releases & APK | Read from GitHub Releases carrying `.apk` assets, newest first, keeping up to 10 releases; the version name is the Release tag. For per-ABI split APKs, include `arm64-v8a`, `armeabi-v7a`, `x86_64` or `x86` in the file name; use `universal` / `all` / `fat` for a universal APK |
| Updated date & downloads | Updated date is the publish time of the newest APK-bearing Release (falling back to the last repo push); downloads are the total GitHub Release asset download counts recorded across versions; when an asset carries a SHA-256 digest the client verifies it after download |
| Permissions & package | `uses-permission` entries and the package name are read from the Manifest (including dependency modules or the Manifest inside the APK); no need to repeat them in the README |

<a name="development"></a>

## Development

**Catalog builder (Python 3.12+)**: discovery, triage, metadata and APK analysis, deduplication, verification, and normalized catalog generation.

```powershell
cd catalog-builder
pip install -r requirements.txt
python main.py init-db
python main.py run            # full pipeline: discover -> analyze -> verify -> collect-assets -> build
python official_discovery.py  # allowlisted official-site discovery: candidates and rejection report only
python official_site_apps.py --discover --dry-run  # discover and verify official TV entries (drop --dry-run to write catalog/bootstrap)
python collect_recommendation_data.py  # collect README content and download-growth snapshots via raw.githubusercontent.com (no GitHub REST quota)
python generate_home_feed.py  # recompute home shelves and update catalog/bootstrap after ranking rule changes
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
