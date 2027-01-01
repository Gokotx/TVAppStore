package com.tvappstore.tv.lan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanPageParserTest {
    @Test
    fun extractsHtmlLinksBaseDataAttributesMetaRefreshAndInlineJson() {
        val html = """
            <html><head>
            <base href="https://dl.example.com/apps/">
            <script src="main.js"></script>
            <script src="https://cdn.other.com/analytics.js"></script>
            <meta http-equiv="refresh" content="0;url=https://dl.example.com/redirect/app.apk">
            </head><body>
            <a href="tv/app-release.apk">电视版下载</a>
            <button data-url="/download?id=2">Android 客户端</button>
            <a href="https://cdn.example.com/win/setup.exe">Windows 版下载</a>
            <script type="application/ld+json">{"name":"Example TV","downloadUrl":"https://dl.example.com/ld/app.apk"}</script>
            </body></html>
        """.trimIndent()
        val result = LanPageParser.parseHtml(html, "https://dl.example.com/download/")

        val urls = result.drafts.map { it.url }
        assertTrue(urls.contains("https://dl.example.com/apps/tv/app-release.apk"))
        assertTrue(urls.contains("https://dl.example.com/download?id=2"))
        assertTrue(urls.contains("https://dl.example.com/redirect/app.apk"))
        assertTrue(urls.contains("https://dl.example.com/ld/app.apk"))
        assertEquals(
            listOf("https://dl.example.com/apps/main.js"),
            result.scriptUrls,
        )
        val tv = result.drafts.first { it.url.endsWith("app-release.apk") }
        assertEquals("电视版下载", tv.title)
        assertTrue(tv.fromDataAttribute.not())
        val dataDraft = result.drafts.first { it.url.endsWith("id=2") }
        assertTrue(dataDraft.fromDataAttribute)
        val windows = result.drafts.first { it.url.endsWith("setup.exe") }
        assertTrue(LanPageParser.isClearlyOtherPlatform(windows.context, windows.url))
        val inlineJson = result.drafts.first { it.url.endsWith("ld/app.apk") }
        assertTrue(inlineJson.fromJson)
    }

    @Test
    fun extractsApkLiteralsAndApiEndpointsFromScript() {
        val js = """
            const Tt=bs({baseURL:"https://api.ugnas.com",timeout:1e4});
            async function Hs(){return(await Tt.get("/api/system/v3/sa/apk")).data.appSoftVers??[]}
            const direct="https://dl.example.com/appVer/android/1/tv.apk";
            const rel="/files/app-release.apk";
            const junk="not-a-url.apk";
        """.trimIndent()
        val result = LanPageParser.parseScript(js, "https://www.ugnas.com/download/assets/index.js", "https://www.ugnas.com/download/")

        val urls = result.drafts.map { it.url }
        assertTrue(urls.contains("https://dl.example.com/appVer/android/1/tv.apk"))
        assertTrue(urls.contains("https://www.ugnas.com/files/app-release.apk"))
        assertTrue(result.apiEndpoints.contains("https://api.ugnas.com/api/system/v3/sa/apk"))
    }

    @Test
    fun extractsJsonCandidatesWithMetadataAndSkipsNonAndroidPackages() {
        val json = """
            {"msg":"ok","code":200,"data":{"appSoftVers":[
              {"appName":"绿联云 Android TV","appNo":"com.ugreen.nasprotv.cn.android","verName":"v1.23.0",
               "scopeApplication":"Android TV 5.0 及以上版本",
               "pkgUrl":"https://api-zh.ugnas.com/api/system/v1/ua/temp/link?appType=client&id=687"},
              {"appName":"绿联云 Windows","appNo":"com.ugreenNasPro.win","verName":"v1.22.1",
               "scopeApplication":"Windows 10 及以上版本 64位",
               "pkgUrl":"https://api-zh.ugnas.com/api/system/v1/ua/temp/link?appType=client&id=695"},
              {"appName":"绿联云 Android","appNo":"com.ugreen.pro.android","verName":"v1.22.0",
               "scopeApplication":"Android 7 及以上版本",
               "pkgUrl":"https://api-zh.ugnas.com/api/system/v1/ua/temp/link?appType=client&id=688"}
            ]}}
        """.trimIndent()
        val drafts = LanPageParser.parseJsonDrafts(
            json,
            "https://api.ugnas.com/api/system/v3/sa/apk",
            "https://www.ugnas.com/download/",
            20,
        )
        assertEquals(2, drafts.size)
        assertTrue(drafts.none { it.title?.contains("Windows") == true })
        val tv = drafts.first { it.title == "绿联云 Android TV" }
        assertEquals("v1.23.0", tv.version)
        assertTrue(tv.url.startsWith("https://api-zh.ugnas.com/api/system/v1/ua/temp/link"))
        assertTrue(tv.fromJson)
        assertEquals(LanCandidatePlatform.TV, LanPageParser.classifyPlatform(tv.title + " " + tv.context, tv.url))
        val android = drafts.first { it.title == "绿联云 Android" }
        assertEquals(LanCandidatePlatform.ANDROID, LanPageParser.classifyPlatform(android.title + " " + android.context, android.url))
    }

    @Test
    fun extractsTempUrlFromWrapperJsonAndInheritsMetadata() {
        val wrapper = """{"msg":"ok","code":200,"data":{"linkData":{"tempUrl":"https://dl-cn.ugnas.com/appVer/android/4694/Tv123.apk?timestamp=1&signature=abc"}}}"""
        val drafts = LanPageParser.parseJsonDrafts(
            wrapper,
            "https://api-zh.ugnas.com/api/system/v1/ua/temp/link?appType=client&id=687",
            "https://www.ugnas.com/download/",
            12,
        )
        assertEquals(1, drafts.size)
        assertEquals("https://dl-cn.ugnas.com/appVer/android/4694/Tv123.apk?timestamp=1&signature=abc", drafts[0].url)
        assertTrue(LanPageParser.looksLikeApkUrl(drafts[0].url))
    }

    @Test
    fun classifiesPlatformsAndFiltersClearlyOtherPlatforms() {
        assertEquals(LanCandidatePlatform.TV, LanPageParser.classifyPlatform("当贝市场 TV 版", "https://example.com/a.apk"))
        assertEquals(LanCandidatePlatform.ANDROID, LanPageParser.classifyPlatform("酷安安卓客户端", "https://example.com/a.apk"))
        assertEquals(LanCandidatePlatform.UNKNOWN, LanPageParser.classifyPlatform("", "https://example.com/download"))
        assertFalse(LanPageParser.isClearlyOtherPlatform("Apple TV", "https://example.com/tv.apk"))
        assertTrue(LanPageParser.isClearlyOtherPlatform("App for Windows 64-bit", "https://example.com/setup"))
        assertTrue(LanPageParser.isClearlyOtherPlatform("Download for macOS", "https://example.com/download"))
        assertTrue(LanPageParser.isClearlyOtherPlatform("iOS 客户端下载", "https://example.com/download"))
        assertFalse(LanPageParser.isClearlyOtherPlatform("Android 客户端下载", "https://example.com/download"))
        // Windows app whose package id starts with com. must still be filtered.
        assertTrue(
            LanPageParser.isClearlyOtherPlatform(
                "绿联云 Windows com.ugreenNasPro.win Windows 10 64位",
                "https://api-zh.ugnas.com/api/system/v1/ua/temp/link?id=695",
            ),
        )
    }

    @Test
    fun matchesApkUrlsAndResolvesRelativeUrls() {
        assertTrue(LanPageParser.looksLikeApkUrl("https://example.com/app.apk"))
        assertTrue(LanPageParser.looksLikeApkUrl("https://example.com/app.APK?x=1"))
        assertTrue(LanPageParser.looksLikeApkUrl("https://example.com/app.apk#frag"))
        assertFalse(LanPageParser.looksLikeApkUrl("https://example.com/download?file=app.apk"))
        assertFalse(LanPageParser.looksLikeApkUrl("https://example.com/app.apk.txt"))
        assertEquals("https://example.com/a/b.apk", LanPageParser.resolveUrl("../b.apk", "https://example.com/a/c/page"))
        assertNull(LanPageParser.resolveUrl("javascript:alert(1)", "https://example.com/"))
        assertNull(LanPageParser.resolveUrl("ftp://example.com/a.apk", "https://example.com/"))
        assertNull(LanPageParser.resolveUrl("#top", "https://example.com/"))
    }

    @Test
    fun ranksTvThenAndroidThenVerifiedAndDeduplicates() {
        val raw = listOf(
            LanResolvedCandidate("https://e.com/unknown", "Other", null, LanCandidatePlatform.UNKNOWN, true, null),
            LanResolvedCandidate("https://e.com/android", "Android", null, LanCandidatePlatform.ANDROID, true, null),
            LanResolvedCandidate("https://e.com/tv-unverified", "TV前", null, LanCandidatePlatform.TV, false, null),
            LanResolvedCandidate("https://e.com/tv", "TV", "v1", LanCandidatePlatform.TV, true, null),
            LanResolvedCandidate("https://e.com/tv", null, null, LanCandidatePlatform.TV, false, "tv.apk"),
        )
        val ranked = LanLinkResolver.finalizeCandidates(raw)
        assertEquals(4, ranked.size)
        assertEquals("https://e.com/tv", ranked[0].url)
        assertEquals("TV", ranked[0].title)
        assertTrue(ranked[0].verified)
        assertEquals("https://e.com/tv-unverified", ranked[1].url)
        assertEquals("https://e.com/android", ranked[2].url)
        assertEquals("https://e.com/unknown", ranked[3].url)
    }

    @Test
    fun policyAllowsEmptyPathOnlyWhenRequested() {
        assertEquals(
            LanInstallPolicy.UrlError.INVALID,
            LanInstallPolicy.validateApkUrl("https://example.com", requireApkExtension = false).error,
        )
        val page = LanInstallPolicy.validateApkUrl(
            "https://example.com",
            requireApkExtension = false,
            allowEmptyPath = true,
        )
        assertTrue(page.isValid)
        assertEquals("https://example.com", page.normalizedUrl)
        assertEquals(
            LanInstallPolicy.UrlError.FORBIDDEN_HOST,
            LanInstallPolicy.validateApkUrl(
                "http://127.0.0.1",
                requireApkExtension = false,
                allowEmptyPath = true,
            ).error,
        )
    }

    @Test
    fun decodesEntitiesUsedInLinks() {
        assertEquals("a&b'c\"d", LanPageParser.decodeEntities("a&amp;b&#39;c&quot;d"))
        assertNotNull(LanPageParser.resolveUrl("https://example.com/a?x=1&amp;y=2", "https://example.com/"))
    }
}
