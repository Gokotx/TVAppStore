<p align="center"><strong>简体中文</strong> &nbsp;·&nbsp; <a href="docs/README.en.md">English</a> &nbsp;·&nbsp; <a href="docs/README.zh-TW.md">繁體中文</a> &nbsp;·&nbsp; <a href="docs/README.ja.md">日本語</a> &nbsp;·&nbsp; <a href="docs/README.ko.md">한국어</a> &nbsp;·&nbsp; <a href="docs/README.es.md">Español</a> &nbsp;·&nbsp; <a href="docs/README.pt-BR.md">Português (BR)</a> &nbsp;·&nbsp; <a href="docs/README.ru.md">Русский</a></p>

<p align="center"><a href="docs/screenshots/zh/home.jpg"><img src="docs/screenshots/zh/home.jpg" width="100%" alt="TVAppStore 探索首页：编辑精选大图轮播与应用书架"></a></p>

<p align="center">
  <a href="https://github.com/Gokotx/TVAppStore/releases/latest"><img src="https://img.shields.io/badge/%E7%89%88%E6%9C%AC-0.2.0-0969da?style=flat" alt="版本 0.2.0"></a>
  <a href="https://github.com/Gokotx/TVAppStore/stargazers"><img src="https://img.shields.io/github/stars/Gokotx/TVAppStore?style=flat&amp;label=Stars&amp;color=bf8700&amp;cacheSeconds=3600" alt="GitHub Stars"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-0969da?style=flat" alt="GPL-3.0 许可"></a>
  <a href="android-app/app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-8.0%2B-087e9f?style=flat" alt="支持 Android 8.0 及以上"></a>
</p>

<p align="center"><strong>TVAppStore 是为 Android TV / Google TV 打造的第三方开源应用商店。</strong><br>自动收录 GitHub 上适配 TV 端的开源应用，以及在厂商官网提供 Android TV 版的官方应用，方便在电视上直接下载使用；遥控器优先，离线可用，下载后校验安装。</p>

<p align="center"><strong><a href="#下载">下载</a></strong> &nbsp;·&nbsp; <a href="#功能">功能</a> &nbsp;·&nbsp; <a href="#截图">截图</a> &nbsp;·&nbsp; <a href="#安装与使用">安装与使用</a> &nbsp;·&nbsp; <a href="#开发">开发</a></p>

> **免责声明**：本项目代码以 [GPL-3.0](LICENSE) 授权。目录中展示和下载的第三方应用版权归各自作者所有，本项目仅提供索引；请于下载后 24 小时内删除通过本项目下载的应用。

<a name="下载"></a>

## 下载

适用于 **Android TV / Google TV（Android 8.0+）**。

