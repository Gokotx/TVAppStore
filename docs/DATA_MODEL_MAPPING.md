# 数据模型映射约定（JSON Schema ↔ Python ↔ Kotlin）

三端字段名统一使用 **camelCase**（JSON 序列化形态），Python 内部使用 `snake_case` 属性并通过 Pydantic `alias_generator` / `populate_by_name=True` 与 JSON 严格对齐；Kotlin 使用 `@SerialName`（`kotlinx.serialization`）显式映射。

| 对象 | JSON 字段 | Python (Pydantic) | Kotlin (`@Serializable`) |
|---|---|---|---|
| `Catalog` | `schemaVersion` | `schema_version: int` | `val schemaVersion: Int` |
| `Catalog` | `catalogVersion` | `catalog_version: int` | `val catalogVersion: Long` |
| `Catalog` | `generatedAt` | `generated_at: datetime` | `val generatedAt: String` |
| `Catalog` | `contentHash` | `content_hash: str` | `val contentHash: String` |
| `Catalog` | `signature` | `signature: CatalogSignature \| None` | `val signature: CatalogSignature?` |
| `Catalog` | `apps` | `apps: list[AppEntry]` | `val apps: List<AppEntry>` |
| `AppEntry` | `id` | `id: str` | `val id: String` |
| `AppEntry` | `packageName` | `package_name: str` | `val packageName: String` |
| `AppEntry` | `name` / `nameEn` | `name: str` / `name_en: str \| None` | `val name: String` / `val nameEn: String?` |
| `AppEntry` | `summary` / `description` | `summary: str` / `description: str` | `val summary: String` / `val description: String` |
| `AppEntry` | `pinyin` / `pinyinInitials` | `pinyin: str` / `pinyin_initials: str` | `val pinyin: String` / `val pinyinInitials: String` |
| `AppEntry` | `categories` | `categories: list[CategoryAssignment]` | `val categories: List<CategoryAssignment>` |
| `AppEntry` | `compatibility` | `compatibility: CompatibilityReport` | `val compatibility: CompatibilityReport` |
| `AppEntry` | `sources` | `sources: list[SourceRef]` | `val sources: List<SourceRef>` |
| `AppEntry` | `releases` | `releases: list[ReleaseInfo]` | `val releases: List<ReleaseInfo>` |
| `AppEntry` | `media` | `media: MediaAssets` | `val media: MediaAssets` |
| `AppEntry` | `popularity` | `popularity: PopularityInfo` | `val popularity: PopularityInfo` |
| `AppEntry` | `featured` | `featured: bool` | `val featured: Boolean` |
| `AppEntry` | `updatedAt` | `updated_at: datetime \| None` | `val updatedAt: String?` |
| `ApkAsset` | `sha256` | `sha256: str \| None`（仅官方/可信来源提供） | `val sha256: String?` |
| `ApkAsset` | `localSha256` | `local_sha256: str \| None`（本地计算指纹，非可信校验） | `val localSha256: String?` |
| `ApkAsset` | `isSplitApk` | `is_split_apk: bool` | `val isSplitApk: Boolean` |
| `CompatibilityReport` | `level` | `CompatibilityLevel` (`T1`–`T5`) | `CompatibilityLevel` (`T1`–`T5`) |
| `CompatibilityReport` | `score` | `score: int` (`0..100`) | `val score: Int` |
| `CompatibilityReport` | `confidence` | `confidence: float` (`0.0..1.0`) | `val confidence: Double` |
| `CompatibilityReport` | `evidence` | `evidence: list[CompatibilityEvidence]` | `val evidence: List<CompatibilityEvidence>` |
| `CompatibilityReport` | `negativeEvidence` | `negative_evidence: list[CompatibilityEvidence]` | `val negativeEvidence: List<CompatibilityEvidence>` |
| `CompatibilityReport` | `unknownEvidence` | `unknown_evidence: list[CompatibilityEvidence]` | `val unknownEvidence: List<CompatibilityEvidence>` |
| `CompatibilityReport` | `blockingReasons` | `blocking_reasons: list[BlockingReason]` | `val blockingReasons: List<BlockingReason>` |

## 空值与可信度语义

- 未知字段统一使用 `null`（而非空字符串或猜测值）。
- `ApkAsset.sha256` **只能**来自官方/可信来源（如 F-Droid 索引、开发者签名的 Release 校验文件）；若来源未提供，必须保持 `null`。
- `ReleaseInfo.signingCertSha256` 同理：仅记录可信来源提供的证书指纹。