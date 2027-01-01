package com.tvappstore.tv.install

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.data.model.ReleaseInfo
import com.tvappstore.tv.download.ApkDownloadEngine
import com.tvappstore.tv.download.DownloadStatus
import com.tvappstore.tv.linkinstall.LinkInstallStore
import com.tvappstore.tv.update.sanitizeUpdateApkFileName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile

enum class InstallSessionPhase {
    PREPARING,
    AWAITING_CONFIRM,
    AWAITING_PERMISSION,
    AWAITING_SYSTEM_INSTALLER,
    FAILED,
}

enum class InstallError {
    FILE_MISSING,
    PREPARE_FAILED,
    INSTALL_FAILED,
    CANCELLED,
    BLOCKED,
    CONFLICT,
    STORAGE,
    INCOMPATIBLE,
    INVALID,
    SYSTEM_UNRESPONSIVE,
    INSTALLER_UNAVAILABLE,
}

data class InstallSessionState(
    val phase: InstallSessionPhase,
    val writeProgress: Float? = null,
    val error: InstallError? = null,
)

enum class LinkUpdateInstallPhase {
    DOWNLOADING,
    INSTALLING,
    FAILED,
}

data class LinkUpdateInstallState(
    val packageName: String,
    val phase: LinkUpdateInstallPhase,
    val error: InstallError? = null,
)

/**
 * Drives the catalog app install lifecycle: download (via [ApkDownloadEngine]), APK hand-off to
 * the installer, and the installed-state bookkeeping that drives the "Open / Update / Uninstall"
 * buttons.
 *
 * Two install paths are used:
 * - PackageInstaller session (real write progress, system confirmation) on AOSP-like ROMs;
 * - the system installer UI via an APK intent on Chinese vendor ROMs whose PackageInstaller
 *   session API is broken or intercepted (MIUI / HyperOS, TCL / FFALCON, Hisense VIDAA, Huawei
 *   EMUI / HarmonyOS 2-4, Skyworth, YunOS).
 * Both paths fall back to the other, so a wrong ROM detection never traps the user.
 */
