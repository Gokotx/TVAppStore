# TVAppStore 技术架构

## 1. 核心原则

1. **Local First**：客户端优先读取本地 Room 数据库。
2. **Cache First**：优先使用有效缓存（Bootstrap + Room + HTTP/图片/APK 缓存）。
3. **Network Async**：网络请求不阻塞首页与主要交互。
4. **Progressive Rendering**：先渲染已有内容，后台静默更新。
5. **Offline Friendly**：弱网、断网仍可浏览已缓存目录与管理本地应用。
6. **Source Independent**：每个数据源独立 Adapter、独立超时/退避/失败恢复。
7. **Verifiable**：目录签名、APK 文件完整性与来源签名严格分层。
8. **Extensible**：支持多源、多 Release、多 APK Asset 与未来目录分片。
9. **Evidence Based**：TV 兼容性判断基于可追溯证据（静态分析/Manifest/真机/人工）。
10. **Incremental**：增量发现与增量刷新，避免全量重复扫描。

## 2. 总体数据流

```text
GitHub / F-Droid / 其他公开源
        │
        ▼
Discovery Engine (SourceAdapter)
        │
        ▼
Qualification Engine (Android App 初筛)
        │
        ▼
Metadata & APK Analyzer (README / aapt2 / apkanalyzer / apksigner)
        │
        ▼
Compatibility Scorer (T1–T5 + score + confidence + evidence + blockingReasons)
        │
        ▼
Deduplication Engine (packageName > GitHub Repo ID > Repo URL > Source ID)
        │
        ▼
人工审核与精选 (SQLite + YAML override)
        │
        ▼
Catalog Generator -> JSON Schema Validation -> Ed25519/ECDSA Signing
        │
        ▼
GitHub Pages / Releases (静态目录服务)
        │
        ▼
Android TV 客户端 (Room + FTS5 + OkHttp + DownloadEngine + PackageInstaller)
```

## 3. 安全可信三层模型

| 层级 | 验证目标 | 机制 |
|---|---|---|
| 1. 目录可信 | 目录是否被篡改或回滚 | Ed25519 签名 + 公钥内置客户端 + 单调递增 `catalogVersion` |
| 2. 文件完整 | APK 下载是否损坏 | 文件大小 + SHA-256（来源提供时比对；未提供时明确标注 `null`） |
| 3. 来源真实 | APK 是否由预期开发者签名 | `apksigner` 证书指纹比对（F-Droid / 官方声明指纹） |

## 4. 目录分片预留

第一版支持单文件 `catalog.json`（便于 MVP 验证与内置 Bootstrap），Schema 同时预留 `catalog-manifest.json` 索引与分片扩展路径：
- `catalog-manifest.json`
- `featured.json`
- `categories.json`
- `apps/index.json`
- `apps/{appId}.json`