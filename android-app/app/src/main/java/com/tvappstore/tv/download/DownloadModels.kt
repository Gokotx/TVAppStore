package com.tvappstore.tv.download

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    VERIFYING,
    COMPLETED,
    FAILED,
    CANCELLED,
}

data class DownloadTask(
    val id: String,
    val appId: String,
    val fileName: String,
    val url: String,
    val totalBytes: Long? = null,
    val downloadedBytes: Long = 0L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val rangeFallbackUsed: Boolean = false,
    val verificationStatus: String? = null,
    val localSha256: String? = null,
    val filePath: String? = null,
    val errorMessage: String? = null,
)