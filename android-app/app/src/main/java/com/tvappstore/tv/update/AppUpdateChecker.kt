package com.tvappstore.tv.update

import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** A downloadable APK attached to a GitHub Release. */
data class UpdateApkAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long?,
    val sha256: String?,
)

/** Parsed metadata for the newest published GitHub Release of TVAppStore. */
data class AppUpdateRelease(
    val tagName: String,
    val versionName: String,
    val releaseName: String?,
    val releaseNotes: String,
    val releaseUrl: String,
    val publishedAt: String?,
    val apkAsset: UpdateApkAsset?,
)

enum class UpdateCheckError { NETWORK, RATE_LIMITED, HTTP, INVALID_RESPONSE }

sealed interface UpdateCheckResult {
    data class UpToDate(val latestVersion: String) : UpdateCheckResult
    data class UpdateAvailable(val release: AppUpdateRelease) : UpdateCheckResult
    data object NoReleaseYet : UpdateCheckResult
    data class Failed(val reason: UpdateCheckError, val httpCode: Int? = null) : UpdateCheckResult
}

/**
 * Checks GitHub Releases for a newer TVAppStore build.
 *
 * Reads https://api.github.com/repos/<owner>/<repo>/releases/latest (unauthenticated,
 * public repo only). Mainland China requests go through the same mirror ordering
 * as other GitHub downloads, falling back to the next candidate on network or
 * gateway errors. The release APK is downloaded later by the mirror-aware
 * ApkDownloadEngine and verified against GitHub's asset digest when present.
 */
