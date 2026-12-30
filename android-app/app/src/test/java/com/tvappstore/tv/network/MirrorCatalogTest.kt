package com.tvappstore.tv.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MirrorCatalogTest {
    private val releaseUrl =
        "https://github.com/termux/termux-app/releases/download/v0.119.0-beta.3/termux-app_v0.119.0-beta.3%2Bapt-android-7-github-debug_x86_64.apk"
    private val rawUrl =
        "https://raw.githubusercontent.com/jellyfin/jellyfin-androidtv/master/fastlane/metadata/android/en-US/images/tvScreenshots/1.png"
    private val fdroidIcon =
        "https://f-droid.org/repo/org.jellyfin.androidtv/en-US/icon_WNAOP6fEejq3JZi4eaiyummteKMOE_-M95RYCVQtFro=.png"

    @Test
    fun detectsMainlandChinaFromCountryOrTimeZone() {
        assertEquals(MirrorRegion.CHINA_MAINLAND, MirrorCatalog.detectRegion("CN", "America/New_York"))
        assertEquals(MirrorRegion.CHINA_MAINLAND, MirrorCatalog.detectRegion("US", "Asia/Shanghai"))
        assertEquals(MirrorRegion.CHINA_MAINLAND, MirrorCatalog.detectRegion(null, "Asia/Chongqing"))
        assertEquals(MirrorRegion.GLOBAL, MirrorCatalog.detectRegion("US", "America/New_York"))
        assertEquals(MirrorRegion.GLOBAL, MirrorCatalog.detectRegion("HK", "Asia/Hong_Kong"))
        assertEquals(MirrorRegion.GLOBAL, MirrorCatalog.detectRegion(null, null))
    }

    @Test
    fun classifiesSupportedHostsOnly() {
        assertEquals(MirrorKind.GITHUB_RELEASE, MirrorCatalog.kindFor(releaseUrl))
        assertEquals(MirrorKind.GITHUB_RAW, MirrorCatalog.kindFor(rawUrl))
        assertEquals(
            MirrorKind.GITHUB_API,
            MirrorCatalog.kindFor("https://api.github.com/repos/Gokotx/TVAppStore/releases/latest"),
        )
        assertEquals(MirrorKind.FDROID_REPO, MirrorCatalog.kindFor(fdroidIcon))
        assertEquals(MirrorKind.NONE, MirrorCatalog.kindFor("https://i.imgur.com/4Oe1APd.jpeg"))
        // user-attachments is not a release download and must stay direct.
        assertEquals(MirrorKind.NONE, MirrorCatalog.kindFor("https://github.com/user-attachments/assets/abc"))
    }

    @Test
    fun rewritesGithubReleaseThroughProxies() {
        val candidates = MirrorCatalog.candidatesFor(releaseUrl)
        assertEquals(listOf("direct", "gh-proxy.org", "ghproxy.net"), candidates.map { it.label })
        assertEquals(releaseUrl, candidates.first().url)
        assertEquals("https://gh-proxy.org/$releaseUrl", candidates[1].url)
        assertEquals("https://ghproxy.net/$releaseUrl", candidates[2].url)
        assertTrue(candidates[1].viaMirror)
    }

    @Test
    fun rewritesGithubApiThroughTheVerifiedApiProxy() {
        val apiUrl = "https://api.github.com/repos/Gokotx/TVAppStore/releases/latest"
        val candidates = MirrorCatalog.candidatesFor(apiUrl)
        assertEquals(listOf("direct", "gh-proxy.org"), candidates.map { it.label })
        assertEquals(apiUrl, candidates.first().url)
        assertEquals("https://gh-proxy.org/$apiUrl", candidates[1].url)
        assertTrue(candidates[1].viaMirror)
        val chinaOrder = MirrorCatalog.defaultChinaOrder(candidates)
        assertEquals(listOf("gh-proxy.org", "direct"), chinaOrder.map { it.label })
    }

    @Test
    fun rewritesRawImagesThroughProxiesAndJsdelivr() {
        val candidates = MirrorCatalog.candidatesFor(rawUrl)
        assertEquals(
            listOf("direct", "gh-proxy.org", "ghproxy.net", "jsdelivr-gcore", "jsdelivr-testingcf"),
            candidates.map { it.label },
        )
        assertEquals("https://gh-proxy.org/$rawUrl", candidates[1].url)
        assertEquals(
            "https://gcore.jsdelivr.net/gh/jellyfin/jellyfin-androidtv@master/fastlane/metadata/android/en-US/images/tvScreenshots/1.png",
            candidates[3].url,
        )
        assertEquals(
            "https://testingcf.jsdelivr.net/gh/jellyfin/jellyfin-androidtv@master/fastlane/metadata/android/en-US/images/tvScreenshots/1.png",
            candidates[4].url,
        )
    }

    @Test
    fun rawWithoutEnoughPathSegmentsSkipsJsdelivr() {
        val candidates = MirrorCatalog.candidatesFor("https://raw.githubusercontent.com/owner/repo")
        assertEquals(listOf("direct", "gh-proxy.org", "ghproxy.net"), candidates.map { it.label })
    }

    @Test
    fun rewritesFdroidRepoThroughChineseMirrors() {
        val candidates = MirrorCatalog.candidatesFor(fdroidIcon)
        assertEquals(listOf("direct", "nju", "tuna", "hust", "zju"), candidates.map { it.label })
        val rest = fdroidIcon.removePrefix("https://f-droid.org/repo/")
        assertEquals("https://mirror.nju.edu.cn/fdroid/repo/$rest", candidates[1].url)
        assertEquals("https://mirrors.tuna.tsinghua.edu.cn/fdroid/repo/$rest", candidates[2].url)
    }

    @Test
    fun leavesOtherHostsUntouched() {
        val url = "https://i.imgur.com/4Oe1APd.jpeg"
        val candidates = MirrorCatalog.candidatesFor(url)
        assertEquals(1, candidates.size)
        assertEquals(url, candidates.single().url)
    }

    @Test
    fun probeUrlsProduceTheSameCandidateLabelsAsTheirKind() {
        assertEquals(
            MirrorCatalog.candidatesFor(releaseUrl).map { it.label },
            MirrorCatalog.candidatesFor(MirrorCatalog.probeUrlFor(MirrorKind.GITHUB_RELEASE)!!).map { it.label },
        )
        assertEquals(
            MirrorCatalog.candidatesFor(rawUrl).map { it.label },
            MirrorCatalog.candidatesFor(MirrorCatalog.probeUrlFor(MirrorKind.GITHUB_RAW)!!).map { it.label },
        )
        assertEquals(
            MirrorCatalog.candidatesFor("https://api.github.com/repos/Gokotx/TVAppStore/releases/latest").map { it.label },
            MirrorCatalog.candidatesFor(MirrorCatalog.probeUrlFor(MirrorKind.GITHUB_API)!!).map { it.label },
        )
        assertEquals(
            MirrorCatalog.candidatesFor(fdroidIcon).map { it.label },
            MirrorCatalog.candidatesFor(MirrorCatalog.probeUrlFor(MirrorKind.FDROID_REPO)!!).map { it.label },
        )
    }

    @Test
    fun cachedOrderPutsChosenLabelsFirstAndKeepsRest() {
        val candidates = MirrorCatalog.candidatesFor(fdroidIcon)
        val ordered = MirrorCatalog.applyCachedOrder(candidates, listOf("tuna", "missing", "nju"))
        assertEquals(listOf("tuna", "nju", "direct", "hust", "zju"), ordered.map { it.label })
    }

    @Test
    fun latencyOrderPrefersFastestReachableAndPutsDirectBeforeMirrorsWhenAllFail() {
        val candidates = MirrorCatalog.candidatesFor(releaseUrl)
        val latencies = mapOf<String, Long?>(
            "direct" to null,
            "gh-proxy.org" to 320L,
            "ghproxy.net" to 90L,
        )
        val ordered = MirrorCatalog.orderByLatency(candidates, latencies)
        assertEquals(listOf("ghproxy.net", "gh-proxy.org", "direct"), ordered.map { it.label })

        val allFailed = MirrorCatalog.orderByLatency(
            candidates,
            mapOf("direct" to null, "gh-proxy.org" to null, "ghproxy.net" to null),
        )
        assertEquals(listOf("direct", "gh-proxy.org", "ghproxy.net"), allFailed.map { it.label })
    }

    @Test
    fun defaultChinaOrderPutsMirrorsFirstAndOfficialHostLast() {
        val candidates = MirrorCatalog.candidatesFor(rawUrl)
        val ordered = MirrorCatalog.defaultChinaOrder(candidates)
        assertEquals(
            listOf("gh-proxy.org", "ghproxy.net", "jsdelivr-gcore", "jsdelivr-testingcf", "direct"),
            ordered.map { it.label },
        )
        assertEquals(rawUrl, ordered.last().url)
    }

    @Test
    fun rotateImageOrderCyclesThroughReachableMirrorsAndKeepsFallbacksLast() {
        val candidates = MirrorCatalog.candidatesFor(rawUrl)
        val reachable = setOf("gh-proxy.org", "jsdelivr-gcore", "jsdelivr-testingcf")

        val first = MirrorCatalog.rotateImageOrder(candidates, reachable, 0)
        assertEquals(
            listOf("gh-proxy.org", "jsdelivr-gcore", "jsdelivr-testingcf", "direct", "ghproxy.net"),
            first.map { it.label },
        )

        val second = MirrorCatalog.rotateImageOrder(candidates, reachable, 1)
        assertEquals(
            listOf("jsdelivr-gcore", "jsdelivr-testingcf", "gh-proxy.org", "direct", "ghproxy.net"),
            second.map { it.label },
        )

        val wrapped = MirrorCatalog.rotateImageOrder(candidates, reachable, 3)
        assertEquals(first.map { it.label }, wrapped.map { it.label })
    }

    @Test
    fun rotateImageOrderBeforeProbeOnlyRotatesReliableMirrorsNeverDirectOrFallbackOnly() {
        val candidates = MirrorCatalog.candidatesFor(rawUrl)
        val rotated = MirrorCatalog.rotateImageOrder(candidates, emptySet(), 1)
        assertEquals(
            listOf("jsdelivr-gcore", "jsdelivr-testingcf", "gh-proxy.org", "direct", "ghproxy.net"),
            rotated.map { it.label },
        )
        assertEquals("direct", rotated[3].label)
        assertEquals("ghproxy.net", rotated.last().label)
    }
}
