<p align="center"><strong>简体中文</strong> &nbsp;·&nbsp; <a href="docs/README.en.md">English</a> &nbsp;·&nbsp; <a href="docs/README.zh-TW.md">繁體中文</a> &nbsp;·&nbsp; <a href="docs/README.ja.md">日本語</a> &nbsp;·&nbsp; <a href="docs/README.ko.md">한국어</a> &nbsp;·&nbsp; <a href="docs/README.es.md">Español</a> &nbsp;·&nbsp; <a href="docs/README.pt-BR.md">Português (BR)</a> &nbsp;·&nbsp; <a href="docs/README.ru.md">Русский</a></p>

<p align="center"><a href="docs/screenshots/zh/home.jpg"><img src="docs/screenshots/zh/home.jpg" width="100%" alt="TVAppStore 探索首页：编辑精选大图轮播与应用书架"></a></p>

<p align="center">
  <a href="https://github.com/Gokotx/TVAppStore/releases/latest"><img src="https://img.shields.io/badge/%E7%89%88%E6%9C%AC-0.2.0-0969da?style=flat" alt="版本 0.2.0"></a>
  <a href="https://github.com/Gokotx/TVAppStore/stargazers"><img src="https://img.shields.io/github/stars/Gokotx/TVAppStore?style=flat&amp;label=Stars&amp;color=bf8700&amp;cacheSeconds=3600" alt="GitHub Stars"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-0969da?style=flat" alt="MIT 许可"></a>
  <a href="android-app/app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-8.0%2B-087e9f?style=flat" alt="支持 Android 8.0 及以上"></a>
</p>

<p align="center"><strong>TVAppStore 是为 Android TV / Google TV 打造的第三方开源应用商店。</strong><br>收录 583 款开源电视应用，遥控器优先，离线可用，下载后校验安装。</p>

<p align="center"><strong><a href="#下载">下载</a></strong> &nbsp;·&nbsp; <a href="#功能">功能</a> &nbsp;·&nbsp; <a href="#截图">截图</a> &nbsp;·&nbsp; <a href="#安装与使用">安装与使用</a> &nbsp;·&nbsp; <a href="#开发">开发</a> &nbsp;·&nbsp; <a href="#项目结构">项目结构</a></p>

<a name="下载"></a>

## 下载

当前版本 **TVAppStore 0.2.0**，适用于 **Android TV / Google TV（Android 8.0+，minSdk 26）**。

