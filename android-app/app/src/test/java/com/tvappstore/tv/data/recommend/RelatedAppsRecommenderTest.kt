package com.tvappstore.tv.data.recommend

import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.data.model.CategoryAssignment
import com.tvappstore.tv.data.model.PopularityInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class RelatedAppsRecommenderTest {
    private val now = Instant.parse("2026-01-01T00:00:00Z").toEpochMilli()

    private fun app(
        id: String,
        category: String = "misc",
        confidence: Double = 0.9,
        categories: List<CategoryAssignment>? = null,
        tags: List<String> = emptyList(),
        stars: Int? = null,
        downloads: Int? = null,
        developer: String? = null,
        updatedAt: String? = "2025-12-01T00:00:00Z",
    ) = AppEntry(
        id = id,
        packageName = "pkg.$id",
        name = id,
        developer = developer,
        categories = categories ?: listOf(CategoryAssignment(category, confidence, isPrimary = true, source = "rule")),
        tags = tags,
        popularity = PopularityInfo(stars = stars, downloads = downloads),
        updatedAt = updatedAt,
    )

    private fun ids(target: AppEntry, pool: List<AppEntry>, limit: Int = 8): List<String> =
        RelatedAppsRecommender.recommend(target, pool, nowMillis = now, limit = limit).map { it.id }

    @Test
    fun excludesTargetAndRespectsLimit() {
        val target = app("target", category = "iptv", stars = 100)
        val pool = listOf(target) + (1..12).map { app("a$it", category = "iptv", stars = it) }
        val result = RelatedAppsRecommender.recommend(target, pool, nowMillis = now, limit = 5)
        assertEquals(5, result.size)
        assertTrue(result.none { it.id == "target" })
        assertTrue(RelatedAppsRecommender.recommend(target, emptyList(), nowMillis = now).isEmpty())
        assertTrue(RelatedAppsRecommender.recommend(target, pool, nowMillis = now, limit = 0).isEmpty())
    }

    @Test
    fun sameCategoryRanksAboveUnrelated() {
        val target = app("target", category = "iptv")
        val sameCategory = app("same", category = "iptv")
        val unrelated = app("other", category = "launcher", updatedAt = null)
        assertEquals(listOf("same", "other"), ids(target, listOf(unrelated, sameCategory)))
    }

    @Test
    fun usesAllCategoriesNotOnlyPrimary() {
        val targetCategories = listOf(
            CategoryAssignment("iptv", 0.9, isPrimary = true, source = "rule"),
            CategoryAssignment("video-player", 0.5, isPrimary = false, source = "rule"),
        )
        val bothCategories = listOf(
            CategoryAssignment("iptv", 0.9, isPrimary = true, source = "rule"),
            CategoryAssignment("video-player", 0.5, isPrimary = false, source = "rule"),
        )
        val target = app("target", categories = targetCategories)
        val secondaryOnly = app(
            "secondary",
            categories = listOf(CategoryAssignment("video-player", 0.5, isPrimary = true, source = "rule")),
        )
        val both = app("both", categories = bothCategories)
        val unrelated = app("unrelated", category = "launcher", updatedAt = null)
        assertEquals(listOf("both", "secondary", "unrelated"), ids(target, listOf(unrelated, secondaryOnly, both)))
    }

    @Test
    fun moreStarsRankHigherWhenOtherSignalsEqual() {
        val target = app("target", category = "iptv")
        val popular = app("popular", category = "iptv", stars = 5000)
        val quiet = app("quiet", category = "iptv", stars = 10)
        val noStars = app("nostars", category = "iptv", stars = null)
        assertEquals(listOf("popular", "quiet", "nostars"), ids(target, listOf(noStars, quiet, popular)))
    }

    @Test
    fun moreDownloadsRankHigherWhenOtherSignalsEqual() {
        val target = app("target", category = "iptv")
        val popular = app("popular", category = "iptv", downloads = 20_000)
        val quiet = app("quiet", category = "iptv", downloads = 10)
        val unknown = app("unknown", category = "iptv", downloads = null)
        assertEquals(listOf("popular", "quiet", "unknown"), ids(target, listOf(unknown, quiet, popular)))
    }

    @Test
    fun newerUpdateRanksHigherWithFixedNow() {
        val target = app("target", category = "iptv", updatedAt = "2025-12-01T00:00:00Z")
        val fresh = app("fresh", category = "iptv", updatedAt = "2025-12-30T00:00:00Z")
        val stale = app("stale", category = "iptv", updatedAt = "2024-01-01T00:00:00Z")
        assertEquals(listOf("fresh", "stale"), ids(target, listOf(stale, fresh)))
    }

    @Test
    fun domainTagsMatterWhileGenericTagsAreIgnored() {
        val target = app("target", category = "iptv", tags = listOf("iptv", "m3u", "android", "kotlin"))
        val domainMatch = app("domain", category = "iptv", tags = listOf("IPTV", "m3u", "android", "kotlin"))
        val genericOnly = app("generic", category = "iptv", tags = listOf("android", "kotlin"))
        assertEquals(listOf("domain", "generic"), ids(target, listOf(genericOnly, domainMatch)))
    }

    @Test
    fun sameDeveloperGetsBonus() {
        val target = app("target", category = "iptv", developer = "Jellyfin")
        val sameDev = app("same-dev", category = "iptv", developer = " jellyfin ")
        val otherDev = app("other-dev", category = "iptv", developer = "someone-else")
        assertEquals(listOf("same-dev", "other-dev"), ids(target, listOf(otherDev, sameDev)))
    }

    @Test
    fun deterministicAndDifferentTargetsGiveDifferentLists() {
        val iptvApps = (1..10).map { app("tv$it", category = "iptv", stars = it * 100) }
        val launcherApps = (1..10).map { app("home$it", category = "launcher", stars = it * 100) }
        val pool = iptvApps + launcherApps
        val iptvTarget = iptvApps.first()
        val launcherTarget = launcherApps.first()

        val firstRun = ids(iptvTarget, pool)
        val secondRun = ids(iptvTarget, pool)
        assertEquals(firstRun, secondRun)
        assertTrue(firstRun.all { it.startsWith("tv") })

        val launcherResult = ids(launcherTarget, pool)
        assertTrue(launcherResult.all { it.startsWith("home") })
        assertTrue(firstRun != launcherResult)
        assertNotNull(firstRun)
    }

    @Test
    fun handlesMissingAndMalformedData() {
        val target = app("target", category = "iptv", stars = null, developer = "  ", updatedAt = "not-a-date")
        val broken = app("broken", category = "iptv", stars = null, developer = null, updatedAt = null)
        val dated = app("dated", category = "iptv", stars = null, developer = null, updatedAt = "2025-12-20")
        val result = ids(target, listOf(broken, dated))
        assertEquals(setOf("broken", "dated"), result.toSet())
        assertEquals(null, RelatedAppsRecommender.parseUpdatedAt("not-a-date"))
        assertEquals(null, RelatedAppsRecommender.parseUpdatedAt(null))
    }
}
