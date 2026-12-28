# TVAppStore

面向 **Android TV / Google TV** 的第三方开源应用商店平台，包含两个独立但协同工作的核心部分：

- **`catalog-builder/`**（Python 3.12+）：自动发现、初筛、元数据与 APK 分析、TV 兼容性评分、去重、人工审核、标准化目录生成、Schema 校验与目录签名。
- **`android-app/`**（Kotlin + Jetpack Compose for TV）：Local-First、Cache-First、离线友好、D-pad 遥控器优先的电视端应用商店客户端。

## 目录结构

```text
TVAppStore/
├── android-app/              # Android TV 客户端 (Kotlin + Compose for TV)
├── catalog-builder/          # Python 目录构建与自动发现引擎
│   ├── discovery/            # 数据源适配器 (GitHub / F-Droid / ...)
│   ├── analyzer/             # 项目初筛、APK/Manifest/硬件与 TV 兼容性分析
│   ├── metadata/             # README / Release 解析、图片收集与分类器
│   ├── scoring/              # 可配置的 TV 兼容性评分引擎
│   ├── deduplication/        # 多源去重引擎
│   ├── verification/         # APK 与来源可信度校验
│   ├── storage/              # SQLite 数据库与迁移脚本
│   ├── generator/            # 目录生成、校验、签名与资源优化
│   ├── config/               # keywords / categories / sources / scoring 配置
│   └── tests/                # 单元测试与契约测试
├── schema/
│   └── catalog.schema.json   # Python 与 Kotlin 共享的唯一目录契约
├── docs/
│   ├── ARCHITECTURE.md       # 整体架构与数据流说明
│   ├── DATA_MODEL_MAPPING.md # Python <-> JSON Schema <-> Kotlin 字段映射
│   └── ADR/                  # 架构决策记录
└── .github/
    └── workflows/            # 后续 CI/CD 自动化发布工作流
```

## 开发阶段

当前进度：**Phase 0（工程初始化与架构确认）**。

后续按以下阶段逐步推进：
1. Phase 1：Catalog Builder MVP（GitHub + F-Droid 真实数据抓取、分析、评分、生成 `catalog.json`）
2. Phase 2：Android TV 客户端 MVP（首页、分类、搜索、详情、Room 缓存、D-pad 焦点）
3. Phase 3：下载与安装（断点续传、SHA-256 与签名校验、ABI 选择、安装流程）
4. Phase 4：目录安全与自动发布（Ed25519/ECDSA 验签、防回滚、GitHub Actions）
5. Phase 5：兼容性分析增强（源码深度静态分析、真实设备验证、测试集）
6. Phase 6：体验完善与扩展（更多数据源、排行榜、专题、更新提醒）

## 快速验证（Phase 0）

在 `catalog-builder/` 目录下运行测试：

```powershell
cd catalog-builder
python -m unittest discover -s tests -v
```