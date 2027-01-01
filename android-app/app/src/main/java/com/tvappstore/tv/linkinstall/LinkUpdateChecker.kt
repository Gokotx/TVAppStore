package com.tvappstore.tv.linkinstall

import android.content.Context
import android.os.Build
import com.tvappstore.tv.install.ApkIdentity
import com.tvappstore.tv.install.ApkIdentityInfo
import com.tvappstore.tv.install.InstallManager
import com.tvappstore.tv.lan.LanHttp
import com.tvappstore.tv.lan.LanInstallPolicy
import com.tvappstore.tv.lan.LanLinkResolver
import com.tvappstore.tv.lan.LanResolveResult
import com.tvappstore.tv.lan.PageValidators
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Background update checker for link-pushed installs. One IO worker processes due records;
 * each package is single-flight. Results are published only through [LinkInstallStore.records].
 * All network work is bounded, cached for 6 hours, retried after 30 minutes on failure, and
 * temporary APK files are deleted immediately after manifest/signature inspection.
 */
class LinkUpdateChecker(
    private val context: Context,
    private val store: LinkInstallStore,
    private val installManager: InstallManager,
) {
    companion object {
        const val CACHE_TTL_MS = 6L * 60L * 60L * 1000L
        const val FAILURE_BACKOFF_MS = 30L * 60L * 1000L
        private const val DOWNLOAD_TIMEOUT_SECONDS = 60L
        private const val MAX_CANDIDATES = LinkUpdateRules.MAX_UPDATE_CANDIDATES
        private const val USER_AGENT = "TVAppStore-Update/1.0"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val baseClient = LanHttp.newClient()
    private val resolverClient = LanHttp.newResolverClient(baseClient)
    private val downloadClient = baseClient.newBuilder()
        .callTimeout(DOWNLOAD_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()
    private val tempDir = File(context.cacheDir, "link_update")

    private val sessionLock = Any()
    private var sessionJob: Job? = null
    private var runGeneration = 0L
    private val packageLocks = ConcurrentHashMap<String, Mutex>()
    private val activeCalls = ConcurrentHashMap<Call, Unit>()

    /** Called when the Installed tab becomes visible/resumed. Idempotent. */
    fun onInstalledVisible() {
        synchronized(sessionLock) {
            if (sessionJob?.isActive == true) return
            val generation = ++runGeneration
            sessionJob = scope.launch {
                try {
                    runDueChecks(generation)
                } catch (_: CancellationException) {
                    // Expected when leaving the Installed tab or backgrounding the app.
                }
            }
        }
    }

    /** Called when leaving the Installed tab or backgrounding the app. */
    fun onInstalledHidden() {
        val job = synchronized(sessionLock) {
            runGeneration++
            val current = sessionJob
            sessionJob = null
            current
        }
        job?.cancel()
        for (call in activeCalls.keys.toList()) runCatching { call.cancel() }
    }

    private suspend fun runDueChecks(generation: Long) {
        val now = System.currentTimeMillis()
        val due = store.records.value.filter { isDue(it, now) }
        for (record in due) {
            currentCoroutineContext().ensureActive()
            if (!isCurrent(generation)) return
            if (!isDue(store.get(record.packageName) ?: continue, System.currentTimeMillis())) continue
            checkPackage(record.packageName)
        }
    }

    private fun isCurrent(generation: Long): Boolean = synchronized(sessionLock) {
        generation == runGeneration && sessionJob?.isActive == true
    }

    private fun isDue(record: LinkInstallRecord, now: Long): Boolean {
        if (record.updateCheckedAt <= 0L) return true
        val ttl = if (record.updateError != null) FAILURE_BACKOFF_MS else CACHE_TTL_MS
        return now - record.updateCheckedAt >= ttl
    }

    private suspend fun checkPackage(packageName: String) {
        val mutex = packageLocks.getOrPut(packageName) { Mutex() }
        mutex.withLock {
            val initial = store.get(packageName) ?: return
            val installed = installManager.getInstalledInfo(packageName)
            if (installed == null) {
                store.remove(packageName)
                return
            }
            if (installed.versionCode > initial.installedVersionCode ||
                installed.versionCode < initial.installedVersionCode ||
                (installed.versionName != null && installed.versionName != initial.installedVersionName)
            ) {
                store.markUpdated(packageName, installed.versionCode, installed.versionName)
            }
            val record = store.get(packageName) ?: return
            val now = System.currentTimeMillis()
            val result = runCatching {
                LanLinkResolver(resolverClient).resolve(
                    record.sourceUrl,
                    PageValidators(record.pageEtag, record.pageLastModified),
                )
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                store.checkFailed(packageName, now, "RESOLVE_FAILED")
                return
            }
            when (result) {
                is LanResolveResult.Failure -> {
                    store.checkFailed(packageName, now, result.error.name)
                    return
                }
                is LanResolveResult.Success -> {
                    if (result.notModified) {
                        store.markCheckFresh(packageName, now, result.etag, result.lastModified)
                        return
                    }
                    val pageEtag = result.etag
                    val pageLastModified = result.lastModified
                    val ranked = LinkUpdateRules.rankCandidates(record, result.candidates, MAX_CANDIDATES)
                    if (ranked.isEmpty()) {
                        store.updateNotFound(packageName, now, pageEtag, pageLastModified)
                        return
                    }
                    verifyCandidates(record, installed, ranked, now, pageEtag, pageLastModified)
                }
            }
        }
    }

    private suspend fun verifyCandidates(
        record: LinkInstallRecord,
        installed: com.tvappstore.tv.install.InstalledAppInfo,
        candidates: List<com.tvappstore.tv.lan.LanResolvedCandidate>,
        checkedAt: Long,
        pageEtag: String?,
        pageLastModified: String?,
    ) {
        val expectedSignature = record.signatureSha256?.takeIf { it.isNotBlank() }
            ?: ApkIdentity.readInstalled(context, record.packageName)?.signatureSha256
        var best: VerifiedCandidate? = null
        var hadDownloadFailure = false
        var sawNotModified = false
        for (candidate in candidates) {
            currentCoroutineContext().ensureActive()
            val allowConditional = record.updateAvailable &&
                record.updateApkUrl.equals(candidate.url, ignoreCase = true)
            val conditional = if (allowConditional) {
                DownloadConditional(record.updateEtag, record.updateLastModified)
            } else {
                null
            }
            val outcome = downloadAndInspect(candidate.url, conditional)
            when (outcome) {
                is DownloadOutcome.NotModified -> {
                    sawNotModified = true
                    if (record.updateAvailable) break
                }
                is DownloadOutcome.Failed, is DownloadOutcome.Redirect -> hadDownloadFailure = true
                is DownloadOutcome.Inspected -> {
                    val info = outcome.identity
                    if (info.packageName != record.packageName) continue
                    if (!ApkIdentity.signatureMatches(expectedSignature, info.signatureSha256)) continue
                    if (info.versionCode <= installed.versionCode) continue
                    if (!ApkIdentity.isCompatible(info, Build.VERSION.SDK_INT)) continue
                    val verified = VerifiedCandidate(
                        versionCode = info.versionCode,
                        versionName = info.versionName,
                        url = candidate.url,
                        etag = outcome.etag,
                        lastModified = outcome.lastModified,
                        sizeBytes = outcome.sizeBytes,
                    )
                    if (best == null || verified.versionCode > best.versionCode) best = verified
                }
            }
        }
        if (sawNotModified && record.updateAvailable) {
            store.markCheckFresh(record.packageName, checkedAt, pageEtag, pageLastModified)
            return
        }
        val winner = best
        if (winner != null) {
            store.updateFound(
                packageName = record.packageName,
                checkedAt = checkedAt,
                latestVersionCode = winner.versionCode,
                latestVersionName = winner.versionName,
                apkUrl = winner.url,
                etag = winner.etag,
                lastModified = winner.lastModified,
                sizeBytes = winner.sizeBytes,
                pageEtag = pageEtag,
                pageLastModified = pageLastModified,
            )
        } else if (hadDownloadFailure) {
            store.checkFailed(record.packageName, checkedAt, "DOWNLOAD_FAILED")
        } else {
            store.updateNotFound(record.packageName, checkedAt, pageEtag, pageLastModified)
        }
    }

    private data class VerifiedCandidate(
        val versionCode: Long,
        val versionName: String?,
        val url: String,
        val etag: String?,
        val lastModified: String?,
        val sizeBytes: Long?,
    )

    private data class DownloadConditional(val etag: String?, val lastModified: String?)

    private sealed class DownloadOutcome {
        data class Inspected(
            val identity: ApkIdentityInfo,
            val etag: String?,
            val lastModified: String?,
            val sizeBytes: Long,
        ) : DownloadOutcome()
        data object NotModified : DownloadOutcome()
        data class Redirect(val nextUrl: String) : DownloadOutcome()
        data class Failed(val error: String) : DownloadOutcome()
    }

    private suspend fun downloadAndInspect(
        startUrl: String,
        conditional: DownloadConditional?,
    ): DownloadOutcome {
        tempDir.mkdirs()
        val tempFile = File(tempDir, UUID.randomUUID().toString() + ".apk")
        try {
            var currentUrl = startUrl
            var redirects = 0
            var condition = conditional?.takeIf {
                !it.etag.isNullOrBlank() || !it.lastModified.isNullOrBlank()
            }
            while (true) {
                currentCoroutineContext().ensureActive()
                val check = LanInstallPolicy.validateApkUrl(
                    currentUrl,
                    requireApkExtension = false,
                    allowEmptyPath = false,
                )
                if (!check.isValid) return DownloadOutcome.Failed("INVALID_URL")
                currentUrl = check.normalizedUrl!!
                val builder = Request.Builder()
                    .url(currentUrl)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
                    .header("Accept-Encoding", "identity")
                    .get()
                condition?.etag?.takeIf { it.isNotBlank() }?.let { builder.header("If-None-Match", it) }
                condition?.lastModified?.takeIf { it.isNotBlank() }?.let { builder.header("If-Modified-Since", it) }
                val call = downloadClient.newCall(builder.build())
                val outcome: DownloadOutcome = try {
                    activeCalls[call] = Unit
                    call.execute().use { response ->
                        readResponse(response, currentUrl, condition, tempFile)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    val forbidden = LanHttp.isForbiddenFailure(e)
                    DownloadOutcome.Failed(if (forbidden) "FORBIDDEN_HOST" else "NETWORK")
                } finally {
                    activeCalls.remove(call)
                }
                when (outcome) {
                    is DownloadOutcome.Redirect -> {
                        if (redirects >= LanInstallPolicy.MAX_DOWNLOAD_REDIRECTS) {
                            return DownloadOutcome.Failed("REDIRECT")
                        }
                        val nextCheck = LanInstallPolicy.validateApkUrl(
                            outcome.nextUrl,
                            requireApkExtension = false,
                        )
                        if (!nextCheck.isValid) return DownloadOutcome.Failed("INVALID_URL")
                        currentUrl = nextCheck.normalizedUrl!!
                        redirects++
                        condition = null
                    }
                    else -> return outcome
                }
            }
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private suspend fun readResponse(
        response: Response,
        currentUrl: String,
        condition: DownloadConditional?,
        tempFile: File,
    ): DownloadOutcome {
        if (response.code == 304 && condition != null) return DownloadOutcome.NotModified
        if (response.code in setOf(301, 302, 303, 307, 308)) {
            val location = response.header("Location")
            if (location.isNullOrBlank()) return DownloadOutcome.Failed("REDIRECT")
            val next = runCatching { URI(currentUrl).resolve(location.trim()).toString() }.getOrNull()
                ?: return DownloadOutcome.Failed("INVALID_URL")
            if (currentUrl.lowercase(Locale.ROOT).startsWith("https://") &&
                next.lowercase(Locale.ROOT).startsWith("http://")
            ) {
                return DownloadOutcome.Failed("UNSUPPORTED_SCHEME")
            }
            return DownloadOutcome.Redirect(next)
        }
        if (!response.isSuccessful) return DownloadOutcome.Failed("HTTP_" + response.code)
        val body = response.body ?: return DownloadOutcome.Failed("EMPTY")
        val headerLength = body.contentLength().takeIf { it >= 0L }
        if (headerLength != null && headerLength > LanInstallPolicy.MAX_APK_BYTES) {
            return DownloadOutcome.Failed("TOO_LARGE")
        }
        if (headerLength == 0L) return DownloadOutcome.Failed("EMPTY")
        var received = 0L
        body.byteStream().use { input ->
            FileOutputStream(tempFile).use { out ->
                val buffer = ByteArray(64 * 1024)
                var read = input.read(buffer)
                while (read >= 0) {
                    currentCoroutineContext().ensureActive()
                    received += read
                    if (received > LanInstallPolicy.MAX_APK_BYTES) {
                        return DownloadOutcome.Failed("TOO_LARGE")
                    }
                    out.write(buffer, 0, read)
                    read = input.read(buffer)
                }
                out.flush()
            }
        }
        if (received <= 0L) return DownloadOutcome.Failed("EMPTY")
        if (headerLength != null && received != headerLength) {
            return DownloadOutcome.Failed("TRUNCATED")
        }
        val identity = ApkIdentity.readArchive(context, tempFile)
            ?: return DownloadOutcome.Failed("INVALID_APK")
        return DownloadOutcome.Inspected(
            identity = identity,
            etag = response.header("ETag"),
            lastModified = response.header("Last-Modified"),
            sizeBytes = received,
        )
    }
}
