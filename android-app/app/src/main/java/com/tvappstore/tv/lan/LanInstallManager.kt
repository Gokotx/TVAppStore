package com.tvappstore.tv.lan

import android.content.Context
import android.os.Build
import android.os.Looper
import com.tvappstore.tv.install.AbiSelector
import com.tvappstore.tv.install.ApkIdentity
import com.tvappstore.tv.install.AppInstallController
import com.tvappstore.tv.install.InstallError
import com.tvappstore.tv.install.InstallManager
import com.tvappstore.tv.install.InstallSessionPhase
import com.tvappstore.tv.install.InstallResultVerifier
import com.tvappstore.tv.install.InstalledAppInfo
import com.tvappstore.tv.linkinstall.LinkInstallStore
import com.tvappstore.tv.ui.i18n.AppStrings
import com.tvappstore.tv.ui.i18n.loadSavedLanguage
import com.tvappstore.tv.ui.i18n.stringsFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.URI
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipFile

enum class LanInstallPhase {
    IDLE,
    RECEIVING,
    DOWNLOADING,
    VERIFYING,
    INSTALLING,
    SUCCESS,
    FAILED,
    CANCELLED;

    val isBusy: Boolean
        get() = this == RECEIVING || this == DOWNLOADING || this == VERIFYING || this == INSTALLING
}

enum class LanInstallError {
    INVALID_URL,
    UNSUPPORTED_SCHEME,
    FORBIDDEN_HOST,
    NOT_APK,
    FILE_NOT_APK,
    TOO_LARGE,
    EMPTY_FILE,
    INVALID_APK,
    INCOMPATIBLE,
    BUSY,
    BAD_REQUEST,
    DOWNLOAD_FAILED,
    TOO_MANY_REDIRECTS,
    UPLOAD_INTERRUPTED,
    INSTALL_FAILED,
    CANCELLED,
    NETWORK,
    NO_APK_FOUND,
    RESOLVE_TIMEOUT,
    RESOLVE_FAILED,
}

data class LanInstallState(
    val phase: LanInstallPhase = LanInstallPhase.IDLE,
    val progress: Float? = null,
    val receivedBytes: Long = 0L,
    val totalBytes: Long? = null,
    val fileName: String? = null,
    val appLabel: String? = null,
    val packageName: String? = null,
    val versionName: String? = null,
    val error: LanInstallError? = null,
    val installError: InstallError? = null,
    val installPhase: InstallSessionPhase? = null,
)

data class LanServerInfo(
    val host: String,
    val port: Int,
    val token: String,
    val url: String,
)

