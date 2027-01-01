package com.tvappstore.tv.linkinstall

/**
 * A link-pushed app that has been installed successfully. Only successful installs are stored.
 * The original page URL is kept so update checks re-resolve the page instead of trusting the
 * initial APK URL (which may change for every new release).
 */
data class LinkInstallRecord(
    val packageName: String,
    val label: String,
    val installedVersionCode: Long,
    val installedVersionName: String? = null,
    val installedAt: Long = 0L,
    val sourceUrl: String,
    val apkUrl: String,
    val apkTitle: String? = null,
    val apkFileName: String? = null,
    val hintVersion: String? = null,
    val signatureSha256: String? = null,
    val updateCheckedAt: Long = 0L,
    val updateLatestVersionCode: Long? = null,
    val updateLatestVersionName: String? = null,
    val updateApkUrl: String? = null,
    val updateAvailable: Boolean = false,
    val updateError: String? = null,
    val updateEtag: String? = null,
    val updateLastModified: String? = null,
    val updateSizeBytes: Long? = null,
    val pageEtag: String? = null,
    val pageLastModified: String? = null,
) {
    val updateVersionLabel: String?
        get() = updateLatestVersionName?.takeIf { it.isNotBlank() }
            ?: updateLatestVersionCode?.let { "code $it" }
}
