package com.tvappstore.tv.linkinstall

import com.tvappstore.tv.lan.LanCandidatePlatform
import com.tvappstore.tv.lan.LanResolvedCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkUpdateRulesTest {
    private fun record(
        apkUrl: String = "https://downloads.example.com/lite-tv-launcher/lite-tv-launcher-1.0.apk",
        sourceUrl: String = "https://example.com/apps/lite-tv-launcher",
    ) = LinkInstallRecord(
        packageName = "dev.lite.launcher",
        label = "Lite TV Launcher",
        installedVersionCode = 1L,
        installedVersionName = "1.0",
        installedAt = 1_000L,
        sourceUrl = sourceUrl,
        apkUrl = apkUrl,
        apkTitle = "Lite TV Launcher",
        apkFileName = "lite-tv-launcher-1.0.apk",
    )

    private fun candidate(
        url: String,
        title: String? = "Lite TV Launcher",
        version: String? = null,
        fileName: String? = null,
        platform: LanCandidatePlatform = LanCandidatePlatform.TV,
    ) = LanResolvedCandidate(
        url = url,
        title = title,
        version = version,
        platform = platform,
        verified = true,
        fileName = fileName,
    )

    @Test
    fun changedApkUrlWithNewerVersionIsSelectedByTitleAndVersion() {
        val old = record()
        val newUrl = "https://cdn.example.com/releases/2027/lite-tv-launcher-2.0.apk"
        val ranked = LinkUpdateRules.rankCandidates(
            old,
            listOf(candidate(newUrl, title = "Lite TV Launcher", version = "2.0")),
        )
        assertEquals(1, ranked.size)
        assertEquals(newUrl, ranked.first().url)
    }

    @Test
    fun changedApkUrlOnSameHostIsSelectedEvenWithoutVersionHint() {
        val old = record()
        val newUrl = "https://downloads.example.com/lite-tv-launcher/build-42.apk"
        val ranked = LinkUpdateRules.rankCandidates(
            old,
            listOf(candidate(newUrl, title = null, version = null, fileName = "lite-tv-launcher-build-42.apk")),
        )
        assertEquals(1, ranked.size)
        assertEquals(newUrl, ranked.first().url)
    }

    @Test
    fun unrelatedAppIsFilteredOut() {
        val old = record()
        val ranked = LinkUpdateRules.rankCandidates(
            old,
            listOf(
                candidate(
                    "https://other.example.org/files/vlc-3.6.apk",
                    title = "VLC Player",
                    version = "3.6",
                    fileName = "vlc-3.6.apk",
                    platform = LanCandidatePlatform.ANDROID,
                ),
            ),
        )
        assertTrue(ranked.isEmpty())
    }

    @Test
    fun multipleCandidatesAreRankedAndCapped() {
        val old = record()
        val best = "https://downloads.example.com/lite-tv-launcher/lite-tv-launcher-2.0.apk"
        val second = "https://downloads.example.com/other/lite-tv-launcher-old.apk"
        val third = "https://mirror.example.net/lite-tv-launcher-2.0.apk"
        val fourth = "https://downloads.example.com/unrelated/weather-1.0.apk"
        val ranked = LinkUpdateRules.rankCandidates(
            old,
            listOf(
                candidate(fourth, title = "Weather TV", version = "1.0", fileName = "weather-1.0.apk"),
                candidate(second, title = "Lite TV Launcher", version = "1.5"),
                candidate(best, title = "Lite TV Launcher", version = "2.0"),
                candidate(third, title = "Lite TV Launcher", version = "2.0"),
            ),
            max = 3,
        )
        assertEquals(3, ranked.size)
        assertEquals(best, ranked.first().url)
        assertFalse(ranked.any { it.url == fourth })
    }

    @Test
    fun versionComparisonDetectsNewerAndIgnoresOlder() {
        assertTrue(LinkUpdateRules.isVersionHintNewer("2.0", "1.0"))
        assertTrue(LinkUpdateRules.isVersionHintNewer("v1.10.1", "1.9"))
        assertFalse(LinkUpdateRules.isVersionHintNewer("1.0", "1.0"))
        assertFalse(LinkUpdateRules.isVersionHintNewer("0.9", "1.0"))
        assertEquals(0, LinkUpdateRules.compareVersionNames("v2.1", "2.1.0"))
        assertEquals(null, LinkUpdateRules.compareVersionNames("latest", "1.0"))
    }

    @Test
    fun urlAffinityRewardsSameHostAndFilename() {
        val old = record()
        val sameSibling = LinkUpdateRules.urlAffinity(
            old,
            "https://downloads.example.com/lite-tv-launcher/lite-tv-launcher-2.0.apk",
        )
        val sameHost = LinkUpdateRules.urlAffinity(
            old,
            "https://downloads.example.com/other/thing.apk",
        )
        val otherHost = LinkUpdateRules.urlAffinity(old, "https://mirror.example.net/thing.apk")
        assertEquals(1.0, LinkUpdateRules.urlAffinity(old, old.apkUrl), 0.0001)
        assertTrue(sameSibling > sameHost)
        assertTrue(sameHost > otherHost)
    }

    @Test
    fun titleSimilarityAndVersionSuffixStripping() {
        assertEquals(1.0, LinkUpdateRules.titleSimilarity("Lite TV Launcher", "lite tv launcher"), 0.0001)
        assertTrue(LinkUpdateRules.titleSimilarity("Lite TV Launcher", "Lite TV Launcher Pro") > 0.5)
        assertTrue(
            LinkUpdateRules.titleSimilarity("Lite TV Launcher", "Weather TV") <
                LinkUpdateRules.MIN_TITLE_SIMILARITY,
        )
        assertEquals("Lite TV Launcher", LinkUpdateRules.stripVersionSuffix("Lite TV Launcher v2.0.1.apk"))
        assertEquals("lite-tv-launcher", LinkUpdateRules.stripVersionSuffix("lite-tv-launcher-2.0.apk"))
    }
}
