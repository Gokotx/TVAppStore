package com.tvappstore.tv.update

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class AppUpdateCheckerTest {

    @Test
    fun newerVersionsAreDetectedNumerically() {
        assertTrue(AppUpdateChecker.isNewerVersion("0.10.0", "0.2.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("v1.0.0", "0.9.9"))
        assertTrue(AppUpdateChecker.isNewerVersion("0.2.0", "0.1.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("0.2.0", "0.2.0-beta.1"))
        assertTrue(AppUpdateChecker.isNewerVersion("0.2.0-beta.2", "0.2.0-beta.1"))
    }

    @Test
    fun sameOrOlderVersionsAreNotNewer() {
        assertFalse(AppUpdateChecker.isNewerVersion("0.1.0", "0.1.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("v0.2.0", "0.2.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("0.2", "0.2.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("0.1.9", "0.2.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("0.2.0-beta.1", "0.2.0"))
        assertEquals(0, AppUpdateChecker.compareVersions("V1.2.3", "1.2.3"))
    }

    @Test
    fun parsesReleaseWithDigestAndApk() {
        val body = """
            {
              "tag_name": "v0.3.0",
              "name": "TVAppStore 0.3.0",
              "body": "## Changes\n- Real update checker\n- Faster downloads",
              "html_url": "https://github.com/Gokotx/TVAppStore/releases/tag/v0.3.0",
              "published_at": "2026-12-28T10:00:00Z",
              "draft": false,
              "assets": [
                {
                  "name": "TVAppStore-v0.3.0.apk",
                  "browser_download_url": "https://github.com/Gokotx/TVAppStore/releases/download/v0.3.0/TVAppStore-v0.3.0.apk",
                  "size": 12345678,
                  "digest": "sha256:${"A".repeat(64)}"
                }
              ]
            }
        """.trimIndent()

        val release = AppUpdateChecker.parseLatestRelease(body, listOf("arm64-v8a"))
        assertNotNull(release)
        release!!
        assertEquals("v0.3.0", release.tagName)
        assertEquals("0.3.0", release.versionName)
        assertEquals("https://github.com/Gokotx/TVAppStore/releases/tag/v0.3.0", release.releaseUrl)
        assertTrue(release.releaseNotes.contains("Real update checker"))
        val asset = release.apkAsset!!
        assertEquals("TVAppStore-v0.3.0.apk", asset.name)
        assertEquals(12345678L, asset.sizeBytes)
        assertEquals("a".repeat(64), asset.sha256)
    }

    @Test
    fun missingOrMalformedDigestIsNeverFabricated() {
        assertNull(AppUpdateChecker.parseDigest(null))
        assertNull(AppUpdateChecker.parseDigest(""))
        assertNull(AppUpdateChecker.parseDigest("sha256:not-a-hash"))
        assertNull(AppUpdateChecker.parseDigest("md5:${"a".repeat(32)}"))
        assertEquals("b".repeat(64), AppUpdateChecker.parseDigest("sha256:${"B".repeat(64)}"))

        val body = """
            {
              "tag_name": "v0.4.0",
              "html_url": "https://github.com/Gokotx/TVAppStore/releases/tag/v0.4.0",
              "assets": [
                {"name": "app.apk", "browser_download_url": "https://example.com/app.apk", "size": 10}
              ]
            }
        """.trimIndent()
        val release = AppUpdateChecker.parseLatestRelease(body)!!
        assertNull(release.apkAsset!!.sha256)
    }

    @Test
    fun picksUniversalThenMatchingAbiThenAnyApk() {
        fun asset(name: String) = UpdateApkAsset(name, "https://example.com/$name", null, null)

        val universal = AppUpdateChecker.selectApkAsset(
            listOf(asset("TVAppStore-arm64-v8a.apk"), asset("TVAppStore-universal.apk"), asset("TVAppStore-x86_64.apk")),
            listOf("x86_64"),
        )
        assertEquals("TVAppStore-universal.apk", universal?.name)

        val abiMatch = AppUpdateChecker.selectApkAsset(
            listOf(asset("TVAppStore-arm64-v8a.apk"), asset("TVAppStore-x86_64.apk")),
            listOf("x86_64"),
        )
        assertEquals("TVAppStore-x86_64.apk", abiMatch?.name)

        val plain = AppUpdateChecker.selectApkAsset(
            listOf(asset("TVAppStore-v1.0.apk")),
            listOf("arm64-v8a"),
        )
        assertEquals("TVAppStore-v1.0.apk", plain?.name)
    }

    @Test
    fun releaseWithoutApkAssetIsStillReported() {
        val body = """
            {
              "tag_name": "v0.5.0",
              "html_url": "https://github.com/Gokotx/TVAppStore/releases/tag/v0.5.0",
              "assets": [
                {"name": "notes.txt", "browser_download_url": "https://example.com/notes.txt", "size": 3},
                {"name": "app.apk", "browser_download_url": "http://insecure.example.com/app.apk", "size": 3}
              ]
            }
        """.trimIndent()
        val release = AppUpdateChecker.parseLatestRelease(body)!!
        assertEquals("0.5.0", release.versionName)
        assertNull(release.apkAsset)
        assertNull(AppUpdateChecker.parseLatestRelease("""{"message":"Not Found"}"""))
        assertNull(AppUpdateChecker.parseLatestRelease("not json"))
    }

    @Test
    fun apkFileNameIsSanitized() {
        assertEquals("TVAppStore-v0.2.0.apk", sanitizeUpdateApkFileName("TVAppStore-v0.2.0.apk", "0.2.0"))
        assertEquals("evil.apk", sanitizeUpdateApkFileName("../../evil", "0.2.0"))
        assertEquals("app_build.apk", sanitizeUpdateApkFileName("app build", "0.2.0"))
        assertEquals("TVAppStore-0.2.0.apk", sanitizeUpdateApkFileName("   ", "0.2.0"))
    }

    @Test
    fun updateCheckFallsBackFromBrokenMirrorToNextCandidate() = runBlocking {
        val requested = mutableListOf<String>()
        val validBody = """
            {
              "tag_name": "v0.2.0",
              "html_url": "https://github.com/Gokotx/TVAppStore/releases/tag/v0.2.0",
              "assets": []
            }
        """.trimIndent()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                requested += request.url.toString()
                val body = if (request.url.host == "gh-proxy.org") {
                    "<html>mirror gateway error</html>".toResponseBody("text/html".toMediaType())
                } else {
                    validBody.toResponseBody("application/json".toMediaType())
                }
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body)
                    .build()
            }
            .build()
        val checker = AppUpdateChecker(
            client = client,
            supportedAbisProvider = { listOf("arm64-v8a") },
            candidateProvider = { listOf("https://gh-proxy.org/$it", it) },
        )

        val result = checker.checkForUpdate("0.1.0")

        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        assertEquals("0.2.0", (result as UpdateCheckResult.UpdateAvailable).release.versionName)
        assertEquals(
            listOf("gh-proxy.org", "api.github.com"),
            requested.map { it.substringAfter("://").substringBefore("/") },
        )
    }

    @Test
    fun updateCheckStopsAtFirstHealthyMirror() = runBlocking {
        val requested = mutableListOf<String>()
        val validBody = """{"tag_name":"v0.1.0","html_url":"https://github.com/Gokotx/TVAppStore/releases/tag/v0.1.0","assets":[]}"""
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                requested += request.url.toString()
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(validBody.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val checker = AppUpdateChecker(
            client = client,
            candidateProvider = { listOf("https://gh-proxy.org/$it", it) },
        )

        val result = checker.checkForUpdate("0.1.0")

        assertTrue(result is UpdateCheckResult.UpToDate)
        assertEquals(1, requested.size)
        assertTrue(requested.single().startsWith("https://gh-proxy.org/"))
    }

    @Test
    fun updateCheckInvalidatesMirrorOrderWhenAllCandidatesFailNetwork() = runBlocking {
        var invalidated: String? = null
        val client = OkHttpClient.Builder()
            .addInterceptor { throw IOException("offline") }
            .build()
        val checker = AppUpdateChecker(
            client = client,
            candidateProvider = { listOf("https://gh-proxy.org/$it", it) },
            onAllFailed = { invalidated = it },
        )

        val result = checker.checkForUpdate("0.1.0")

        assertEquals(UpdateCheckResult.Failed(UpdateCheckError.NETWORK), result)
        assertEquals("https://api.github.com/repos/Gokotx/TVAppStore/releases/latest", invalidated)
    }
}