package com.tvappstore.tv.download

import com.tvappstore.tv.install.ApkVerificationResult
import com.tvappstore.tv.install.ApkVerifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Independent APK download engine with HTTP Range resume, temp-file atomicity,
 * and post-download size + SHA-256 verification.
 */
class ApkDownloadEngine(
    private val downloadDir: File,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val _tasks = MutableStateFlow<Map<String, DownloadTask>>(emptyMap())
    val tasks: StateFlow<Map<String, DownloadTask>> = _tasks.asStateFlow()

    private val activeJobs = ConcurrentHashMap<String, Job>()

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
            it ?: DownloadTask(
                id = taskId,
                appId = appId,
                fileName = fileName,
                url = url,
                totalBytes = expectedSizeBytes,
                downloadedBytes = if (partFile.exists()) partFile.length() else 0L,
                status = DownloadStatus.QUEUED,
            )
        }

        activeJobs[taskId]?.cancel()
        val job = scope.launch {
            try {
                downloadWithResume(
                    taskId = taskId,
                    url = url,
                    partFile = partFile,
                    finalFile = finalFile,
                    expectedSizeBytes = expectedSizeBytes,
                    trustedSha256 = trustedSha256,
                )
            } catch (_: CancellationException) {
                // Keep PAUSED/CANCELLED status set by caller
            } catch (e: Exception) {
                updateTask(taskId) { prev ->
                    prev?.copy(status = DownloadStatus.FAILED, errorMessage = e.message ?: "下载失败")
                }
            } finally {
                activeJobs.remove(taskId)
            }
        }
        activeJobs[taskId] = job
    }

    fun pause(taskId: String) {
        activeJobs[taskId]?.cancel()
        updateTask(taskId) { prev -> prev?.copy(status = DownloadStatus.PAUSED) }
    }

    fun cancel(taskId: String) {
        activeJobs[taskId]?.cancel()
        val fileName = _tasks.value[taskId]?.fileName
        if (fileName != null) {
            File(downloadDir, "$fileName.part").delete()
        }
        updateTask(taskId) { prev -> prev?.copy(status = DownloadStatus.CANCELLED, downloadedBytes = 0L) }
    }

    private fun downloadWithResume(
        taskId: String,
        url: String,
        partFile: File,
        finalFile: File,
        expectedSizeBytes: Long?,
        trustedSha256: String?,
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

        client.newCall(reqBuilder.build()).execute().use { resp ->
            val rangeFallback = existingBytes > 0L && resp.code == 200
            if (resp.code == 416 && expectedSizeBytes != null && existingBytes == expectedSizeBytes) {
                // Already fully downloaded
            } else {
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body ?: error("Empty response body")
                val append = resp.code == 206 && existingBytes > 0L
                val startOffset = if (append) existingBytes else 0L
                val contentLength = body.contentLength().takeIf { it > 0L }
                val totalBytes = expectedSizeBytes ?: contentLength?.let { it + startOffset }

                updateTask(taskId) { prev ->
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
                            output.write(buffer, 0, read)
                            downloaded += read
                            updateTask(taskId) { prev -> prev?.copy(downloadedBytes = downloaded) }
                        }
                        output.flush()
                    }
                }
            }
        }

        updateTask(taskId) { prev -> prev?.copy(status = DownloadStatus.VERIFYING) }
        val verify = ApkVerifier.verify(partFile, expectedSizeBytes, trustedSha256)
        if (verify is ApkVerificationResult.SizeMismatch || verify is ApkVerificationResult.HashMismatch) {
            partFile.delete()
            updateTask(taskId) { prev ->
                prev?.copy(
                    status = DownloadStatus.FAILED,
                    verificationStatus = verify.label,
                    errorMessage = "APK 校验失败：${verify.label}",
                )
            }
            return
        }

        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
            error("Failed to atomically move downloaded APK to final path")
        }

        updateTask(taskId) { prev ->
            prev?.copy(
                status = DownloadStatus.COMPLETED,
                downloadedBytes = finalFile.length(),
                filePath = finalFile.absolutePath,
                verificationStatus = verify.label,
                localSha256 = verify.localSha256,
            )
        }
    }

    private fun updateTask(taskId: String, transform: (DownloadTask?) -> DownloadTask?) {
        _tasks.update { map ->
            val next = transform(map[taskId]) ?: return@update map - taskId
            map + (taskId to next)
        }
    }
}