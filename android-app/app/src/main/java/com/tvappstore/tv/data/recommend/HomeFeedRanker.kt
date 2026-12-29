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
 * Ranking result for the home feed. Every shelf uses its own scoring profile so the
 * rows do not collapse into the same popularity-sorted list, and apps featured in
 * earlier shelves are not repeated in later shelves (except "All Apps").
 */
data class HomeFeed(
    val hero: List<AppEntry>,
    val editorial: List<AppEntry>,
    val charts: List<AppEntry>,
    val media: List<AppEntry>,
    val tools: List<AppEntry>,
    val all: List<AppEntry>,
)

object HomeFeedRanker {
    const val EDITORIAL_LIMIT = 6
    const val CHARTS_LIMIT = 6

    private const val DAY_MS = 24L * 60L * 60L * 1000L
    private const val RECENCY_HALF_LIFE_DAYS = 90.0

    private val MEDIA_CATEGORIES = setOf(
        "media-center",
        "video-player",
        "streaming",
        "iptv",
        "games",
        "music",
    )
    private val TOOL_CATEGORIES = setOf(
        "launcher",
        "browser",
        "file-manager",
        "system-tools",
    )
    private val TV_TAGS = setOf(
        "android-tv",
        "androidtv",
        "google-tv",
        "googletv",
        "fire-tv",
        "firetv",
        "leanback",
        "tv",
    )

    private class Signals(
        val app: AppEntry,
        val popularity: Double,
        val downloads: Double,
        val forks: Double,
        val recency: Double,
        val richness: Double,
        val tvAffinity: Double,
        val jitter: Double,
        val primaryCategory: String,
    )

