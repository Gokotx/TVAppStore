<p align="center"><a href="../README.md">简体中文</a> &nbsp;·&nbsp; <a href="README.en.md">English</a> &nbsp;·&nbsp; <strong>繁體中文</strong> &nbsp;·&nbsp; <a href="README.ja.md">日本語</a> &nbsp;·&nbsp; <a href="README.ko.md">한국어</a> &nbsp;·&nbsp; <a href="README.es.md">Español</a> &nbsp;·&nbsp; <a href="README.pt-BR.md">Português (BR)</a> &nbsp;·&nbsp; <a href="README.ru.md">Русский</a></p>

<p align="center"><a href="screenshots/zh/home.jpg"><img src="screenshots/zh/home.jpg" width="100%" alt="TVAppStore 探索首頁：編輯精選大圖輪播與應用書架"></a></p>

<p align="center">
  <a href="https://github.com/Gokotx/TVAppStore/releases/latest"><img src="https://img.shields.io/badge/%E7%89%88%E6%9C%AC-0.2.0-0969da?style=flat" alt="版本 0.2.0"></a>
  <a href="https://github.com/Gokotx/TVAppStore/stargazers"><img src="https://img.shields.io/github/stars/Gokotx/TVAppStore?style=flat&amp;label=Stars&amp;color=bf8700&amp;cacheSeconds=3600" alt="GitHub Stars"></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-0969da?style=flat" alt="GPL-3.0 授權"></a>
  <a href="../android-app/app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-8.0%2B-087e9f?style=flat" alt="支援 Android 8.0 以上"></a>
</p>

<p align="center"><strong>TVAppStore 是為 Android TV / Google TV 打造的第三方開源應用商店。</strong><br>自動收錄 GitHub 上適配 TV 端的開源應用，方便在電視上直接下載使用；遙控器優先，離線可用，下載後校驗安裝。</p>

<p align="center"><strong><a href="#下載">下載</a></strong> &nbsp;·&nbsp; <a href="#功能">功能</a> &nbsp;·&nbsp; <a href="#截圖">截圖</a> &nbsp;·&nbsp; <a href="#安裝與使用">安裝與使用</a> &nbsp;·&nbsp; <a href="#開發">開發</a></p>

> **免責聲明**：本專案程式碼以 [GPL-3.0](../LICENSE) 授權。目錄中展示與下載的第三方應用版權歸各自作者所有，本專案僅提供索引；請於下載後 24 小時內刪除透過本專案下載的應用。

<a name="下載"></a>

## 下載

適用於 **Android TV / Google TV（Android 8.0+）**。