class LanInstallManager(
    private val context: Context,
    private val installManager: InstallManager,
    private val installController: AppInstallController,
    private val linkInstallStore: LinkInstallStore? = null,
) {
    companion object {
        private const val APP_ID_PREFIX = "lan-"
        private const val PREFERRED_PORT_START = 8765
        private const val PREFERRED_PORT_COUNT = 12
        private const val MAX_JSON_BODY = 4096
        private const val TOKEN_LENGTH = 6
    }

    private data class ActiveUpload(
        val uploadId: String,
        val partFile: File,
        val finalFile: File,
        val appId: String,
        val displayName: String,
        val totalBytes: Long,
    )

    sealed class UploadStart {
        data class Ready(
            val uploadId: String,
            val partFile: File,
            val totalBytes: Long,
            val displayName: String,
        ) : UploadStart()

        data class Rejected(val httpCode: Int, val error: LanInstallError) : UploadStart()
    }

    sealed class SubmitResult {
        data object Accepted : SubmitResult()
        data class Rejected(val httpCode: Int, val error: LanInstallError) : SubmitResult()
    }

    private val resolveInFlight = AtomicBoolean(false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val baseDir = File(context.cacheDir, "lan_install").apply { mkdirs() }

    private val _state = MutableStateFlow(LanInstallState())
    val state: StateFlow<LanInstallState> = _state.asStateFlow()

    private val _serverInfo = MutableStateFlow<LanServerInfo?>(null)
    val serverInfo: StateFlow<LanServerInfo?> = _serverInfo.asStateFlow()

    private val _scanned = MutableStateFlow(false)
    val scanned: StateFlow<Boolean> = _scanned.asStateFlow()

    @Volatile
    private var server: LanInstallServer? = null

    private var activeId: String? = null
    private var activeAppId: String? = null
    private var activeFile: File? = null
    private var activeJob: Job? = null
    private var activeUpload: ActiveUpload? = null
    private var activePackageName: String? = null
    private var activeBaselineInstalled: InstalledAppInfo? = null
    private var activeSawSession: Boolean = false
    private var activeSourceUrl: String? = null
    private var activeApkUrl: String? = null
    private var activeRequestTitle: String? = null
    private var activeDisplayName: String? = null
    private var activeHintVersion: String? = null
    private var activeVersionCode: Long? = null
    private var activeSignatureSha256: String? = null

    private fun clearLinkMetadataLocked() {
        activeSourceUrl = null
        activeApkUrl = null
        activeRequestTitle = null
        activeDisplayName = null
        activeHintVersion = null
        activeVersionCode = null
        activeSignatureSha256 = null
    }

    private val httpClient = LanHttp.newClient()

    // Resolver calls share the safe DNS and connection pool but get tight per-call timeouts.
    private val resolverClient = LanHttp.newResolverClient(httpClient)

    // --- Server lifecycle ---------------------------------------------------

    fun startServer(): LanServerInfo? {
        _serverInfo.value?.let { existing ->
            if (server?.isRunning == true) return existing
        }
        val host = findLocalIpv4() ?: return null
        stopServerInternal(resetState = true)
        cleanupAllTempFiles()
        val token = generateToken()
        val srv = LanInstallServer(this, token)
        val port = srv.start() ?: run {
            srv.stop()
            return null
        }
        val info = LanServerInfo(
            host = host,
            port = port,
            token = token,
            url = "http://" + host + ":" + port + "/s/" + token + "/",
        )
        server = srv
        _scanned.value = false
        _serverInfo.value = info
        return info
    }

    fun stopServer() {
        stopServerInternal(resetState = true)
        cleanupAllTempFiles()
    }

    fun hasLocalNetwork(): Boolean = findLocalIpv4() != null

    private fun stopServerInternal(resetState: Boolean) {
        val oldServer: LanInstallServer?
        val oldJob: Job?
        val oldAppId: String?
        val oldFiles: List<File>
        synchronized(lock) {
            oldServer = server
            server = null
            _scanned.value = false
            _serverInfo.value = null
            oldJob = activeJob
            oldAppId = activeAppId
            oldFiles = listOfNotNull(activeFile, activeUpload?.partFile, activeUpload?.finalFile)
            activeId = null
            activeAppId = null
            activeJob = null
            activeFile = null
            activeUpload = null
            activePackageName = null
            activeBaselineInstalled = null
            activeSawSession = false
            clearLinkMetadataLocked()
            if (resetState) _state.value = LanInstallState()
        }
        oldJob?.cancel()
        oldServer?.stop()
        oldAppId?.let { installController.cancelLocalInstall(it) }
        oldFiles.forEach { runCatching { it.delete() } }
    }

    fun resetState() {
        val oldFiles: List<File>
        synchronized(lock) {
            if (_state.value.phase.isBusy) return
            oldFiles = listOfNotNull(activeFile, activeUpload?.partFile, activeUpload?.finalFile)
            activeFile = null
            activeUpload = null
            activeId = null
            activeAppId = null
            activeJob = null
            activePackageName = null
            activeBaselineInstalled = null
            activeSawSession = false
            clearLinkMetadataLocked()
            _state.value = LanInstallState()
        }
        oldFiles.forEach { runCatching { it.delete() } }
    }

    fun onResume() {
        val appId = synchronized(lock) {
            if (_state.value.phase == LanInstallPhase.INSTALLING) activeAppId else null
        } ?: return
        installController.onLocalInstallResumed(appId)
    }

    /**
     * Ends the current transfer/install and returns the session to the waiting-push state.
     * The LAN server, token and page stay alive: the phone can immediately push again
     * without rescanning a QR code, and the TV keeps showing the waiting-push layout.
     */
    fun cancelActive() {
        val oldJob: Job?
        val oldAppId: String?
        val oldFiles: List<File>
        synchronized(lock) {
            if (!_state.value.phase.isBusy) return
            oldJob = activeJob
            oldAppId = activeAppId
            oldFiles = listOfNotNull(activeFile, activeUpload?.partFile, activeUpload?.finalFile)
            _state.value = LanInstallState()
            activeId = null
            activeAppId = null
            activeJob = null
            activeFile = null
            activeUpload = null
            activePackageName = null
            activeBaselineInstalled = null
            activeSawSession = false
            clearLinkMetadataLocked()
        }
        oldJob?.cancel()
        oldAppId?.let { installController.cancelLocalInstall(it) }
        oldFiles.forEach { runCatching { it.delete() } }
    }

    // --- Server-facing API --------------------------------------------------

    fun pageHtml(): String {
        val language = loadSavedLanguage(context)
        return LanInstallPage.render(stringsFor(language), language.code)
    }

    /** The phone actually opened the scanned page (GET, not a link preview or HEAD). */
    fun markPageOpened(token: String) {
        synchronized(lock) {
            if (_serverInfo.value?.token != token) return
            if (!_scanned.value) _scanned.value = true
        }
    }

    fun statusSnapshot(): LanInstallState = _state.value

    fun statusJson(): String = stateToJson(_state.value)

    fun errorResponseJson(error: LanInstallError): String {
        val strings = stringsFor(loadSavedLanguage(context))
        val json = JSONObject()
        json.put("phase", "FAILED")
        json.put("busy", false)
        json.put("canCancel", false)
        json.put("progress", JSONObject.NULL)
        json.put("receivedBytes", 0L)
        json.put("totalBytes", JSONObject.NULL)
        json.put("fileName", JSONObject.NULL)
        json.put("appLabel", JSONObject.NULL)
        json.put("packageName", JSONObject.NULL)
        json.put("versionName", JSONObject.NULL)
        json.put("errorCode", error.name)
        json.put("installPhase", JSONObject.NULL)
        json.put("message", lanErrorMessage(error, strings))
        return json.toString()
    }

    private fun stateToJson(state: LanInstallState): String {
        val strings = stringsFor(loadSavedLanguage(context))
        val message = statusMessage(state, strings)
        val json = JSONObject()
        json.put("phase", state.phase.name)
        json.put("busy", state.phase.isBusy)
        json.put("canCancel", state.phase.isBusy)
        state.progress?.let { json.put("progress", it.toDouble()) } ?: json.put("progress", JSONObject.NULL)
        json.put("receivedBytes", state.receivedBytes)
        state.totalBytes?.let { json.put("totalBytes", it) } ?: json.put("totalBytes", JSONObject.NULL)
        json.put("fileName", state.fileName ?: JSONObject.NULL)
        json.put("appLabel", state.appLabel ?: JSONObject.NULL)
        json.put("packageName", state.packageName ?: JSONObject.NULL)
        json.put("versionName", state.versionName ?: JSONObject.NULL)
        json.put("errorCode", state.error?.name ?: JSONObject.NULL)
        json.put("installPhase", state.installPhase?.name ?: JSONObject.NULL)
        json.put("message", message)
        return json.toString()
    }

    fun statusMessage(state: LanInstallState, strings: AppStrings): String = when (state.phase) {
        LanInstallPhase.IDLE -> strings.scanInstallWaiting
        LanInstallPhase.RECEIVING -> strings.scanInstallReceiving
        LanInstallPhase.DOWNLOADING -> strings.scanInstallDownloading
        LanInstallPhase.VERIFYING -> strings.scanInstallVerifying
        LanInstallPhase.INSTALLING -> when (state.installPhase) {
            InstallSessionPhase.PREPARING -> strings.installInstalling
            InstallSessionPhase.AWAITING_CONFIRM -> strings.installAwaitingConfirm
            InstallSessionPhase.AWAITING_PERMISSION -> strings.installAwaitingPermission
            InstallSessionPhase.AWAITING_SYSTEM_INSTALLER -> strings.installAwaitingSystemInstaller
            InstallSessionPhase.FAILED -> installErrorMessage(state.installError, strings)
            else -> strings.scanInstallInstalling
        }
        LanInstallPhase.SUCCESS -> strings.scanInstallSuccess
        LanInstallPhase.FAILED -> when {
            state.installError != null -> installErrorMessage(state.installError, strings)
            state.error != null -> lanErrorMessage(state.error, strings)
            else -> strings.scanInstallFailed
        }
        LanInstallPhase.CANCELLED -> strings.scanInstallCancelled
    }

    fun lanErrorMessage(error: LanInstallError, strings: AppStrings): String = when (error) {
        LanInstallError.INVALID_URL -> strings.scanInstallErrInvalidUrl
        LanInstallError.UNSUPPORTED_SCHEME -> strings.scanInstallErrUnsupportedScheme
        LanInstallError.FORBIDDEN_HOST -> strings.scanInstallErrForbiddenHost
        LanInstallError.NOT_APK, LanInstallError.FILE_NOT_APK -> strings.scanInstallErrNotApk
        LanInstallError.TOO_LARGE -> strings.scanInstallErrTooLarge
        LanInstallError.EMPTY_FILE -> strings.scanInstallErrEmptyFile
        LanInstallError.INVALID_APK -> strings.scanInstallErrInvalidApk
        LanInstallError.INCOMPATIBLE -> strings.installErrorIncompatible
        LanInstallError.BUSY -> strings.scanInstallErrBusy
        LanInstallError.BAD_REQUEST -> strings.scanInstallErrBadRequest
        LanInstallError.DOWNLOAD_FAILED -> strings.scanInstallErrDownload
        LanInstallError.TOO_MANY_REDIRECTS -> strings.scanInstallErrTooManyRedirects
        LanInstallError.UPLOAD_INTERRUPTED -> strings.scanInstallErrUploadInterrupted
        LanInstallError.NETWORK -> strings.scanInstallErrNetwork
        LanInstallError.INSTALL_FAILED -> strings.installErrorFailed
        LanInstallError.CANCELLED -> strings.scanInstallCancelled
        LanInstallError.NO_APK_FOUND -> strings.scanInstallErrNoApk
        LanInstallError.RESOLVE_TIMEOUT -> strings.scanInstallErrResolveTimeout
        LanInstallError.RESOLVE_FAILED -> strings.scanInstallErrResolveFailed
    }

    fun installErrorMessage(error: InstallError?, strings: AppStrings): String = when (error) {
        InstallError.FILE_MISSING -> strings.installErrorFileMissing
        InstallError.PREPARE_FAILED -> strings.installErrorPreparing
        InstallError.CANCELLED -> strings.installErrorCancelled
        InstallError.BLOCKED -> strings.installErrorBlocked
        InstallError.CONFLICT -> strings.installErrorConflict
        InstallError.STORAGE -> strings.installErrorStorage
        InstallError.INCOMPATIBLE -> strings.installErrorIncompatible
        InstallError.INVALID -> strings.installErrorInvalid
        InstallError.SYSTEM_UNRESPONSIVE -> strings.installErrorSystemUnresponsive
        InstallError.INSTALLER_UNAVAILABLE -> strings.installErrorInstallerUnavailable
        InstallError.INSTALL_FAILED, null -> strings.installErrorFailed
    }

    fun installVendorHint(strings: AppStrings): String? = when (installController.romProfile.family.name) {
        "HUAWEI" -> strings.installHintHuawei
        "YUNOS" -> strings.installHintYunos
        "TCL" -> strings.installHintTcl
        "SKYWORTH" -> strings.installHintSkyworth
        else -> null
    }

    fun beginUpload(rawName: String, contentLength: Long): UploadStart {
        synchronized(lock) {
            if (_state.value.phase.isBusy) {
                return UploadStart.Rejected(409, LanInstallError.BUSY)
            }
            val displayName = LanInstallPolicy.sanitizeApkFileName(rawName)
            if (displayName == null) {
                failIdleLocked(LanInstallError.FILE_NOT_APK)
                return UploadStart.Rejected(400, LanInstallError.FILE_NOT_APK)
            }
            if (contentLength <= 0L) {
                failIdleLocked(LanInstallError.EMPTY_FILE)
                return UploadStart.Rejected(400, LanInstallError.EMPTY_FILE)
            }
            if (contentLength > LanInstallPolicy.MAX_APK_BYTES) {
                failIdleLocked(LanInstallError.TOO_LARGE)
                return UploadStart.Rejected(413, LanInstallError.TOO_LARGE)
            }
            val uid = UUID.randomUUID().toString()
            val appId = APP_ID_PREFIX + uid
            val dir = File(baseDir, "uploads").apply { mkdirs() }
            val partFile = File(dir, uid + ".part")
            val finalFile = File(dir, uid + ".apk")
            activeId = uid
            activeAppId = appId
            activeFile = partFile
            activeJob = null
            _scanned.value = true
            activeUpload = ActiveUpload(uid, partFile, finalFile, appId, displayName, contentLength)
            activePackageName = null
            activeBaselineInstalled = null
            activeSawSession = false
            clearLinkMetadataLocked()
            val identity = guessApkIdentity(displayName)
            _state.value = LanInstallState(
                phase = LanInstallPhase.RECEIVING,
                progress = 0f,
                receivedBytes = 0L,
                totalBytes = contentLength,
                fileName = displayName,
                appLabel = identity.first,
                versionName = identity.second,
            )
            return UploadStart.Ready(uid, partFile, contentLength, displayName)
        }
    }

    private fun failIdleLocked(error: LanInstallError) {
        if (_state.value.phase.isBusy) return
        _state.value = LanInstallState(phase = LanInstallPhase.FAILED, error = error)
    }

    fun updateUploadProgress(uploadId: String, receivedBytes: Long): Boolean {
        synchronized(lock) {
            val upload = activeUpload ?: return false
            if (upload.uploadId != uploadId) return false
            val total = upload.totalBytes.coerceAtLeast(1L)
            val p = (receivedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            _state.value = _state.value.copy(
                phase = LanInstallPhase.RECEIVING,
                receivedBytes = receivedBytes.coerceAtMost(upload.totalBytes),
                progress = p,
            )
            return true
        }
    }

    fun finishUpload(uploadId: String, interrupted: Boolean) {
        val deleteOnly: File?
        val jobToStart: Job?
        val startParams: Triple<String, File, String>?
        synchronized(lock) {
            val upload = activeUpload ?: return
            if (upload.uploadId != uploadId) return
            activeUpload = null
            if (interrupted) {
                failActiveLocked(LanInstallError.UPLOAD_INTERRUPTED)
                deleteOnly = upload.partFile
                jobToStart = null
                startParams = null
            } else if (!upload.partFile.exists() || upload.partFile.length() != upload.totalBytes) {
                failActiveLocked(LanInstallError.UPLOAD_INTERRUPTED)
                deleteOnly = upload.partFile
                jobToStart = null
                startParams = null
            } else {
                if (!upload.partFile.renameTo(upload.finalFile)) {
                    failActiveLocked(LanInstallError.UPLOAD_INTERRUPTED)
                    deleteOnly = upload.partFile
                    jobToStart = null
                    startParams = null
                } else {
                    activeFile = upload.finalFile
                    _state.value = _state.value.copy(
                        phase = LanInstallPhase.VERIFYING,
                        progress = null,
                        receivedBytes = upload.totalBytes,
                    )
                    val id = activeId ?: upload.uploadId
                    jobToStart = scope.launch {
                        validateAndInstall(id, upload.finalFile, upload.displayName, upload.appId)
                    }
                    activeJob = jobToStart
                    deleteOnly = null
                    startParams = null
                }
            }
        }
        deleteOnly?.let { runCatching { it.delete() } }
    }

    fun submitUrl(rawUrl: String): SubmitResult =
        submitUrlInternal(rawUrl, requireApkExtension = true, title = null, version = null, sourceUrl = null)

    /** Pushes a candidate the phone user confirmed after page recognition. */
    fun submitResolvedUrl(
        rawUrl: String,
        title: String?,
        version: String? = null,
        sourceUrl: String? = null,
    ): SubmitResult =
        submitUrlInternal(
            rawUrl,
            requireApkExtension = false,
            title = title,
            version = version,
            sourceUrl = sourceUrl,
        )

    private fun submitUrlInternal(
        rawUrl: String,
        requireApkExtension: Boolean,
        title: String?,
        version: String? = null,
        sourceUrl: String? = null,
    ): SubmitResult {
        val job: Job
        synchronized(lock) {
            if (_state.value.phase.isBusy) {
                return SubmitResult.Rejected(409, LanInstallError.BUSY)
            }
            val check = LanInstallPolicy.validateApkUrl(rawUrl, requireApkExtension = requireApkExtension)
            if (!check.isValid) {
                val error = mapUrlError(check.error)
                failIdleLocked(error)
                return SubmitResult.Rejected(400, error)
            }
            val url = check.normalizedUrl!!
            val cleanSourceRaw = sourceUrl?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            val normalizedSource = cleanSourceRaw?.let { rawSource ->
                LanInstallPolicy.validateApkUrl(
                    rawSource,
                    requireApkExtension = false,
                    allowEmptyPath = true,
                ).takeIf { it.isValid }?.normalizedUrl
            } ?: url
            val uid = UUID.randomUUID().toString()
            val appId = APP_ID_PREFIX + uid
            val fallbackName = "lan-install-" + uid.take(8) + ".apk"
            val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }?.take(80)
            val titleFileName = cleanTitle?.let { candidate ->
                val withExt = if (candidate.lowercase(Locale.ROOT).endsWith(".apk")) candidate else candidate + ".apk"
                LanInstallPolicy.sanitizeApkFileName(withExt)
            }
            val displayName = titleFileName ?: LanInstallPolicy.fileNameFromUrl(url, fallbackName)
            val identity = guessApkIdentity(displayName)
            val initialLabel = cleanTitle ?: identity.first
            val initialVersion = normalizeVersionLabel(version) ?: identity.second
            val dir = File(baseDir, "downloads").apply { mkdirs() }
            val partFile = File(dir, uid + ".part")
            val finalFile = File(dir, uid + ".apk")
            activeId = uid
            activeAppId = appId
            activeFile = partFile
            activeUpload = null
            _scanned.value = true
            activePackageName = null
            activeBaselineInstalled = null
            activeSawSession = false
            clearLinkMetadataLocked()
            activeSourceUrl = normalizedSource
            activeApkUrl = url
            activeRequestTitle = cleanTitle
            activeDisplayName = displayName
            activeHintVersion = initialVersion
            _state.value = LanInstallState(
                phase = LanInstallPhase.DOWNLOADING,
                progress = 0f,
                receivedBytes = 0L,
                totalBytes = null,
                fileName = displayName,
                appLabel = initialLabel,
                versionName = initialVersion,
            )
            job = scope.launch {
                downloadAndInstall(
                    id = uid,
                    initialUrl = url,
                    partFile = partFile,
                    finalFile = finalFile,
                    displayName = displayName,
                    appId = appId,
                    requireApkOnInitial = requireApkExtension,
                )
            }
            activeJob = job
        }
        return SubmitResult.Accepted
    }

    /** Best-effort display name/version before the APK manifest is parsed. */
    private fun guessApkIdentity(displayName: String): Pair<String?, String?> {
        var base = displayName.trim()
        if (base.lowercase(Locale.ROOT).endsWith(".apk")) base = base.dropLast(4)
        base = base.trim()
        if (base.isEmpty()) return null to null
        val match = Regex("""(?i)(?:^|[\s._-])v?(\d+(?:\.\d+){1,3})(?=$|[\s._-])""").find(base)
        if (match == null) return base.take(80) to null
        val version = match.groupValues[1].take(24)
        val name = (base.substring(0, match.range.first) + base.substring(match.range.last + 1))
            .trim { it.isWhitespace() || it == '-' || it == '_' || it == '.' }
            .takeIf { it.isNotEmpty() }
            ?: base
        return name.take(80) to version
    }

    private fun normalizeVersionLabel(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) return null
        val stripped = if (trimmed.startsWith("v", ignoreCase = true)) trimmed.drop(1) else trimmed
        return stripped.trim().take(32).takeIf { it.isNotEmpty() }
    }

    data class ResolveHttpResult(val httpCode: Int, val json: String)

    /** Resolves a page/APK link on the TV. Never mutates install state while discovering. */
    fun resolveUrl(rawUrl: String): ResolveHttpResult {
        if (!resolveInFlight.compareAndSet(false, true)) {
            return ResolveHttpResult(409, errorResponseJson(LanInstallError.BUSY))
        }
        try {
            synchronized(lock) {
                if (_state.value.phase.isBusy) {
                    return ResolveHttpResult(409, errorResponseJson(LanInstallError.BUSY))
                }
            }
            return when (val result = LanLinkResolver(resolverClient).resolve(rawUrl)) {
                is LanResolveResult.Success -> {
                    if (result.candidates.isEmpty()) {
                        ResolveHttpResult(404, errorResponseJson(LanInstallError.NO_APK_FOUND))
                    } else {
                        ResolveHttpResult(200, resolveSuccessJson(result.candidates))
                    }
                }
                is LanResolveResult.Failure -> ResolveHttpResult(
                    resolveErrorHttpCode(result.error),
                    errorResponseJson(result.error),
                )
            }
        } finally {
            resolveInFlight.set(false)
        }
    }

    private fun resolveErrorHttpCode(error: LanInstallError): Int = when (error) {
        LanInstallError.BUSY -> 409
        LanInstallError.NO_APK_FOUND -> 404
        LanInstallError.RESOLVE_TIMEOUT -> 504
        LanInstallError.NETWORK,
        LanInstallError.RESOLVE_FAILED,
        LanInstallError.DOWNLOAD_FAILED,
        LanInstallError.TOO_MANY_REDIRECTS,
        -> 502
        else -> 400
    }

    private fun resolveSuccessJson(candidates: List<LanResolvedCandidate>): String {
        val json = JSONObject()
        json.put("ok", true)
        val array = org.json.JSONArray()
        for (candidate in candidates) {
            val item = JSONObject()
            item.put("url", candidate.url)
            item.put("title", candidate.title ?: JSONObject.NULL)
            item.put("version", candidate.version ?: JSONObject.NULL)
            item.put("platform", candidate.platform.name)
            item.put("verified", candidate.verified)
            item.put("fileName", candidate.fileName ?: JSONObject.NULL)
            array.put(item)
        }
        json.put("candidates", array)
        json.put("count", candidates.size)
        return json.toString()
    }

    private fun mapUrlError(error: LanInstallPolicy.UrlError?): LanInstallError = when (error) {
        LanInstallPolicy.UrlError.UNSUPPORTED_SCHEME -> LanInstallError.UNSUPPORTED_SCHEME
        LanInstallPolicy.UrlError.FORBIDDEN_HOST -> LanInstallError.FORBIDDEN_HOST
        LanInstallPolicy.UrlError.NOT_APK -> LanInstallError.NOT_APK
        LanInstallPolicy.UrlError.USER_INFO, LanInstallPolicy.UrlError.INVALID, null -> LanInstallError.INVALID_URL
    }

    private sealed class UpdateResult {
        data object Applied : UpdateResult()
        data object Stale : UpdateResult()
    }

    private fun updateActive(id: String, transform: (LanInstallState) -> LanInstallState): Boolean {
        synchronized(lock) {
            if (activeId != id) return false
            _state.value = transform(_state.value)
            return true
        }
    }

    private fun failActive(id: String?, error: LanInstallError, installError: InstallError? = null) {
        val file: File?
        val appId: String?
        synchronized(lock) {
            if (id != null && activeId != id) return
            if (!_state.value.phase.isBusy) return
            _state.value = _state.value.copy(
                phase = LanInstallPhase.FAILED,
                error = error,
                installError = installError,
                progress = null,
                installPhase = null,
            )
            file = activeFile
            appId = activeAppId
            activeFile = null
            activeUpload = null
            activeId = null
            activeAppId = null
            activeJob = null
            activePackageName = null
            activeBaselineInstalled = null
            activeSawSession = false
            clearLinkMetadataLocked()
        }
        file?.let { runCatching { it.delete() } }
        if (installError != null) {
            appId?.let { installController.cancelLocalInstall(it) }
        }
    }

    private fun failActiveLocked(error: LanInstallError) {
        val file = activeFile
        _state.value = _state.value.copy(
            phase = LanInstallPhase.FAILED,
            error = error,
            progress = null,
            installPhase = null,
        )
        activeFile = null
        activeUpload = null
        activeId = null
        activeAppId = null
        activeJob = null
        activePackageName = null
        activeBaselineInstalled = null
        activeSawSession = false
        file?.let { runCatching { it.delete() } }
    }

    // --- Download / validation / install ------------------------------------

    private suspend fun downloadAndInstall(
        id: String,
        initialUrl: String,
        partFile: File,
        finalFile: File,
        displayName: String,
        appId: String,
        requireApkOnInitial: Boolean = true,
    ) {
        var currentUrl = initialUrl
        var redirects = 0
        var response: okhttp3.Response? = null
        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                val check = LanInstallPolicy.validateApkUrl(
                    currentUrl,
                    requireApkExtension = requireApkOnInitial && redirects == 0,
                )
                if (!check.isValid) {
                    failActive(id, mapUrlError(check.error))
                    return
                }
                val request = Request.Builder()
                    .url(currentUrl)
                    .header("User-Agent", "TVAppStore-LAN/1.0")
                    .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
                    .header("Accept-Encoding", "identity")
                    .get()
                    .build()
                val resp = try {
                    httpClient.newCall(request).execute()
                } catch (e: IOException) {
                    val forbidden = generateSequence<Throwable>(e) { it.cause }
                        .any { it is LanForbiddenHostException }
                    failActive(
                        id,
                        if (forbidden) LanInstallError.FORBIDDEN_HOST else LanInstallError.NETWORK,
                    )
                    return
                }
                if (resp.code in setOf(301, 302, 303, 307, 308)) {
                    val location = resp.header("Location")
                    resp.close()
                    if (location.isNullOrBlank()) {
                        failActive(id, LanInstallError.DOWNLOAD_FAILED)
                        return
                    }
                    if (redirects >= LanInstallPolicy.MAX_DOWNLOAD_REDIRECTS) {
                        failActive(id, LanInstallError.TOO_MANY_REDIRECTS)
                        return
                    }
                    val next = runCatching { URI(currentUrl).resolve(location).toString() }.getOrNull()
                    if (next == null) {
                        failActive(id, LanInstallError.INVALID_URL)
                        return
                    }
                    if (currentUrl.lowercase(Locale.ROOT).startsWith("https://") &&
                        next.lowercase(Locale.ROOT).startsWith("http://")
                    ) {
                        failActive(id, LanInstallError.UNSUPPORTED_SCHEME)
                        return
                    }
                    val nextCheck = LanInstallPolicy.validateApkUrl(next, requireApkExtension = false)
                    if (!nextCheck.isValid) {
                        failActive(id, mapUrlError(nextCheck.error))
                        return
                    }
                    currentUrl = nextCheck.normalizedUrl!!
                    redirects++
                    continue
                }
                if (!resp.isSuccessful) {
                    resp.close()
                    failActive(id, LanInstallError.DOWNLOAD_FAILED)
                    return
                }
                response = resp
                break
            }

            val resp = response ?: return
            resp.use { result ->
                val body = result.body
                if (body == null) {
                    failActive(id, LanInstallError.INVALID_APK)
                    return
                }
                val headerLength = body.contentLength().takeIf { it >= 0L }
                if (headerLength != null && headerLength > LanInstallPolicy.MAX_APK_BYTES) {
                    failActive(id, LanInstallError.TOO_LARGE)
                    return
                }
                if (headerLength == 0L) {
                    failActive(id, LanInstallError.EMPTY_FILE)
                    return
                }
                updateActive(id) { it.copy(totalBytes = headerLength) }
                FileOutputStream(partFile).use { out ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        var received = 0L
                        var lastUpdate = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            received += read
                            if (received > LanInstallPolicy.MAX_APK_BYTES) {
                                failActive(id, LanInstallError.TOO_LARGE)
                                runCatching { partFile.delete() }
                                return
                            }
                            out.write(buffer, 0, read)
                            val now = System.currentTimeMillis()
                            if (now - lastUpdate >= 200L || read < buffer.size) {
                                lastUpdate = now
                                val total = headerLength
                                val progress = if (total != null && total > 0L) {
                                    (received.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    null
                                }
                                if (!updateActive(id) {
                                        it.copy(
                                            phase = LanInstallPhase.DOWNLOADING,
                                            receivedBytes = received,
                                            progress = progress,
                                        )
                                    }
                                ) {
                                    partFile.delete()
                                    return
                                }
                            }
                        }
                        out.flush()
                        if (received <= 0L) {
                            failActive(id, LanInstallError.EMPTY_FILE)
                            return
                        }
                        if (headerLength != null && received != headerLength) {
                            failActive(id, LanInstallError.DOWNLOAD_FAILED)
                            return
                        }
                    }
                }
            }
            response = null
            if (!partFile.exists() || partFile.length() <= 0L) {
                failActive(id, LanInstallError.EMPTY_FILE)
                return
            }
            if (!partFile.renameTo(finalFile)) {
                failActive(id, LanInstallError.DOWNLOAD_FAILED)
                return
            }
            val renamed = synchronized(lock) {
                if (activeId != id) false else {
                    activeFile = finalFile
                    _state.value = _state.value.copy(
                        phase = LanInstallPhase.VERIFYING,
                        progress = null,
                        totalBytes = finalFile.length(),
                        receivedBytes = finalFile.length(),
                    )
                    true
                }
            }
            if (!renamed) {
                finalFile.delete()
                return
            }
            validateAndInstall(id, finalFile, displayName, appId)
        } catch (e: CancellationException) {
            runCatching { partFile.delete() }
            throw e
        } catch (_: Exception) {
            runCatching { partFile.delete() }
            failActive(id, LanInstallError.DOWNLOAD_FAILED)
        } finally {
            runCatching { response?.close() }
        }
    }

    private suspend fun validateAndInstall(
        id: String,
        apkFile: File,
        displayName: String,
        appId: String,
    ) {
        try {
            currentCoroutineContext().ensureActive()
            val validation = validateApkArchive(apkFile)
            if (validation.error != null) {
                failActive(id, validation.error)
                return
            }
            val packageName = validation.packageName ?: run {
                failActive(id, LanInstallError.INVALID_APK)
                return
            }
            val label = validation.label
            val versionName2 = validation.versionName
            val appLabel = label?.takeIf { it.isNotBlank() } ?: displayName.removeSuffix(".apk")
            val applied = updateActive(id) {
                it.copy(
                    phase = LanInstallPhase.VERIFYING,
                    progress = null,
                    fileName = displayName,
                    appLabel = appLabel,
                    packageName = packageName,
                    versionName = versionName2,
                )
            }
            if (!applied) return
            val baseline = installManager.getInstalledInfo(packageName)
            val stillCurrent = synchronized(lock) {
                if (activeId != id) false else {
                    activePackageName = packageName
                    activeBaselineInstalled = baseline
                    activeVersionCode = validation.versionCode
                    activeSignatureSha256 = validation.signatureSha256
                    activeSawSession = false
                    true
                }
            }
            if (!stillCurrent) return
            withContext(Dispatchers.Main.immediate) {
                val current = synchronized(lock) { activeId == id }
                if (current) installController.startLocalInstall(appId, packageName, apkFile)
            }
            val started = synchronized(lock) {
                activeId == id && activeFile == apkFile
            }
            if (!started) return
            // startLocalInstall may have failed synchronously (missing file / prepare failure).
            watchInstall(id, appId, packageName, baseline)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failActive(id, LanInstallError.INVALID_APK)
        }
    }

    private data class ApkValidation(
        val packageName: String? = null,
        val label: String? = null,
        val versionName: String? = null,
        val versionCode: Long? = null,
        val signatureSha256: String? = null,
        val error: LanInstallError? = null,
    )

    private fun validateApkArchive(apkFile: File): ApkValidation {
        if (!apkFile.exists()) return ApkValidation(error = LanInstallError.EMPTY_FILE)
        if (apkFile.length() <= 0L) return ApkValidation(error = LanInstallError.EMPTY_FILE)
        if (apkFile.length() > LanInstallPolicy.MAX_APK_BYTES) {
            return ApkValidation(error = LanInstallError.TOO_LARGE)
        }
        val magic = ByteArray(2)
        val magicRead = runCatching {
            apkFile.inputStream().use { it.read(magic) }
        }.getOrDefault(0)
        if (magicRead != 2 || magic[0] != 0x50.toByte() || magic[1] != 0x4B.toByte()) {
            return ApkValidation(error = LanInstallError.INVALID_APK)
        }
        val zipOk = runCatching {
            ZipFile(apkFile).use { zip ->
                zip.getEntry("AndroidManifest.xml") != null
            }
        }.getOrDefault(false)
        if (!zipOk) return ApkValidation(error = LanInstallError.INVALID_APK)

        val info = runCatching {
            context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
        }.getOrNull() ?: return ApkValidation(error = LanInstallError.INVALID_APK)
        val packageName = info.packageName?.takeIf { it.isNotBlank() }
            ?: return ApkValidation(error = LanInstallError.INVALID_APK)
        val appInfo = info.applicationInfo ?: return ApkValidation(error = LanInstallError.INVALID_APK)
        val minSdk = appInfo.minSdkVersion.takeIf { it > 0 }
        if (!AbiSelector.isSdkCompatible(minSdk, Build.VERSION.SDK_INT)) {
            return ApkValidation(error = LanInstallError.INCOMPATIBLE)
        }
        val targetSdk = appInfo.targetSdkVersion.takeIf { it > 0 }
        val floor = AbiSelector.minAllowedTargetSdk(Build.VERSION.SDK_INT)
        if (targetSdk != null && targetSdk < floor) {
            return ApkValidation(error = LanInstallError.INCOMPATIBLE)
        }
        val nativeAbis = runCatching {
            ZipFile(apkFile).use { zip ->
                AbiSelector.nativeAbisFromZipEntries(zip.entries().asSequence().map { it.name })
            }
        }.getOrNull() ?: return ApkValidation(error = LanInstallError.INVALID_APK)
        if (!AbiSelector.isAbiCompatible(nativeAbis, Build.SUPPORTED_ABIS.toList())) {
            return ApkValidation(error = LanInstallError.INCOMPATIBLE)
        }
        val label = runCatching { appInfo.loadLabel(context.packageManager).toString() }.getOrNull()
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION") info.versionCode.toLong()
        }.takeIf { it > 0L }
        val signatureSha256 = ApkIdentity.readArchive(context, apkFile)?.signatureSha256
        return ApkValidation(
            packageName = packageName,
            label = label,
            versionName = info.versionName,
            versionCode = versionCode,
            signatureSha256 = signatureSha256,
        )
    }

    private suspend fun watchInstall(
        id: String,
        appId: String,
        packageName: String,
        baseline: InstalledAppInfo?,
    ) {
        var sawSession = false
        var loops = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val sessions = installController.sessions.value
            val session = sessions[appId]
            if (session != null) {
                sawSession = true
                when (session.phase) {
                    InstallSessionPhase.PREPARING -> {
                        updateActive(id) {
                            it.copy(
                                phase = LanInstallPhase.INSTALLING,
                                installPhase = session.phase,
                                progress = session.writeProgress,
                                installError = null,
                                error = null,
                            )
                        }
                    }
                    InstallSessionPhase.AWAITING_CONFIRM -> {
                        updateActive(id) {
                            it.copy(
                                phase = LanInstallPhase.INSTALLING,
                                installPhase = session.phase,
                                progress = 1f,
                                installError = null,
                                error = null,
                            )
                        }
                    }
                    InstallSessionPhase.AWAITING_PERMISSION -> {
                        updateActive(id) {
                            it.copy(
                                phase = LanInstallPhase.INSTALLING,
                                installPhase = session.phase,
                                progress = null,
                                installError = null,
                                error = null,
                            )
                        }
                    }
                    InstallSessionPhase.AWAITING_SYSTEM_INSTALLER -> {
                        updateActive(id) {
                            it.copy(
                                phase = LanInstallPhase.INSTALLING,
                                installPhase = session.phase,
                                progress = null,
                                installError = null,
                                error = null,
                            )
                        }
                    }
                    InstallSessionPhase.FAILED -> {
                        val installError = session.error ?: InstallError.INSTALL_FAILED
                        // A vendor installer can report failure/abort after the package was
                        // already committed (e.g. dismissing its post-install dialog). Never
                        // claim failure when the target app is actually installed.
                        if (installedTargetReached(packageName, baseline)) {
                            succeedActive(id)
                        } else {
                            failActive(
                                id,
                                if (installError == InstallError.CANCELLED) LanInstallError.CANCELLED
                                else LanInstallError.INSTALL_FAILED,
                                installError = installError,
                            )
                        }
                        return
                    }
                }
            } else if (sawSession) {
                val completed = installController.consumeLocalInstallCompleted(appId)
                if (completed || installedTargetReached(packageName, baseline)) {
                    succeedActive(id)
                } else {
                    failActive(id, LanInstallError.CANCELLED)
                }
                return
            } else {
                loops++
                if (loops > 40) {
                    // No session was ever created and nothing was installed.
                    if (installedTargetReached(packageName, baseline)) {
                        succeedActive(id)
                    } else {
                        failActive(id, LanInstallError.INSTALL_FAILED)
                    }
                    return
                }
            }
            delay(180L)
        }
    }

    /**
     * True when [packageName] changed compared with the pre-install [baseline]: newly installed,
     * upgraded, or reinstalled with the same version (the package manager bumps lastUpdateTime).
     * A same-version package whose timestamp is unchanged means the user cancelled.
     */
    private fun installedTargetReached(
        packageName: String,
        baseline: InstalledAppInfo?,
    ): Boolean {
        val now = installManager.getInstalledInfo(packageName) ?: return false
        return InstallResultVerifier.hasChanged(baseline, now)
    }

    private fun succeedActive(id: String) {
        val file: File?
        val state = _state.value
        val packageName: String?
        val versionCode: Long?
        val versionName: String?
        val sourceUrl: String?
        val apkUrl: String?
        val requestTitle: String?
        val displayName: String?
        val hintVersion: String?
        val signature: String?
        synchronized(lock) {
            if (activeId != id) return
            _state.value = _state.value.copy(
                phase = LanInstallPhase.SUCCESS,
                progress = 1f,
                installPhase = null,
                installError = null,
                error = null,
            )
            file = activeFile
            packageName = activePackageName
            versionCode = activeVersionCode
            versionName = state.versionName
            sourceUrl = activeSourceUrl
            apkUrl = activeApkUrl
            requestTitle = activeRequestTitle
            displayName = activeDisplayName
            hintVersion = activeHintVersion
            signature = activeSignatureSha256
            activeFile = null
            activeUpload = null
            activeId = null
            activeAppId = null
            activeJob = null
            activePackageName = null
            activeBaselineInstalled = null
            activeSawSession = false
            clearLinkMetadataLocked()
        }
        file?.let { runCatching { it.delete() } }
        if (packageName != null && sourceUrl != null && apkUrl != null && versionCode != null) {
            val label = state.appLabel?.takeIf { it.isNotBlank() }
                ?: requestTitle
                ?: displayName?.removeSuffix(".apk")
                ?: packageName
            linkInstallStore?.recordInstalled(
                packageName = packageName,
                label = label,
                versionCode = versionCode,
                versionName = versionName,
                sourceUrl = sourceUrl,
                apkUrl = apkUrl,
                apkTitle = requestTitle,
                apkFileName = displayName,
                hintVersion = hintVersion,
                signatureSha256 = signature,
            )
        }
    }

    // --- Helpers ------------------------------------------------------------

    private fun findLocalIpv4(): String? {
        val candidates = mutableListOf<Pair<Int, String>>()
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList().orEmpty() }
            .getOrDefault(emptyList())
        for (iface in interfaces) {
            val up = runCatching { iface.isUp }.getOrDefault(false)
            if (!up || runCatching { iface.isLoopback }.getOrDefault(false)) continue
            val name = iface.name.lowercase(Locale.ROOT)
            val score = when {
                name.startsWith("wlan") || name.startsWith("wifi") -> 0
                name.startsWith("eth") || name.startsWith("en") -> 1
                name.startsWith("ap") || name.startsWith("swlan") -> 2
                else -> 3
            }
            for (address in iface.inetAddresses.toList()) {
                if (address is java.net.Inet4Address && !address.isLoopbackAddress &&
                    address.isSiteLocalAddress && !address.isLinkLocalAddress
                ) {
                    val host = address.hostAddress?.takeIf { it.isNotBlank() } ?: continue
                    candidates.add(score to host)
                }
            }
        }
        return candidates.minByOrNull { it.first }?.second
    }

    private fun generateToken(): String {
        val alphabet = "abcdefghjkmnpqrstuvwxyz23456789"
        val random = SecureRandom()
        return buildString(TOKEN_LENGTH) {
            repeat(TOKEN_LENGTH) {
                append(alphabet[random.nextInt(alphabet.length)])
            }
        }
    }

    private fun cleanupAllTempFiles() {
        runCatching {
            baseDir.listFiles()?.forEach { child ->
                if (child.isDirectory) child.listFiles()?.forEach { it.delete() }
                else child.delete()
            }
        }
    }

    internal fun decodeQueryValue(raw: String): String? = runCatching {
        URLDecoder.decode(raw, "UTF-8")
    }.getOrNull()

    internal fun maxJsonBody(): Int = MAX_JSON_BODY
}