| 我想做什么 | 从这里开始 |
| :--- | :--- |
| 获取电视端 APK | [GitHub Releases](https://github.com/Gokotx/TVAppStore/releases/latest)（应用内「设置 → 检查更新」会自动检查新版本） |
| 自己构建 APK | 见下方 [开发](#开发)：`gradle :app:assembleDebug` |
| 安装到电视 | [安装与使用](#安装与使用) · U 盘安装 · ADB 安装 |
| 新增/修正应用条目 | [主动收录与信息规范](#submit) · GitHub Issues |
| 查阅源码与许可 | [android-app](android-app) · [catalog-builder](catalog-builder) · [GPL-3.0](LICENSE) |

<a name="功能"></a>

## 功能

**探索首页**：编辑精选大图轮播（可左右切换焦点），以及精选、榜单、媒体与娱乐、启动器与工具、全部应用等书架。推荐顺序由目录构建服务按口碑、更新与资料完整度生成并写入目录，App 端只加载展示；服务端推荐更新后，App 启动或手动刷新会自动同步新目录。

**分类浏览**：按类别浏览应用——系统工具、桌面启动器、IPTV 直播、在线串流、媒体中心、视频播放、电视浏览器、文件管理、游戏串流。

**搜索**：支持中文、英文、拼音、首字母和包名搜索，例如输入 `tv` 即可命中 TV 相关应用；搜索页提供 Apple TV 风格字母键盘与拼音回退。

**应用详情**：GitHub 星标与下载量、类别、安装包大小与版本、开源许可、最近更新日期，多张实机预览图与可全屏浏览的截图灯箱（遥控器左右切换），应用简介、来源二维码、所需权限。

**已安装**：新增「已安装」标签页，列出本机应用并支持启动、卸载与更新；进入时自动刷新，过滤系统设置等系统条目并保留缓存。通过「扫码安装」推送安装的应用会记录来源页面、APK 地址、版本与签名，并在后台重新解析来源页面检查新版本。

**扫码安装**：在设置页点击「扫码安装」显示局域网二维码与 H5 推送页，手机扫码后可在页面中确认智能识别的 APK 链接或候选安装包并推送到电视；取消后可继续重试，H5 页面采用 Apple 风格弹窗并锁定缩放与横向滚动。

**下载与安装**：国内自动走可用镜像、HTTP Range 断点续传；下载完成后校验文件大小与 SHA-256，再交给系统安装器；对华为纯模式、TCL、创维、YunOS 等限制第三方安装的电视固件给出明确提示。安装结果严格校验，取消或厂商安装器中止时不会误报成功，兼容同版本重装；应用内下载或推送的 APK 在安装使用或取消后自动清理。

**应用更新**：通过 GitHub Releases 检查 TVAppStore 自身版本，下载、校验并安装；通过链接推送安装的应用也会在「已安装」页后台检查新版本。

**电视体验**：D-pad 遥控器全流程焦点记忆、离线优先的本地缓存、中英文界面（跟随系统语言，也可在设置中切换），按 `MENU` / `M` 键或各标签页右上角的设置按钮随时打开设置，外观支持深色 / 浅色 / 自动。

<a name="截图"></a>

## 截图

<p align="center">
  <a href="docs/screenshots/zh/home.jpg"><img src="docs/screenshots/zh/home.jpg" width="49%" alt="探索首页"></a>
  <a href="docs/screenshots/zh/categories.jpg"><img src="docs/screenshots/zh/categories.jpg" width="49%" alt="分类浏览"></a>
</p>
<p align="center"><sub>探索：编辑精选 + 应用书架</sub> &nbsp;&nbsp;&nbsp; <sub>分类：按类别筛选全部应用</sub></p>

<p align="center">
  <a href="docs/screenshots/zh/search.jpg"><img src="docs/screenshots/zh/search.jpg" width="49%" alt="搜索"></a>
  <a href="docs/screenshots/zh/detail-top.jpg"><img src="docs/screenshots/zh/detail-top.jpg" width="49%" alt="应用详情"></a>
</p>
<p align="center"><sub>搜索：中文 / 英文 / 拼音 / 首字母 / 包名</sub> &nbsp;&nbsp;&nbsp; <sub>详情：星标、下载量、许可与更新时间</sub></p>

<p align="center">
  <a href="docs/screenshots/zh/detail-preview.jpg"><img src="docs/screenshots/zh/detail-preview.jpg" width="49%" alt="预览图、简介与权限"></a>
  <a href="docs/screenshots/zh/lightbox.jpg"><img src="docs/screenshots/zh/lightbox.jpg" width="49%" alt="截图灯箱"></a>
</p>
<p align="center"><sub>预览图、应用简介与所需权限</sub> &nbsp;&nbsp;&nbsp; <sub>截图灯箱：遥控器左右切换</sub></p>

<p align="center">
  <a href="docs/screenshots/zh/settings.jpg"><img src="docs/screenshots/zh/settings.jpg" width="49%" alt="设置"></a>
  <a href="docs/screenshots/zh/update.jpg"><img src="docs/screenshots/zh/update.jpg" width="49%" alt="软件更新"></a>
</p>
<p align="center"><sub>设置：界面语言与版本信息</sub> &nbsp;&nbsp;&nbsp; <sub>软件更新：从 GitHub Releases 检查新版本</sub></p>

<p align="center">
  <a href="docs/screenshots/zh/scan-install.jpg"><img src="docs/screenshots/zh/scan-install.jpg" width="49%" alt="扫码安装"></a>
  <a href="docs/screenshots/zh/scan-install-phone.jpg"><img src="docs/screenshots/zh/scan-install-phone.jpg" width="49%" alt="手机端扫码安装页面"></a>
</p>
<p align="center"><sub>扫码安装：电视端局域网二维码</sub> &nbsp;&nbsp;&nbsp; <sub>手机端 H5：上传 APK 或粘贴链接，选择安装包推送到电视</sub></p>

[English screenshots](docs/README.en.md#screenshots)

<a name="安装与使用"></a>

## 安装与使用

<details>
<summary>使用 U 盘安装</summary>

把构建好的 APK（或 Releases 中下载的 APK）复制到 U 盘，插到电视上，用电视自带的文件管理器打开 APK，按系统提示允许安装即可。安装完成后，应用会出现在电视的应用列表中。
</details>

<details>
<summary>使用 ADB 安装</summary>

在电脑上打开终端，确认电视已开启开发者模式并允许 USB 调试：

```bash
adb connect <电视 IP>:5555
adb install -r TVAppStore.apk
adb shell monkey -p com.tvappstore.tv -c android.intent.category.LEANBACK_LAUNCHER 1
```

仓库里的 `scripts/start-tv-emulator.ps1` 会启动一台 Android TV 模拟器并安装调试版，方便先在电脑上试用。
</details>

<details>
<summary>首次安装应用时提示「未知来源」</summary>

TVAppStore 使用系统安装器安装应用，需要允许安装未知来源应用。按提示进入系统设置，为 TVAppStore 开启「允许安装未知应用」后返回，安装会继续。若电视是华为 / 荣耀（纯模式、增强防护）、TCL / 雷鸟、创维 / 酷开或 YunOS 盒子，应用内会给出对应的解锁提示。
</details>

<details>
<summary>国内网络为什么还需要等一会儿</summary>

GitHub 与 F-Droid 在国内经常被限速或无法直连。TVAppStore 会在启动后台探测可用的镜像，优先使用最快的镜像加载图标与预览图，APK 下载也支持镜像与断点续传。镜像带宽有限，首次打开详情页的预览图可能仍需要几秒。
</details>

<details>
<summary>下载安全吗？会校验吗</summary>

下载完成后会校验文件大小与 SHA-256（目录中提供校验值时），校验失败的安装包不会被安装。应用收录开源项目，以及在厂商官网提供 Android TV 版的官方应用；详情页可以看到数据来源（GitHub / F-Droid / 官网）、开源许可和来源二维码。
</details>

<details>
<summary>怎么切换界面语言、检查更新</summary>

在任意页面按遥控器的 `MENU` 键（外接键盘按 `M`），或点击各标签页右上角的设置按钮打开设置：界面语言支持 English 与 简体中文，默认跟随电视系统语言；外观可选深色、浅色或自动；「检查更新」会通过 GitHub Releases 检查 TVAppStore 自身的新版本。
</details>

<details>
<summary>怎么用手机扫码给电视安装应用</summary>

确保电视和手机连接在同一局域网，打开设置 → 右上角「扫码安装」，用手机扫描电视上的二维码打开 H5 推送页；页面会自动识别当前链接中的 APK 或列出候选安装包，确认后即可推送到电视安装。取消或失败后可以重新发起，推送记录会保留在「已安装」标签页。
</details>

<details>
<summary>已安装的应用怎么管理、更新的 APK 去哪了</summary>

「已安装」标签页会在进入时自动刷新，支持启动、卸载和更新提示，并过滤系统设置等系统条目；通过扫码推送安装的应用会记录来源页面并后台检查新版本。应用内下载或推送的 APK 在安装使用或用户取消后会自动删除，不会在内部缓存或 Downloads 中留下文件。
</details>

<details>
<summary>应用列表是离线数据吗</summary>

首次启动会把随 APK 打包的目录数据导入本地数据库，之后的浏览、搜索、详情都不依赖网络，只有图标、预览图和 APK 需要联网下载。App 启动或手动刷新时会尝试同步服务端最新目录（包含首页推荐顺序），同步失败不影响离线浏览。
</details>

<a name="submit"></a>

## 主动收录与信息规范

TVAppStore 收录公开的开源 Android 应用，以及在厂商官网提供 Android TV 版的官方应用；应用必须能在 Android TV / Google TV 上运行。除自动发现外，项目作者也可以主动让仓库进入抓取队列。

### 官网官方 TV 版

部分应用不在官方 TV 应用商店上架，但厂商会在官网提供 Android TV 版 APK。这类应用通过人工审核的官方下载页（`catalog-builder/config/official_sites.yaml`）收录：构建任务从官网页面提取真实 APK 链接，并用 HTTP Range 读取 APK Manifest 核验。

- 发现流程只访问 `catalog-builder/config/official_companies.yaml` 白名单中的主流互联网公司官网入口；页面、同站 JS 脚本与 APK/媒体资源都必须位于该公司允许的官方域名（含重定向后的最终域名），不会全量抓取整个互联网；
- 页面 HTML 中没有直链时，会限量扫描同站 JS 脚本中的 `.apk` 字面量，以及配置中显式声明的官方下载端点（如无 `.apk` 后缀的下载接口）；所有候选仍需读取真实 APK Manifest 核验包名与 TV 证据；
- 包名必须与配置一致，Manifest 必须声明 `LEANBACK_LAUNCHER` 入口，或声明 `android.hardware.type.television`（部分国内电视端应用只依赖电视系统桌面），并具备 `android.software.leanback`、非触屏依赖、电视横幅等 TV 证据；缺少明确 TV 证据、包名不符或 Manifest 无法读取的 APK 会被拒绝；
- 版本号、minSdk/targetSdk、ABI、权限与文件大小全部来自真实 APK 和 HTTP 响应，不猜测、不伪造；官网未提供校验值时不填写 SHA-256；
- 多架构拆分包合并为同一版本下的多个下载项；下载量等官网不提供的统计保持为空，不按 0 处理；
- 目录只索引官网下载地址，不托管也不镜像 APK；若同一包名已由 GitHub / F-Droid 收录，则保留原来源条目，不覆盖。

官方应用的详情页「数据来源」显示为「官网」。

### 主动收录（GitHub Topic）

1. 在 GitHub 仓库的 **About → Topics** 添加 `tvappstore`（可同时加上 `android-tv`、`leanback`、`google-tv` 等 TV 相关 Topic）。
2. 确认仓库满足以下条件：
   - 公开、未归档，且最近 3 年内有更新；
   - GitHub Releases 中 APK 资产的累计下载量至少 100 次（downloads ≥ 100）；
   - 源码 `AndroidManifest.xml` 或 Release 中 APK 的 Manifest 至少包含一项 TV 声明：`LEANBACK_LAUNCHER` 启动入口、`<uses-feature android:name="android.software.leanback" .../>` 或 `android:banner`；
   - 至少有一个 GitHub Release 附带 `.apk` 资产（不需要把 APK 提交进源码仓库）；
   - 仓库应声明开源许可（LICENSE）；目录会读取 GitHub 识别的 SPDX 许可并展示，无法识别时显示「未声明」。
3. 目录构建任务会搜索 `topic:tvappstore` 并完整分页，不依赖关键词匹配或搜索排名；所有 GitHub 仓库都必须符合下载量门槛（GitHub Releases 中 APK 资产累计下载量 ≥ 100）才会进入校验和收录。添加 Topic 只是让项目优先进入检查队列：包名、版本、权限和 TV 能力仍以真实 Manifest / APK 校验为准，校验不通过或没有可用 APK 的仓库不会被收录。

### 信息规范

商店展示的信息全部从仓库与 Release 自动读取。按下面的约定准备，可以避免图标缺失、截图空白或简介为空：

| 展示内容 | 读取方式与要求 |
| :--- | :--- |
| 应用名称 | 取 GitHub 仓库名（`-`、`_` 转为空格，最多 48 字符），建议直接用简洁的应用名作仓库名 |
| 一句话简介 | 仓库 About 的 Description，用于列表与搜索结果 |
| 应用简介 | README 开头的前 3 段纯文本（约 520 字符）。中英文可分别提供：`README.md` 写英文，`README.zh.md` / `README.zh-CN.md` / `README_zh.md` 等写中文（中文 README 不会被当作英文）；`README_EN.md` / `README.en.md` 也会作为英文来源 |
| 图标 | 推荐 `fastlane/metadata/android/en-US/images/icon.png`；也可使用仓库树中名为 `icon` / `logo` / `ic_launcher` 的 PNG/JPG/WebP。需接近正方形（宽高比 0.8–1.25、边长 ≥ 96 像素，推荐 512×512）；不会使用 GitHub 头像 |
| 横幅 / 主视觉 | 推荐 `fastlane/metadata/android/en-US/images/tvBanner.png`、`featureGraphic.png`（或同目录 `tvBanner/1.png`、`featureGraphic/1.png`）；也可在 README 中引用文件名含 `banner` / `feature` / `cover` / `hero` / `header` / `backdrop` / `promo` / `poster` 的图片。横图需 ≥ 480×240 且宽高比 ≥ 1.25，推荐 16:9（1920×1080 或 1280×720）；缺省时使用第一张截图 |
| 电视截图 | 横屏 ≥ 480×240、宽高比 ≥ 1.05，最多展示 6 张。优先 `fastlane/metadata/android/en-US/images/tvScreenshots/1.png`–`4.png`（`phoneScreenshots/1.png`–`4.png` 作为后备），其次是 README 中引用的图片（支持 Markdown、HTML 与相对路径）及 `screenshots/`、`previews/`、`images/`、`docs/` 等目录中的图片；文件名含 `tv` / `leanback` 的优先，含 `phone` / `tablet` 的排在后面；徽章、二维码、SVG 与视频链接会被忽略。推荐 16:9 |
| 分类 | 根据仓库名、Description、Topics 与 README 关键词自动归类，可选：`media-center`（媒体中心）、`video-player`（视频播放）、`streaming`（在线串流）、`iptv`（IPTV 直播）、`launcher`（桌面启动器）、`browser`（电视浏览器）、`file-manager`（文件管理）、`games`（游戏串流）、`system-tools`（系统工具）。在 About 中写明应用类型并添加相关 Topic 即可 |
| 版本与 APK | 读取 GitHub Releases 中带 `.apk` 资产的发布，按发布时间从新到旧最多保留 10 个版本，版本名取 Release Tag。多架构拆分包请在文件名中写明 `arm64-v8a`、`armeabi-v7a`、`x86_64`、`x86`，通用包写 `universal` / `all` / `fat` |
| 更新时间与下载量 | 更新时间取最新含 APK 的 Release 发布时间（没有 Release 时用仓库最近推送时间）；下载量为目录中记录的各版本 GitHub Release 资产下载次数合计；资产带 SHA-256 摘要时客户端下载后会校验 |
| 权限与包名 | 自动读取 Manifest（含依赖模块，或 APK 内的 Manifest）中的 `uses-permission` 与包名，无需在 README 中重复填写 |

<a name="开发"></a>

## 开发

**目录构建（Python 3.12+）**：发现、初筛、元数据与 APK 分析、去重、校验与标准化目录生成。

```powershell
cd catalog-builder
pip install -r requirements.txt
python main.py init-db
python main.py run            # 完整流水线：discover → analyze → verify → collect-assets → build
python official_discovery.py  # 白名单官网发现：输出候选与拒绝原因报告（不写目录）
python official_site_apps.py --discover --dry-run  # 发现并校验官网官方 TV 版条目（去掉 --dry-run 后写入 catalog/bootstrap）
python collect_recommendation_data.py  # 采集 README 与下载增长快照（raw.githubusercontent.com，不占 GitHub REST 配额）
python generate_home_feed.py  # 按 config/hero_apps.yaml 人工名单加权排序首页 Hero，并更新 catalog/bootstrap
python -m unittest discover -s tests -v
```

**电视端应用（Kotlin + Jetpack Compose for TV）**：

```powershell
cd android-app
gradle :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

需要 JDK 17、Android SDK 35 与 Gradle 8.11。CI 位于 [.github/workflows](.github/workflows)：`build-and-publish.yml` 运行单元测试并校验目录 Schema，`discover-incremental.yml` 增量发现新应用。

更多设计说明：[架构与数据流](docs/ARCHITECTURE.md) · [Python ↔ Schema ↔ Kotlin 字段映射](docs/DATA_MODEL_MAPPING.md) · [架构决策记录](docs/ADR/001-core-architecture.md)