| 我想做什麼 | 從這裡開始 |
| :--- | :--- |
| 取得電視端 APK | [GitHub Releases](https://github.com/Gokotx/TVAppStore/releases/latest)（應用內「設定 → 檢查更新」會自動檢查新版本） |
| 自行建置 APK | 見下方 [開發](#開發)：`gradle :app:assembleDebug` |
| 安裝到電視 | [安裝與使用](#安裝與使用) · USB 隨身碟 · ADB |
| 新增或修正應用條目 | [主動收錄與資訊規範](#submit) · GitHub Issues |
| 查閱原始碼與授權 | [android-app](../android-app) · [catalog-builder](../catalog-builder) · [GPL-3.0](../LICENSE) |

<a name="功能"></a>

## 功能

**探索首頁**：編輯精選大圖輪播（可用方向鍵左右切換），以及精選、榜單、媒體與娛樂、啟動器與工具、全部應用等書架，依口碑、更新與資料完整度綜合排序。

**分類瀏覽**：依分類瀏覽應用——系統工具、桌面啟動器、IPTV 直播、線上串流、媒體中心、影片播放、電視瀏覽器、檔案管理、遊戲串流。

**搜尋**：支援中文、英文、拼音、首字母與套件名稱搜尋；搜尋頁提供 Apple TV 風格字母鍵盤與拼音回退。

**應用詳情**：GitHub 星標與下載量、類別、安裝包大小與版本、開源授權、最近更新日期，多張實機預覽圖與可全螢幕瀏覽的截圖燈箱，應用簡介、來源 QR Code、所需權限。

**已安裝**：新增「已安裝」標籤頁，列出本機應用並支援啟動、解除安裝與更新；進入時自動重新整理，過濾系統設定等系統項目並保留快取。透過「掃碼安裝」推送安裝的應用會記錄來源頁面、APK 網址、版本與簽章，並在背景重新解析來源頁面檢查新版本。

**掃碼安裝**：在設定頁點擊「掃碼安裝」顯示區域網路 QR Code 與 H5 推送頁，手機掃碼後可在頁面中確認智慧辨識的 APK 連結或候選安裝包並推送到電視；取消後可繼續重試，H5 頁面採用 Apple 風格彈窗並鎖定縮放與橫向捲動。

**下載與安裝**：在中國大陸自動選擇可用鏡像、HTTP Range 斷點續傳；下載完成後校驗檔案大小與 SHA-256，再交給系統安裝器；對華為純淨模式、TCL、創維、YunOS 等限制第三方安裝的電視韌體給出明確提示。安裝結果嚴格校驗，取消或廠商安裝器中止時不會誤報成功，相容同版本重裝；應用程式內下載或推送的 APK 在安裝使用或取消後自動清理。

**應用更新**：透過 GitHub Releases 檢查 TVAppStore 自身版本，下載、校驗並安裝；透過連結推送安裝的應用也會在「已安裝」頁背景檢查新版本。

**電視體驗**：D-pad 遙控器全流程焦點記憶、離線優先的本機快取、中英文介面（跟隨系統語言，也可在設定中切換），按 `MENU` / `M` 鍵或各標籤頁右上角的設定按鈕隨時開啟設定，外觀支援深色 / 淺色 / 自動。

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

<p align="center">
  <a href="screenshots/zh/scan-install.jpg"><img src="screenshots/zh/scan-install.jpg" width="49%" alt="掃碼安裝"></a>
  <a href="screenshots/zh/scan-install-phone.jpg"><img src="screenshots/zh/scan-install-phone.jpg" width="49%" alt="手機端掃碼安裝頁面"></a>
</p>
<p align="center"><sub>掃碼安裝：電視端區域網路 QR Code</sub> &nbsp;&nbsp;&nbsp; <sub>手機端 H5：上傳 APK 或貼上連結，選擇安裝包推送到電視</sub></p>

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

下載完成後會校驗檔案大小與 SHA-256（目錄提供校驗值時），校驗失敗的安裝包不會被安裝。應用收錄開源專案，以及在廠商官網提供 Android TV 版的官方應用；詳情頁可看到資料來源（GitHub / F-Droid / 官網）、開源授權與來源 QR Code。
</details>

<details>
<summary>如何切換介面語言、檢查更新</summary>

在任意頁面按遙控器的 `MENU` 鍵（外接鍵盤按 `M`），或點擊各標籤頁右上角的設定按鈕開啟設定：介面語言支援 English 與 简体中文，預設跟隨電視系統語言；外觀可選深色、淺色或自動；「檢查更新」會透過 GitHub Releases 檢查 TVAppStore 自身的新版本。
</details>

<details>
<summary>怎麼用手機掃碼給電視安裝應用</summary>

確保電視和手機連接同一區域網路，開啟設定 → 右上角「掃碼安裝」，用手機掃描電視上的 QR Code 開啟 H5 推送頁；頁面會自動辨識目前連結中的 APK 或列出候選安裝包，確認後即可推送到電視安裝。取消或失敗後可以重新發起，推送記錄會保留在「已安裝」標籤頁。
</details>

<details>
<summary>已安裝的應用怎麼管理、更新的 APK 去哪了</summary>

「已安裝」標籤頁會在進入時自動重新整理，支援啟動、解除安裝與更新提示，並過濾系統設定等系統項目；透過掃碼推送安裝的應用會記錄來源頁面並在背景檢查新版本。應用程式內下載或推送的 APK 在安裝使用或使用者取消後會自動刪除，不會在內部快取或 Downloads 中留下檔案。
</details>

<details>
<summary>應用列表是離線資料嗎</summary>

首次啟動會把隨 APK 打包的目錄資料匯入本機資料庫，之後的瀏覽、搜尋、詳情都不依賴網路，只有圖示、預覽圖和 APK 需要連網下載。
</details>

<a name="submit"></a>

## 主動收錄與資訊規範

TVAppStore 收錄公開的開源 Android 應用，以及在廠商官網提供 Android TV 版的官方應用；應用必須能在 Android TV / Google TV 上執行。除自動發現外，專案作者也可以主動讓儲存庫進入抓取佇列。

### 官網官方 TV 版

部分應用不在官方 TV 應用商店上架，但廠商會在官網提供 Android TV 版 APK。這類應用透過人工審核的官方下載頁（`catalog-builder/config/official_sites.yaml`）收錄：建置任務從官網頁面擷取真實 APK 連結，並用 HTTP Range 讀取 APK Manifest 核驗。

- 套件名稱必須與設定一致，Manifest 必須宣告 `LEANBACK_LAUNCHER` 入口，並具備 `android.software.leanback`、非觸控依賴、電視橫幅等 TV 證據；
- 版本號、minSdk/targetSdk、ABI、權限與檔案大小全部來自真實 APK 和 HTTP 回應，不猜測、不偽造；官網未提供校驗值時不填寫 SHA-256；
- 多架構拆分 APK 合併為同一版本下的多個下載項目；下載量等官網不提供的統計保持為空，不按 0 處理；
- 目錄只索引官網下載位址，不託管也不鏡像 APK；若同一套件名稱已由 GitHub / F-Droid 收錄，則保留原來源條目，不覆蓋。

官方應用的詳情頁「資料來源」顯示為「官網」。

### 主動收錄（GitHub Topic）

1. 在 GitHub 儲存庫的 **About → Topics** 加入 `tvappstore`（可同時加上 `android-tv`、`leanback`、`google-tv` 等 TV 相關 Topic）。
2. 確認儲存庫符合以下條件：
   - 公開、未封存，且最近 3 年內有更新；
   - GitHub Releases 中 APK 資產的累計下載量至少 100 次（downloads ≥ 100）；
   - 原始碼 `AndroidManifest.xml` 或 Release 中 APK 的 Manifest 至少包含一項 TV 宣告：`LEANBACK_LAUNCHER` 啟動入口、`<uses-feature android:name="android.software.leanback" .../>` 或 `android:banner`；
   - 至少有一個 GitHub Release 附帶 `.apk` 資產（不需要把 APK 提交進原始碼儲存庫）；
   - 儲存庫應宣告開源授權（LICENSE）；目錄會讀取 GitHub 識別的 SPDX 授權並顯示，無法識別時顯示「未宣告」。
3. 目錄建置任務會搜尋 `topic:tvappstore` 並完整分頁，不依賴關鍵字比對或搜尋排名；所有 GitHub 儲存庫都必須符合下載量門檻（GitHub Releases 中 APK 資產累計下載量 ≥ 100）才會進入校驗與收錄。加入 Topic 只是讓專案優先進入檢查佇列：套件名稱、版本、權限與 TV 能力仍以真實 Manifest / APK 校驗為準，校驗不通過或沒有可用 APK 的儲存庫不會被收錄。

### 資訊規範

商店顯示的資訊全部從儲存庫與 Release 自動讀取。依下列約定準備，可避免圖示缺失、截圖空白或簡介為空：

| 顯示內容 | 讀取方式與要求 |
| :--- | :--- |
| 應用名稱 | 取 GitHub 儲存庫名稱（`-`、`_` 轉為空格，最多 48 字元），建議直接用簡潔的應用名稱作儲存庫名稱 |
| 一句話簡介 | 儲存庫 About 的 Description，用於列表與搜尋結果 |
| 應用簡介 | README 開頭的前 3 段純文字（約 520 字元）。中英文可分別提供：`README.md` 寫英文，`README.zh.md` / `README.zh-CN.md` / `README_zh.md` 等寫中文（中文 README 不會被當作英文）；`README_EN.md` / `README.en.md` 也會作為英文來源 |
| 圖示 | 推薦 `fastlane/metadata/android/en-US/images/icon.png`；也可使用儲存庫樹中名為 `icon` / `logo` / `ic_launcher` 的 PNG/JPG/WebP。需接近正方形（寬高比 0.8–1.25、邊長 ≥ 96 像素，推薦 512×512）；不會使用 GitHub 頭像 |
| 橫幅 / 主視覺 | 推薦 `fastlane/metadata/android/en-US/images/tvBanner.png`、`featureGraphic.png`（或同目錄 `tvBanner/1.png`、`featureGraphic/1.png`）；也可在 README 中引用檔名含 `banner` / `feature` / `cover` / `hero` / `header` / `backdrop` / `promo` / `poster` 的圖片。橫圖需 ≥ 480×240 且寬高比 ≥ 1.25，推薦 16:9（1920×1080 或 1280×720）；缺省時使用第一張截圖 |
| 電視截圖 | 橫向 ≥ 480×240、寬高比 ≥ 1.05，最多顯示 6 張。優先 `fastlane/metadata/android/en-US/images/tvScreenshots/1.png`–`4.png`（`phoneScreenshots/1.png`–`4.png` 作為後備），其次是 README 中引用的圖片（支援 Markdown、HTML 與相對路徑）及 `screenshots/`、`previews/`、`images/`、`docs/` 等目錄中的圖片；檔名含 `tv` / `leanback` 的優先，含 `phone` / `tablet` 的排在後面；徽章、QR Code、SVG 與影片連結會被忽略。推薦 16:9 |
| 分類 | 依儲存庫名稱、Description、Topics 與 README 關鍵字自動歸類，可選：`media-center`（媒體中心）、`video-player`（影片播放）、`streaming`（線上串流）、`iptv`（IPTV 直播）、`launcher`（桌面啟動器）、`browser`（電視瀏覽器）、`file-manager`（檔案管理）、`games`（遊戲串流）、`system-tools`（系統工具）。在 About 中寫明應用類型並加入相關 Topic 即可 |
| 版本與 APK | 讀取 GitHub Releases 中帶 `.apk` 資產的發布，依發布時間從新到舊最多保留 10 個版本，版本名稱取 Release Tag。多架構拆分包請在檔名中寫明 `arm64-v8a`、`armeabi-v7a`、`x86_64`、`x86`，通用包寫 `universal` / `all` / `fat` |
| 更新時間與下載量 | 更新時間取最新含 APK 的 Release 發布時間（沒有 Release 時用儲存庫最近推送時間）；下載量為目錄中記錄的各版本 GitHub Release 資產下載次數合計；資產帶 SHA-256 摘要時用戶端下載後會校驗 |
| 權限與套件名稱 | 自動讀取 Manifest（含相依模組，或 APK 內的 Manifest）中的 `uses-permission` 與套件名稱，無需在 README 中重複填寫 |

<a name="開發"></a>

## 開發

**目錄建置（Python 3.12+）**：

```powershell
cd catalog-builder
pip install -r requirements.txt
python main.py init-db
python main.py run            # 完整流程：discover -> analyze -> verify -> collect-assets -> build
python official_discovery.py  # allowlisted official-site discovery report
python official_site_apps.py --discover --dry-run  # verify official TV entries (drop --dry-run to write)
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
