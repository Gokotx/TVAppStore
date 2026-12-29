<p align="center"><a href="../README.md">简体中文</a> &nbsp;·&nbsp; <a href="README.en.md">English</a> &nbsp;·&nbsp; <strong>繁體中文</strong> &nbsp;·&nbsp; <a href="README.ja.md">日本語</a> &nbsp;·&nbsp; <a href="README.ko.md">한국어</a> &nbsp;·&nbsp; <a href="README.es.md">Español</a> &nbsp;·&nbsp; <a href="README.pt-BR.md">Português (BR)</a> &nbsp;·&nbsp; <a href="README.ru.md">Русский</a></p>

<p align="center"><a href="screenshots/zh/home.jpg"><img src="screenshots/zh/home.jpg" width="100%" alt="TVAppStore 探索首頁：編輯精選大圖輪播與應用書架"></a></p>

<p align="center">
  <a href="https://github.com/Gokotx/TVAppStore/releases/latest"><img src="https://img.shields.io/badge/%E7%89%88%E6%9C%AC-0.2.0-0969da?style=flat" alt="版本 0.2.0"></a>
  <a href="https://github.com/Gokotx/TVAppStore/stargazers"><img src="https://img.shields.io/github/stars/Gokotx/TVAppStore?style=flat&amp;label=Stars&amp;color=bf8700&amp;cacheSeconds=3600" alt="GitHub Stars"></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-MIT-0969da?style=flat" alt="MIT 授權"></a>
  <a href="../android-app/app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-8.0%2B-087e9f?style=flat" alt="支援 Android 8.0 以上"></a>
</p>

<p align="center"><strong>TVAppStore 是為 Android TV / Google TV 打造的第三方開源應用商店。</strong><br>收錄 583 款開源電視應用，遙控器優先，離線可用，下載後校驗安裝。</p>

<p align="center"><strong><a href="#下載">下載</a></strong> &nbsp;·&nbsp; <a href="#功能">功能</a> &nbsp;·&nbsp; <a href="#截圖">截圖</a> &nbsp;·&nbsp; <a href="#安裝與使用">安裝與使用</a> &nbsp;·&nbsp; <a href="#開發">開發</a> &nbsp;·&nbsp; <a href="#專案結構">專案結構</a></p>

<a name="下載"></a>

## 下載

目前版本 **TVAppStore 0.2.0**，適用於 **Android TV / Google TV（Android 8.0+，minSdk 26）**。

