package com.tvappstore.tv.data.recommend

import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.data.model.CatalogHomeFeed

/**
 * Home feed shelf order published by the catalog builder (catalog.homeFeed).
 * The client does not score or sort apps for the home page; it only resolves the
 * server-provided app IDs against the locally loaded catalog and displays them.
 */
data class HomeFeed(
    val hero: List<AppEntry>,
    val editorial: List<AppEntry>,
    val charts: List<AppEntry>,
    val media: List<AppEntry>,
    val tools: List<AppEntry>,
    val all: List<AppEntry>,
) {
    companion object {
        val EMPTY = HomeFeed(
            hero = emptyList(),
            editorial = emptyList(),
            charts = emptyList(),
            media = emptyList(),
            tools = emptyList(),
            all = emptyList(),
        )
    }
}

object HomeFeedLoader {
    /**
     * Resolve server shelf IDs to catalog entries, preserving the exact published order.
     * Unknown IDs (catalog changed) are skipped and duplicate IDs within a shelf are
     * collapsed so LazyRow keys stay unique. When no server feed is stored yet, the
     * catalog's own app order is shown as a display-only fallback.
     */
    fun load(feed: CatalogHomeFeed?, apps: List<AppEntry>): HomeFeed {
        if (feed == null) {
            return HomeFeed(
                hero = emptyList(),
                editorial = emptyList(),
                charts = emptyList(),
                media = emptyList(),
                tools = emptyList(),
                all = apps,
            )
        }
        val byId = apps.associateBy { it.id }
        fun resolve(ids: List<String>): List<AppEntry> {
            if (ids.isEmpty()) return emptyList()
            val seen = HashSet<String>(ids.size)
            val resolved = ArrayList<AppEntry>(ids.size)
            for (id in ids) {
                if (!seen.add(id)) continue
                val app = byId[id] ?: continue
                resolved += app
            }
            return resolved
        }
        return HomeFeed(
            hero = resolve(feed.hero),
            editorial = resolve(feed.editorial),
            charts = resolve(feed.charts),
            media = resolve(feed.media),
            tools = resolve(feed.tools),
            all = resolve(feed.all),
        )
    }
}
