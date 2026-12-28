# ADR-001：TVAppStore 核心架构与技术选型

- 状态：已接受
- 日期：2026-12-28

## 背景

需要构建一个面向 Android TV / Google TV 的第三方开源应用商店 **TVAppStore**，具备自动发现、多源聚合、TV 兼容性证据评分、离线优先体验和长期可扩展性。

## 关键决策

1. **双端解耦 + 单一契约**：`catalog-builder/`（Python 3.12+）与 `android-app/`（Kotlin + Jetpack Compose for TV）完全解耦，共享唯一的 `schema/catalog.schema.json`。
2. **纯静态目录分发**：首版不引入云后端、数据库服务、微服务或用户账号体系；由 GitHub Actions 定期运行 Catalog Builder 并发布静态 JSON 至 GitHub Pages / Releases。
3. **SQLite 作为 Builder 本地状态库**：记录已发现候选、搜索游标、数据源健康状态、分析证据、审核状态和变更历史，支持增量运行与断点续搜。
4. **Room + FTS5 作为客户端本地引擎**：首装读取内置 Bootstrap 目录，后续读取本地 Room；拼音与首字母由 Builder 预生成，搜索完全离线且不阻塞主线程。
5. **证据驱动的 T1–T5 兼容性模型**：不使用布尔值 `tvReady`；将 `level`、`score`、`confidence`、`evidence`、`negativeEvidence`、`unknownEvidence` 和 `blockingReasons` 分离。`UNKNOWN` 不按负面扣分，高分不能抵消硬性阻断条件。
6. **APK 工具复用**：真实 APK 解析优先调用 Android SDK 官方工具（`aapt2`、`apkanalyzer`、`apksigner`）；当本机缺少这些工具时，显式返回 `unknownEvidence` 与工具缺失状态，严禁伪造解析结果。
7. **目录签名**：默认采用 **Ed25519**（兼容预留 ECDSA P-256），私钥仅保存于本地安全路径或 GitHub Actions Secrets，公钥内置客户端。客户端强制校验证书签名、Schema 和单调递增 `catalogVersion`。
8. **安全边界清晰**：绝不把本地计算的 SHA-256 冒充官方提供的校验值；第三方镜像仅作传输加速，不能作为信任依据。

## 影响与约束

- 本机当前未安装 JDK、Gradle 与 Android SDK build-tools；Phase 1（Python Catalog Builder）可立即推进，Phase 2/3（Android 客户端编译与真实 APK 解析）前需安装 JDK 17+ 与 Android SDK Command-line Tools（含 `build-tools`）。