| 我想做什么 | 从这里开始 |
| :--- | :--- |
| 获取电视端 APK | [GitHub Releases](https://github.com/Gokotx/TVAppStore/releases/latest)（仓库暂未发布正式版本；首次发布后，应用内「设置 → 检查更新」也会自动发现新版本） |
| 自己构建 APK | 见下方 [开发](#开发)：`gradle :app:assembleDebug` |
| 安装到电视 | [安装与使用](#安装与使用) · U 盘安装 · ADB 安装 |
| 新增/修正应用条目 | [数据目录](#项目结构) · `catalog-builder/` · GitHub Issues |
| 查阅源码与许可 | [android-app](android-app) · [catalog-builder](catalog-builder) · [MIT](LICENSE) |

<a name="功能"></a>

## 功能

**探索首页**：编辑精选大图轮播（可左右切换焦点），以及精选、榜单、媒体与娱乐、启动器与工具、全部应用等书架，按口碑、更新与资料完整度综合排序。

**分类浏览**：9 个分类共 583 款应用——系统工具 126、桌面启动器 104、IPTV 直播 103、在线串流 87、媒体中心 66、视频播放 42、电视浏览器 24、文件管理 21、游戏串流 10。

**搜索**：支持中文、英文、拼音、首字母和包名搜索，例如输入 `tv` 即可命中 TV 相关应用。

**应用详情**：GitHub 星标与下载量、类别、安装包大小与版本、开源许可、最近更新日期，多张实机预览图与可全屏浏览的截图灯箱（遥控器左右切换），应用简介、来源二维码、所需权限。

**下载与安装**：国内自动走可用镜像、HTTP Range 断点续传；下载完成后校验文件大小与 SHA-256，再交给系统安装器；对华为纯模式、TCL、创维、YunOS 等限制第三方安装的电视固件给出明确提示。

**应用更新**：通过 GitHub Releases 检查 TVAppStore 自身版本，下载、校验并安装。

**电视体验**：D-pad 遥控器全流程焦点记忆、离线优先的本地缓存、中英文界面（跟随系统语言，也可在设置中切换），按 `MENU` / `M` 键随时打开设置。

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

下载完成后会校验文件大小与 SHA-256（目录中提供校验值时），校验失败的安装包不会被安装。应用只收录开源项目，详情页可以看到数据来源（GitHub / F-Droid）、开源许可和源码二维码。
</details>

<details>
<summary>怎么切换界面语言、检查更新</summary>

在任意页面按遥控器的 `MENU` 键（外接键盘按 `M`）打开设置：界面语言支持 English 与 简体中文，默认跟随电视系统语言；「检查更新」会通过 GitHub Releases 检查 TVAppStore 自身的新版本。
</details>

<details>
<summary>应用列表是离线数据吗</summary>

首次启动会把随 APK 打包的目录数据导入本地数据库，之后的浏览、搜索、详情都不依赖网络，只有图标、预览图和 APK 需要联网下载。
</details>

<a name="开发"></a>

## 开发

**目录构建（Python 3.12+）**：发现、初筛、元数据与 APK 分析、去重、校验与标准化目录生成。

```powershell
cd catalog-builder
pip install -r requirements.txt
python main.py init-db
python main.py run            # 完整流水线：discover → analyze → verify → collect-assets → build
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

<a name="项目结构"></a>

## 项目结构

TVAppStore 由两个独立但协同工作的部分组成：

- **`catalog-builder/`**（Python 3.12+）：自动发现、初筛、元数据与 APK 分析、去重、人工审核、标准化目录生成、Schema 校验与目录签名。
- **`android-app/`**（Kotlin + Jetpack Compose for TV）：Local-First、Cache-First、离线友好、D-pad 遥控器优先的电视端应用商店客户端。

```text
TVAppStore/
├── android-app/              # Android TV 客户端 (Kotlin + Compose for TV)
├── catalog-builder/          # Python 目录构建与自动发现引擎
│   ├── discovery/            # 数据源适配器 (GitHub / F-Droid / ...)
│   ├── analyzer/             # 项目初筛、APK/Manifest/硬件与 TV 兼容性分析
│   ├── metadata/             # README / Release 解析、图片收集与分类器
│   ├── scoring/              # TV 兼容性评分引擎
│   ├── deduplication/        # 多源去重引擎
│   ├── verification/         # APK 与来源可信度校验
│   ├── storage/              # SQLite 数据库与迁移脚本
│   ├── generator/            # 目录生成、校验与资源优化
│   ├── config/               # keywords / categories / sources / scoring 配置
│   └── tests/                # 单元测试与契约测试
├── schema/
│   └── catalog.schema.json   # Python 与 Kotlin 共享的唯一目录契约
├── docs/                     # 架构文档、字段映射、ADR 与多语言 README
├── scripts/                  # 模拟器等本地开发脚本
└── .github/workflows/        # 目录构建与增量发现 CI
```

目录数据当前状态：583 款应用（GitHub 567、F-Droid 22），2250 张截图，累计星标 732,734、下载 35,623,152。

<a name="许可"></a>

## 许可与致谢

本项目使用 [MIT 许可](LICENSE)。应用目录中的所有应用均来自开源项目，版权与许可归各自作者；TVAppStore 只做发现、整理与安装，不修改任何应用内容。感谢 [Jellyfin](https://github.com/jellyfin/jellyfin-androidtv)、[SmartTube](https://github.com/yuliskov/SmartTube)、[Moonlight](https://github.com/moonlight-stream)、[HaloTV](https://github.com/Null9797/halo-tv) 等项目的开源工作，以及 F-Droid 提供的应用元数据。

问题反馈与建议：[GitHub Issues](https://github.com/Gokotx/TVAppStore/issues)