package com.tvappstore.tv.data.recommend

import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.data.model.CategoryAssignment
import com.tvappstore.tv.data.model.MediaAsset
import com.tvappstore.tv.data.model.MediaAssets
import com.tvappstore.tv.data.model.PopularityInfo
import com.tvappstore.tv.data.model.ReleaseInfo
import com.tvappstore.tv.data.model.ReviewStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class HomeFeedRankerTest {
    private val now = Instant.parse("2026-12-29T12:00:00Z").toEpochMilli()
    private val dayMs = 24L * 60L * 60L * 1000L

    private val mediaCategories = listOf(
        "media-center", "video-player", "streaming", "iptv", "games", "music",
    )
    private val toolCategories = listOf("launcher", "browser", "file-manager", "system-tools")

    private fun app(
        id: String,
        category: String,
        stars: Int,
        downloads: Int? = null,
        forks: Int = stars / 10,
        updatedAt: String? = "2026-12-20T00:00:00Z",
        tags: List<String> = emptyList(),
        featured: Boolean = false,
        rich: Boolean = true,
        description: String = "A complete description for $id ".repeat(3),
    ) = AppEntry(
        id = id,
        packageName = "pkg.$id",
        name = id,
        summary = "Summary for $id",
        description = description,
        developer = "dev-$id",
        website = "https://example.com/$id",
        repository = "https://github.com/example/$id",
        license = if (rich) "MIT" else null,
        categories = listOf(CategoryAssignment(category, 0.9, isPrimary = true, source = "rule")),
        tags = tags,
        popularity = PopularityInfo(stars = stars, forks = forks, downloads = downloads),
        releases = if (rich) listOf(ReleaseInfo(versionName = "1.0")) else emptyList(),
        media = MediaAssets(
            icon = if (rich) "https://example.com/$id.png" else null,
            screenshots = if (rich) listOf(MediaAsset("https://example.com/$id-1.png")) else emptyList(),
        ),
        featured = featured,
        reviewStatus = ReviewStatus.APPROVED,
        updatedAt = updatedAt,
    )

    private fun ids(list: List<AppEntry>) = list.map { it.id }

    @Test
    fun emptyCatalogProducesEmptyFeed() {
        val feed = HomeFeedRanker.build(emptyList(), now)
        assertTrue(feed.hero.isEmpty())
        assertTrue(feed.editorial.isEmpty())
        assertTrue(feed.charts.isEmpty())
        assertTrue(feed.media.isEmpty())
        assertTrue(feed.tools.isEmpty())
        assertTrue(feed.all.isEmpty())
    }

    @Test
    fun shelvesUseDistinctAppsAndCoverAllCategories() {
        val categories = mediaCategories + toolCategories
        val catalog = ArrayList<AppEntry>()
        for ((ci, category) in categories.withIndex()) {
            for (k in 0 until 6) {
                catalog += app(
                    id = "$category-$k",
                    category = category,
                    stars = 5000 - ci * 300 - k * 100,
                    forks = (5000 - ci * 300 - k * 100) / 20,
                    tags = if ((ci + k) % 2 == 0) listOf("android-tv") else emptyList(),
                    rich = (ci + k) % 4 != 0,
                    featured = ci == 0 && k == 0,
                )
            }
        }
        val feed = HomeFeedRanker.build(catalog, now)

        assertEquals(listOf("media-center-0"), ids(feed.hero))
        assertEquals(HomeFeedRanker.EDITORIAL_LIMIT, feed.editorial.size)
        assertEquals(HomeFeedRanker.CHARTS_LIMIT, feed.charts.size)
        assertTrue(feed.media.isNotEmpty())
        assertTrue(feed.tools.isNotEmpty())
        assertEquals(catalog.map { it.id }.toSet(), ids(feed.all).toSet())

        val earlier = ids(feed.hero) + ids(feed.editorial) + ids(feed.charts) + ids(feed.media) + ids(feed.tools)
        assertEquals(earlier.size, earlier.toSet().size)

        // Editorial spans distinct primary categories.
        val editorialCategories = feed.editorial.map { it.categories.first().id }
        assertEquals(editorialCategories.size, editorialCategories.toSet().size)

        // Charts are ordered by popularity and never repeat hero/editorial picks.
        val chartStars = feed.charts.map { it.popularity.stars ?: 0 }
        assertEquals(chartStars.sortedDescending(), chartStars)
        assertTrue(feed.charts.none { it.id in ids(feed.hero) || it.id in ids(feed.editorial) })

        // Media and tools shelves only contain their own category groups.
        assertTrue(feed.media.all { it.categories.any { c -> c.id in mediaCategories } })
        assertTrue(feed.tools.all { it.categories.any { c -> c.id in toolCategories } })
    }

    @Test
    fun toolsShelfInterleavesCategoriesInsteadOfClustering() {
        val catalog = ArrayList<AppEntry>()
        // Media apps dominate editorial and charts, leaving tools untouched.
        var n = 0
        for (category in mediaCategories) {
            for (k in 0 until 4) {
                catalog += app("$category-$k", category, stars = 100_000 - n * 100, forks = 1000 - n)
                n++
            }
        }
        for ((ci, category) in toolCategories.withIndex()) {
            for (k in 0 until 4) {
                catalog += app("$category-$k", category, stars = 2000 - ci * 100 - k * 10, forks = 50 - k)
            }
        }
        val feed = HomeFeedRanker.build(catalog, now)
        assertEquals(16, feed.tools.size)
        for (round in 0 until 4) {
            val chunk = feed.tools.drop(round * 4).take(4).map { it.categories.first().id }
            assertEquals(4, chunk.toSet().size)
        }
    }

    @Test
    fun mediaShelfPrefersFreshCompleteTvAppsOverStaleStarHeavyOnes() {
        val catalog = ArrayList<AppEntry>()
        // Fillers fill editorial and charts so the two IPTV candidates stay in media.
        val fillerCategories = listOf(
            "launcher", "browser", "file-manager", "system-tools",
            "games", "streaming", "media-center", "video-player",
        )
        var n = 0
        for (category in fillerCategories) {
            for (k in 0 until 2) {
                catalog += app(
                    "$category-$k",
                    category,
                    stars = 100_000 - n * 1000,
                    forks = 1000 - n,
                    tags = listOf("android-tv"),
                )
                n++
            }
        }
        val staleStarHeavy = app(
            "stale-star-heavy",
            "iptv",
            stars = 1000,
            forks = 0,
            updatedAt = "2024-01-01T00:00:00Z",
            rich = false,
        )
        val freshComplete = app(
            "fresh-complete",
            "iptv",
            stars = 500,
            forks = 0,
            updatedAt = "2026-12-28T00:00:00Z",
            tags = listOf("android-tv"),
        )
        catalog += staleStarHeavy
        catalog += freshComplete
        val feed = HomeFeedRanker.build(catalog, now)
        val mediaIds = ids(feed.media)
        assertTrue("fresh-complete" in mediaIds)
        assertTrue("stale-star-heavy" in mediaIds)
        assertTrue(mediaIds.indexOf("fresh-complete") < mediaIds.indexOf("stale-star-heavy"))
    }

    @Test
    fun chartsRankHigherDownloadCountAboveLowerWhenStarsAreEqual() {
        val catalog = ArrayList<AppEntry>()
        catalog += app("hero", "media-center", stars = 100_000, featured = true)
        for (category in mediaCategories) {
            catalog += app("filler-$category", category, stars = 90_000, forks = 1000)
        }
        catalog += app("dl-high", "launcher", stars = 100, downloads = 500_000, forks = 0, updatedAt = "2025-01-01T00:00:00Z")
        catalog += app("dl-low", "launcher", stars = 100, downloads = 10, forks = 0, updatedAt = "2025-01-01T00:00:00Z")
        val feed = HomeFeedRanker.build(catalog, now)
        assertEquals(listOf("dl-high", "dl-low"), ids(feed.charts))
    }

    @Test
    fun dailyRotationChangesAllShelfOrderButIsStableWithinADay() {
        val catalog = (1..24).map { i ->
            app("app-$i", "system-tools", stars = 500, forks = 50)
        }
        val morning = HomeFeedRanker.build(catalog, now - 6 * 60 * 60 * 1000L)
        val evening = HomeFeedRanker.build(catalog, now + 6 * 60 * 60 * 1000L)
        val nextDay = HomeFeedRanker.build(catalog, now + dayMs)
        assertEquals(ids(morning.all), ids(evening.all))
        assertNotEquals(ids(morning.all), ids(nextDay.all))
        assertEquals(ids(HomeFeedRanker.build(catalog, now).all), ids(HomeFeedRanker.build(catalog, now).all))
    }

    @Test
    fun heroFallsBackToRankedCandidatesWhenNoFeaturedApps() {
        val catalog = (1..10).map { i ->
            app("app-$i", toolCategories[i % toolCategories.size], stars = i * 100)
        }
        val feed = HomeFeedRanker.build(catalog, now)
        assertEquals(3, feed.hero.size)
        assertTrue(feed.hero.none { it.id in ids(feed.editorial) || it.id in ids(feed.charts) })
    }
}