class AppInstallController(
    private val context: Context,
    private val installManager: InstallManager,
    private val downloadEngine: ApkDownloadEngine,
    private val linkInstallStore: LinkInstallStore? = null,
    val romProfile: TvRomProfile = TvRomProfile.detect(context),
) {
    companion object {
        const val TASK_PREFIX = "install-"
        const val ACTION_INSTALL_RESULT = "com.tvappstore.tv.action.INSTALL_RESULT"

        /** How long a committed session may stay unanswered before the system installer takes over. */
        const val SESSION_RESPONSE_TIMEOUT_MS = 8_000L

        /** Android 12+ can update an app silently, which legitimately takes much longer. */
        const val SILENT_INSTALL_TIMEOUT_MS = 90_000L

        /** Delay before re-checking the installed package after returning from the installer. */
        const val RECONCILE_DELAY_MS = 900L

        /** Poll interval while the vendor's system installer UI is in front of our app. */
        const val SYSTEM_INSTALLER_POLL_MS = 700L

        private const val KEY_RESOLVED_PACKAGES = "resolved_packages"
        const val LINK_UPDATE_APP_ID_PREFIX = "link-update-"

        fun taskId(appId: String): String = TASK_PREFIX + appId

        fun linkUpdateAppId(packageName: String): String = LINK_UPDATE_APP_ID_PREFIX + packageName

        /**
         * Maps a PackageInstaller failure status to a user-actionable error. [PackageInstaller.STATUS_FAILURE_TIMEOUT]
         * and generic failures are returned as-is; callers may still retry through the system installer.
         */
        fun mapSessionFailureError(status: Int): InstallError = when (status) {
            PackageInstaller.STATUS_FAILURE_BLOCKED -> InstallError.BLOCKED
            PackageInstaller.STATUS_FAILURE_CONFLICT -> InstallError.CONFLICT
            PackageInstaller.STATUS_FAILURE_STORAGE -> InstallError.STORAGE
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> InstallError.INCOMPATIBLE
            PackageInstaller.STATUS_FAILURE_INVALID -> InstallError.INVALID
            PackageInstaller.STATUS_FAILURE_TIMEOUT -> InstallError.SYSTEM_UNRESPONSIVE
            PackageInstaller.STATUS_FAILURE_ABORTED -> InstallError.CANCELLED
            else -> InstallError.INSTALL_FAILED
        }

        /**
         * A session that updates an app we installed ourselves can complete without any UI on
         * Android 12+ (silent update: SDK >= 31, targetSdk >= 29, same installer package), so the
         * "system never answered" watchdog must wait longer in that case.
         */
        fun sessionResponseTimeoutMs(
            sdkInt: Int,
            archiveTargetSdk: Int?,
            installedBySelf: Boolean,
        ): Long = if (
            sdkInt >= Build.VERSION_CODES.S &&
            (archiveTargetSdk ?: 0) >= Build.VERSION_CODES.Q &&
            installedBySelf
        ) {
            SILENT_INSTALL_TIMEOUT_MS
        } else {
            SESSION_RESPONSE_TIMEOUT_MS
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** packageName -> installed info (null = definitely not installed). */
    private val _installed = MutableStateFlow<Map<String, InstalledAppInfo?>>(emptyMap())
    val installed: StateFlow<Map<String, InstalledAppInfo?>> = _installed.asStateFlow()

    /** appId -> install session phase while a download has finished and installation is underway. */
    private val _sessions = MutableStateFlow<Map<String, InstallSessionState>>(emptyMap())
    val sessions: StateFlow<Map<String, InstallSessionState>> = _sessions.asStateFlow()

    /** packageName -> link-pushed update install phase (no per-byte progress updates). */
    private val _linkUpdates = MutableStateFlow<Map<String, LinkUpdateInstallState>>(emptyMap())
    val linkUpdates: StateFlow<Map<String, LinkUpdateInstallState>> = _linkUpdates.asStateFlow()

    /**
     * appId -> package name read from the downloaded APK itself or matched from the TV's installed
     * packages. Usually identical to the catalog packageName, but some releases ship APKs whose
     * manifest declares another package; tracking the real one keeps installed-state detection
     * accurate across app restarts (persisted in SharedPreferences).
     */
    private val installPrefs = context.getSharedPreferences("install_state", Context.MODE_PRIVATE)
    private val _resolvedPackages = MutableStateFlow(loadResolvedPackages())
    val resolvedPackages: StateFlow<Map<String, String>> = _resolvedPackages.asStateFlow()

    private fun loadResolvedPackages(): Map<String, String> =
        installPrefs.getStringSet(KEY_RESOLVED_PACKAGES, emptySet()).orEmpty()
            .mapNotNull { entry ->
                val idx = entry.indexOf('=')
                if (idx <= 0 || idx == entry.lastIndex) null
                else entry.substring(0, idx) to entry.substring(idx + 1)
            }
            .toMap()

    private fun setResolvedPackage(appId: String, packageName: String) {
        if (_resolvedPackages.value[appId] == packageName) return
        _resolvedPackages.update { it + (appId to packageName) }
        val entries = _resolvedPackages.value.map { (id, pkg) -> "$id=$pkg" }.toSet()
        installPrefs.edit().putStringSet(KEY_RESOLVED_PACKAGES, entries).apply()
    }

    fun effectivePackage(app: AppEntry): String = _resolvedPackages.value[app.id] ?: app.packageName

    private data class PendingInstall(
        val appId: String,
        val packageName: String,
        val url: String,
        val fileName: String,
        val sizeBytes: Long?,
        val sha256: String?,
        val releases: List<ReleaseInfo> = emptyList(),
        val excludedUrls: Set<String> = emptySet(),
        val localPath: String? = null,
        val ephemeral: Boolean = false,
        val linkUpdate: Boolean = false,
    )

    private data class ArchiveInfo(
        val packageName: String?,
        val targetSdk: Int?,
        val versionCode: Long?,
        val versionName: String?,
        /** Installed state right before this install attempt; proves the install changed it. */
        val installedBefore: InstalledAppInfo? = null,
    )

    private data class SystemInstallerAttempt(
        val watchedPackages: List<String>,
        val baseline: Map<String, InstalledAppInfo?>,
    )

    private val pendingInstalls = ConcurrentHashMap<String, PendingInstall>()
    private val pipelineJobs = ConcurrentHashMap<String, Job>()
    private val watchdogJobs = ConcurrentHashMap<String, Job>()
    private val sessionApps = ConcurrentHashMap<Int, String>()
    private val appSessions = ConcurrentHashMap<String, Int>()
    private val archiveInfos = ConcurrentHashMap<String, ArchiveInfo>()
    private val systemAttempts = ConcurrentHashMap<String, SystemInstallerAttempt>()

    /** appIds currently routed through the system installer UI (sticky after a session fallback). */
    private val systemInstallerMode = ConcurrentHashMap.newKeySet<String>()

    /** Ephemeral local installs that reached the system SUCCESS callback. */
    private val completedLocalInstalls = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var receiverRegistered = false

    private val resultReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != ACTION_INSTALL_RESULT) return
            val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
            val appId = sessionApps[sessionId] ?: return

            when (status) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    // Keep sessionApps[sessionId] here: the success/failure broadcast for this
                    // session arrives after the user answers the system confirmation dialog.
                    cancelWatchdog(appId)
                    @Suppress("DEPRECATION")
                    val confirm: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    } else {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    }
                    if (confirm == null) {
                        handleSessionNoResponse(appId)
                        return
                    }
                    _sessions.update { it + (appId to InstallSessionState(InstallSessionPhase.AWAITING_CONFIRM)) }
                    val started = runCatching {
                        context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }.isSuccess
                    if (!started) handleSessionNoResponse(appId)
                }
                PackageInstaller.STATUS_SUCCESS -> {
                    forgetSession(sessionId, appId, abandon = false)
                    completeInstall(appId)
                }
                PackageInstaller.STATUS_FAILURE_ABORTED -> {
                    forgetSession(sessionId, appId, abandon = false)
                    // Some vendor installers report ABORTED when the user dismisses their
                    // post-install completion dialog even though the package is installed.
                    if (isTargetInstalled(appId)) completeInstall(appId)
                    else fail(appId, InstallError.CANCELLED)
                }
                else -> {
                    forgetSession(sessionId, appId, abandon = true)
                    cancelWatchdog(appId)
                    if (isTargetInstalled(appId)) {
                        completeInstall(appId)
                        return
                    }
                    val error = mapSessionFailureError(status)
                    // Vendor session failures (blocked / generic) are often a broken session
                    // implementation rather than a real problem with the APK: try the system
                    // installer UI before giving up.
                    if (error == InstallError.BLOCKED || error == InstallError.INSTALL_FAILED) {
                        val request = pendingInstalls[appId]
                        val path = completedApkPath(appId)
                        if (request != null && path != null && handOffToSystemInstaller(appId, path, request)) {
                            return
                        }
                    }
                    fail(appId, error)
                }
            }
        }
    }

    /** Registers the PackageInstaller status receiver. Idempotent; call once from Application.onCreate. */
    fun register() {
        if (receiverRegistered) return
        receiverRegistered = true
        refreshAllInstalled()
        ContextCompat.registerReceiver(
            context,
            resultReceiver,
            IntentFilter(ACTION_INSTALL_RESULT),
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    /** First release that carries a single, installable (non-split) APK for this device. */
    fun targetRelease(app: AppEntry): ReleaseInfo? =
        app.releases.firstOrNull { AbiSelector.selectBestApk(it.assets) != null }

    fun refreshInstalled(packageName: String) {
        val info = installManager.getInstalledInfo(packageName)
        _installed.update { it + (packageName to info) }
    }

    /** Seeds the installed map from a full PackageManager scan of the TV. */
    fun refreshAllInstalled() {
        val snapshot = installManager.getAllInstalledPackages()
        if (snapshot.isEmpty()) return
        _installed.update { current ->
            current + snapshot.associate { rec ->
                rec.packageName to InstalledAppInfo(rec.versionCode, rec.versionName)
            }
        }
    }

    /**
     * Refreshes installed state for [app]. Checks the catalog packageName, the persisted real
     * package (from a downloaded APK or a previous match), and finally the TV's full installed
     * package list for the same app distributed under another applicationId.
     */
    fun refreshInstalledForApp(app: AppEntry) {
        // Package-manager scans can take tens of milliseconds on TV boxes; never run them
        // on the main thread while a screen transition is animating.
        if (Looper.myLooper() == Looper.getMainLooper()) {
            scope.launch { refreshInstalledForApp(app) }
            return
        }
        refreshInstalled(app.packageName)
        val resolved = _resolvedPackages.value[app.id]
        if (resolved != null && resolved != app.packageName) refreshInstalled(resolved)
        val installedNow = _installed.value
        val knownInstalled = (!resolved.isNullOrBlank() && installedNow[resolved] != null) ||
            installedNow[app.packageName] != null
        if (knownInstalled) return
        val match = matchInstalledPackage(app) ?: return
        setResolvedPackage(app.id, match.packageName)
        _installed.update {
            it + (match.packageName to InstalledAppInfo(match.versionCode, match.versionName))
        }
    }

    private fun matchInstalledPackage(app: AppEntry): InstalledPackageRecord? {
        val records = runCatching {
            installManager.getAllInstalledPackages().filter { it.packageName != context.packageName }
        }.getOrDefault(emptyList())
        if (records.isEmpty()) return null
        // 1) Same last two package segments, e.g. com.halotv.launcher <-> app.halotv.launcher.
        val suffix = packageSuffix(app.packageName)
        if (suffix.isNotEmpty()) {
            val suffixMatches = records.filter { packageSuffix(it.packageName) == suffix }
            if (suffixMatches.size == 1) return suffixMatches.first()
        }
        // 2) Unique application label equal to the catalog name / nameEn.
        val names = listOfNotNull(app.name, app.nameEn)
            .map { normalizeLabel(it) }
            .filter { it.isNotBlank() }
            .toSet()
        if (names.isNotEmpty()) {
            val labelMatches = records.filter { normalizeLabel(it.label ?: "") in names }
            if (labelMatches.size == 1) return labelMatches.first()
        }
        return null
    }

    private fun packageSuffix(packageName: String): String =
        packageName.lowercase().split('.').takeLast(2).joinToString(".")

    private fun normalizeLabel(value: String): String =
        value.lowercase().filter { it.isLetterOrDigit() }

    /** Download the best APK of [app]'s target release; installation starts automatically when done. */
    fun startInstall(app: AppEntry) {
        val release = targetRelease(app) ?: return
        val asset = AbiSelector.selectBestApk(release.assets) ?: return
        val request = PendingInstall(
            appId = app.id,
            packageName = app.packageName,
            url = asset.url,
            fileName = sanitizeUpdateApkFileName(asset.fileName, release.versionName),
            sizeBytes = asset.sizeBytes,
            sha256 = asset.sha256,
            releases = app.releases,
        )
        pendingInstalls[app.id] = request
        cancelWatchdog(app.id)
        systemAttempts.remove(app.id)
        systemInstallerMode.remove(app.id)
        _sessions.update { it - app.id }
        enqueueDownload(request)
        followDownload(app.id)
    }

    /**
     * Installs an APK received over the local network ("Scan to Install"). The file is not
     * persisted in download history and its synthetic appId is never saved into resolvedPackages.
     */
    fun startLocalInstall(appId: String, packageName: String, apkFile: File) {
        if (!apkFile.exists()) {
            fail(appId, InstallError.FILE_MISSING)
            return
        }
        completedLocalInstalls.remove(appId)
        cancelWatchdog(appId)
        pipelineJobs.remove(appId)?.cancel()
        systemAttempts.remove(appId)
        systemInstallerMode.remove(appId)
        archiveInfos.remove(appId)
        val request = PendingInstall(
            appId = appId,
            packageName = packageName,
            url = "",
            fileName = apkFile.name,
            sizeBytes = apkFile.length(),
            sha256 = null,
            localPath = apkFile.absolutePath,
            ephemeral = true,
        )
        pendingInstalls[appId] = request
        _sessions.update { it - appId }
        beginInstall(appId, apkFile.absolutePath)
    }

    /** Stops tracking (and abandons the installer session of) an ephemeral local install. */
    fun cancelLocalInstall(appId: String) {
        cancelWatchdog(appId)
        pipelineJobs.remove(appId)?.cancel()
        appSessions.remove(appId)?.let { sessionId ->
            forgetSession(sessionId, appId, abandon = true)
        }
        systemAttempts.remove(appId)
        systemInstallerMode.remove(appId)
        val request = pendingInstalls.remove(appId)
        completedLocalInstalls.remove(appId)
        archiveInfos.remove(appId)
        _sessions.update { it - appId }
        cleanupRequestFiles(appId, request)
    }

    /**
     * Starts installing an already verified link update APK. The synthetic appId is never saved
     * into resolvedPackages; success is recorded only after the strict install result verifier.
     */
    fun startLinkUpdateInstall(packageName: String, apkFileName: String? = null) {
        val record = linkInstallStore?.get(packageName) ?: return
        val apkUrl = record.updateApkUrl?.takeIf { it.isNotBlank() } ?: return
        val appId = linkUpdateAppId(packageName)
        cancelWatchdog(appId)
        pipelineJobs.remove(appId)?.cancel()
        appSessions.remove(appId)?.let { sessionId -> forgetSession(sessionId, appId, abandon = true) }
        systemAttempts.remove(appId)
        systemInstallerMode.remove(appId)
        archiveInfos.remove(appId)
        val versionLabel = record.updateLatestVersionName ?: record.updateLatestVersionCode?.toString() ?: "update"
        val rawName = apkFileName?.takeIf { it.lowercase().endsWith(".apk") }
            ?: (packageName + "-" + versionLabel + ".apk")
        val fileName = sanitizeUpdateApkFileName(rawName, versionLabel)
        val request = PendingInstall(
            appId = appId,
            packageName = packageName,
            url = apkUrl,
            fileName = fileName,
            sizeBytes = record.updateSizeBytes,
            sha256 = null,
            linkUpdate = true,
        )
        pendingInstalls[appId] = request
        _sessions.update { it - appId }
        _linkUpdates.update {
            it + (packageName to LinkUpdateInstallState(packageName, LinkUpdateInstallPhase.DOWNLOADING))
        }
        enqueueDownload(request)
        followDownload(appId)
    }

    /** Cancels an in-flight link update download/install request and frees its APK file. */
    fun cancelLinkUpdate(packageName: String) {
        val appId = linkUpdateAppId(packageName)
        val taskId = taskId(appId)
        downloadEngine.cancel(taskId)
        cancelWatchdog(appId)
        pipelineJobs.remove(appId)?.cancel()
        appSessions.remove(appId)?.let { sessionId -> forgetSession(sessionId, appId, abandon = true) }
        systemAttempts.remove(appId)
        systemInstallerMode.remove(appId)
        val request = pendingInstalls.remove(appId)
        archiveInfos.remove(appId)
        _sessions.update { it - appId }
        _linkUpdates.update { it - packageName }
        cleanupRequestFiles(appId, request)
    }

    fun dismissLinkUpdateFailure(packageName: String) {
        _linkUpdates.update { map ->
            if (map[packageName]?.phase == LinkUpdateInstallPhase.FAILED) map - packageName else map
        }
    }

    private fun cleanupRequestFiles(appId: String, request: PendingInstall?) {
        request?.localPath?.let { InstallFileCleanup.deleteOwnedFile(context, it) }
        InstallFileCleanup.deleteTaskFiles(context, downloadEngine, taskId(appId))
        InstallFileCleanup.cleanupExternalCopies(context)
    }

    private fun failLinkUpdate(appId: String, packageName: String, error: InstallError, showFailure: Boolean) {
        cancelWatchdog(appId)
        appSessions.remove(appId)?.let { sessionId -> forgetSession(sessionId, appId, abandon = true) }
        systemAttempts.remove(appId)
        systemInstallerMode.remove(appId)
        val request = pendingInstalls.remove(appId)
        archiveInfos.remove(appId)
        _sessions.update { it - appId }
        _linkUpdates.update { map ->
            if (showFailure) map + (packageName to LinkUpdateInstallState(packageName, LinkUpdateInstallPhase.FAILED, error))
            else map - packageName
        }
        cleanupRequestFiles(appId, request)
    }

    private fun verifyLinkUpdateApk(packageName: String, apkFile: File): Boolean {
        val record = linkInstallStore?.get(packageName) ?: return false
        val installed = installManager.getInstalledInfo(packageName) ?: return false
        val archive = ApkIdentity.readArchive(context, apkFile) ?: return false
        if (archive.packageName != packageName) return false
        val expectedSignature = record.signatureSha256?.takeIf { it.isNotBlank() }
            ?: ApkIdentity.readInstalled(context, packageName)?.signatureSha256
        if (!ApkIdentity.signatureMatches(expectedSignature, archive.signatureSha256)) return false
        if (archive.versionCode <= installed.versionCode) return false
        if (!ApkIdentity.isCompatible(archive, Build.VERSION.SDK_INT)) return false
        return true
    }

    /** True once, when an ephemeral local install reported PackageInstaller.STATUS_SUCCESS. */
    fun consumeLocalInstallCompleted(appId: String): Boolean =
        completedLocalInstalls.remove(appId)

    fun onLocalInstallResumed(appId: String) {
        onInstallResumed(appId)
    }

    /** Call from ON_RESUME of the Installed tab to reconcile an active link update install. */
    fun onLinkUpdateResumed(packageName: String) {
        onInstallResumed(linkUpdateAppId(packageName))
    }

    fun pause(appId: String) {
        val status = downloadEngine.tasks.value[taskId(appId)]?.status ?: return
        if (status == DownloadStatus.QUEUED || status == DownloadStatus.DOWNLOADING) {
            downloadEngine.pause(taskId(appId))
        }
    }

    fun resume(app: AppEntry) {
        val request = pendingInstalls[app.id]
        if (request == null) {
            startInstall(app)
            return
        }
        enqueueDownload(request)
        followDownload(app.id)
    }

    /** Re-enters the install step (e.g. after the unknown-sources permission was granted). */
    fun retryInstall(app: AppEntry) {
        val session = _sessions.value[app.id]
        val rejected = session?.phase == InstallSessionPhase.FAILED && session.error == InstallError.INCOMPATIBLE
        // The downloaded file was rejected as incompatible; never hand it to the installer again.
        val path = if (rejected) null else completedApkPath(app.id)
        if (path != null) {
            beginInstall(app.id, path)
        } else {
            startInstall(app)
        }
    }

    /** Call from ON_RESUME of a screen showing [app]: refreshes installed state and continues pending installs. */
    fun onAppResumed(app: AppEntry) {
        refreshInstalledForApp(app)
        onInstallResumed(app.id)
    }

    private fun onInstallResumed(appId: String) {
        val session = _sessions.value[appId] ?: return
        when (session.phase) {
            InstallSessionPhase.AWAITING_PERMISSION -> {
                val path = completedApkPath(appId)
                if (path == null) {
                    val request = pendingInstalls[appId]
                    if (request?.linkUpdate == true) {
                        failLinkUpdate(appId, request.packageName, InstallError.FILE_MISSING, showFailure = false)
                    } else {
                        pendingInstalls.remove(appId)
                        archiveInfos.remove(appId)
                        _sessions.update { it - appId }
                        cleanupRequestFiles(appId, request)
                    }
                    return
                }
                if (installManager.canInstallUnknownSources()) {
                    beginInstall(appId, path)
                } else {
                    // The permission page could not grant access (or there was none). Hand the
                    // APK to the system installer, which shows its own permission prompt.
                    val request = pendingInstalls[appId]
                    val handedOff = request != null && handOffToSystemInstaller(appId, path, request)
                    if (!handedOff) {
                        _sessions.update {
                            it + (appId to InstallSessionState(InstallSessionPhase.AWAITING_PERMISSION))
                        }
                    }
                }
            }
            InstallSessionPhase.AWAITING_SYSTEM_INSTALLER -> {
                if (systemAttempts[appId] == null) {
                    abandonUninstalledAttempt(appId)
                    return
                }
                if (checkSystemInstallCompleted(appId)) return
                // The package may finish committing just after we resume; re-check shortly, then
                // treat it as "came back without installing" so the buttons unlock again.
                cancelWatchdog(appId)
                watchdogJobs[appId] = scope.launch {
                    delay(RECONCILE_DELAY_MS)
                    watchdogJobs.remove(appId)
                    if (checkSystemInstallCompleted(appId)) return@launch
                    abandonUninstalledAttempt(appId)
                }
            }
            else -> Unit
        }
    }

    /** Reconcile timed out without an installed change: drop the request and free its APK. */
    private fun abandonUninstalledAttempt(appId: String) {
        systemAttempts.remove(appId)
        systemInstallerMode.remove(appId)
        val request = pendingInstalls[appId]
        if (request?.linkUpdate == true) {
            failLinkUpdate(appId, request.packageName, InstallError.CANCELLED, showFailure = false)
            return
        }
        if (request != null && !request.ephemeral) {
            refreshInstalled(request.packageName)
            _resolvedPackages.value[appId]?.let { refreshInstalled(it) }
        }
        pendingInstalls.remove(appId)
        archiveInfos.remove(appId)
        _sessions.update { it - appId }
        cleanupRequestFiles(appId, request)
    }

    fun openApp(packageName: String): Boolean {
        val intent = installManager.createLaunchIntent(packageName) ?: return false
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    fun uninstallApp(packageName: String) {
        runCatching { context.startActivity(installManager.createUninstallIntent(packageName)) }
    }

    private fun enqueueDownload(request: PendingInstall) {
        downloadEngine.enqueue(
            taskId = taskId(request.appId),
            appId = request.appId,
            url = request.url,
            fileName = request.fileName,
            expectedSizeBytes = request.sizeBytes,
            trustedSha256 = request.sha256,
        )
    }

    private fun followDownload(appId: String) {
        pipelineJobs[appId]?.cancel()
        pipelineJobs[appId] = scope.launch {
            val id = taskId(appId)
            while (true) {
                val terminal = downloadEngine.tasks
                    .map { it[id] }
                    .filterNotNull()
                    .first {
                        it.status == DownloadStatus.COMPLETED ||
                            it.status == DownloadStatus.FAILED ||
                            it.status == DownloadStatus.CANCELLED
                    }
                val request = pendingInstalls[appId]
                if (terminal.status != DownloadStatus.COMPLETED) {
                    if (request?.linkUpdate == true) {
                        val cancelled = terminal.status == DownloadStatus.CANCELLED
                        failLinkUpdate(
                            appId,
                            request.packageName,
                            if (cancelled) InstallError.CANCELLED else InstallError.INSTALL_FAILED,
                            showFailure = !cancelled,
                        )
                    }
                    return@launch
                }
                val path = terminal.filePath
                if (path.isNullOrBlank() || !File(path).exists()) {
                    fail(appId, InstallError.FILE_MISSING)
                    return@launch
                }
                if (request?.linkUpdate == true) {
                    // The APK may have been swapped between the background check and now.
                    if (!verifyLinkUpdateApk(request.packageName, File(path))) {
                        failLinkUpdate(appId, request.packageName, InstallError.INVALID, showFailure = true)
                    } else {
                        beginInstall(appId, path)
                    }
                    return@launch
                }
                if (isDownloadedApkCompatible(path)) {
                    beginInstall(appId, path)
                    return@launch
                }
                // The catalog metadata was missing or wrong for this variant (e.g. an x86 or
                // too-new APK): exclude its URL and try the next compatible variant.
                if (request == null) {
                    fail(appId, InstallError.INCOMPATIBLE)
                    return@launch
                }
                val excluded = request.excludedUrls + request.url
                val next = if (request.releases.isEmpty()) {
                    null
                } else {
                    AbiSelector.selectBestVariant(request.releases, excludedUrls = excluded)
                }
                if (next == null) {
                    fail(appId, InstallError.INCOMPATIBLE)
                    return@launch
                }
                val (release, asset) = next
                val nextRequest = PendingInstall(
                    appId = request.appId,
                    packageName = request.packageName,
                    url = asset.url,
                    fileName = sanitizeUpdateApkFileName(asset.fileName, release.versionName),
                    sizeBytes = asset.sizeBytes,
                    sha256 = asset.sha256,
                    releases = request.releases,
                    excludedUrls = excluded,
                )
                pendingInstalls[appId] = nextRequest
                enqueueDownload(nextRequest)
            }
        }
    }

    /**
     * Checks the downloaded file itself instead of trusting catalog metadata: its manifest
     * minSdkVersion must not exceed the device SDK, and if it ships native libraries at least
     * one must match a device ABI.
     */
    private fun isDownloadedApkCompatible(apkPath: String): Boolean {
        val sdkInt = Build.VERSION.SDK_INT
        val info = runCatching { context.packageManager.getPackageArchiveInfo(apkPath, 0) }.getOrNull()
        val minSdk = info?.applicationInfo?.minSdkVersion?.takeIf { it > 0 }
        if (!AbiSelector.isSdkCompatible(minSdk, sdkInt)) return false
        val nativeAbis = runCatching {
            ZipFile(apkPath).use { zip ->
                AbiSelector.nativeAbisFromZipEntries(zip.entries().asSequence().map { it.name })
            }
        }.getOrNull() ?: return true
        return AbiSelector.isAbiCompatible(nativeAbis, Build.SUPPORTED_ABIS.toList())
    }

    /**
     * Entry point for an already downloaded APK. Chooses between a PackageInstaller session and
     * the system installer UI based on the ROM profile and previous fallbacks.
     */
    private fun beginInstall(appId: String, apkPath: String) {
        val request = pendingInstalls[appId] ?: return
        val apk = File(apkPath)
        if (!apk.exists()) {
            fail(appId, InstallError.FILE_MISSING)
            return
        }
        cancelWatchdog(appId)
        systemAttempts.remove(appId)
        resolveApkInfo(appId, apkPath)
        if (request.linkUpdate) {
            _linkUpdates.update { map ->
                map + (request.packageName to LinkUpdateInstallState(request.packageName, LinkUpdateInstallPhase.INSTALLING))
            }
        }

        val canInstall = installManager.canInstallUnknownSources()
        val preferSystem = romProfile.preferSystemInstaller || systemInstallerMode.contains(appId)

        if (preferSystem) {
            // Vendor installers handle their own permission prompts; hand the APK over directly.
            if (handOffToSystemInstaller(appId, apkPath, request)) return
            // No launchable system installer: fall back to the session path when allowed.
            systemInstallerMode.remove(appId)
            if (!canInstall) {
                _sessions.update { it + (appId to InstallSessionState(InstallSessionPhase.AWAITING_PERMISSION)) }
                if (!installManager.launchUnknownSourcesSettings()) {
                    fail(appId, InstallError.INSTALLER_UNAVAILABLE)
                }
                return
            }
            writeToSession(appId, apkPath, request)
            return
        }

        if (!canInstall) {
            _sessions.update { it + (appId to InstallSessionState(InstallSessionPhase.AWAITING_PERMISSION)) }
            if (!installManager.launchUnknownSourcesSettings()) {
                // No settings screen at all: let the system installer show its own prompt.
                if (handOffToSystemInstaller(appId, apkPath, request)) return
                fail(appId, InstallError.INSTALLER_UNAVAILABLE)
            }
            return
        }

        writeToSession(appId, apkPath, request)
    }

    private fun writeToSession(appId: String, apkPath: String, request: PendingInstall) {
        val installer = context.packageManager.packageInstaller
        val apk = File(apkPath)
        _sessions.update { it + (appId to InstallSessionState(InstallSessionPhase.PREPARING, writeProgress = 0f)) }
        scope.launch {
            val sessionId: Int = try {
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setSize(apk.length())
                }
                installer.createSession(params)
            } catch (_: Exception) {
                handleSessionStartFailure(appId, apkPath, request)
                return@launch
            }
            sessionApps[sessionId] = appId
            appSessions[appId] = sessionId
            var committed = false
            try {
                val session = installer.openSession(sessionId)
                try {
                    val total = apk.length().coerceAtLeast(1L)
                    var copied = 0L
                    val out = session.openWrite("base.apk", 0L, apk.length())
                    try {
                        apk.inputStream().use { input ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                out.write(buffer, 0, read)
                                copied += read
                                val progress = (copied.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                _sessions.update { map ->
                                    val current = map[appId]
                                    if (current?.phase == InstallSessionPhase.PREPARING) {
                                        map + (appId to current.copy(writeProgress = progress))
                                    } else {
                                        map
                                    }
                                }
                            }
                        }
                        out.flush()
                        session.fsync(out)
                    } finally {
                        runCatching { out.close() }
                    }
                    val statusIntent = Intent(ACTION_INSTALL_RESULT).setPackage(context.packageName)
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                    val sender = PendingIntent.getBroadcast(context, sessionId, statusIntent, flags).intentSender
                    session.commit(sender)
                    committed = true
                    // Only move to waiting if the system has not already answered the commit.
                    if (_sessions.value[appId]?.phase == InstallSessionPhase.PREPARING) {
                        _sessions.update { it + (appId to InstallSessionState(InstallSessionPhase.AWAITING_CONFIRM)) }
                        val targetPackage = archiveInfos[appId]?.packageName
                            ?: if (request.ephemeral) request.packageName else resolvedPackages.value[appId] ?: request.packageName
                        val timeoutMs = sessionResponseTimeoutMs(
                            sdkInt = Build.VERSION.SDK_INT,
                            archiveTargetSdk = archiveInfos[appId]?.targetSdk,
                            installedBySelf = installedBySelf(targetPackage),
                        )
                        armSessionWatchdog(appId, timeoutMs)
                    }
                } finally {
                    runCatching { session.close() }
                }
            } catch (_: Exception) {
                if (!committed) {
                    forgetSession(sessionId, appId, abandon = true)
                    handleSessionStartFailure(appId, apkPath, request)
                }
            }
        }
    }

    /** The session could not even be created/written; try the system installer instead. */
    private fun handleSessionStartFailure(appId: String, apkPath: String, request: PendingInstall) {
        if (handOffToSystemInstaller(appId, apkPath, request)) return
        fail(appId, InstallError.PREPARE_FAILED)
    }

    /**
     * The system never showed the confirmation page or answered the committed session (known
     * MIUI / HyperOS and Hisense VIDAA behaviour). Abandon the session and hand the APK to the
     * system installer UI instead.
     */
    private fun handleSessionNoResponse(appId: String) {
        appSessions[appId]?.let { forgetSession(it, appId, abandon = true) }
        val request = pendingInstalls[appId]
        if (request == null) {
            _sessions.update { it - appId }
            return
        }
        val path = completedApkPath(appId)
        if (path == null) {
            fail(appId, InstallError.FILE_MISSING)
            return
        }
        if (handOffToSystemInstaller(appId, path, request)) return
        fail(appId, InstallError.SYSTEM_UNRESPONSIVE)
    }

    /**
     * Launches the system installer UI for [apkPath] and records the installed-version baseline
     * so the return from the installer can be verified. Returns false without changing state when
     * the installer cannot be launched.
     */
    private fun handOffToSystemInstaller(appId: String, apkPath: String, request: PendingInstall): Boolean {
        val apk = File(apkPath)
        if (!apk.exists()) return false
        resolveApkInfo(appId, apkPath)
        val packages = watchPackages(appId, request)
        val baseline = packages.associateWith { installManager.getInstalledInfo(it) }
        if (!installManager.launchSystemInstaller(apk)) return false
        cancelWatchdog(appId)
        systemInstallerMode.add(appId)
        systemAttempts[appId] = SystemInstallerAttempt(packages, baseline)
        _sessions.update { it + (appId to InstallSessionState(InstallSessionPhase.AWAITING_SYSTEM_INSTALLER)) }
        armSystemInstallerWatch(appId)
        return true
    }

    /**
     * Vendor installer windows often do not return a result to us and some stay in front even
     * after the package is committed. Poll the installed state while the session waits for the
     * system installer so success is detected no matter which vendor UI is used or whether our
     * activity gets resumed.
     */
    private fun armSystemInstallerWatch(appId: String) {
        watchdogJobs.remove(appId)?.cancel()
        watchdogJobs[appId] = scope.launch {
            while (true) {
                delay(SYSTEM_INSTALLER_POLL_MS)
                if (_sessions.value[appId]?.phase != InstallSessionPhase.AWAITING_SYSTEM_INSTALLER) {
                    return@launch
                }
                if (checkSystemInstallCompleted(appId)) return@launch
            }
        }
    }

    private fun watchPackages(appId: String, request: PendingInstall): List<String> =
        listOfNotNull(
            request.packageName,
            resolvedPackages.value[appId],
            archiveInfos[appId]?.packageName,
        ).distinct()

    /** Re-reads the installed state and completes the session when the target package changed. */
    private fun checkSystemInstallCompleted(appId: String): Boolean {
        if (_sessions.value[appId]?.phase != InstallSessionPhase.AWAITING_SYSTEM_INSTALLER) return true
        val attempt = systemAttempts[appId] ?: return false
        var changed = false
        for (pkg in attempt.watchedPackages) {
            val before = attempt.baseline[pkg]
            val now = installManager.getInstalledInfo(pkg)
            _installed.update { it + (pkg to now) }
            if (isInstalledChange(before, now)) changed = true
        }
        if (changed) {
            completeInstall(appId)
            return true
        }
        if (isTargetInstalled(appId)) {
            completeInstall(appId)
            return true
        }
        return false
    }

    /**
     * True when the package targeted by [appId] is currently installed at the exact version
     * packaged in its APK. Used by vendor installers that report a failure/cancel after the
     * package has already been committed successfully.
     */
    private fun isTargetInstalled(appId: String): Boolean {
        val request = pendingInstalls[appId] ?: return false
        val archive = archiveInfos[appId] ?: return false
        val pkg = archive.packageName?.takeIf { it.isNotBlank() }
            ?: request.packageName.takeIf { it.isNotBlank() }
            ?: return false
        val now = installManager.getInstalledInfo(pkg) ?: return false
        return InstallResultVerifier.matchesArchive(
            archiveVersionCode = archive.versionCode,
            archiveVersionName = archive.versionName,
            before = archive.installedBefore,
            now = now,
        )
    }

    private fun isInstalledChange(before: InstalledAppInfo?, now: InstalledAppInfo?): Boolean =
        InstallResultVerifier.hasChanged(before, now)

    private fun armSessionWatchdog(appId: String, timeoutMs: Long) {
        watchdogJobs.remove(appId)?.cancel()
        watchdogJobs[appId] = scope.launch {
            delay(timeoutMs)
            watchdogJobs.remove(appId)
            if (_sessions.value[appId]?.phase == InstallSessionPhase.AWAITING_CONFIRM) {
                handleSessionNoResponse(appId)
            }
        }
    }

    private fun cancelWatchdog(appId: String) {
        watchdogJobs.remove(appId)?.cancel()
    }

    private fun completeInstall(appId: String) {
        cancelWatchdog(appId)
        systemAttempts.remove(appId)
        systemInstallerMode.remove(appId)
        val request = pendingInstalls.remove(appId)
        val archive = archiveInfos.remove(appId)
        _sessions.update { it - appId }
        if (request == null) return
        if (request.linkUpdate) {
            val packageName = request.packageName
            val installedNow = installManager.getInstalledInfo(packageName) ?: _installed.value[packageName]
            if (installedNow != null) {
                linkInstallStore?.markUpdated(packageName, installedNow.versionCode, installedNow.versionName, request.url)
            }
            _linkUpdates.update { it - packageName }
            archive?.packageName?.let { refreshInstalled(it) }
            refreshInstalled(packageName)
        } else if (request.ephemeral) {
            completedLocalInstalls.add(appId)
            archive?.packageName?.let { refreshInstalled(it) }
            refreshInstalled(request.packageName)
        } else {
            refreshInstalled(request.packageName)
            _resolvedPackages.value[appId]?.let { refreshInstalled(it) }
            archive?.packageName?.let { refreshInstalled(it) }
        }
        // The APK has been consumed by the installer; free the storage immediately.
        cleanupRequestFiles(appId, request)
    }

    private fun fail(appId: String, error: InstallError) {
        cancelWatchdog(appId)
        systemAttempts.remove(appId)
        completedLocalInstalls.remove(appId)
        val request = pendingInstalls[appId]
        if (request?.linkUpdate == true) {
            failLinkUpdate(appId, request.packageName, error, showFailure = error != InstallError.CANCELLED)
            return
        }
        if (error == InstallError.CANCELLED) {
            pendingInstalls.remove(appId)
            archiveInfos.remove(appId)
            cleanupRequestFiles(appId, request)
        }
        _sessions.update { it + (appId to InstallSessionState(InstallSessionPhase.FAILED, error = error)) }
    }

    private fun forgetSession(sessionId: Int, appId: String, abandon: Boolean) {
        sessionApps.remove(sessionId)
        appSessions.remove(appId, sessionId)
        if (abandon) {
            runCatching { context.packageManager.packageInstaller.abandonSession(sessionId) }
        }
    }

    private fun completedApkPath(appId: String): String? {
        val localPath = pendingInstalls[appId]?.localPath
        if (localPath != null) return localPath.takeIf { File(it).exists() }
        val task = downloadEngine.tasks.value[taskId(appId)] ?: return null
        if (task.status != DownloadStatus.COMPLETED) return null
        val path = task.filePath ?: return null
        return path.takeIf { File(it).exists() }
    }

    private fun installedBySelf(packageName: String): Boolean = runCatching {
        val pm = context.packageManager
        val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pm.getInstallSourceInfo(packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            pm.getInstallerPackageName(packageName)
        }
        installer == context.packageName
    }.getOrDefault(false)

    private fun resolveApkInfo(appId: String, apkPath: String) {
        val info = runCatching {
            context.packageManager.getPackageArchiveInfo(apkPath, 0)
        }.getOrNull() ?: return
        val archivePackage = info.packageName?.takeIf { it.isNotBlank() }
        val archiveVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION") info.versionCode.toLong()
        }.takeIf { it > 0 }
        val before = (archivePackage ?: pendingInstalls[appId]?.packageName)
            ?.takeIf { it.isNotBlank() }
            ?.let { installManager.getInstalledInfo(it) }
        archiveInfos[appId] = ArchiveInfo(
            packageName = archivePackage,
            targetSdk = info.applicationInfo?.targetSdkVersion,
            versionCode = archiveVersionCode,
            versionName = info.versionName?.takeIf { it.isNotBlank() },
            installedBefore = before,
        )
        val pending = pendingInstalls[appId]
        if (archivePackage != null && pending?.ephemeral != true && pending?.linkUpdate != true) {
            setResolvedPackage(appId, archivePackage)
        }
    }
}
