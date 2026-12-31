package com.tvappstore.tv.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Shared catalog contract models mirroring schema/catalog.schema.json.
 * Keep field names and nullability semantics in sync with catalog-builder/storage/models.py.
 */
@Serializable
data class Catalog(
    val schemaVersion: Int = 1,
    val catalogVersion: Long,
    val generatedAt: String,
    val contentHash: String,
    val signature: CatalogSignature? = null,
    val categories: List<CategoryDefinition> = emptyList(),
    val featuredCollections: List<Collection> = emptyList(),
    /** Server-side home feed: ordered shelf app IDs. The client only loads and displays it. */
    val homeFeed: CatalogHomeFeed? = null,
    val apps: List<AppEntry> = emptyList(),
)

@Serializable
data class CatalogSignature(
    val algorithm: String,
    val keyId: String,
    val value: String,
)

@Serializable
data class CategoryDefinition(
    val id: String,
    val name: String,
    val nameEn: String,
    val order: Int = 0,
)

@Serializable
data class Collection(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val appIds: List<String> = emptyList(),
)

@Serializable
data class CatalogHomeFeed(
    val algorithm: String? = null,
    val generatedAt: String? = null,
    val hero: List<String> = emptyList(),
    val editorial: List<String> = emptyList(),
    val charts: List<String> = emptyList(),
    val media: List<String> = emptyList(),
    val tools: List<String> = emptyList(),
    val all: List<String> = emptyList(),
)

@Serializable
data class CategoryAssignment(
    val id: String,
    val confidence: Double,
    val isPrimary: Boolean = false,
    val source: String = "rule",
)

@Serializable
data class PopularityInfo(
    val stars: Int? = null,
    val forks: Int? = null,
    val watchers: Int? = null,
    val openIssues: Int? = null,
    /** Sum of known GitHub release asset download counts. Null when no source provides stats. */
    val downloads: Int? = null,
)

@Serializable
enum class CompatibilityLevel {
    T1,
    T2,
    T3,
    T4,
    T5,
}

@Serializable
data class CompatibilityEvidence(
    val code: String? = null,
    val content: String,
    val source: String,
    val method: String,
    val confidence: Double,
    val detectedAt: String,
)

@Serializable
data class BlockingReason(
    val code: String,
    val message: String,
    val source: String? = null,
)

@Serializable
data class CompatibilityReport(
    val level: CompatibilityLevel = CompatibilityLevel.T4,
    val score: Int = 0,
    val confidence: Double = 0.0,
    val summary: String? = null,
    val evidence: List<CompatibilityEvidence> = emptyList(),
    val negativeEvidence: List<CompatibilityEvidence> = emptyList(),
    val unknownEvidence: List<CompatibilityEvidence> = emptyList(),
    val blockingReasons: List<BlockingReason> = emptyList(),
    val verifiedOnDevice: Boolean = false,
)

@Serializable
data class SourceRef(
    val type: String,
    val sourceId: String,
    val url: String,
    val repoFullName: String? = null,
    val trustLevel: String,
    val lastFetchedAt: String? = null,
)

@Serializable
data class ApkAsset(
    val url: String,
    val fileName: String,
    val sizeBytes: Long? = null,
    /** GitHub release asset download_count. Null when unavailable (e.g. F-Droid assets). */
    val downloadCount: Int? = null,
    val abis: List<String> = emptyList(),
    val minSdk: Int? = null,
    val targetSdk: Int? = null,
    /** Official or trusted-source SHA-256 only. Null when unavailable. */
    val sha256: String? = null,
    /** Locally computed fingerprint; never proves source authenticity. */
    val localSha256: String? = null,
    val signingCertSha256: String? = null,
    val isSplitApk: Boolean = false,
    val hasTvBanner: Boolean? = null,
    val sourceType: String,
)

@Serializable
data class ReleaseInfo(
    val versionName: String,
    val versionCode: Long? = null,
    val publishedAt: String? = null,
    val changelog: String? = null,
    val prerelease: Boolean = false,
    val releaseUrl: String? = null,
    val assets: List<ApkAsset> = emptyList(),
)

@Serializable
data class MediaAsset(
    val url: String,
    val source: String? = null,
    val license: String? = null,
    val width: Int? = null,
    val height: Int? = null,
)

@Serializable
data class MediaAssets(
    val icon: String? = null,
    val tile: String? = null,
    val banner: String? = null,
    val hero: String? = null,
    val screenshots: List<MediaAsset> = emptyList(),
)

@Serializable
enum class ReviewStatus {
    @SerialName("pending") PENDING,
    @SerialName("approved") APPROVED,
    @SerialName("rejected") REJECTED,
    @SerialName("deferred") DEFERRED,
}

@Serializable
data class AppEntry(
    val id: String,
    val packageName: String,
    val name: String,
    val nameEn: String? = null,
    val summary: String = "",
    val summaryEn: String? = null,
    val description: String = "",
    val descriptionEn: String? = null,
    val developer: String? = null,
    val website: String? = null,
    val repository: String? = null,
    val license: String? = null,
    val versionName: String? = null,
    val categories: List<CategoryAssignment> = emptyList(),
    val tags: List<String> = emptyList(),
    val permissions: List<String> = emptyList(),
    val pinyin: String = "",
    val pinyinInitials: String = "",
    val popularity: PopularityInfo = PopularityInfo(),
    val compatibility: CompatibilityReport = CompatibilityReport(),
    val sources: List<SourceRef> = emptyList(),
    val releases: List<ReleaseInfo> = emptyList(),
    val media: MediaAssets = MediaAssets(),
    val featured: Boolean = false,
    val reviewStatus: ReviewStatus = ReviewStatus.PENDING,
    val updatedAt: String? = null,
)