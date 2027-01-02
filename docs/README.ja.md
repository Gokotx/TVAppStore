<p align="center"><a href="../README.md">简体中文</a> &nbsp;·&nbsp; <a href="README.en.md">English</a> &nbsp;·&nbsp; <a href="README.zh-TW.md">繁體中文</a> &nbsp;·&nbsp; <strong>日本語</strong> &nbsp;·&nbsp; <a href="README.ko.md">한국어</a> &nbsp;·&nbsp; <a href="README.es.md">Español</a> &nbsp;·&nbsp; <a href="README.pt-BR.md">Português (BR)</a> &nbsp;·&nbsp; <a href="README.ru.md">Русский</a></p>

<p align="center"><a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="100%" alt="TVAppStore の探索ホーム：編集部おすすめのヒーローカルーセルとアプリの棚"></a></p>

<p align="center">
  <a href="https://github.com/Gokotx/TVAppStore/releases/latest"><img src="https://img.shields.io/badge/version-0.2.1-0969da?style=flat" alt="バージョン 0.2.1"></a>
  <a href="https://github.com/Gokotx/TVAppStore/stargazers"><img src="https://img.shields.io/github/stars/Gokotx/TVAppStore?style=flat&amp;label=Stars&amp;color=bf8700&amp;cacheSeconds=3600" alt="GitHub Stars"></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-0969da?style=flat" alt="GPL-3.0 ライセンス"></a>
  <a href="../android-app/app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-8.0%2B-087e9f?style=flat" alt="Android 8.0 以上対応"></a>
</p>

<p align="center"><strong>TVAppStore は Android TV / Google TV 向けのオープンソース TV アプリストアです。</strong><br>TV 向けに最適化された GitHub のオープンソースアプリを自動収集し、テレビで直接ダウンロードして使えるようにします。リモコン操作に最適化し、オフラインでも使え、ダウンロード後に検証してインストールします。</p>

<p align="center"><strong><a href="#ダウンロード">ダウンロード</a></strong> &nbsp;·&nbsp; <a href="#機能">機能</a> &nbsp;·&nbsp; <a href="#スクリーンショット">スクリーンショット</a> &nbsp;·&nbsp; <a href="#インストールと使い方">インストールと使い方</a> &nbsp;·&nbsp; <a href="#開発">開発</a></p>

> **免責事項**：本プロジェクトのコードは [GPL-3.0](../LICENSE) でライセンスされています。本プロジェクトで紹介・ダウンロードされるサードパーティ製アプリの著作権は各作者に帰属し、本プロジェクトは索引のみを提供します。本プロジェクトを通じてダウンロードしたアプリは、ダウンロード後 24 時間以内に削除してください。

<a name="ダウンロード"></a>

## ダウンロード

**Android TV / Google TV（Android 8.0+）** に対応。