| 我想做什麼 | 從這裡開始 |
| :--- | :--- |
| 取得電視端 APK | [GitHub Releases](https://github.com/Gokotx/TVAppStore/releases/latest)（倉庫尚未發布正式版本；發布後，應用內「設定 → 檢查更新」也會自動發現新版本） |
| 自行建置 APK | 見下方 [開發](#開發)：`gradle :app:assembleDebug` |
| 安裝到電視 | [安裝與使用](#安裝與使用) · USB 隨身碟 · ADB |
| 新增或修正應用條目 | [資料目錄](#專案結構) · `catalog-builder/` · GitHub Issues |
| 查閱原始碼與授權 | [android-app](../android-app) · [catalog-builder](../catalog-builder) · [MIT](../LICENSE) |

<a name="功能"></a>

## 功能

**探索首頁**：編輯精選大圖輪播（可用方向鍵左右切換），以及精選、榜單、媒體與娛樂、啟動器與工具、全部應用等書架，依口碑、更新與資料完整度綜合排序。

**分類瀏覽**：9 個分類共 583 款應用——系統工具 126、桌面啟動器 104、IPTV 直播 103、線上串流 87、媒體中心 66、影片播放 42、電視瀏覽器 24、檔案管理 21、遊戲串流 10。

**搜尋**：支援中文、英文、拼音、首字母與套件名稱搜尋。

**應用詳情**：GitHub 星標與下載量、類別、安裝包大小與版本、開源授權、最近更新日期，多張實機預覽圖與可全螢幕瀏覽的截圖燈箱，應用簡介、來源 QR Code、所需權限。

**下載與安裝**：在中國大陸自動選擇可用鏡像、HTTP Range 斷點續傳；下載完成後校驗檔案大小與 SHA-256，再交給系統安裝器；對華為純淨模式、TCL、創維、YunOS 等限制第三方安裝的電視韌體給出明確提示。

**應用更新**：透過 GitHub Releases 檢查 TVAppStore 自身版本，下載、校驗並安裝。

**電視體驗**：D-pad 遙控器全流程焦點記憶、離線優先的本機快取、中英文介面（跟隨系統語言，也可在設定中切換），按 `MENU` / `M` 鍵隨時開啟設定。

<a name="截圖"></a>

## 截圖

<p align="center">
  <a href="screenshots/zh/home.jpg"><img src="screenshots/zh/home.jpg" width="49%" alt="探索首頁"></a>
  <a href="screenshots/zh/categories.jpg"><img src="screenshots/zh/categories.jpg" width="49%" alt="分類瀏覽"></a>
</p>
<p align="center"><sub>探索：編輯精選 + 應用書架</sub> &nbsp;&nbsp;&nbsp; <sub>分類：依類別篩選全部應用</sub></p>

<p align="center">
  <a href="screenshots/zh/search.jpg"><img src="screenshots/zh/search.jpg" width="49%" alt="搜尋"></a>
  <a href="screenshots/zh/detail-top.jpg"><img src="screenshots/zh/detail-top.jpg" width="49%" alt="應用詳情"></a>
</p>
<p align="center"><sub>搜尋：中文 / 英文 / 拼音 / 首字母 / 套件名</sub> &nbsp;&nbsp;&nbsp; <sub>詳情：星標、下載量、授權與更新時間</sub></p>

<p align="center">
  <a href="screenshots/zh/detail-preview.jpg"><img src="screenshots/zh/detail-preview.jpg" width="49%" alt="預覽圖、簡介與權限"></a>
  <a href="screenshots/zh/lightbox.jpg"><img src="screenshots/zh/lightbox.jpg" width="49%" alt="截圖燈箱"></a>
</p>
<p align="center"><sub>預覽圖、應用簡介與所需權限</sub> &nbsp;&nbsp;&nbsp; <sub>截圖燈箱：遙控器左右切換</sub></p>

<p align="center">
  <a href="screenshots/zh/settings.jpg"><img src="screenshots/zh/settings.jpg" width="49%" alt="設定"></a>
  <a href="screenshots/zh/update.jpg"><img src="screenshots/zh/update.jpg" width="49%" alt="軟體更新"></a>
</p>
<p align="center"><sub>設定：介面語言與版本資訊</sub> &nbsp;&nbsp;&nbsp; <sub>軟體更新：從 GitHub Releases 檢查新版本</sub></p>

[English screenshots](README.en.md#screenshots)

> 應用介面目前僅提供 **简体中文** 與 **English**；本頁截圖為簡體中文介面實機畫面。

<a name="安裝與使用"></a>

## 安裝與使用

<details>
<summary>使用 USB 隨身碟安裝</summary>

把建置好的 APK（或 Releases 下載的 APK）複製到 USB 隨身碟，插到電視上，用電視內建的檔案管理器開啟 APK，依系統提示允許安裝即可。
</details>

<details>
<summary>使用 ADB 安裝</summary>

在電視上開啟開發者模式並允許 USB 偵錯，然後在電腦終端機執行：

```bash
adb connect <電視 IP>:5555
adb install -r TVAppStore.apk
adb shell monkey -p com.tvappstore.tv -c android.intent.category.LEANBACK_LAUNCHER 1
```

倉庫中的 `scripts/start-tv-emulator.ps1` 會啟動 Android TV 模擬器並安裝除錯版，方便先在電腦上試用。
</details>

<details>
<summary>首次安裝提示「未知來源」</summary>

TVAppStore 透過系統安裝器安裝應用，需要允許安裝未知來源應用。依提示為 TVAppStore 開啟「允許安裝未知應用」後返回，安裝會繼續。華為 / 榮耀（純淨模式、增強防護）、TCL / 雷鳥、創維 / 酷開或 YunOS 盒子會顯示對應的解除限制提示。
</details>

<details>
<summary>在中國大陸為什麼需要等一會兒</summary>

GitHub 與 F-Droid 經常被限速或無法直連。TVAppStore 會在啟動後於背景探測可用鏡像，優先以最快鏡像載入圖示與預覽圖，APK 下載也支援鏡像與斷點續傳。鏡像頻寬有限，首次開啟詳情頁的預覽圖可能需要數秒。
</details>

<details>
<summary>下載安全嗎？會校驗嗎</summary>

下載完成後會校驗檔案大小與 SHA-256（目錄提供校驗值時），校驗失敗的安裝包不會被安裝。應用只收錄開源專案，詳情頁可看到資料來源（GitHub / F-Droid）、開源授權與原始碼 QR Code。
</details>

<details>
<summary>如何切換介面語言、檢查更新</summary>

在任意頁面按遙控器的 `MENU` 鍵（外接鍵盤按 `M`）開啟設定：介面語言支援 English 與 简体中文，預設跟隨電視系統語言；「檢查更新」會透過 GitHub Releases 檢查 TVAppStore 自身的新版本。
</details>

<details>
<summary>應用列表是離線資料嗎</summary>

首次啟動會把隨 APK 打包的目錄資料匯入本機資料庫，之後的瀏覽、搜尋、詳情都不依賴網路，只有圖示、預覽圖和 APK 需要連網下載。
</details>

<a name="開發"></a>

## 開發

**目錄建置（Python 3.12+）**：

```powershell
cd catalog-builder
pip install -r requirements.txt
python main.py init-db
python main.py run            # 完整流程：discover -> analyze -> verify -> collect-assets -> build
python -m unittest discover -s tests -v
```

**電視端應用（Kotlin + Jetpack Compose for TV）**：

```powershell
cd android-app
gradle :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

需要 JDK 17、Android SDK 35 與 Gradle 8.11。CI 位於 [.github/workflows](../.github/workflows)：`build-and-publish.yml` 執行單元測試並校驗目錄 Schema，`discover-incremental.yml` 增量發現新應用。

更多設計說明：[架構與資料流](ARCHITECTURE.md) · [Python ↔ Schema ↔ Kotlin 欄位對應](DATA_MODEL_MAPPING.md) · [架構決策記錄](ADR/001-core-architecture.md)

<a name="專案結構"></a>

## 專案結構

TVAppStore 由兩個獨立但協同工作的部分組成：

- **`catalog-builder/`**（Python 3.12+）：自動發現、初篩、中繼資料與 APK 分析、TV 相容性評分、去重、人工審核、標準化目錄產生、Schema 校驗與目錄簽章。
- **`android-app/`**（Kotlin + Jetpack Compose for TV）：Local-First、Cache-First、離線友善、D-pad 遙控器優先的電視端應用商店用戶端。

```text
TVAppStore/
├── android-app/              # Android TV 用戶端 (Kotlin + Compose for TV)
├── catalog-builder/          # Python 目錄建置與自動發現引擎
│   ├── discovery/            # 資料來源轉接器 (GitHub / F-Droid / ...)
│   ├── analyzer/             # 初篩、APK/Manifest/硬體與 TV 相容性分析
│   ├── metadata/             # README / Release 解析、圖片收集與分類器
│   ├── scoring/              # TV 相容性評分引擎
│   ├── deduplication/        # 多來源去重引擎
│   ├── verification/         # APK 與來源可信度校驗
│   ├── storage/              # SQLite 資料庫與遷移腳本
│   ├── generator/            # 目錄產生、校驗與資源最佳化
│   ├── config/               # keywords / categories / sources / scoring 設定
│   └── tests/                # 單元測試與契約測試
├── schema/
│   └── catalog.schema.json   # Python 與 Kotlin 共享的唯一目錄契約
├── docs/                     # 架構文件、欄位對應、ADR 與多語言 README
├── scripts/                  # 模擬器等本機開發腳本
└── .github/workflows/        # 目錄建置與增量發現 CI
```

目錄資料現況：583 款應用（GitHub 567、F-Droid 22），2250 張截圖，累計星標 732,734、下載 35,623,152。

<a name="授權"></a>

## 授權與致謝

本專案使用 [MIT 授權](../LICENSE)。目錄中的所有應用均來自開源專案，著作權與授權歸各自作者；TVAppStore 只做發現、整理與安裝，不修改任何應用內容。感謝 [Jellyfin](https://github.com/jellyfin/jellyfin-androidtv)、[SmartTube](https://github.com/yuliskov/SmartTube)、[Moonlight](https://github.com/moonlight-stream)、[HaloTV](https://github.com/Null9797/halo-tv) 等專案的開源工作，以及 F-Droid 提供的應用中繼資料。

問題回報與建議：[GitHub Issues](https://github.com/Gokotx/TVAppStore/issues)