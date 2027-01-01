package com.tvappstore.tv.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.tv.material3.Text
import com.tvappstore.tv.BuildConfig
import com.tvappstore.tv.TvAppStoreApp
import com.tvappstore.tv.download.DownloadStatus
import com.tvappstore.tv.download.DownloadTask
import com.tvappstore.tv.install.InstallFileCleanup
import com.tvappstore.tv.ui.components.TvAppStoreLogoMark
import com.tvappstore.tv.ui.components.TvBackButton
import com.tvappstore.tv.ui.components.TvPillButton
import com.tvappstore.tv.ui.components.tvGlassPlate
import com.tvappstore.tv.ui.i18n.LocalAppStrings
import com.tvappstore.tv.ui.theme.TvColors
import com.tvappstore.tv.update.AppUpdateRelease
import com.tvappstore.tv.update.UpdateCheckError
import com.tvappstore.tv.update.UpdateCheckResult
import com.tvappstore.tv.update.sanitizeUpdateApkFileName
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private const val SELF_UPDATE_APP_ID = "com.tvappstore.tv"

/**
 * Full-screen tvOS "Software Update" style page.
 *
 * Centered version lockup, frosted release-notes card, capsule progress bar and a single
 * prominent action pill — opened from Settings and checked automatically on entry.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun UpdateScreen(
    onBack: () -> Unit,
    initialUpdate: AppUpdateRelease? = null,
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val app = context.applicationContext as TvAppStoreApp
    val scope = rememberCoroutineScope()

    val backFocus = remember { FocusRequester() }
    val primaryFocus = remember { FocusRequester() }
    val secondaryFocus = remember { FocusRequester() }

    var isCheckingUpdate by remember { mutableStateOf(false) }
    var checkResult by remember {
        mutableStateOf<UpdateCheckResult?>(initialUpdate?.let { UpdateCheckResult.UpdateAvailable(it) })
    }
    var installUiError by remember { mutableStateOf<String?>(null) }
    var permissionHint by remember { mutableStateOf(false) }
    var permissionSettingsOpened by remember { mutableStateOf(false) }
    var waitingForDownload by remember { mutableStateOf(false) }
    var pendingPermissionInstall by remember { mutableStateOf(false) }
    var installerHandoffPending by remember { mutableStateOf(false) }
    var canInstallUnknownSources by remember { mutableStateOf(app.installManager.canInstallUnknownSources()) }

    val downloadTasks by app.downloadEngine.tasks.collectAsState()
    val result = checkResult
    val updateRelease = (result as? UpdateCheckResult.UpdateAvailable)?.release
    val taskId = updateRelease?.let { "self-update-" + it.tagName }
    val activeTask = taskId?.let { downloadTasks[it] }
    val taskStatus = activeTask?.status

    fun openUnknownSourcesSettings(): Boolean = app.installManager.launchUnknownSourcesSettings()

    fun openReleasePage(release: AppUpdateRelease) {
        installUiError = null
        val launched = runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(release.releaseUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }.isSuccess
        if (!launched) installUiError = strings.updateOpenReleaseFailed
    }

    fun launchInstaller(path: String) {
        permissionHint = false
        installUiError = null
        val launched = app.installManager.launchSystemInstaller(File(path))
        if (!launched) {
            installUiError = strings.updateInstallLaunchFailed
        } else {
            installerHandoffPending = true
        }
    }

    fun startUpdateDownload(release: AppUpdateRelease) {
        val asset = release.apkAsset ?: return
        installUiError = null
        permissionHint = false
        permissionSettingsOpened = false
        pendingPermissionInstall = false
        waitingForDownload = true
        app.downloadEngine.enqueue(
            taskId = "self-update-" + release.tagName,
            appId = SELF_UPDATE_APP_ID,
            url = asset.downloadUrl,
            fileName = sanitizeUpdateApkFileName(asset.name, release.versionName),
            expectedSizeBytes = asset.sizeBytes,
            trustedSha256 = asset.sha256,
        )
    }

    fun installDownloadedTask(task: DownloadTask) {
        val path = task.filePath
        if (path.isNullOrBlank() || !File(path).exists()) {
            installUiError = strings.updateDownloadFailed
            return
        }
        if (!app.installManager.canInstallUnknownSources()) {
            canInstallUnknownSources = false
            permissionHint = true
            pendingPermissionInstall = true
            permissionSettingsOpened = true
            // Without a settings screen on this ROM, hand the APK to the system installer,
            // which shows its own permission prompt.
            if (!openUnknownSourcesSettings()) launchInstaller(path)
            return
        }
        canInstallUnknownSources = true
        pendingPermissionInstall = false
        launchInstaller(path)
    }

    fun runCheck() {
        if (isCheckingUpdate) return
        installUiError = null
        permissionHint = false
        pendingPermissionInstall = false
        checkResult = null
        isCheckingUpdate = true
        scope.launch {
            checkResult = app.updateChecker.checkForUpdate(BuildConfig.VERSION_NAME)
            isCheckingUpdate = false
        }
    }

    // tvOS checks as soon as the page opens, unless a startup-check result was handed in.
    LaunchedEffect(Unit) { if (initialUpdate == null) runCheck() }

    // Once a download started on this page completes, verify permission and hand off to the
    // system installer (or the unknown-sources screen when permission is still missing).
    LaunchedEffect(taskStatus, activeTask?.filePath, updateRelease?.tagName) {
        val task = activeTask
        if (waitingForDownload && task != null && task.status == DownloadStatus.COMPLETED && !task.filePath.isNullOrBlank()) {
            waitingForDownload = false
            if (app.installManager.canInstallUnknownSources()) {
                canInstallUnknownSources = true
                launchInstaller(task.filePath)
            } else {
                canInstallUnknownSources = false
                pendingPermissionInstall = true
                permissionHint = true
                if (!permissionSettingsOpened) {
                    permissionSettingsOpened = true
                    if (!openUnknownSourcesSettings()) launchInstaller(task.filePath)
                }
            }
        }
    }

    // --- Derived page state ------------------------------------------------
    val isChecking = isCheckingUpdate || result == null
    val downloadErrorText = activeTask
        ?.takeIf { it.status == DownloadStatus.FAILED }
        ?.let { task ->
            // Only surface short, human-readable reasons; raw IO paths stay out of the UI.
            val reason = task.errorMessage?.trim()?.takeIf { it.isNotEmpty() && it.length <= 60 && '/' !in it }
            if (reason != null) strings.updateDownloadFailedWithReason(reason) else strings.updateDownloadFailed
        }

    val eyebrow: String
    val eyebrowColor: Color
    val title: String
    val subtitle: String
    val subtitleColor: Color
    val showNotes: Boolean
    val isDownloading = taskStatus == DownloadStatus.QUEUED || taskStatus == DownloadStatus.DOWNLOADING
    val isVerifying = taskStatus == DownloadStatus.VERIFYING

    when {
        isChecking -> {
            eyebrow = "TVAppStore"
            eyebrowColor = TvColors.OnSurfaceMuted
            title = strings.updateCheckingTitle
            subtitle = strings.updateCheckingSubtitle
            subtitleColor = TvColors.OnSurfaceMuted
            showNotes = false
        }
        result is UpdateCheckResult.NoReleaseYet -> {
            eyebrow = "TVAppStore"
            eyebrowColor = TvColors.OnSurfaceMuted
            title = strings.updateNoReleaseTitle
            subtitle = strings.updateNoReleaseHint
            subtitleColor = TvColors.OnSurfaceMuted
            showNotes = false
        }
        result is UpdateCheckResult.UpToDate -> {
            eyebrow = "TVAppStore"
            eyebrowColor = TvColors.OnSurfaceMuted
            title = strings.updateUpToDateTitle
            subtitle = strings.updateUpToDateVersion(result.latestVersion)
            subtitleColor = TvColors.OnSurfaceSecondary
            showNotes = false
        }
        result is UpdateCheckResult.Failed -> {
            eyebrow = strings.updatePageTitle
            eyebrowColor = TvColors.OnSurfaceMuted
            title = strings.updateFailedTitle
            subtitle = when (result.reason) {
                UpdateCheckError.NETWORK -> strings.updateCheckNetworkError
                UpdateCheckError.RATE_LIMITED -> strings.updateCheckRateLimited
                UpdateCheckError.HTTP -> strings.updateCheckHttpError(result.httpCode ?: 0)
                UpdateCheckError.INVALID_RESPONSE -> strings.updateCheckInvalid
            }
            subtitleColor = TvColors.CompatWarn
            showNotes = false
        }
        updateRelease != null -> {
            eyebrow = strings.updatePageTitle
            eyebrowColor = TvColors.AccentCool
            title = "v" + updateRelease.versionName
            showNotes = activeTask == null || taskStatus == DownloadStatus.CANCELLED
            when {
                taskStatus == DownloadStatus.COMPLETED -> {
                    subtitle = strings.updateReadySubtitle
                    subtitleColor = TvColors.CompatGood
                }
                taskStatus == DownloadStatus.FAILED -> {
                    subtitle = downloadErrorText ?: strings.updateDownloadFailed
                    subtitleColor = TvColors.CompatWarn
                }
                isDownloading -> {
                    subtitle = strings.updateDownloadingStage
                    subtitleColor = TvColors.OnSurfaceSecondary
                }
                isVerifying -> {
                    subtitle = strings.updateVerifying
                    subtitleColor = TvColors.OnSurfaceSecondary
                }
                updateRelease.apkAsset == null -> {
                    subtitle = strings.updateNoApk
                    subtitleColor = TvColors.CompatWarn
                }
                else -> {
                    subtitle = strings.updateAvailableSubtitle(BuildConfig.VERSION_NAME)
                    subtitleColor = TvColors.OnSurfaceSecondary
                }
            }
        }
        else -> {
            eyebrow = "TVAppStore"
            eyebrowColor = TvColors.OnSurfaceMuted
            title = strings.updateCheckingTitle
            subtitle = strings.updateCheckingSubtitle
            subtitleColor = TvColors.OnSurfaceMuted
            showNotes = false
        }
    }

    val isVersionTitle = updateRelease != null && !isChecking

    // Progress bar values for the active download.
    val downloadedBytes = activeTask?.downloadedBytes ?: 0L
    val totalBytes = activeTask?.totalBytes ?: updateRelease?.apkAsset?.sizeBytes
    val progressFraction = if (totalBytes != null && totalBytes > 0L) {
        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction,
        animationSpec = tween(durationMillis = 280),
        label = "updateProgress",
    )
    val progressPercent = (progressFraction * 100f).toInt().coerceIn(0, 100)
    val progressBytesLabel = when {
        totalBytes != null && totalBytes > 0L ->
            formatUpdateBytes(downloadedBytes.coerceAtMost(totalBytes)) + " / " + formatUpdateBytes(totalBytes)
        downloadedBytes > 0L -> formatUpdateBytes(downloadedBytes)
        else -> strings.updateDownloadingStage
    }
    val showProgress = updateRelease != null && (isDownloading || isVerifying)

    val notes = remember(updateRelease?.releaseNotes) {
        updateRelease?.releaseNotes?.let { releaseNoteHighlights(it, maxLines = 3) }.orEmpty()
    }

    // --- Action buttons ----------------------------------------------------
    var primaryKey: String? = null
    var primaryLabel: String? = null
    var primaryAction: (() -> Unit)? = null
    var secondaryLabel: String? = null
    var secondaryAction: (() -> Unit)? = null

    when {
        isChecking -> Unit
        result is UpdateCheckResult.NoReleaseYet || result is UpdateCheckResult.UpToDate -> {
            primaryKey = "recheck"
            primaryLabel = strings.updateRecheck
            primaryAction = { runCheck() }
        }
        result is UpdateCheckResult.Failed -> {
            primaryKey = "retry"
            primaryLabel = strings.updateRetry
            primaryAction = { runCheck() }
        }
        updateRelease != null -> {
            val asset = updateRelease.apkAsset
            val task = activeTask
            when {
                asset == null -> {
                    primaryKey = "release"
                    primaryLabel = strings.updateOpenRelease
                    primaryAction = { openReleasePage(updateRelease) }
                }
                task == null || task.status == DownloadStatus.FAILED || task.status == DownloadStatus.CANCELLED -> {
                    primaryKey = "download"
                    primaryLabel = strings.updateDownloadAndInstall
                    primaryAction = { startUpdateDownload(updateRelease) }
                    if (task?.status == DownloadStatus.FAILED) {
                        secondaryLabel = strings.updateOpenRelease
                        secondaryAction = { openReleasePage(updateRelease) }
                    }
                }
                task.status == DownloadStatus.QUEUED ||
                    task.status == DownloadStatus.DOWNLOADING ||
                    task.status == DownloadStatus.VERIFYING -> {
                    primaryKey = "cancel"
                    primaryLabel = strings.updateCancelDownload
                    primaryAction = {
                        app.downloadEngine.cancel(task.id)
                        InstallFileCleanup.deleteOwnedFile(context, task.filePath)
                    }
                }
                task.status == DownloadStatus.COMPLETED -> {
                    primaryKey = "install"
                    primaryLabel = strings.updateInstall
                    primaryAction = { installDownloadedTask(task) }
                    secondaryLabel = strings.updateOpenRelease
                    secondaryAction = { openReleasePage(updateRelease) }
                }
                else -> Unit
            }
        }
    }
    val hasSecondary = secondaryLabel != null && secondaryAction != null

    // Keep D-pad focus on the prominent action; while checking, focus rests on Back.
    LaunchedEffect(primaryKey) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching {
            if (primaryKey != null) primaryFocus.requestFocus() else backFocus.requestFocus()
        }
    }

    // Coming back from the system installer or unknown-sources settings: refresh the
    // permission state, continue to the installer when access was just granted, and
    // restore D-pad focus (TV activities do not always restore it).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, primaryKey, taskStatus, activeTask?.filePath, taskId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (installerHandoffPending) {
                    installerHandoffPending = false
                    val task = app.downloadEngine.tasks.value[taskId]
                    val path = task?.filePath
                    if (task != null && task.status == DownloadStatus.COMPLETED) {
                        app.downloadEngine.cancel(task.id)
                    }
                    InstallFileCleanup.deleteOwnedFile(context, path)
                    if (task != null) {
                        InstallFileCleanup.deleteTaskFiles(context, app.downloadEngine, task.id)
                    }
                    InstallFileCleanup.cleanupExternalCopies(context)
                }
                val allowed = app.installManager.canInstallUnknownSources()
                canInstallUnknownSources = allowed
                if (allowed) permissionHint = false
                scope.launch {
                    withFrameNanos { }
                    withFrameNanos { }
                    val path = activeTask?.filePath
                    // Whether or not the settings page granted access, hand the APK to the
                    // system installer: it shows its own permission prompt when still needed.
                    if (pendingPermissionInstall &&
                        activeTask?.status == DownloadStatus.COMPLETED && !path.isNullOrBlank()
                    ) {
                        pendingPermissionInstall = false
                        launchInstaller(path)
                    } else {
                        runCatching {
                            if (primaryKey != null) primaryFocus.requestFocus() else backFocus.requestFocus()
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // --- Layout ------------------------------------------------------------
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Background),
    ) {
        // Soft blue ambient spotlight behind the hero, in place of tvOS' screen saver glow.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            TvColors.Primary.copy(alpha = 0.20f),
                            TvColors.Primary.copy(alpha = 0.05f),
                            Color.Transparent,
                        ),
                        radius = 860f,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 56.dp, vertical = 28.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                TvBackButton(
                    onClick = onBack,
                    modifier = Modifier
                        .focusRequester(backFocus)
                        .focusProperties {
                            down = if (primaryKey != null) primaryFocus else FocusRequester.Cancel
                        },
                )
                Spacer(modifier = Modifier.width(18.dp))
                Text(
                    text = strings.updatePageTitle,
                    color = TvColors.OnSurface,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Hero app icon with the same luminous shadow as the Settings identity mark.
                    Box(
                        modifier = Modifier.size(96.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            TvColors.Primary.copy(alpha = 0.42f),
                                            TvColors.Primary.copy(alpha = 0.10f),
                                            Color.Transparent,
                                        ),
                                    ),
                                    CircleShape,
                                ),
                        )
                        TvAppStoreLogoMark(
                            size = 66.dp,
                            modifier = Modifier.shadow(
                                elevation = 22.dp,
                                shape = RoundedCornerShape(16.dp),
                                ambientColor = TvColors.Primary.copy(alpha = 0.55f),
                                spotColor = TvColors.Primary.copy(alpha = 0.55f),
                            ),
                        )
                    }

                    Text(
                        text = eyebrow,
                        color = eyebrowColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.8.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp),
                    )

                    Text(
                        text = title,
                        color = TvColors.OnSurface,
                        fontSize = if (isVersionTitle) 46.sp else 34.sp,
                        lineHeight = if (isVersionTitle) 54.sp else 42.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = if (isVersionTitle) (-1.2).sp else (-0.6).sp,
                        textAlign = TextAlign.Center,
                        maxLines = if (isVersionTitle) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )

                    Text(
                        text = subtitle,
                        color = subtitleColor,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .widthIn(max = 560.dp),
                    )

                    if (isChecking) {
                        IndeterminateCapsuleBar(
                            modifier = Modifier
                                .padding(top = 26.dp)
                                .width(200.dp)
                                .height(5.dp),
                        )
                    }

                    if (showNotes && notes.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .padding(top = 18.dp)
                                .widthIn(max = 620.dp)
                                .fillMaxWidth()
                                .tvGlassPlate(
                                    shape = RoundedCornerShape(20.dp),
                                    ambientTint = TvColors.Primary,
                                    baseColor = TvColors.GlassCardBase,
                                    baseAlpha = TvColors.GlassCardAlpha,
                                    tintStrength = 0.06f,
                                    borderWidth = 0.75.dp,
                                    elevation = 0.dp,
                                )
                                .padding(horizontal = 22.dp, vertical = 13.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = strings.updateReleaseNotesPrefix,
                                color = TvColors.OnSurfaceMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.0.sp,
                            )
                            notes.forEach { line ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                    modifier = Modifier.padding(top = 1.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 7.dp)
                                            .size(4.dp)
                                            .clip(CircleShape)
                                            .background(TvColors.AccentCool),
                                    )
                                    Text(
                                        text = line,
                                        color = TvColors.OnSurfaceSecondary,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    if (showProgress) {
                        Column(
                            modifier = Modifier
                                .padding(top = 18.dp)
                                .widthIn(max = 440.dp)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            if (isVerifying) {
                                // The subtitle already reads "Verifying package…", so only the
                                // sliding bar is shown during this short stage.
                                IndeterminateCapsuleBar(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp),
                                )
                            } else {
                                CapsuleProgressBar(
                                    progress = animatedProgress,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = progressBytesLabel,
                                        color = TvColors.OnSurfaceMuted,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = progressPercent.toString() + "%",
                                        color = TvColors.OnSurface,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    val resolvedPrimaryLabel = primaryLabel
                    val resolvedPrimaryAction = primaryAction
                    val resolvedSecondaryLabel = secondaryLabel
                    val resolvedSecondaryAction = secondaryAction
                    if (resolvedPrimaryLabel != null && resolvedPrimaryAction != null) {
                        Row(
                            modifier = Modifier.padding(top = if (showProgress) 20.dp else 22.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TvPillButton(
                                label = resolvedPrimaryLabel,
                                primary = true,
                                onClick = resolvedPrimaryAction,
                                modifier = Modifier
                                    .widthIn(min = 236.dp)
                                    .focusRequester(primaryFocus)
                                    .focusProperties {
                                        up = backFocus
                                        down = FocusRequester.Cancel
                                        left = if (resolvedSecondaryLabel != null && resolvedSecondaryAction != null) {
                                            secondaryFocus
                                        } else {
                                            FocusRequester.Cancel
                                        }
                                    },
                            )
                            if (resolvedSecondaryLabel != null && resolvedSecondaryAction != null) {
                                TvPillButton(
                                    label = resolvedSecondaryLabel,
                                    primary = false,
                                    onClick = resolvedSecondaryAction,
                                    modifier = Modifier
                                        .widthIn(min = 180.dp)
                                        .focusRequester(secondaryFocus)
                                        .focusProperties {
                                            up = backFocus
                                            down = FocusRequester.Cancel
                                            left = primaryFocus
                                            right = FocusRequester.Cancel
                                        },
                                )
                            }
                        }
                    }

                    val footerMessage: String? = when {
                        permissionHint && !canInstallUnknownSources && taskStatus == DownloadStatus.COMPLETED ->
                            strings.updatePermissionHint
                        installUiError != null -> installUiError.orEmpty()
                        else -> null
                    }
                    if (footerMessage != null) {
                        Text(
                            text = footerMessage,
                            color = TvColors.CompatWarn,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(top = 14.dp)
                                .widthIn(max = 560.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapsuleProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val trackColor = TvColors.ProgressTrack
    val fillColor = TvColors.ProgressFill
    Canvas(modifier = modifier) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color = trackColor, cornerRadius = radius)
        if (clamped > 0f) {
            drawRoundRect(
                color = fillColor,
                size = Size(maxOf(size.width * clamped, size.height), size.height),
                cornerRadius = radius,
            )
        }
    }
}

@Composable
private fun IndeterminateCapsuleBar(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "updateIndeterminate")
    val head by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = LinearEasing),
        ),
        label = "updateIndeterminateHead",
    )
    val trackColor = TvColors.ProgressTrack
    val fillColor = TvColors.ProgressFill
    Canvas(modifier = modifier) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color = trackColor, cornerRadius = radius)
        val segmentWidth = size.width * 0.36f
        val startX = -segmentWidth + (size.width + segmentWidth) * head
        val visibleLeft = startX.coerceAtLeast(0f)
        val visibleRight = (startX + segmentWidth).coerceAtMost(size.width)
        if (visibleRight > visibleLeft) {
            drawRoundRect(
                color = fillColor,
                topLeft = Offset(visibleLeft, 0f),
                size = Size(visibleRight - visibleLeft, size.height),
                cornerRadius = radius,
            )
        }
    }
}

/** Turns Markdown release notes into up to [maxLines] clean one-line highlights. */
private fun releaseNoteHighlights(raw: String, maxLines: Int = 3): List<String> {
    return raw.lineSequence()
        .map { it.trim() }
        // Headings (like "## What's New") are shown as the card title already, so skip them.
        .filter { line ->
            line.isNotEmpty() &&
                !line.startsWith("#") &&
                !line.startsWith("![") &&
                !line.startsWith("```") &&
                !line.startsWith("---") &&
                !line.startsWith("<") &&
                !line.startsWith("|")
        }
        .map { line ->
            line.removePrefix("-")
                .removePrefix("*")
                .removePrefix("•")
                .trim()
                .replace(Regex("^\\[[ xX]\\]\\s*"), "")
        }
        .filter { it.isNotEmpty() }
        .map { line ->
            line.replace(Regex("\\[([^\\]]+)\\]\\([^)]+\\)")) { it.groupValues[1] }
                .replace(Regex("[`*_>#]"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
        .filter { it.isNotEmpty() }
        .take(maxLines)
        .toList()
}

private fun formatUpdateBytes(bytes: Long): String {
    val mb = 1024.0 * 1024.0
    val kb = 1024.0
    return when {
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / kb)
        else -> bytes.toString() + " B"
    }
}
