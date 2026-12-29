package com.tvappstore.tv.download

import com.tvappstore.tv.install.ApkVerificationResult
import com.tvappstore.tv.install.ApkVerifier
import com.tvappstore.tv.network.MirrorResolver
import com.tvappstore.tv.ui.i18n.AppLanguage
import com.tvappstore.tv.ui.i18n.stringsFor
import com.tvappstore.tv.ui.i18n.verificationLabelFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Independent APK download engine with HTTP Range resume, temp-file atomicity,
 * and post-download size + SHA-256 verification.
 */
class ApkDownloadEngine(
    private val downloadDir: File,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val languageProvider: () -> AppLanguage = { AppLanguage.EN },
    private val mirrorResolver: MirrorResolver? = null,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val _tasks = MutableStateFlow<Map<String, DownloadTask>>(emptyMap())
    val tasks: StateFlow<Map<String, DownloadTask>> = _tasks.asStateFlow()

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeCalls = ConcurrentHashMap<String, Call>()

    /**
     * Every enqueue/pause/cancel claims a fresh run id for the task. A job that
     * is still winding down after being cancelled therefore fails [isCurrentRun]
     * and can never touch the state or temp file of the run that replaced it.
     */
    private val runIdCounter = AtomicLong(0L)
    private val currentRunIds = ConcurrentHashMap<String, Long>()

    private fun beginRun(taskId: String): Long {
        val runId = runIdCounter.incrementAndGet()
        currentRunIds[taskId] = runId
        return runId
    }

    private fun isCurrentRun(taskId: String, runId: Long): Boolean = currentRunIds[taskId] == runId

    fun enqueue(
        taskId: String,
        appId: String,
        url: String,
        fileName: String,
        expectedSizeBytes: Long? = null,
        trustedSha256: String? = null,
    ) {
        downloadDir.mkdirs()
        val partFile = File(downloadDir, "$fileName.part")
        val finalFile = File(downloadDir, fileName)

        updateTask(taskId) {
            val base = it ?: DownloadTask(
                id = taskId,
                appId = appId,
                fileName = fileName,
                url = url,
                totalBytes = expectedSizeBytes,
                downloadedBytes = if (partFile.exists()) partFile.length() else 0L,
            )
            // A re-enqueue (retry / resume / new version) always restarts from QUEUED so
            // observers never mistake a stale COMPLETED state for the new run.
            base.copy(
                status = DownloadStatus.QUEUED,
                url = url,
                fileName = fileName,
                totalBytes = expectedSizeBytes ?: base.totalBytes,
                errorMessage = null,
                verificationStatus = null,
            )
        }

        val runId = beginRun(taskId)
        val previousJob = activeJobs[taskId]
        // Unblock a superseded job that may be parked in a socket read.
        activeCalls.remove(taskId)?.cancel()
        previousJob?.cancel()

        val job = scope.launch {
            try {
                // Wait for the superseded job to finish releasing the .part file
                // before this run opens it, so two writers never overlap.
                previousJob?.cancelAndJoin()
                if (!isCurrentRun(taskId, runId)) return@launch
                downloadWithResume(
                    taskId = taskId,
                    runId = runId,
                    url = url,
                    partFile = partFile,
                    finalFile = finalFile,
                    expectedSizeBytes = expectedSizeBytes,
                    trustedSha256 = trustedSha256,
                )
            } catch (_: CancellationException) {
                // Keep PAUSED/CANCELLED/restarted status set by the caller.
            } catch (e: Exception) {
                updateTaskIfCurrent(taskId, runId) { prev ->
                    prev?.copy(status = DownloadStatus.FAILED, errorMessage = stringsFor(languageProvider()).downloadFailed)
                }
            } finally {
                activeCalls.remove(taskId)
                activeJobs.remove(taskId, coroutineContext[Job])
            }
        }
        activeJobs[taskId] = job
    }

    fun pause(taskId: String) {
        beginRun(taskId)
        activeCalls.remove(taskId)?.cancel()
        activeJobs[taskId]?.cancel()
        updateTask(taskId) { prev -> prev?.copy(status = DownloadStatus.PAUSED) }
    }

    fun cancel(taskId: String) {
        beginRun(taskId)
        activeCalls.remove(taskId)?.cancel()
        activeJobs[taskId]?.cancel()
        val fileName = _tasks.value[taskId]?.fileName
        if (fileName != null) {
            File(downloadDir, "$fileName.part").delete()
        }
        updateTask(taskId) { prev -> prev?.copy(status = DownloadStatus.CANCELLED, downloadedBytes = 0L) }
    }

    private suspend fun downloadWithResume(
        taskId: String,
        runId: Long,
        url: String,
        partFile: File,
        finalFile: File,
        expectedSizeBytes: Long?,
        trustedSha256: String?,
    ) {
        currentCoroutineContext().ensureActive()
        if (!isCurrentRun(taskId, runId)) return

        // In mainland China the resolver may reorder mirrors by measured latency;
        // every candidate (including the official URL) is tried before giving up.
        val candidates = mirrorResolver?.orderCandidates(url)?.takeIf { it.isNotEmpty() } ?: listOf(url)
        var lastError: Exception? = null
        var lastVerification: ApkVerificationResult? = null
        var verify: ApkVerificationResult? = null
        for ((index, candidateUrl) in candidates.withIndex()) {
            currentCoroutineContext().ensureActive()
            if (!isCurrentRun(taskId, runId)) return
            try {
                downloadAttempt(taskId, runId, candidateUrl, partFile, expectedSizeBytes)
                // Verify per candidate: a mirror can answer HTTP 200 with an HTML error
                // page or a truncated file. In that case discard the bad bytes and try
                // the next candidate instead of failing the whole download.
                currentCoroutineContext().ensureActive()
                if (!isCurrentRun(taskId, runId)) return
                updateTaskIfCurrent(taskId, runId) { prev -> prev?.copy(status = DownloadStatus.VERIFYING) }
                val result = ApkVerifier.verify(partFile, expectedSizeBytes, trustedSha256)
                currentCoroutineContext().ensureActive()
                if (!isCurrentRun(taskId, runId)) return
                if (result is ApkVerificationResult.SizeMismatch || result is ApkVerificationResult.HashMismatch) {
                    partFile.delete()
                    lastVerification = result
                    lastError = IOException("Verification failed: ${result.label}")
                    continue
                }
                verify = result
                lastVerification = null
                lastError = null
                break
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                lastVerification = null
                if (index == candidates.lastIndex && e is IOException) {
                    mirrorResolver?.invalidate(url)
                }
            }
        }
        val finalVerify = verify
        if (finalVerify == null) {
            val verification = lastVerification
            if (verification != null) {
                val language = languageProvider()
                val strings = stringsFor(language)
                updateTaskIfCurrent(taskId, runId) { prev ->
                    prev?.copy(
                        status = DownloadStatus.FAILED,
                        verificationStatus = verification.label,
                        errorMessage = strings.verifyFailed(verificationLabelFor(verification.label, language)),
                    )
                }
                return
            }
            throw lastError ?: error("Download failed")
        }

        currentCoroutineContext().ensureActive()
        if (!isCurrentRun(taskId, runId)) return
        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
            error(stringsFor(languageProvider()).downloadFailed)
        }

        updateTaskIfCurrent(taskId, runId) { prev ->
            prev?.copy(
                status = DownloadStatus.COMPLETED,
                downloadedBytes = finalFile.length(),
                filePath = finalFile.absolutePath,
                verificationStatus = finalVerify.label,
                localSha256 = finalVerify.localSha256,
            )
        }
    }

    private suspend fun downloadAttempt(
        taskId: String,
        runId: Long,
        url: String,
        partFile: File,
        expectedSizeBytes: Long?,
    ) {
        var existingBytes = if (partFile.exists()) partFile.length() else 0L
        if (expectedSizeBytes != null && existingBytes > expectedSizeBytes) {
            partFile.delete()
            existingBytes = 0L
        }

        val reqBuilder = Request.Builder().url(url)
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        val call = client.newCall(reqBuilder.build())
        activeCalls[taskId] = call
        try {
            call.execute().use { resp ->
                val rangeFallback = existingBytes > 0L && resp.code == 200
                if (resp.code == 416 && expectedSizeBytes != null && existingBytes == expectedSizeBytes) {
                    // Already fully downloaded
                } else {
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val contentType = resp.header("Content-Type").orEmpty().lowercase()
                    if (contentType.startsWith("text/html") || contentType.startsWith("application/json")) {
                        error("Unexpected response type: $contentType")
                    }
                    val body = resp.body ?: error("Empty response body")
                    val append = resp.code == 206 && existingBytes > 0L
                    val startOffset = if (append) existingBytes else 0L
                    val contentLength = body.contentLength().takeIf { it > 0L }
                    // A proxy error page served with HTTP 200 usually has a tiny
                    // Content-Length; reject it before overwriting the partial file.
                    if (expectedSizeBytes != null && !append && contentLength != null &&
                        contentLength != expectedSizeBytes
                    ) {
                        error("Content length mismatch")
                    }
                    val totalBytes = expectedSizeBytes ?: contentLength?.let { it + startOffset }

                    updateTaskIfCurrent(taskId, runId) { prev ->
                        prev?.copy(
                            status = DownloadStatus.DOWNLOADING,
                            totalBytes = totalBytes,
                            downloadedBytes = startOffset,
                            rangeFallbackUsed = rangeFallback,
                            errorMessage = null,
                        )
                    }

                    body.byteStream().use { input ->
                        FileOutputStream(partFile, append).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var downloaded = startOffset
                            var read: Int
                            while (input.read(buffer).also { read = it } != -1) {
                                currentCoroutineContext().ensureActive()
                                if (!isCurrentRun(taskId, runId)) return
                                output.write(buffer, 0, read)
                                downloaded += read
                                updateTaskIfCurrent(taskId, runId) { prev ->
                                    prev?.copy(downloadedBytes = downloaded)
                                }
                            }
                            output.flush()
                        }
                    }
                }
            }
        } finally {
            if (activeCalls[taskId] === call) activeCalls.remove(taskId)
        }
    }

    private fun updateTask(taskId: String, transform: (DownloadTask?) -> DownloadTask?) {
        _tasks.update { map ->
            val next = transform(map[taskId]) ?: return@update map - taskId
            map + (taskId to next)
        }
    }

    /** Like [updateTask], but drops the write if a newer run (or cancel) superseded [runId]. */
    private fun updateTaskIfCurrent(taskId: String, runId: Long, transform: (DownloadTask?) -> DownloadTask?) {
        _tasks.update { map ->
            if (!isCurrentRun(taskId, runId)) return@update map
            val next = transform(map[taskId]) ?: return@update map - taskId
            map + (taskId to next)
        }
    }
}
