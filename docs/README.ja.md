<p align="center"><a href="../README.md">简体中文</a> &nbsp;·&nbsp; <a href="README.en.md">English</a> &nbsp;·&nbsp; <a href="README.zh-TW.md">繁體中文</a> &nbsp;·&nbsp; <strong>日本語</strong> &nbsp;·&nbsp; <a href="README.ko.md">한국어</a> &nbsp;·&nbsp; <a href="README.es.md">Español</a> &nbsp;·&nbsp; <a href="README.pt-BR.md">Português (BR)</a> &nbsp;·&nbsp; <a href="README.ru.md">Русский</a></p>

<p align="center"><a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="100%" alt="TVAppStore の探索ホーム：編集部おすすめのヒーローカルーセルとアプリの棚"></a></p>

<p align="center">
  <a href="https://github.com/Gokotx/TVAppStore/releases/latest"><img src="https://img.shields.io/badge/version-0.2.0-0969da?style=flat" alt="バージョン 0.2.0"></a>
  <a href="https://github.com/Gokotx/TVAppStore/stargazers"><img src="https://img.shields.io/github/stars/Gokotx/TVAppStore?style=flat&amp;label=Stars&amp;color=bf8700&amp;cacheSeconds=3600" alt="GitHub Stars"></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-MIT-0969da?style=flat" alt="MIT ライセンス"></a>
  <a href="../android-app/app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-8.0%2B-087e9f?style=flat" alt="Android 8.0 以上対応"></a>
</p>

<p align="center"><strong>TVAppStore は Android TV / Google TV 向けのオープンソース TV アプリストアです。</strong><br>583 本のオープンソース TV アプリを収録。リモコン操作に最適化し、オフラインでも使え、ダウンロード後に検証してインストールします。</p>

<p align="center"><strong><a href="#ダウンロード">ダウンロード</a></strong> &nbsp;·&nbsp; <a href="#機能">機能</a> &nbsp;·&nbsp; <a href="#スクリーンショット">スクリーンショット</a> &nbsp;·&nbsp; <a href="#インストールと使い方">インストールと使い方</a> &nbsp;·&nbsp; <a href="#開発">開発</a> &nbsp;·&nbsp; <a href="#プロジェクト構成">プロジェクト構成</a></p>

<a name="ダウンロード"></a>

## ダウンロード

現行バージョン **TVAppStore 0.2.0**、**Android TV / Google TV（Android 8.0+、minSdk 26）** 対応。