    fun build(apps: List<AppEntry>, nowMillis: Long = System.currentTimeMillis()): HomeFeed {
        if (apps.isEmpty()) {
            return HomeFeed(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        }
        val pool = apps.distinctBy { it.id }
        val maxStars = pool.maxOf { max(0, it.popularity.stars ?: 0) }.coerceAtLeast(1)
        val maxDownloads = pool.maxOf { max(0, it.popularity.downloads ?: 0) }.coerceAtLeast(1)
        val maxForks = pool.maxOf { max(0, it.popularity.forks ?: 0) }.coerceAtLeast(1)
        val maxStarLog = ln(1.0 + maxStars)
        val maxDownloadLog = ln(1.0 + maxDownloads)
        val maxForkLog = ln(1.0 + maxForks)
        val day = Math.floorDiv(nowMillis, DAY_MS)

        val signalsById = pool.associate { app ->
            app.id to Signals(
                app = app,
                popularity = normalizeLog(app.popularity.stars, maxStarLog),
                downloads = normalizeLog(app.popularity.downloads, maxDownloadLog),
                forks = normalizeLog(app.popularity.forks, maxForkLog),
                recency = recencyScore(app.updatedAt, nowMillis),
                richness = richnessScore(app),
                tvAffinity = tvAffinityScore(app),
                jitter = dailyJitter(app.id, day),
                primaryCategory = primaryCategory(app),
            )
        }
        fun signals(list: List<AppEntry>): List<Signals> = list.map { signalsById.getValue(it.id) }

        // Hero: curated featured apps. Fallback picks the top editorial candidates.
        val featured = pool.filter { it.featured }
        val hero = if (featured.isNotEmpty()) {
            featured
        } else {
            signals(pool).sortedWith(rankCompare(::editorialScore)).take(3).map { it.app }
        }
        val heroIds = hero.map { it.id }.toSet()

        // Editorial: quality + freshness + metadata completeness, one app per primary
        // category so the row spans genres instead of repeating the star leaders.
        val editorial = pickEditorial(signals(pool.filterNot { it.id in heroIds }), EDITORIAL_LIMIT)
        val editorialIds = editorial.map { it.id }.toSet()

        // Top Charts: popularity (stars + download counts + forks), excluding hero
        // and editorial apps.
        val chartPool = pool.filterNot { it.id in heroIds || it.id in editorialIds }
        val charts = signals(chartPool)
            .sortedWith(
                compareByDescending<Signals> { chartScore(it) }
                    .thenByDescending { it.app.popularity.stars ?: 0 }
                    .thenByDescending { it.app.popularity.downloads ?: 0 }
                    .thenByDescending { it.app.popularity.forks ?: 0 }
                    .thenByDescending { it.app.updatedAt ?: "" }
                    .thenBy { it.app.id },
            )
            .take(CHARTS_LIMIT)
            .map { it.app }
        val shownIds = heroIds + editorialIds + charts.map { it.id }.toSet()

        // Media & entertainment: every media/entertainment category, ranked by
        // popularity, freshness, presentation quality and TV-specific tags.
        val media = signals(
            pool.filter { app ->
                app.id !in shownIds && app.categories.any { it.id.trim().lowercase(Locale.ROOT) in MEDIA_CATEGORIES }
            },
        )
            .sortedWith(rankCompare(::mediaScore))
            .map { it.app }

        // Launchers & tools: internal utility ranking, interleaved across tool
        // categories so system tools do not crowd out launchers/browsers/managers.
        val tools = interleaveByCategory(
            candidates = signals(
                pool.filter { app ->
                    app.id !in shownIds && app.categories.any { it.id.trim().lowercase(Locale.ROOT) in TOOL_CATEGORIES }
                },
            ),
            score = ::toolScore,
        )

        // All Apps: balanced discovery score with a small daily rotation so the
        // catalogue does not always open with the same order.
        val all = signals(pool)
            .sortedWith(rankCompare(::allScore))
            .map { it.app }

        return HomeFeed(
            hero = hero,
            editorial = editorial,
            charts = charts,
            media = media,
            tools = tools,
            all = all,
        )
    }

    // ---- scoring profiles ----

    // Popularity is split between GitHub stars and release download counts so a
    // well-downloaded app is not buried just because its repo gets fewer stars.
    private fun editorialScore(s: Signals): Double =
        0.30 * s.recency + 0.25 * s.richness + 0.16 * s.popularity + 0.14 * s.downloads +
            0.08 * s.forks + 0.07 * s.jitter

    private fun chartScore(s: Signals): Double =
        0.50 * s.popularity + 0.35 * s.downloads + 0.15 * s.forks

    private fun mediaScore(s: Signals): Double =
        0.21 * s.popularity + 0.20 * s.downloads + 0.28 * s.recency + 0.19 * s.richness +
            0.07 * s.tvAffinity + 0.05 * s.jitter

    private fun toolScore(s: Signals): Double =
        0.24 * s.popularity + 0.20 * s.downloads + 0.26 * s.recency + 0.20 * s.richness +
            0.06 * s.forks + 0.04 * s.jitter

    private fun allScore(s: Signals): Double =
        0.22 * s.popularity + 0.18 * s.downloads + 0.22 * s.recency + 0.18 * s.richness +
            0.10 * s.forks + 0.05 * s.tvAffinity + 0.05 * s.jitter

    // ---- selection helpers ----

    private fun rankCompare(score: (Signals) -> Double): Comparator<Signals> =
        compareByDescending<Signals> { score(it) }
            .thenByDescending { it.app.popularity.stars ?: 0 }
            .thenByDescending { it.app.popularity.downloads ?: 0 }
            .thenByDescending { it.app.updatedAt ?: "" }
            .thenBy { it.app.id }

    private fun pickEditorial(candidates: List<Signals>, limit: Int): List<AppEntry> {
        if (limit <= 0) return emptyList()
        val sorted = candidates.sortedWith(rankCompare(::editorialScore))
        val picked = ArrayList<AppEntry>(limit)
        val usedCategories = HashSet<String>()
        for (s in sorted) {
            if (s.primaryCategory in usedCategories) continue
            picked += s.app
            usedCategories += s.primaryCategory
            if (picked.size == limit) break
        }
        if (picked.size < limit) {
            val pickedIds = picked.map { it.id }.toSet()
            for (s in sorted) {
                if (s.app.id in pickedIds) continue
                picked += s.app
                if (picked.size == limit) break
            }
        }
        return picked
    }

    private fun interleaveByCategory(candidates: List<Signals>, score: (Signals) -> Double): List<AppEntry> {
        if (candidates.isEmpty()) return emptyList()
        val queues = candidates.groupBy { it.primaryCategory }
            .mapValues { (_, list) -> list.sortedWith(rankCompare(score)) }
            .values
            .sortedByDescending { queue -> score(queue.first()) }
        val indices = IntArray(queues.size)
        val result = ArrayList<AppEntry>(candidates.size)
        var anyAdded: Boolean
        do {
            anyAdded = false
            for (i in queues.indices) {
                val queue = queues[i]
                val index = indices[i]
                if (index >= queue.size) continue
                result += queue[index].app
                indices[i] = index + 1
                anyAdded = true
            }
        } while (anyAdded)
        return result
    }

    // ---- signals ----

    private fun normalizeLog(value: Int?, maxLog: Double): Double {
        val v = value ?: return 0.0
        if (v <= 0 || maxLog <= 0.0) return 0.0
        return (ln(1.0 + v) / maxLog).coerceIn(0.0, 1.0)
    }

    private fun recencyScore(updatedAt: String?, nowMillis: Long): Double {
        val updatedMillis = parseUpdatedAt(updatedAt) ?: return 0.0
        val ageDays = (nowMillis - updatedMillis).coerceAtLeast(0L).toDouble() / DAY_MS.toDouble()
        return exp(-ln(2.0) * ageDays / RECENCY_HALF_LIFE_DAYS).coerceIn(0.0, 1.0)
    }

    private fun richnessScore(app: AppEntry): Double {
        var score = 0
        if (!app.media.icon.isNullOrBlank() || !app.media.tile.isNullOrBlank()) score++
        if (app.media.screenshots.isNotEmpty()) score++
        if (app.description.isNotBlank() || app.summary.isNotBlank()) score++
        if (!app.license.isNullOrBlank()) score++
        if (!app.repository.isNullOrBlank() || !app.website.isNullOrBlank()) score++
        if (app.releases.isNotEmpty()) score++
        return score / 6.0
    }

    private fun tvAffinityScore(app: AppEntry): Double =
        if (app.tags.any { tag ->
                val normalized = tag.trim().lowercase(Locale.ROOT)
                normalized in TV_TAGS
            }
        ) 1.0 else 0.0

    private fun primaryCategory(app: AppEntry): String {
        val primary = app.categories.firstOrNull { it.isPrimary } ?: app.categories.firstOrNull()
        return primary?.id?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: "other"
    }

    /**
     * Deterministic [0, 1) value per app and epoch day: stays stable during a day,
     * rotates the ordering on the next day.
     */
    private fun dailyJitter(id: String, epochDay: Long): Double {
        var hash = 1125899906842597L
        val key = "$id#$epochDay"
        for (ch in key) {
            hash = hash xor ch.code.toLong()
            hash *= 1099511628211L
        }
        val positive = hash ushr 1
        return (positive % 1_000_003L).toDouble() / 1_000_003.0
    }

    internal fun parseUpdatedAt(value: String?): Long? {
        val raw = value?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull()
            ?: runCatching {
                LocalDate.parse(raw.take(10)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            }.getOrNull()
    }
}
