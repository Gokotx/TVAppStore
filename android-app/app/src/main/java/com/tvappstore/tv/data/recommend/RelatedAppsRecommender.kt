package com.tvappstore.tv.data.recommend

import com.tvappstore.tv.data.model.AppEntry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/**
 * Ranks related apps for a detail page using data already present in the catalog.
 *
 * The score is a deterministic weighted sum of:
 *  - category relevance: weighted overlap across *all* category assignments of both apps
 *  - tag similarity: IDF-weighted Jaccard over domain tags (generic platform/tech tags ignored)
 *  - popularity: log-scaled GitHub stars relative to the pool
 *  - downloads: log-scaled GitHub release download counts relative to the pool
 *  - recency: exponential decay on updatedAt (90-day half-life)
 *  - developer: same developer (case-insensitive)
 */
object RelatedAppsRecommender {
    const val DEFAULT_LIMIT = 8

    private const val WEIGHT_CATEGORY = 0.38
    private const val WEIGHT_TAGS = 0.20
    private const val WEIGHT_POPULARITY = 0.13
    private const val WEIGHT_DOWNLOADS = 0.10
    private const val WEIGHT_RECENCY = 0.11
    private const val WEIGHT_DEVELOPER = 0.08

    private const val RECENCY_HALF_LIFE_DAYS = 90.0
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    /** Tags shared by huge parts of the catalog and carrying no domain signal. */
    private val GENERIC_TAGS = setOf(
        "android",
        "androidtv",
        "android-tv",
        "android_tv",
        "google-tv",
        "googletv",
        "fire-tv",
        "firetv",
        "tv",
        "leanback",
        "kotlin",
        "java",
        "jetpack",
        "jetpack-compose",
        "compose",
        "flutter",
        "exoplayer",
        "media3",
        "material",
        "material-design",
        "open-source",
        "opensource",
    )

    private data class ScoredApp(val app: AppEntry, val score: Double)

    fun recommend(
        target: AppEntry,
        candidates: List<AppEntry>,
        nowMillis: Long = System.currentTimeMillis(),
        limit: Int = DEFAULT_LIMIT,
    ): List<AppEntry> {
        if (limit <= 0) return emptyList()
        val pool = candidates.filter { it.id != target.id }
        if (pool.isEmpty()) return emptyList()

        val targetCategories = categoryWeights(target)
        val targetTags = meaningfulTags(target)
        val targetDeveloper = developerKey(target)

        // Document frequency for IDF over the candidate pool.
        val poolTags = ArrayList<Set<String>>(pool.size)
        val documentFrequency = HashMap<String, Int>()
        for (candidate in pool) {
            val tags = meaningfulTags(candidate)
            poolTags.add(tags)
            for (tag in tags) {
                documentFrequency[tag] = (documentFrequency[tag] ?: 0) + 1
            }
        }
        val poolSize = pool.size.toDouble()
        val idfCache = HashMap<String, Double>()
        fun idf(tag: String): Double = idfCache.getOrPut(tag) {
            ln(1.0 + poolSize / (1.0 + (documentFrequency[tag] ?: 0)))
        }

        val maxStars = pool.maxOf { max(0, it.popularity.stars ?: 0) }.coerceAtLeast(1)
        val maxDownloads = pool.maxOf { max(0, it.popularity.downloads ?: 0) }.coerceAtLeast(1)
        val maxStarLog = ln(1.0 + maxStars)
        val maxDownloadLog = ln(1.0 + maxDownloads)

        val scored = pool.mapIndexed { index, candidate ->
            val categoryScore = categoryScore(targetCategories, categoryWeights(candidate))
            val tagScore = tagScore(targetTags, poolTags[index], ::idf)
            val popularityScore = popularityScore(candidate, maxStarLog)
            val downloadsScore = downloadsScore(candidate, maxDownloadLog)
            val recencyScore = recencyScore(candidate.updatedAt, nowMillis)
            val developerScore =
                if (targetDeveloper != null && targetDeveloper == developerKey(candidate)) 1.0 else 0.0
            val total = WEIGHT_CATEGORY * categoryScore +
                WEIGHT_TAGS * tagScore +
                WEIGHT_POPULARITY * popularityScore +
                WEIGHT_DOWNLOADS * downloadsScore +
                WEIGHT_RECENCY * recencyScore +
                WEIGHT_DEVELOPER * developerScore
            ScoredApp(candidate, total)
        }

        return scored
            .sortedWith(
                compareByDescending<ScoredApp> { it.score }
                    .thenByDescending { it.app.popularity.stars ?: 0 }
                    .thenByDescending { it.app.popularity.downloads ?: 0 }
                    .thenByDescending { it.app.updatedAt ?: "" }
                    .thenBy { it.app.id },
            )
            .take(limit)
            .map { it.app }
    }