class AppUpdateChecker(
    private val repo: String = DEFAULT_REPO,
    private val client: OkHttpClient = defaultClient(),
    private val supportedAbisProvider: () -> List<String> = {
        runCatching { Build.SUPPORTED_ABIS?.toList() }.getOrNull() ?: DEFAULT_ABIS
    },
    private val candidateProvider: (String) -> List<String> = { listOf(it) },
    private val onAllFailed: (String) -> Unit = {},
) {
    suspend fun checkForUpdate(currentVersionName: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        val originalUrl = "https://api.github.com/repos/$repo/releases/latest"
        val candidates = runCatching { candidateProvider(originalUrl) }
            .getOrDefault(emptyList())
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf(originalUrl) }

        var sawHttpResponse = false
        var sawNetworkError = false
        var sawInvalidResponse = false
        var sawRateLimited = false
        var notFoundCount = 0
        var lastHttpCode: Int? = null

        for (candidateUrl in candidates) {
            val request = Request.Builder()
                .url(candidateUrl)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "TVAppStore/$currentVersionName")
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    sawHttpResponse = true
                    val code = response.code
                    when {
                        code == 404 -> notFoundCount += 1
                        code == 429 ||
                            (code == 403 && response.header("x-ratelimit-remaining") == "0") -> {
                            sawRateLimited = true
                            lastHttpCode = code
                        }
                        !response.isSuccessful -> lastHttpCode = code
                        else -> {
                            val body = response.body?.string().orEmpty()
                            val release = parseLatestRelease(body, supportedAbisProvider())
                            if (release == null) {
                                // A mirror can answer HTTP 200 with an HTML/text error page;
                                // keep the next candidate in the fallback chain.
                                sawInvalidResponse = true
                            } else {
                                return@withContext if (isNewerVersion(release.versionName, currentVersionName)) {
                                    UpdateCheckResult.UpdateAvailable(release)
                                } else {
                                    UpdateCheckResult.UpToDate(release.versionName)
                                }
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                sawNetworkError = true
            } catch (_: Exception) {
                sawInvalidResponse = true
            }
        }

        // Only a total network failure suggests the cached mirror ordering is stale;
        // HTTP responses (even 404) mean the endpoint itself was reached.
        if (!sawHttpResponse) onAllFailed(originalUrl)
        when {
            candidates.isNotEmpty() && notFoundCount == candidates.size -> UpdateCheckResult.NoReleaseYet
            sawRateLimited -> UpdateCheckResult.Failed(UpdateCheckError.RATE_LIMITED, lastHttpCode)
            lastHttpCode != null -> UpdateCheckResult.Failed(UpdateCheckError.HTTP, lastHttpCode)
            sawNetworkError -> UpdateCheckResult.Failed(UpdateCheckError.NETWORK)
            sawInvalidResponse -> UpdateCheckResult.Failed(UpdateCheckError.INVALID_RESPONSE)
            else -> UpdateCheckResult.Failed(UpdateCheckError.NETWORK)
        }
    }

    companion object {
        const val DEFAULT_REPO = "Gokotx/TVAppStore"
        private val DEFAULT_ABIS = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
        private val SHA256_RE = Regex("^[0-9a-fA-F]{64}$")
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        /** Parses the GitHub "latest release" payload. Returns null if no publishable release is present. */
        internal fun parseLatestRelease(body: String, supportedAbis: List<String> = emptyList()): AppUpdateRelease? {
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
            if (root.boolean("draft") == true) return null
            val tagName = root.string("tag_name")?.trim().orEmpty()
            if (tagName.isBlank()) return null
            val releaseUrl = root.string("html_url")?.trim().orEmpty()
            if (releaseUrl.isBlank()) return null

            val assets = (root["assets"] as? JsonArray).orEmpty().mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                val name = obj.string("name")?.trim().orEmpty()
                val url = obj.string("browser_download_url")?.trim().orEmpty()
                if (name.isBlank() || url.isBlank()) return@mapNotNull null
                UpdateApkAsset(
                    name = name,
                    downloadUrl = url,
                    sizeBytes = obj.long("size"),
                    sha256 = parseDigest(obj.string("digest")),
                )
            }

            return AppUpdateRelease(
                tagName = tagName,
                versionName = normalizeVersion(tagName),
                releaseName = root.string("name")?.trim()?.takeIf { it.isNotEmpty() },
                releaseNotes = root.string("body")?.trim().orEmpty(),
                releaseUrl = releaseUrl,
                publishedAt = root.string("published_at")?.trim()?.takeIf { it.isNotEmpty() },
                apkAsset = selectApkAsset(assets, supportedAbis),
            )
        }

        /** Extracts the hex SHA-256 from GitHub's asset `digest` field (`sha256:<hex>`), or null. */
        internal fun parseDigest(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            val value = raw.trim().removePrefix("sha256:").removePrefix("SHA256:").trim()
            return value.takeIf { SHA256_RE.matches(it) }?.lowercase()
        }

        /** Picks the best APK for this device: universal builds first, then a matching ABI, then any APK. */
        internal fun selectApkAsset(assets: List<UpdateApkAsset>, supportedAbis: List<String> = emptyList()): UpdateApkAsset? {
            val apks = assets.filter {
                it.name.endsWith(".apk", ignoreCase = true) && it.downloadUrl.startsWith("https://", ignoreCase = true)
            }
            if (apks.isEmpty()) return null
            apks.firstOrNull { asset ->
                val lower = asset.name.lowercase()
                listOf("universal", "fat", "all-abi", "allabi").any { it in lower }
            }?.let { return it }

            val normalizedAbis = supportedAbis.map { it.lowercase().trim() }.filter { it.isNotEmpty() }
            for (abi in normalizedAbis) {
                apks.firstOrNull { assetMatchesAbi(it.name, abi) }?.let { return it }
            }
            return apks.firstOrNull { asset ->
                val lower = asset.name.lowercase()
                ABI_TOKENS.none { it in lower }
            } ?: apks.first()
        }

        private val ABI_TOKENS = listOf("arm64", "armeabi", "armv7", "x86_64", "x86", "aarch64", "universal")

        private fun assetMatchesAbi(name: String, abi: String): Boolean {
            val lower = name.lowercase().replace('_', '-')
            return when (abi) {
                "arm64-v8a", "aarch64" -> "arm64" in lower || "aarch64" in lower
                "armeabi-v7a", "armeabi" -> "armeabi" in lower || "armv7" in lower
                "x86_64" -> "x86-64" in lower || "x86_64" in lower
                "x86" -> ("x86" in lower && "x64" !in lower)
                else -> abi in lower
            }
        }

        /** Strips a leading "v"/"V" so tags like `v0.2.0` and versions like `0.2.0` compare equally. */
        internal fun normalizeVersion(raw: String): String =
            raw.trim().removePrefix("v").removePrefix("V").trim()

        /** Returns true only when [candidate] is strictly newer than [current] using SemVer-like ordering. */
        internal fun isNewerVersion(candidate: String, current: String): Boolean =
            compareVersions(candidate, current) > 0

        internal fun compareVersions(a: String, b: String): Int {
            val left = parseVersion(a)
            val right = parseVersion(b)
            val mainCmp = compareNumericParts(left.first, right.first)
            if (mainCmp != 0) return mainCmp
            // A release without a pre-release suffix outranks any pre-release of the same base version.
            if (left.second.isEmpty() && right.second.isEmpty()) return 0
            if (left.second.isEmpty()) return 1
            if (right.second.isEmpty()) return -1
            val maxLen = maxOf(left.second.size, right.second.size)
            for (i in 0 until maxLen) {
                val x = left.second.getOrNull(i) ?: return -1
                val y = right.second.getOrNull(i) ?: return 1
                val xNum = x.toLongOrNull()
                val yNum = y.toLongOrNull()
                val cmp = when {
                    xNum != null && yNum != null -> xNum.compareTo(yNum)
                    xNum != null -> -1
                    yNum != null -> 1
                    else -> x.compareTo(y)
                }
                if (cmp != 0) return cmp
            }
            return 0
        }

        private fun parseVersion(raw: String): Pair<List<Long>, List<String>> {
            val cleaned = normalizeVersion(raw).substringBefore('+')
            val main = cleaned.substringBefore('-', missingDelimiterValue = cleaned)
            val pre = cleaned.substringAfter('-', missingDelimiterValue = "").trim()
            val mainParts = main.split('.').map { part ->
                val digits = part.takeWhile { it.isDigit() }
                digits.toLongOrNull() ?: 0L
            }
            val preParts = if (pre.isEmpty()) emptyList() else pre.split('.')
            return mainParts to preParts
        }

        private fun compareNumericParts(a: List<Long>, b: List<Long>): Int {
            val maxLen = maxOf(a.size, b.size)
            for (i in 0 until maxLen) {
                val cmp = (a.getOrNull(i) ?: 0L).compareTo(b.getOrNull(i) ?: 0L)
                if (cmp != 0) return cmp
            }
            return 0
        }

        private fun JsonObject.string(key: String): String? =
            (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

        private fun JsonObject.boolean(key: String): Boolean? =
            (this[key] as? JsonPrimitive)?.booleanOrNull

        private fun JsonObject.long(key: String): Long? =
            (this[key] as? JsonPrimitive)?.longOrNull
    }
}

/** Makes an asset file name safe to use inside the app's private cache/downloads directory. */
fun sanitizeUpdateApkFileName(assetName: String, fallbackVersion: String): String {
    val base = assetName.substringAfterLast('/').substringAfterLast('\\')
    val cleaned = base.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.', '_', '-')
    val withExt = when {
        cleaned.isBlank() -> "TVAppStore-${fallbackVersion.replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk"
        cleaned.endsWith(".apk", ignoreCase = true) -> cleaned
        else -> "$cleaned.apk"
    }
    return withExt.take(96)
}