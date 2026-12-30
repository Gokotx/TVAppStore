package com.tvappstore.tv.data.recommend

import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.data.model.Catalog
import com.tvappstore.tv.data.model.CatalogHomeFeed
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFeedLoaderTest {
    private fun app(id: String) = AppEntry(
        id = id,
        packageName = "pkg.$id",
        name = id,
    )

    private val apps = listOf(app("a"), app("b"), app("c"), app("d"))

    @Test
    fun resolvesServerOrderExactlyWithoutRescoring() {
        val feed = CatalogHomeFeed(
            hero = listOf("d"),
            editorial = listOf("c", "a"),
            charts = listOf("b"),
            media = listOf("d", "c"),
            tools = listOf("a"),
            all = listOf("b", "d", "a", "c"),
        )
        val loaded = HomeFeedLoader.load(feed, apps)

        assertEquals(listOf("d"), loaded.hero.map { it.id })
        assertEquals(listOf("c", "a"), loaded.editorial.map { it.id })
        assertEquals(listOf("b"), loaded.charts.map { it.id })
        assertEquals(listOf("d", "c"), loaded.media.map { it.id })
        assertEquals(listOf("a"), loaded.tools.map { it.id })
        assertEquals(listOf("b", "d", "a", "c"), loaded.all.map { it.id })
    }

    @Test
    fun skipsUnknownIdsAndCollapsesDuplicatesWithinShelf() {
        val feed = CatalogHomeFeed(
            hero = listOf("missing", "b", "b", "a"),
            all = listOf("c", "missing"),
        )
        val loaded = HomeFeedLoader.load(feed, apps)

        assertEquals(listOf("b", "a"), loaded.hero.map { it.id })
        assertEquals(listOf("c"), loaded.all.map { it.id })
        assertTrue(loaded.editorial.isEmpty())
    }

    @Test
    fun nullFeedFallsBackToCatalogOrderOnly() {
        val loaded = HomeFeedLoader.load(null, apps)
        assertTrue(loaded.hero.isEmpty())
        assertTrue(loaded.editorial.isEmpty())
        assertTrue(loaded.charts.isEmpty())
        assertTrue(loaded.media.isEmpty())
        assertTrue(loaded.tools.isEmpty())
        assertEquals(listOf("a", "b", "c", "d"), loaded.all.map { it.id })
    }

    @Test
    fun catalogJsonWithHomeFeedDeserializes() {
        val json = Json { ignoreUnknownKeys = true }
        val raw = """
            {
              "schemaVersion": 1,
              "catalogVersion": 24,
              "generatedAt": "2026-12-30T00:00:00Z",
              "contentHash": "sha256:0000000000000000000000000000000000000000000000000000000000000000",
              "homeFeed": {
                "algorithm": "tvappstore-home-feed-v1",
                "generatedAt": "2026-12-30T00:00:00Z",
                "hero": ["a"],
                "editorial": ["b"],
                "charts": ["c"],
                "media": ["d"],
                "tools": [],
                "all": ["d", "c", "b", "a"]
              },
              "apps": []
            }
        """.trimIndent()
        val catalog = json.decodeFromString<Catalog>(raw)
        val feed = catalog.homeFeed
        assertEquals("tvappstore-home-feed-v1", feed?.algorithm)
        assertEquals(listOf("a"), feed?.hero)
        assertEquals(listOf("d", "c", "b", "a"), feed?.all)

        val minimal = json.decodeFromString<Catalog>(
            """{"schemaVersion":1,"catalogVersion":1,"generatedAt":"2026-12-30T00:00:00Z","contentHash":"sha256:0000000000000000000000000000000000000000000000000000000000000000","apps":[]}""",
        )
        assertNull(minimal.homeFeed)
    }
}