    private fun categoryWeights(app: AppEntry): Map<String, Double> {
        val weights = HashMap<String, Double>()
        for (category in app.categories) {
            val key = category.id.trim().lowercase(Locale.ROOT)
            if (key.isEmpty()) continue
            val weight = category.confidence.coerceIn(0.05, 1.0) * if (category.isPrimary) 1.25 else 1.0
            val existing = weights[key]
            if (existing == null || weight > existing) weights[key] = weight
        }
        return weights
    }

    /**
     * Weighted overlap across all category assignments: shared weight divided by the larger
     * total weight of the two apps, so unrelated extra categories dilute the match.
     */
    private fun categoryScore(a: Map<String, Double>, b: Map<String, Double>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var shared = 0.0
        for ((id, weightA) in a) {
            val weightB = b[id] ?: continue
            shared += minOf(weightA, weightB)
        }
        if (shared <= 0.0) return 0.0
        val denominator = max(a.values.sum(), b.values.sum())
        return if (denominator <= 0.0) 0.0 else (shared / denominator).coerceIn(0.0, 1.0)
    }

    private fun meaningfulTags(app: AppEntry): Set<String> =
        app.tags.asSequence()
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() && it !in GENERIC_TAGS }
            .toSet()

    private fun tagScore(target: Set<String>, other: Set<String>, idf: (String) -> Double): Double {
        if (target.isEmpty() || other.isEmpty()) return 0.0
        var shared = 0.0
        var total = 0.0
        for (tag in target) {
            val weight = idf(tag)
            total += weight
            if (tag in other) shared += weight
        }
        for (tag in other) {
            if (tag !in target) total += idf(tag)
        }
        return if (total <= 0.0) 0.0 else (shared / total).coerceIn(0.0, 1.0)
    }

    private fun popularityScore(app: AppEntry, maxStarLog: Double): Double {
        val stars = app.popularity.stars ?: return 0.0
        if (stars <= 0 || maxStarLog <= 0.0) return 0.0
        return (ln(1.0 + stars) / maxStarLog).coerceIn(0.0, 1.0)
    }

    private fun downloadsScore(app: AppEntry, maxDownloadLog: Double): Double {
        val downloads = app.popularity.downloads ?: return 0.0
        if (downloads <= 0 || maxDownloadLog <= 0.0) return 0.0
        return (ln(1.0 + downloads) / maxDownloadLog).coerceIn(0.0, 1.0)
    }

    private fun recencyScore(updatedAt: String?, nowMillis: Long): Double {
        val updatedMillis = parseUpdatedAt(updatedAt) ?: return 0.0
        val ageDays = (nowMillis - updatedMillis).coerceAtLeast(0L).toDouble() / DAY_MS.toDouble()
        return exp(-ln(2.0) * ageDays / RECENCY_HALF_LIFE_DAYS).coerceIn(0.0, 1.0)
    }

    private fun developerKey(app: AppEntry): String? =
        app.developer?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }

    internal fun parseUpdatedAt(value: String?): Long? {
        val raw = value?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull()
            ?: runCatching {
                LocalDate.parse(raw.take(10)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            }.getOrNull()
    }
}
