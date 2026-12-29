package com.tvappstore.tv.install

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.ContextCompat
import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.data.model.ReleaseInfo
import com.tvappstore.tv.download.ApkDownloadEngine
import com.tvappstore.tv.download.DownloadStatus
import com.tvappstore.tv.update.sanitizeUpdateApkFileName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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

enum class InstallSessionPhase { PREPARING, AWAITING_CONFIRM, AWAITING_PERMISSION, FAILED }

enum class InstallError { FILE_MISSING, PREPARE_FAILED, INSTALL_FAILED, CANCELLED }

data class InstallSessionState(
    val phase: InstallSessionPhase,
    val writeProgress: Float? = null,
    val error: InstallError? = null,
)

/**
 * Drives the catalog app install lifecycle: download (via [ApkDownloadEngine]), APK copy into a
 * PackageInstaller session with real progress, the system install confirmation, and the
 * installed-state bookkeeping that drives the "Open / Update / Uninstall" buttons.
 */
class AppInstallController(
    private val context: Context,
    private val installManager: InstallManager,
    private val downloadEngine: ApkDownloadEngine,
) {
    companion object {
        const val TASK_PREFIX = "install-"
        const val ACTION_INSTALL_RESULT = "com.tvappstore.tv.action.INSTALL_RESULT"

        fun taskId(appId: String): String = TASK_PREFIX + appId
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** packageName -> installed info (null = definitely not installed). */
    private val _installed = MutableStateFlow<Map<String, InstalledAppInfo?>>(emptyMap())
    val installed: StateFlow<Map<String, InstalledAppInfo?>> = _installed.asStateFlow()

    /** appId -> install session phase while a download has finished and installation is underway. */
    private val _sessions = MutableStateFlow<Map<String, InstallSessionState>>(emptyMap())
    val sessions: StateFlow<Map<String, InstallSessionState>> = _sessions.asStateFlow()

    /**
     * appId -> package name read from the downloaded APK itself. Usually identical to the catalog
     * packageName, but some GitHub releases ship companion APKs whose manifest declares another
     * package; tracking the real one keeps installed-state detection accurate.
     */
    private val _resolvedPackages = MutableStateFlow<Map<String, String>>(emptyMap())
    val resolvedPackages: StateFlow<Map<String, String>> = _resolvedPackages.asStateFlow()

    fun effectivePackage(app: AppEntry): String = _resolvedPackages.value[app.id] ?: app.packageName

    private data class PendingInstall(
        val appId: String,
        val packageName: String,
        val url: String,
        val fileName: String,
        val sizeBytes: Long?,
        val sha256: String?,
    )

    private val pendingInstalls = ConcurrentHashMap<String, PendingInstall>()
    private val pipelineJobs = ConcurrentHashMap<String, Job>()
    private val sessionApps = ConcurrentHashMap<Int, String>()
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
                    @Suppress("DEPRECATION")
                    val confirm: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    } else {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    }
                    _sessions.update { it + (appId to InstallSessionState(InstallSessionPhase.AWAITING_CONFIRM)) }
                    if (confirm != null) {
                        runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    } else {
                        fail(appId, InstallError.INSTALL_FAILED)
                    }
                }
                PackageInstaller.STATUS_SUCCESS -> {
                    sessionApps.remove(sessionId)
                    val request = pendingInstalls.remove(appId)
                    _sessions.update { it - appId }
                    if (request != null) {
                        refreshInstalled(request.packageName)
                        _resolvedPackages.value[appId]?.let { refreshInstalled(it) }
                    }
                }
                PackageInstaller.STATUS_FAILURE_ABORTED -> {
                    sessionApps.remove(sessionId)
                    fail(appId, InstallError.CANCELLED)
                }
                else -> {
                    sessionApps.remove(sessionId)
                    fail(appId, InstallError.INSTALL_FAILED)
                }
            }
        }
    }

    /** Registers the PackageInstaller status receiver. Idempotent; call once from Application.onCreate. */
    fun register() {
        if (receiverRegistered) return
        receiverRegistered = true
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
        )
        pendingInstalls[app.id] = request
        _sessions.update { it - app.id }
        enqueueDownload(request)
        followDownload(app.id)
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
        val path = downloadEngine.tasks.value[taskId(app.id)]?.takeIf { it.status == DownloadStatus.COMPLETED }?.filePath
        if (!path.isNullOrBlank() && File(path).exists()) {
            startSessionInstall(app.id, path)
        } else {
            startInstall(app)
        }
    }

    /** Call from ON_RESUME of a screen showing [app]: refreshes installed state and continues pending installs. */
    fun onAppResumed(app: AppEntry) {
        refreshInstalled(app.packageName)
        _resolvedPackages.value[app.id]?.let { refreshInstalled(it) }
        val session = _sessions.value[app.id] ?: return
        if (session.phase == InstallSessionPhase.AWAITING_PERMISSION && installManager.canInstallUnknownSources()) {
            val task = downloadEngine.tasks.value[taskId(app.id)]
            val path = task?.filePath
            if (task?.status == DownloadStatus.COMPLETED && !path.isNullOrBlank() && File(path).exists()) {
                startSessionInstall(app.id, path)
            } else {
                _sessions.update { it - app.id }
            }
        }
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
            val terminal = downloadEngine.tasks
                .map { it[id] }
                .filterNotNull()
                .first {
                    it.status == DownloadStatus.COMPLETED ||
                        it.status == DownloadStatus.FAILED ||
                        it.status == DownloadStatus.CANCELLED
                }
            if (terminal.status == DownloadStatus.COMPLETED) {
                val path = terminal.filePath
                if (path.isNullOrBlank() || !File(path).exists()) {
                    fail(appId, InstallError.FILE_MISSING)
                } else {
                    startSessionInstall(appId, path)
                }
            }
        }
    }

    private fun startSessionInstall(appId: String, apkPath: String) {
        val request = pendingInstalls[appId] ?: return
        if (!installManager.canInstallUnknownSources()) {
            _sessions.update { it + (appId to InstallSessionState(InstallSessionPhase.AWAITING_PERMISSION)) }
            runCatching { context.startActivity(installManager.createUnknownSourcesSettingsIntent()) }
            return
        }
        _sessions.update { it + (appId to InstallSessionState(InstallSessionPhase.PREPARING, writeProgress = 0f)) }
        scope.launch { writeToSession(appId, apkPath) }
    }

    private fun writeToSession(appId: String, apkPath: String) {
        val installer = context.packageManager.packageInstaller
        val apk = File(apkPath)
        resolveApkPackage(appId, apkPath)
        val sessionId: Int = try {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setSize(apk.length())
            }
            installer.createSession(params)
        } catch (_: Exception) {
            fail(appId, InstallError.PREPARE_FAILED)
            return
        }
        sessionApps[sessionId] = appId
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
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                val sender = PendingIntent.getBroadcast(context, sessionId, statusIntent, flags).intentSender
                session.commit(sender)
                committed = true
                _sessions.update { it + (appId to InstallSessionState(InstallSessionPhase.AWAITING_CONFIRM)) }
            } finally {
                runCatching { session.close() }
            }
        } catch (_: Exception) {
            if (!committed) {
                runCatching { installer.abandonSession(sessionId) }
                sessionApps.remove(sessionId)
                fail(appId, InstallError.PREPARE_FAILED)
            }
        }
    }

    private fun fail(appId: String, error: InstallError) {
        _sessions.update { it + (appId to InstallSessionState(InstallSessionPhase.FAILED, error = error)) }
    }

    @Suppress("DEPRECATION")
    private fun resolveApkPackage(appId: String, apkPath: String) {
        val archivePackage = runCatching {
            context.packageManager.getPackageArchiveInfo(apkPath, 0)?.packageName
        }.getOrNull()
        if (!archivePackage.isNullOrBlank() && _resolvedPackages.value[appId] != archivePackage) {
            _resolvedPackages.update { it + (appId to archivePackage) }
        }
    }
}