| やりたいこと | はじめに |
| :--- | :--- |
| TV 用 APK を入手 | [GitHub Releases](https://github.com/Gokotx/TVAppStore/releases/latest)（アプリ内の「設定 → アップデート確認」で新しいバージョンを自動確認） |
| 自分でビルド | 下記 [開発](#開発) を参照：`gradle :app:assembleDebug` |
| TV にインストール | [インストールと使い方](#インストールと使い方) · USB メモリ · ADB |
| アプリ情報の追加・修正 | [掲載申請と情報ガイドライン](#submit) · GitHub Issues |
| ソースとライセンスを確認 | [android-app](../android-app) · [catalog-builder](../catalog-builder) · [GPL-3.0](../LICENSE) |

<a name="機能"></a>

## 機能

**探索ホーム**：編集部おすすめのヒーローカルーセル（左右キーで切り替え）と、編集部おすすめ、トップチャート、メディア＆エンタメ、ランチャー＆ツール、すべてのアプリの棚。評価・更新頻度・情報の充実度で総合的に並べています。

**カテゴリ**：システムツール、ランチャー、IPTV、ストリーミング、メディアセンター、動画プレーヤー、TV ブラウザー、ファイルマネージャー、ゲームの各カテゴリでアプリを絞り込めます。

**検索**：中国語、英語、ピンイン、頭文字、パッケージ名に対応。たとえば `tv` と入力すると TV 関連アプリが見つかります。検索画面には Apple TV 風のアルファベットキーボードとピンインのフォールバックを用意しています。

**アプリ詳細**：GitHub スター数とダウンロード数、カテゴリ、パッケージサイズとバージョン、オープンソースライセンス、最終更新日、複数の実機スクリーンショットと D-pad で切り替えられるフルスクリーンライトボックス、アプリ紹介、ソースの QR コード、要求権限を表示します。

**インストール済み**：新しい「インストール済み」タブで端末内のアプリを一覧表示し、起動・アンインストール・更新に対応。タブを開くと自動更新し、システム設定などのシステム項目を除外してキャッシュを保持します。「QR コードでインストール」からプッシュしたアプリは、元のページ、APK URL、バージョン、署名を記録し、バックグラウンドで元のページを再解析して新しいバージョンを確認します。

**QR コードでインストール**：設定画面の「QR コードでインストール」で LAN 用 QR コードと H5 プッシュページを表示します。スマートフォンで読み取った後、自動検出された APK リンクまたは候補パッケージをページ上で確認して TV にプッシュできます。キャンセル後も再試行でき、H5 ページは Apple 風のモーダルとズーム・横スクロールのロックを採用しています。

**ダウンロードとインストール**：中国本土では使えるミラーを自動選択し、HTTP Range でレジューム。ダウンロード後にサイズと SHA-256 を検証してからシステムインストーラーに渡します。Huawei の Pure Mode、TCL、Skyworth、YunOS などサードパーティー製アプリのインストールを制限する TV ファームウェア向けに具体的なヒントを表示します。インストール結果は厳密に検証し、キャンセルやベンダーインストーラーの中止を成功と誤報告せず、同一バージョンの再インストールにも対応します。アプリ内でダウンロード・プッシュした APK は、インストール後またはキャンセル後に自動削除されます。

**アプリの更新**：GitHub Releases で TVAppStore 本体の新バージョンを確認し、ダウンロード・検証・インストールします。リンクからプッシュしてインストールしたアプリも「インストール済み」タブでバックグラウンド更新確認を行います。

**TV 体験**：D-pad リモコンでのフォーカス移動と記憶、オフラインファーストのローカルキャッシュ、English / 简体中文の UI（システム言語に追従し、設定で切り替え可能）、`MENU` / `M` キーまたは各タブ右上の設定ボタンでいつでも設定を開けます。外観はダーク / ライト / 自動に対応します。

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

<p align="center">
  <a href="screenshots/en/scan-install.jpg"><img src="screenshots/en/scan-install.jpg" width="49%" alt="QR コードでインストール"></a>
  <a href="screenshots/en/scan-install-phone.jpg"><img src="screenshots/en/scan-install-phone.jpg" width="49%" alt="スマホ側の QR インストールページ"></a>
</p>
<p align="center"><sub>QR コードでインストール：テレビ側の LAN QR コード</sub> &nbsp;&nbsp;&nbsp; <sub>スマホ側 H5：APK をアップロードまたはリンクを貼り付け、パッケージを選んでテレビへ送信</sub></p>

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

ダウンロード後にファイルサイズと SHA-256（カタログに値がある場合）を検証し、検証に失敗した APK はインストールされません。オープンソースアプリに加え、公式サイトで Android TV 版を配布している公式アプリも収録し、詳細ページでデータソース（GitHub / F-Droid / 公式サイト）、ライセンス、ソースの QR コードを確認できます。
</details>

<details>
<summary>表示言語の切り替えとアップデート確認</summary>

どの画面でもリモコンの `MENU` キー（キーボードは `M`）または各タブ右上の設定ボタンで設定を開けます。表示言語は English と 简体中文 に対応し、初期値は TV のシステム言語に従います。外観はダーク / ライト / 自動を選べ、「アップデート確認」では GitHub Releases から TVAppStore 本体の新バージョンを確認します。
</details>

<details>
<summary>スマートフォンの QR コードで TV にアプリをインストールするには？</summary>

TV とスマートフォンを同じ LAN に接続し、設定 → 右上の「QR コードでインストール」を開き、TV に表示された QR コードをスマートフォンで読み取って H5 プッシュページを開きます。ページが現在のリンク内の APK を自動検出するか候補パッケージを一覧表示するので、確認して TV にプッシュするとインストールできます。キャンセルや失敗後も再試行でき、プッシュした記録は「インストール済み」タブに残ります。
</details>

<details>
<summary>インストール済みアプリの管理と、ダウンロードした APK の行き先</summary>

「インストール済み」タブは開くと自動更新し、起動・アンインストール・更新の案内に対応し、システム設定などのシステム項目を除外します。QR コードでプッシュしたアプリは元のページを記録し、バックグラウンドで新バージョンを確認します。アプリ内でダウンロード・プッシュした APK は、インストール後またはユーザーがキャンセルすると自動削除され、内部キャッシュや Downloads にファイルを残しません。
</details>

<details>
<summary>アプリ一覧はオフラインで使えますか？</summary>

初回起動時に APK に同梱されたカタログがローカルデータベースに取り込まれます。その後は閲覧・検索・詳細ページがネットワークなしで動作し、アイコン、スクリーンショット、APK のダウンロードのみ通信が必要です。
</details>

<a name="submit"></a>

## 掲載申請と情報ガイドライン

TVAppStore は公開されたオープンソースの Android アプリに加え、公式サイトで Android TV 版を配布している公式アプリも収録します。いずれも Android TV / Google TV で実際に動作する必要があります。自動探索に加えて、リポジトリの作者が掲載申請できます。

### 公式サイトの Android TV アプリ

公式 TV アプリストアにないものの、ベンダーが公式サイトで Android TV 版 APK を配布しているアプリは、`catalog-builder/config/official_sites.yaml` で精査して収録します。ビルドは公式ページから実際の APK リンクを抽出し、HTTP Range で APK Manifest を検証します。

- パッケージ名は設定と一致し、Manifest に `LEANBACK_LAUNCHER` と `android.software.leanback`、タッチスクリーン不要、TV バナーなどの TV 根拠が必要です；
- バージョン、minSdk/targetSdk、ABI、権限、ファイルサイズはすべて実際の APK と HTTP 応答から取得し、推測や捏造はしません。公式サイトがチェックサムを公開していない場合は SHA-256 を空にします；
- ABI 別の分割 APK は同じバージョンの複数ダウンロードとしてまとめます。サイトが提供しないダウンロード数などは 0 にせず空のままにします；
- カタログは公式ダウンロード URL のみを索引し、APK をホスト・ミラーしません。同じパッケージが GitHub / F-Droid に既にある場合は既存の出典を残します。

公式アプリの詳細ページではデータソースが「公式サイト」と表示されます。

### 掲載申請（GitHub Topic）

1. GitHub リポジトリの **About → Topics** に `tvappstore` を追加します（`android-tv`、`leanback`、`google-tv` などの TV 関連 Topic も併記できます）。
2. 次の条件を満たしていることを確認してください：
   - 公開リポジトリでアーカイブされておらず、直近 3 年以内に更新がある；
   - GitHub Releases の APK アセットの合計ダウンロード数が 100 以上（`downloads ≥ 100`）；
   - ソースの `AndroidManifest.xml`、または Release の APK 内 Manifest に TV 向けの宣言が少なくとも 1 つある：`LEANBACK_LAUNCHER` エントリ、`<uses-feature android:name="android.software.leanback" .../>`、`android:banner`；
   - `.apk` アセットを含む GitHub Release が少なくとも 1 つある（APK をソースツリーにコミットする必要はありません）；
   - オープンソースライセンス（LICENSE）を明記している（GitHub が認識した SPDX ライセンスを表示し、認識できない場合は「未宣言」と表示します）。
3. カタログビルドは `topic:tvappstore` を全ページ検索し、キーワード一致・検索順位に依存しません。GitHub リポジトリはダウンロード数の条件（GitHub Releases の APK アセットの合計ダウンロード数 ≥ 100）を満たす場合のみ検証・収録されます。Topic の追加は検証キューへの優先登録にすぎず、パッケージ名・バージョン・権限・TV 対応は実際の Manifest / APK で検証されます。検証に通らない、または利用可能な APK がないリポジトリは収録されません。

### 情報ガイドライン

ストアに表示する情報はすべてリポジトリと Release から自動で読み取ります。次のように用意すると、アイコン欠落・スクリーンショットなし・紹介文なしを避けられます：

| 表示項目 | 読み取り方法と要件 |
| :--- | :--- |
| アプリ名 | GitHub リポジトリ名から取得（`-`・`_` は空白に置換、最大 48 文字）。短いアプリ名をリポジトリ名にするのがおすすめです |
| ひとこと紹介 | リポジトリ About の Description。一覧と検索結果に使用 |
| 紹介文 | README 冒頭のプレーンテキスト最大 3 段落（約 520 文字）。中国語と英語は分けて用意できます：`README.md` を英語、`README.zh.md` / `README.zh-CN.md` / `README_zh.md` などを中国語に（中国語 README は英語として扱われません）。`README_EN.md` / `README.en.md` も英語ソースとして読み取ります |
| アイコン | 推奨：`fastlane/metadata/android/en-US/images/icon.png`。リポジトリ内の `icon` / `logo` / `ic_launcher` という名前の PNG/JPG/WebP も可。正方形に近いこと（縦横比 0.8–1.25、一辺 96 px 以上、512×512 推奨）。GitHub アバターは使用しません |
| バナー / ヒーロー | 推奨：`fastlane/metadata/android/en-US/images/tvBanner.png`、`featureGraphic.png`（同フォルダの `tvBanner/1.png`、`featureGraphic/1.png` も可）。README で参照したファイル名に `banner` / `feature` / `cover` / `hero` / `header` / `backdrop` / `promo` / `poster` を含む画像も対象。横長で 480×240 以上かつ縦横比 1.25 以上、16:9（1920×1080 または 1280×720）推奨。ない場合は最初のスクリーンショットを使用 |
| TV スクリーンショット | 横長で 480×240 以上、縦横比 1.05 以上、最大 6 枚表示。優先順は `fastlane/metadata/android/en-US/images/tvScreenshots/1.png`–`4.png`（予備として `phoneScreenshots/1.png`–`4.png`）、次に README の画像（Markdown・HTML・相対パス対応）と `screenshots/`、`previews/`、`images/`、`docs/` などの画像。名前に `tv` / `leanback` を含むものが優先され、`phone` / `tablet` は後回し。バッジ・QR コード・SVG・動画リンクは無視。16:9 推奨 |
| カテゴリ | リポジトリ名・Description・Topics・README のキーワードから自動分類。選択肢：`media-center`、`video-player`、`streaming`、`iptv`、`launcher`、`browser`、`file-manager`、`games`、`system-tools`。About にアプリの種類を書き、関連 Topic を追加してください |
| バージョンと APK | `.apk` アセットを含む GitHub Release を新しい順に最大 10 件取得し、バージョン名は Release Tag。ABI 別 APK はファイル名に `arm64-v8a`、`armeabi-v7a`、`x86_64`、`x86` を含め、共通 APK は `universal` / `all` / `fat` とします |
| 更新日とダウンロード数 | 更新日は APK を含む最新 Release の公開日時（Release がなければリポジトリの最終 push 日時）。ダウンロード数は収録した各バージョンの GitHub Release アセットの合計。SHA-256 ダイジェスト付きのアセットはダウンロード後に検証します |
| 権限とパッケージ名 | Manifest（依存モジュールや APK 内 Manifest を含む）から `uses-permission` とパッケージ名を自動取得するため、README に重複して書く必要はありません |

<a name="開発"></a>

## 開発

**カタログビルダー（Python 3.12+）**：

```powershell
cd catalog-builder
pip install -r requirements.txt
python main.py init-db
python main.py run            # 全工程：discover -> analyze -> verify -> collect-assets -> build
python official_discovery.py  # allowlisted official-site discovery report
python official_site_apps.py --discover --dry-run  # verify official TV entries (drop --dry-run to write)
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