| やりたいこと | はじめに |
| :--- | :--- |
| TV 用 APK を入手 | [GitHub Releases](https://github.com/Gokotx/TVAppStore/releases/latest)（公式リリースは未公開。公開後はアプリ内の「設定 → アップデート確認」でも検出されます） |
| 自分でビルド | 下記 [開発](#開発) を参照：`gradle :app:assembleDebug` |
| TV にインストール | [インストールと使い方](#インストールと使い方) · USB メモリ · ADB |
| アプリ情報の追加・修正 | [カタログデータ](#プロジェクト構成) · `catalog-builder/` · GitHub Issues |
| ソースとライセンスを確認 | [android-app](../android-app) · [catalog-builder](../catalog-builder) · [MIT](../LICENSE) |

<a name="機能"></a>

## 機能

**探索ホーム**：編集部おすすめのヒーローカルーセル（左右キーで切り替え）と、編集部おすすめ、トップチャート、メディア＆エンタメ、ランチャー＆ツール、すべてのアプリの棚。評価・更新頻度・情報の充実度で総合的に並べています。

**カテゴリ**：9 カテゴリ・583 本——システムツール 126、ランチャー 104、IPTV 103、ストリーミング 87、メディアセンター 66、動画プレーヤー 42、TV ブラウザー 24、ファイルマネージャー 21、ゲーム 10。

**検索**：中国語、英語、ピンイン、頭文字、パッケージ名に対応。たとえば `tv` と入力すると TV 関連アプリが見つかります。

**アプリ詳細**：GitHub スター数とダウンロード数、カテゴリ、パッケージサイズとバージョン、オープンソースライセンス、最終更新日、複数の実機スクリーンショットと D-pad で切り替えられるフルスクリーンライトボックス、アプリ紹介、ソースの QR コード、要求権限を表示します。

**ダウンロードとインストール**：中国本土では使えるミラーを自動選択し、HTTP Range でレジューム。ダウンロード後にサイズと SHA-256 を検証してからシステムインストーラーに渡します。Huawei の Pure Mode、TCL、Skyworth、YunOS などサードパーティー製アプリのインストールを制限する TV ファームウェア向けに具体的なヒントを表示します。

**アプリの更新**：GitHub Releases で TVAppStore 本体の新バージョンを確認し、ダウンロード・検証・インストールします。

**TV 体験**：D-pad リモコンでのフォーカス移動と記憶、オフラインファーストのローカルキャッシュ、English / 简体中文の UI（システム言語に追従し、設定で切り替え可能）、`MENU` / `M` キーでいつでも設定を開けます。

<a name="スクリーンショット"></a>

## スクリーンショット

<p align="center">
  <a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="49%" alt="探索ホーム"></a>
  <a href="screenshots/en/categories.jpg"><img src="screenshots/en/categories.jpg" width="49%" alt="カテゴリ"></a>
</p>
<p align="center"><sub>探索：編集部おすすめとアプリの棚</sub> &nbsp;&nbsp;&nbsp; <sub>カテゴリ：カテゴリ別に全アプリを絞り込み</sub></p>

<p align="center">
  <a href="screenshots/en/search.jpg"><img src="screenshots/en/search.jpg" width="49%" alt="検索"></a>
  <a href="screenshots/en/detail-top.jpg"><img src="screenshots/en/detail-top.jpg" width="49%" alt="アプリ詳細"></a>
</p>
<p align="center"><sub>検索：中国語 / 英語 / ピンイン / 頭文字 / パッケージ名</sub> &nbsp;&nbsp;&nbsp; <sub>詳細：スター数、ダウンロード数、ライセンス、更新日</sub></p>

<p align="center">
  <a href="screenshots/en/detail-preview.jpg"><img src="screenshots/en/detail-preview.jpg" width="49%" alt="スクリーンショット、紹介、権限"></a>
  <a href="screenshots/en/lightbox.jpg"><img src="screenshots/en/lightbox.jpg" width="49%" alt="スクリーンショットのライトボックス"></a>
</p>
<p align="center"><sub>スクリーンショット、アプリ紹介、要求権限</sub> &nbsp;&nbsp;&nbsp; <sub>ライトボックス：D-pad で前後に切り替え</sub></p>

<p align="center">
  <a href="screenshots/en/settings.jpg"><img src="screenshots/en/settings.jpg" width="49%" alt="設定"></a>
  <a href="screenshots/en/update.jpg"><img src="screenshots/en/update.jpg" width="49%" alt="ソフトウェアアップデート"></a>
</p>
<p align="center"><sub>設定：表示言語とバージョン情報</sub> &nbsp;&nbsp;&nbsp; <sub>ソフトウェアアップデート：GitHub Releases を確認</sub></p>

[簡体字中国語のスクリーンショット](../README.md#截图) · [繁體中文截圖](README.zh-TW.md#截圖)

> アプリの UI は現在 **English** と **简体中文** のみです。このページのスクリーンショットは英語 UI の実機画面です。

<a name="インストールと使い方"></a>

## インストールと使い方

<details>
<summary>USB メモリからインストール</summary>

ビルドした APK（または Releases で配布された APK）を USB メモリにコピーして TV に挿し、TV 標準のファイルマネージャーで開き、案内に従ってインストールを許可します。インストール後、アプリ一覧に TVAppStore が表示されます。
</details>

<details>
<summary>ADB でインストール</summary>

TV で開発者モードと USB デバッグを有効にしてから、パソコンのターミナルで実行します：

```bash
adb connect <TV の IP>:5555
adb install -r TVAppStore.apk
adb shell monkey -p com.tvappstore.tv -c android.intent.category.LEANBACK_LAUNCHER 1
```

リポジトリの `scripts/start-tv-emulator.ps1` は Android TV エミュレーターを起動してデバッグ版をインストールするので、まずパソコンで試せます。
</details>

<details>
<summary>初回インストール時の「提供元不明」の表示</summary>

TVAppStore はシステムインストーラーでアプリをインストールするため、「提供元不明のアプリ」のインストール許可が必要です。案内に従って TVAppStore に「不明なアプリのインストール」を許可して戻ると、インストールが続行されます。Huawei / Honor（Pure Mode、拡張保護）、TCL / FFALCON、Skyworth / Coocaa、YunOS のボックスでは、それぞれ解除のヒントが表示されます。
</details>

<details>
<summary>中国本土で読み込みに時間がかかる理由</summary>

GitHub と F-Droid は中国本土で制限されたり接続できなかったりします。TVAppStore は起動後にバックグラウンドで利用可能なミラーを探し、最速のミラーでアイコンとスクリーンショットを読み込みます。APK のダウンロードもミラーとレジュームに対応しています。ミラーの帯域は限られているため、詳細ページの最初のスクリーンショットには数秒かかることがあります。
</details>

<details>
<summary>ダウンロードは安全ですか？検証されますか？</summary>

ダウンロード後にファイルサイズと SHA-256（カタログに値がある場合）を検証し、検証に失敗した APK はインストールされません。収録しているのはオープンソースアプリのみで、詳細ページでデータソース（GitHub / F-Droid）、ライセンス、ソースリポジトリの QR コードを確認できます。
</details>

<details>
<summary>表示言語の切り替えとアップデート確認</summary>

どの画面でもリモコンの `MENU` キー（キーボードは `M`）で設定を開けます。表示言語は English と 简体中文 に対応し、初期値は TV のシステム言語に従います。「アップデート確認」では GitHub Releases から TVAppStore 本体の新バージョンを確認します。
</details>

<details>
<summary>アプリ一覧はオフラインで使えますか？</summary>

初回起動時に APK に同梱されたカタログがローカルデータベースに取り込まれます。その後は閲覧・検索・詳細ページがネットワークなしで動作し、アイコン、スクリーンショット、APK のダウンロードのみ通信が必要です。
</details>

<a name="開発"></a>

## 開発

**カタログビルダー（Python 3.12+）**：

```powershell
cd catalog-builder
pip install -r requirements.txt
python main.py init-db
python main.py run            # 全工程：discover -> analyze -> verify -> collect-assets -> build
python -m unittest discover -s tests -v
```

**TV アプリ（Kotlin + Jetpack Compose for TV）**：

```powershell
cd android-app
gradle :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

JDK 17、Android SDK 35、Gradle 8.11 が必要です。CI は [.github/workflows](../.github/workflows) にあり、`build-and-publish.yml` がユニットテストとカタログ Schema 検証を、`discover-incremental.yml` が新規アプリの差分探索を行います。

詳しい設計資料：[アーキテクチャとデータフロー](ARCHITECTURE.md) · [Python ↔ Schema ↔ Kotlin フィールド対応](DATA_MODEL_MAPPING.md) · [アーキテクチャ決定記録](ADR/001-core-architecture.md)

<a name="プロジェクト構成"></a>

## プロジェクト構成

TVAppStore は独立しながら連携する 2 つの部分で構成されています：

- **`catalog-builder/`**（Python 3.12+）：自動探索、一次選別、メタデータと APK 分析、TV 互換性スコアリング、重複排除、人手レビュー、標準化カタログ生成、Schema 検証、カタログ署名。
- **`android-app/`**（Kotlin + Jetpack Compose for TV）：Local-First、Cache-First、オフライン重視、D-pad リモコン優先の TV 向けアプリストアクライアント。

```text
TVAppStore/
├── android-app/              # Android TV クライアント (Kotlin + Compose for TV)
├── catalog-builder/          # Python カタログビルダーと探索エンジン
│   ├── discovery/            # データソースアダプター (GitHub / F-Droid / ...)
│   ├── analyzer/             # 一次選別、APK/Manifest/ハードウェアと TV 互換性分析
│   ├── metadata/             # README / Release 解析、画像収集と分類器
│   ├── scoring/              # TV 互換性スコアリング
│   ├── deduplication/        # マルチソース重複排除
│   ├── verification/         # APK とソースの信頼性検証
│   ├── storage/              # SQLite データベースとマイグレーション
│   ├── generator/            # カタログ生成、検証、アセット最適化
│   ├── config/               # keywords / categories / sources / scoring 設定
│   └── tests/                # ユニットテストと契約テスト
├── schema/
│   └── catalog.schema.json   # Python と Kotlin が共有する唯一のカタログ契約
├── docs/                     # アーキテクチャ文書、フィールド対応、ADR、多言語 README
├── scripts/                  # エミュレーター起動などのローカル開発スクリプト
└── .github/workflows/        # カタログビルドと差分探索 CI
```

現在のカタログ：583 本のアプリ（GitHub 567、F-Droid 22）、2,250 枚のスクリーンショット、スター合計 732,734、ダウンロード合計 35,623,152。

<a name="ライセンス"></a>

## ライセンスと謝辞

本プロジェクトは [MIT ライセンス](../LICENSE) で公開されています。カタログ内のすべてのアプリはオープンソースプロジェクトであり、著作権とライセンスは各作者に帰属します。TVAppStore は発見・整理・インストールのみを行い、アプリの内容を改変しません。[Jellyfin](https://github.com/jellyfin/jellyfin-androidtv)、[SmartTube](https://github.com/yuliskov/SmartTube)、[Moonlight](https://github.com/moonlight-stream)、[HaloTV](https://github.com/Null9797/halo-tv) などのオープンソース活動と、F-Droid が提供するアプリメタデータに感謝します。

フィードバックと不具合報告：[GitHub Issues](https://github.com/Gokotx/TVAppStore/issues)