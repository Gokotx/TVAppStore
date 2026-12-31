package com.tvappstore.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.tv.material3.Text
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import com.tvappstore.tv.TvAppStoreApp
import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.download.DownloadStatus
import com.tvappstore.tv.install.AbiSelector
import com.tvappstore.tv.install.AppInstallController
import com.tvappstore.tv.install.AppVersionComparator
import com.tvappstore.tv.install.InstallError
import com.tvappstore.tv.install.InstallSessionPhase
import com.tvappstore.tv.install.TvRomFamily
import com.tvappstore.tv.ui.CompatibilityLabels
import com.tvappstore.tv.ui.TvArtwork
import com.tvappstore.tv.ui.components.TvActionPillButton
import com.tvappstore.tv.ui.components.TvAppIconTile
import com.tvappstore.tv.ui.components.TvBackButton
import com.tvappstore.tv.ui.components.TvIconShelfCard
import com.tvappstore.tv.ui.components.TvInfoIconButton
import com.tvappstore.tv.ui.components.TvQrCodeModal
import com.tvappstore.tv.ui.components.TvPillButton
import com.tvappstore.tv.ui.components.backdropBlurIfSupported
import com.tvappstore.tv.ui.components.tvGlassPlate
import com.tvappstore.tv.ui.components.tvLightFocusHalo
import com.tvappstore.tv.ui.components.trackedFocusRequester
import com.tvappstore.tv.ui.i18n.LocalAppLanguage
import com.tvappstore.tv.ui.i18n.LocalAppStrings
import com.tvappstore.tv.ui.i18n.localizedDescription
import com.tvappstore.tv.ui.i18n.localizedName
import com.tvappstore.tv.ui.i18n.localizedSecondaryName
import com.tvappstore.tv.ui.i18n.localizedSummary
import com.tvappstore.tv.ui.theme.LocalIsDarkTheme
import com.tvappstore.tv.ui.theme.TvColors
import java.util.Locale

@Composable
fun AppDetailScreen(
    app: AppEntry,
    relatedApps: List<AppEntry> = emptyList(),
    onRelatedAppClick: (String) -> Unit = {},
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val basePalette = remember(app.id, language) { TvArtwork.paletteFor(app, language) }
    val appContext = LocalContext.current
    var sampledPalette by remember(app.id, app.media.icon) { mutableStateOf<com.tvappstore.tv.ui.ArtworkPalette?>(null) }

    LaunchedEffect(app.id, app.media.icon) {
        val iconUrl = app.media.icon
        if (iconUrl.isNullOrBlank()) {
            sampledPalette = null
            return@LaunchedEffect
        }
        runCatching {
            val request = ImageRequest.Builder(appContext)
                .data(iconUrl)
                .size(64, 64)
                .allowHardware(false)
                .build()
            val result = SingletonImageLoader.get(appContext).execute(request)
            if (result is SuccessResult) {
                val bitmap = result.image.toBitmap()
                sampledPalette = withContext(Dispatchers.Default) {
                    TvArtwork.extractPaletteFromBitmap(bitmap, basePalette)
                }
            }
        }
    }

    val targetPalette = sampledPalette ?: basePalette
    val animatedAccent by animateColorAsState(
        targetValue = targetPalette.accentGlow,
        animationSpec = tween(durationMillis = 480),
        label = "detailAccentColor",
    )
    val animatedStart by animateColorAsState(
        targetValue = targetPalette.start,
        animationSpec = tween(durationMillis = 480),
        label = "detailStartColor",
    )
    val palette = targetPalette.copy(
        start = animatedStart,
        accentGlow = animatedAccent,
    )

    val latestRelease = app.releases.firstOrNull()

    // --- Install / launch flow (Apple TV style: GET pill -> progress ring -> Open / Update / Uninstall) ---
    val tvApplication = remember(appContext) { appContext.applicationContext as? TvAppStoreApp }
    val installController = tvApplication?.installController
    val emptyInstalled = remember { flowOf<Map<String, com.tvappstore.tv.install.InstalledAppInfo?>>(emptyMap()) }
    val installedByPackage by (installController?.installed ?: emptyInstalled)
        .collectAsState(initial = emptyMap())
    val installSessions by (installController?.sessions ?: flowOf(emptyMap()))
        .collectAsState(initial = emptyMap())
    val resolvedPackages by (installController?.resolvedPackages ?: flowOf(emptyMap()))
        .collectAsState(initial = emptyMap())
    val downloadTasks by (tvApplication?.downloadEngine?.tasks ?: flowOf(emptyMap()))
        .collectAsState(initial = emptyMap())
    val installTarget = remember(app.releases, installController) { installController?.targetRelease(app) }
    val installAsset = remember(installTarget) { installTarget?.let { AbiSelector.selectBestApk(it.assets) } }
    val installTaskId = remember(app.id) { AppInstallController.taskId(app.id) }
    val downloadTask = downloadTasks[installTaskId]
    val installSession = installSessions[app.id]
    // Use the package read from the downloaded APK when known (usually == catalog packageName).
    val effectivePackage = resolvedPackages[app.id] ?: app.packageName
    val installedInfo = installedByPackage[effectivePackage]
    val isInstalled = installedInfo != null
    val updateAvailable = installedInfo != null && installTarget != null &&
        AppVersionComparator.isUpdateAvailable(installTarget, installedInfo)
    var actionMessage by remember(app.id) { mutableStateOf<String?>(null) }

    // Size and checksum describe the variant selected for this TV (not just the first asset).
    val firstAsset = installAsset ?: latestRelease?.assets?.firstOrNull()
    val sourcesLabel = remember(app.sources, language) {
        if (app.sources.isEmpty()) strings.detailDemoSource
        else app.sources.joinToString(" / ") { source ->
            when (source.type.lowercase(Locale.US)) {
                "github" -> "GitHub"
                "fdroid", "f-droid" -> "F-Droid"
                "official_website" -> if (language.code == "zh") "官网" else "Official Site"
                else -> source.type
            }
        }
    }
    val starsLabel = remember(app.popularity.stars) {
        val s = app.popularity.stars
        when {
            s == null -> "—"
            s >= 1000 -> String.format(Locale.US, "%.1fk", s / 1000.0)
            else -> "$s"
        }
    }
    val downloadsLabel = remember(app.popularity.downloads) {
        val d = app.popularity.downloads
        when {
            d == null -> "—"
            d >= 1_000_000 -> String.format(Locale.US, "%.1fM", d / 1_000_000.0)
            d >= 1000 -> String.format(Locale.US, "%.1fk", d / 1000.0)
            else -> "$d"
        }
    }
    val sizeLabel = remember(firstAsset?.sizeBytes) {
        val bytes = firstAsset?.sizeBytes
        if (bytes == null || bytes <= 0L) "—"
        else String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }

    val sha256Label = remember(firstAsset?.sha256, language) {
        if (firstAsset?.sha256.isNullOrBlank()) strings.detailShaMissing else strings.detailShaProvided
    }
    // "最近更新" is the publish time of the latest release package, not the repo's push time.
    val latestReleasePublishedAt = latestRelease?.publishedAt ?: app.updatedAt
    val updatedDate = remember(latestReleasePublishedAt) {
        latestReleasePublishedAt?.take(10) ?: "—"
    }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var viewerDirection by remember { mutableIntStateOf(1) }
    var qrPayload by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var allPermissionsVisible by remember { mutableStateOf(false) }

    // Coming back from the system installer / unknown-sources settings refreshes the installed
    // state and continues an install that was waiting for permission.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, app.id) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                installController?.onAppResumed(app)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(app.id, app.packageName, effectivePackage) {
        installController?.refreshInstalledForApp(app)
    }

    val downloadStatus = downloadTask?.status
    val sessionPhase = installSession?.phase
    val isDownloading = downloadStatus == DownloadStatus.QUEUED || downloadStatus == DownloadStatus.DOWNLOADING
    val isPaused = downloadStatus == DownloadStatus.PAUSED
    val isVerifying = downloadStatus == DownloadStatus.VERIFYING
    val isWritingSession = sessionPhase == InstallSessionPhase.PREPARING
    val isAwaitingConfirm = sessionPhase == InstallSessionPhase.AWAITING_CONFIRM
    val isAwaitingPermission = sessionPhase == InstallSessionPhase.AWAITING_PERMISSION
    val isAwaitingSystemInstaller = sessionPhase == InstallSessionPhase.AWAITING_SYSTEM_INSTALLER
    val installFailed = sessionPhase == InstallSessionPhase.FAILED
    val downloadFailed = downloadStatus == DownloadStatus.FAILED

    val knownTotal = downloadTask?.totalBytes ?: installAsset?.sizeBytes
    val hasKnownTotal = knownTotal != null && knownTotal > 0L
    val downloadedBytes = downloadTask?.downloadedBytes ?: 0L
    val progressFraction = if (knownTotal != null && knownTotal > 0L) {
        (downloadedBytes.toFloat() / knownTotal.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val progressPercent = (progressFraction * 100f).toInt().coerceIn(0, 100)
    val sessionProgress = installSession?.writeProgress
    val sessionPercent = ((sessionProgress ?: 0f) * 100f).toInt().coerceIn(0, 100)

    // The pill that represents the download/verify/install pipeline, if one is running or failed.
    val flowPill: FlowPill? = when {
        isDownloading -> FlowPill(
            label = if (hasKnownTotal) "${strings.installDownloading} $progressPercent%" else strings.installDownloading,
            progress = if (hasKnownTotal) progressFraction else null,
            indeterminate = !hasKnownTotal,
            enabled = true,
            onClick = {
                actionMessage = null
                installController?.pause(app.id)
            },
        )
        isPaused -> FlowPill(
            label = if (hasKnownTotal) "${strings.installPaused} $progressPercent%" else strings.installPaused,
            progress = if (hasKnownTotal) progressFraction else null,
            indeterminate = !hasKnownTotal,
            enabled = true,
            onClick = {
                actionMessage = null
                installController?.resume(app)
            },
        )
        isVerifying -> FlowPill(
            label = strings.installVerifying,
            progress = null,
            indeterminate = true,
            enabled = true,
            onClick = { actionMessage = null },
        )
        isWritingSession -> FlowPill(
            label = "${strings.installInstalling} $sessionPercent%",
            progress = sessionProgress ?: 0f,
            indeterminate = false,
            enabled = true,
            onClick = { actionMessage = null },
        )
        isAwaitingConfirm -> FlowPill(
            label = strings.installAwaitingConfirm,
            progress = null,
            indeterminate = true,
            enabled = true,
            onClick = { actionMessage = null },
        )
        isAwaitingPermission -> FlowPill(
            label = strings.installAwaitingPermission,
            progress = null,
            indeterminate = false,
            enabled = true,
            onClick = {
                actionMessage = null
                installController?.retryInstall(app)
            },
        )
        isAwaitingSystemInstaller -> FlowPill(
            label = strings.installAwaitingSystemInstaller,
            progress = null,
            indeterminate = true,
            enabled = true,
            onClick = {
                actionMessage = null
                installController?.retryInstall(app)
            },
        )
        downloadFailed || installFailed -> FlowPill(
            label = strings.actionRetry,
            progress = null,
            indeterminate = false,
            enabled = true,
            onClick = {
                actionMessage = null
                installController?.retryInstall(app)
            },
        )
        else -> null
    }

    val canInstall = installTarget != null && installController != null
    // Installed: "Open" is always the primary pill and the pipeline pill becomes the second one
    // (Update / progress / Retry / permission). Not installed: the pipeline pill is the primary,
    // and an idle "Get" pill takes its place.
    val primaryPill: FlowPill
    val secondaryPill: FlowPill?
    if (isInstalled) {
        primaryPill = FlowPill(
            label = strings.actionOpen,
            progress = null,
            indeterminate = false,
            enabled = true,
            onClick = {
                actionMessage = null
                val opened = installController?.openApp(effectivePackage) ?: false
                if (!opened) actionMessage = strings.installOpenFailed
            },
        )
        secondaryPill = when {
            flowPill != null -> flowPill
            updateAvailable -> FlowPill(
                label = strings.actionUpdate,
                progress = null,
                indeterminate = false,
                enabled = canInstall,
                onClick = {
                    actionMessage = null
                    installController?.startInstall(app)
                },
            )
            else -> FlowPill(
                label = strings.actionUninstall,
                progress = null,
                indeterminate = false,
                enabled = true,
                onClick = {
                    actionMessage = null
                    installController?.uninstallApp(effectivePackage)
                },
            )
        }
    } else {
        primaryPill = flowPill ?: FlowPill(
            label = if (canInstall) strings.getButton else strings.detailNoApk,
            progress = null,
            indeterminate = false,
            enabled = canInstall,
            onClick = {
                actionMessage = null
                installController?.startInstall(app)
            },
        )
        secondaryPill = null
    }

    val romFamily = installController?.romProfile?.family
    val installMessage: String? = when {
        isAwaitingPermission -> strings.installPermissionHint
        isAwaitingSystemInstaller -> when (romFamily) {
            TvRomFamily.HUAWEI -> strings.installHintHuawei
            TvRomFamily.YUNOS -> strings.installHintYunos
            TvRomFamily.TCL -> strings.installHintTcl
            TvRomFamily.SKYWORTH -> strings.installHintSkyworth
            else -> strings.installHintSystemInstaller
        }
        installFailed -> when (installSession?.error) {
            InstallError.FILE_MISSING -> strings.installErrorFileMissing
            InstallError.PREPARE_FAILED -> strings.installErrorPreparing
            InstallError.CANCELLED -> strings.installErrorCancelled
            InstallError.BLOCKED -> when (romFamily) {
                TvRomFamily.HUAWEI -> strings.installErrorBlockedHuawei
                TvRomFamily.YUNOS -> strings.installErrorBlockedYunos
                TvRomFamily.TCL -> strings.installErrorBlockedTcl
                else -> strings.installErrorBlocked
            }
            InstallError.CONFLICT -> strings.installErrorConflict
            InstallError.STORAGE -> strings.installErrorStorage
            InstallError.INCOMPATIBLE -> strings.installErrorIncompatible
            InstallError.INVALID -> strings.installErrorInvalid
            InstallError.SYSTEM_UNRESPONSIVE -> strings.installErrorSystemUnresponsive
            InstallError.INSTALLER_UNAVAILABLE -> strings.installErrorInstallerUnavailable
            else -> strings.installErrorFailed
        }
        downloadFailed -> {
            val reason = downloadTask?.errorMessage?.trim()?.takeIf { it.isNotEmpty() && it.length <= 60 && '/' !in it }
            if (reason != null) strings.updateDownloadFailedWithReason(reason) else strings.downloadFailed
        }
        else -> actionMessage
    }

    // Several raw permissions can share one friendly label (e.g. READ_MEDIA_VIDEO and
    // READ_EXTERNAL_STORAGE both become the same "Read local files" label), so collapse them by title.
    // Sensitive ones are listed first; the rest fill the remaining slots so the card never
    // collapses to a single line. Anything beyond 6 entries moves into the "More" popup.
    val permissionEntries = remember(app.permissions, language) {
        val seen = mutableSetOf<String>()
        app.permissions.mapNotNull { raw ->
            val (title, desc) = CompatibilityLabels.friendlyPermission(raw, language)
            if (title.isBlank() || !seen.add(title)) {
                null
            } else {
                PermissionEntry(
                    title = title,
                    description = desc,
                    sensitive = CompatibilityLabels.isSensitivePermission(raw),
                )
            }
        }.sortedBy { if (it.sensitive) 0 else 1 }
    }
    val highlightedPermissions = permissionEntries.take(MAX_VISIBLE_PERMISSIONS)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Background),
    ) {
        // Full-bleed Apple TV ambient glow backdrop
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            palette.accentGlow.copy(alpha = 0.34f),
                            palette.start.copy(alpha = 0.16f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )

        // Compose only what is on screen: the detail page has several heavy below-the-fold
        // sections (description, permissions, spec table, related shelf), and composing all of
        // them eagerly on entry made the push transition janky on TV hardware.
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 56.dp),
        ) {
            // Minimal top bar: only Back pill on left, category label on right
            item(key = "detail_topbar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 56.dp, vertical = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TvBackButton(
                    onClick = onBack,
                    ambientTint = palette.accentGlow,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = palette.categoryLabel,
                    color = TvColors.OnSurfaceMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            }

            // 1. Apple TV App Store split hero lockup (no favorite button)
            item(key = "detail_hero") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 56.dp)
                    .padding(top = 8.dp, bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(palette.accentGlow),
                        )
                        Text(
                            text = palette.categoryLabel,
                            color = TvColors.OnSurfaceSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        text = app.localizedName(language),
                        color = TvColors.OnSurface,
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = listOfNotNull(app.developer, app.localizedSecondaryName(language)).joinToString("  ·  "),
                        color = TvColors.OnSurfaceMuted,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = app.localizedSummary(language),
                        color = TvColors.OnSurfaceSecondary,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TvActionPillButton(
                                label = primaryPill.label,
                                primary = primaryPill.enabled,
                                enabled = primaryPill.enabled,
                                ambientTint = palette.accentGlow,
                                progress = primaryPill.progress,
                                indeterminate = primaryPill.indeterminate,
                                onClick = primaryPill.onClick,
                            )
                            if (secondaryPill != null) {
                                TvActionPillButton(
                                    label = secondaryPill.label,
                                    primary = false,
                                    enabled = secondaryPill.enabled,
                                    ambientTint = palette.accentGlow,
                                    progress = secondaryPill.progress,
                                    indeterminate = secondaryPill.indeterminate,
                                    onClick = secondaryPill.onClick,
                                )
                            }
                            if (app.license != null) {
                                Text(
                                    text = strings.detailLicenseLine(app.license.orEmpty()),
                                    color = TvColors.OnSurfaceMuted,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                        if (installMessage != null) {
                            Text(
                                text = installMessage,
                                color = TvColors.CompatWarn,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 560.dp),
                            )
                        }
                    }
                }

                // Right large squircle app icon with soft ambient glow
                Box(
                    modifier = Modifier
                        .shadow(
                            elevation = 28.dp,
                            shape = RoundedCornerShape(36.dp),
                            ambientColor = palette.accentGlow,
                            spotColor = palette.accentGlow,
                        ),
                ) {
                    TvAppIconTile(
                        app = app,
                        size = 176.dp,
                        cornerRadius = 36.dp,
                    )
                }
            }
            }

            // 2. Apple TV App Store horizontal stats ribbon (hairline dividers, real fields only)
            item(key = "detail_stats") {
            Column(modifier = Modifier.padding(horizontal = 56.dp)) {
                HairlineDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatRibbonItem(
                        label = strings.statGithubStars,
                        value = starsLabel,
                        sub = if (app.popularity.stars != null) strings.statStarsSub else strings.statNoData,
                        modifier = Modifier.weight(1f),
                    )
                    VerticalHairline()
                    StatRibbonItem(
                        label = strings.statDownloads,
                        value = downloadsLabel,
                        sub = if (app.popularity.downloads != null) strings.statDownloadsSub else strings.statNoData,
                        modifier = Modifier.weight(1f),
                    )
                    VerticalHairline()
                    StatRibbonItem(
                        label = strings.statCategory,
                        value = palette.categoryLabel,
                        sub = app.developer ?: strings.statOpenSourceProject,
                        modifier = Modifier.weight(1f),
                    )
                    VerticalHairline()
                    StatRibbonItem(
                        label = strings.statPackage,
                        value = sizeLabel,
                        sub = latestRelease?.versionName ?: app.versionName ?: strings.statNoRelease,
                        modifier = Modifier.weight(1f),
                    )
                    VerticalHairline()
                    StatRibbonItem(
                        label = strings.statVersion,
                        value = app.versionName ?: latestRelease?.versionName ?: strings.statNoRelease,
                        sub = sourcesLabel,
                        modifier = Modifier.weight(1f),
                    )
                    VerticalHairline()
                    StatRibbonItem(
                        label = strings.statLastUpdated,
                        value = updatedDate,
                        sub = if (latestReleasePublishedAt != null) strings.statUpdatedSub else strings.statNoRecord,
                        valueFontSize = 18.sp,
                        modifier = Modifier.weight(1f),
                    )
                }
                HairlineDivider()
            }
            }

            // 3. Preview / Screenshots section (edge-to-edge LazyRow with focus breathing room)
            // The title and the actual screenshot row are separate lazy items so the row and
            // its Coil image requests stay deferred while only the heading is near the fold.
            item(key = "detail_preview_title") {
            Spacer(modifier = Modifier.height(28.dp))
            Text(
                text = strings.previewTitle,
                color = TvColors.OnSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 56.dp),
            )
            }
            item(key = "detail_preview_content") {
            Spacer(modifier = Modifier.height(12.dp))
                if (app.media.screenshots.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 56.dp)
                            .height(110.dp)
                            .tvGlassPlate(
                                shape = RoundedCornerShape(16.dp),
                                ambientTint = palette.accentGlow,
                                baseColor = TvColors.GlassCardBase,
                                baseAlpha = TvColors.GlassCardAlpha,
                                tintStrength = 0.06f,
                                borderWidth = 0.75.dp,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = strings.noScreenshots,
                            color = TvColors.OnSurfaceMuted,
                            fontSize = 14.sp,
                        )
                    }
                } else {
                    val context = LocalContext.current
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        contentPadding = PaddingValues(horizontal = 56.dp, vertical = 12.dp),
                    ) {
                        itemsIndexed(app.media.screenshots, key = { _, it -> it.url }) { index, shot ->
                            val darkTheme = LocalIsDarkTheme.current
                            var shotFocused by remember { mutableStateOf(false) }
                            val shotShape = RoundedCornerShape(16.dp)
                            Box(
                                modifier = Modifier
                                    .width(340.dp)
                                    .height(192.dp)
                                    .graphicsLayer {
                                        val s = if (shotFocused) (if (darkTheme) 1.04f else 1.055f) else 1f
                                        scaleX = s
                                        scaleY = s
                                        val elevationPx = if (shotFocused && !darkTheme) 20.dp.toPx() else 0f
                                        if (elevationPx > 0.5f) {
                                            shadowElevation = elevationPx
                                            shape = shotShape
                                            ambientShadowColor = Color.Black
                                            spotShadowColor = Color.Black
                                        } else {
                                            shadowElevation = 0f
                                        }
                                    }
                                    .tvLightFocusHalo(
                                        focused = shotFocused,
                                        cornerRadius = 16.dp,
                                        ringColor = TvColors.SolidFocusBg,
                                        enabled = !darkTheme,
                                        gap = 3.dp,
                                        strokeWidth = 3.5.dp,
                                    )
                                    .clip(shotShape)
                                    .background(Color(0xFF16181F))
                                    .border(
                                        width = if (shotFocused) 2.dp else 0.75.dp,
                                        color = if (shotFocused) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.12f),
                                        shape = shotShape,
                                    )
                                    .onFocusChanged { shotFocused = it.isFocused }
                                    .focusable()
                                    .clickable {
                                        viewerDirection = 1
                                        viewerIndex = index
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                AsyncImage(
                                    model = remember(shot.url) {
                                        ImageRequest.Builder(context)
                                            .data(shot.url)
                                            .crossfade(true)
                                            .build()
                                    },
                                    contentDescription = strings.screenshotContentDescription(app.localizedName(language)),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }

            // 4. Two-column Description & Compatibility Evidence (Apple TV reading layout)
            item(key = "detail_about") {
            Spacer(modifier = Modifier.height(28.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 56.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.Top,
            ) {
                val repoLink = app.sources.firstOrNull()?.url
                Column(
                    modifier = Modifier.weight(1.2f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = strings.introTitle,
                            color = TvColors.OnSurface,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (!repoLink.isNullOrBlank()) {
                            TvInfoIconButton(
                                size = 22.dp,
                                onClick = {
                                    qrPayload = Triple(
                                        strings.qrSourceTitle,
                                        strings.qrSourceSubtitle(app.localizedName(language)),
                                        repoLink,
                                    )
                                },
                            )
                        }
                    }
                    Text(
                        text = app.localizedDescription(language).ifBlank { app.localizedSummary(language) },
                        color = TvColors.OnSurfaceSecondary,
                        fontSize = 15.sp,
                        lineHeight = 24.sp,
                    )
                }



                Column(
                    modifier = Modifier
                        .weight(1f)
                        .tvGlassPlate(
                            shape = RoundedCornerShape(18.dp),
                            ambientTint = palette.accentGlow,
                            baseColor = TvColors.GlassCardBase,
                            baseAlpha = TvColors.GlassCardAlpha,
                            tintStrength = 0.08f,
                            borderWidth = 0.75.dp,
                        )
                        .padding(horizontal = 22.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = strings.permissionTitle,
                        color = TvColors.OnSurface,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (permissionEntries.isEmpty()) {
                        Text(
                            text = strings.permissionEmpty,
                            color = TvColors.OnSurfaceMuted,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )
                    } else {
                        if (highlightedPermissions.isEmpty()) {
                            Text(
                                text = strings.permissionNoSensitive,
                                color = TvColors.OnSurfaceMuted,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                            )
                        } else {
                            highlightedPermissions.forEach { entry ->
                                PermissionRow(
                                    title = entry.title,
                                    description = entry.description,
                                    accent = palette.accentGlow,
                                )
                            }
                        }
                        // Long permission lists hijack D-pad focus, so the full list is a
                        // popup reached through this one focusable pill instead.
                        if (permissionEntries.size > highlightedPermissions.size) {
                            TvPillButton(
                                label = strings.permissionMore,
                                compact = true,
                                ambientTint = palette.accentGlow,
                                onClick = { allPermissionsVisible = true },
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
            }

            }

            // 5. Apple TV App Store information specification table (strictly acquirable catalog fields)
            item(key = "detail_specs") {
            Spacer(modifier = Modifier.height(30.dp))
            Column(
                modifier = Modifier.padding(horizontal = 56.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = strings.infoTitle,
                    color = TvColors.OnSurface,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(36.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        InfoSpecRow(strings.infoDeveloper, app.developer ?: strings.infoUnknown)
                        InfoSpecRow(strings.infoPackage, app.packageName)
                        InfoSpecRow(strings.infoCategory, palette.categoryLabel)
                        InfoSpecRow(strings.infoLicense, app.license ?: strings.statUndeclared)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        InfoSpecRow(strings.infoLatestVersion, latestRelease?.versionName ?: app.versionName ?: strings.statNoRelease)
                        InfoSpecRow(strings.infoSha, sha256Label)
                        InfoSpecRow(strings.infoUpdated, updatedDate)
                        InfoSpecRow(strings.infoSources, sourcesLabel)
                    }
                }
            }
            }

            // 6. Related apps shelf
            if (relatedApps.isNotEmpty()) {
                item(key = "detail_related") {
                val relatedItems = remember(relatedApps) { relatedApps.take(8) }
                val relatedListState = rememberLazyListState()
                val relatedFocusRequesters = remember(relatedItems) { relatedItems.map { FocusRequester() } }
                val relatedScope = rememberCoroutineScope()
                // The card opened from this shelf is saved so that returning from the next
                // detail page focuses it again instead of bouncing to the first card.
                var openedRelatedId by rememberSaveable(app.id) { mutableStateOf<String?>(null) }
                var relatedNavigatingAway by remember(app.id) { mutableStateOf(false) }
                // -1 means focus is outside the shelf; otherwise it is the focused card index.
                var relatedFocusedIndex by remember(app.id) { mutableIntStateOf(-1) }
                var relatedRedirecting by remember(app.id) { mutableStateOf(openedRelatedId != null) }
                var relatedFocusLeaveJob by remember(app.id) { mutableStateOf<Job?>(null) }
                LaunchedEffect(openedRelatedId, relatedItems) {
                    if (relatedNavigatingAway) return@LaunchedEffect
                    val targetId = openedRelatedId ?: return@LaunchedEffect
                    val index = relatedItems.indexOfFirst { it.id == targetId }
                    if (index < 0) {
                        openedRelatedId = null
                        return@LaunchedEffect
                    }
                    relatedRedirecting = true
                    relatedFocusedIndex = index
                    // The shelf state is restored from the back stack, so the card is
                    // normally already on screen. Only scroll when it is not composed;
                    // scrolling a visible card to the left edge makes the row jump.
                    val visible = relatedListState.layoutInfo.visibleItemsInfo.any { it.index == index }
                    if (!visible) {
                        runCatching { relatedListState.scrollToItem(index) }
                    }
                    var restored = false
                    val req = relatedFocusRequesters[index]
                    for (attempt in 0 until 30) {
                        withFrameNanos { }
                        if (runCatching { req.requestFocus() }.isSuccess) {
                            restored = true
                            break
                        }
                        delay(16)
                    }
                    if (!restored) relatedFocusedIndex = -1
                    relatedRedirecting = false
                    openedRelatedId = null
                }
                Spacer(modifier = Modifier.height(34.dp))
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = strings.moreAppsTitle,
                        color = TvColors.OnSurface,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 56.dp),
                    )
                    LazyRow(
                        state = relatedListState,
                        contentPadding = PaddingValues(horizontal = 56.dp),
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                    ) {
                        itemsIndexed(relatedItems, key = { _, rel -> "rel_${rel.id}" }) { index, rel ->
                            TvIconShelfCard(
                                app = rel,
                                onClick = {
                                    relatedNavigatingAway = true
                                    openedRelatedId = rel.id
                                    relatedFocusedIndex = index
                                    onRelatedAppClick(rel.id)
                                },
                                modifier = Modifier
                                    .trackedFocusRequester(relatedFocusRequesters[index])
                                    .onFocusChanged { state ->
                                        if (state.isFocused) {
                                            val previous = relatedFocusedIndex
                                            relatedFocusLeaveJob?.cancel()
                                            relatedFocusLeaveJob = null
                                            relatedFocusedIndex = index
                                            if (index == 0) {
                                                relatedRedirecting = false
                                            } else if (
                                                previous == -1 && !relatedRedirecting &&
                                                openedRelatedId == null
                                            ) {
                                                // Entering the shelf from outside: geometric D-pad search picks
                                                // the card nearest the previous focus (often a middle card).
                                                // Always land on the first card instead.
                                                relatedRedirecting = true
                                                val fromIndex = index
                                                relatedScope.launch {
                                                    withFrameNanos { }
                                                    if (relatedFocusedIndex != fromIndex) {
                                                        relatedRedirecting = false
                                                        return@launch
                                                    }
                                                    if (relatedListState.firstVisibleItemIndex != 0 ||
                                                        relatedListState.firstVisibleItemScrollOffset != 0
                                                    ) {
                                                        relatedListState.scrollToItem(0)
                                                        withFrameNanos { }
                                                    }
                                                    if (relatedFocusedIndex != fromIndex) {
                                                        relatedRedirecting = false
                                                        return@launch
                                                    }
                                                    if (runCatching { relatedFocusRequesters[0].requestFocus() }.isFailure) {
                                                        relatedRedirecting = false
                                                    }
                                                }
                                            }
                                        } else if (relatedFocusedIndex == index) {
                                            // Defer clearing so left/right moves inside the shelf do not
                                            // count as a fresh entry and bounce back to the first card.
                                            relatedFocusLeaveJob?.cancel()
                                            relatedFocusLeaveJob = relatedScope.launch {
                                                yield()
                                                if (relatedFocusedIndex == index) {
                                                    relatedFocusedIndex = -1
                                                    relatedRedirecting = false
                                                }
                                            }
                                        }
                                    },
                            )
                        }
                    }
                }
                }
            }
        }

        // QR code popup modal for links that cannot be browsed directly on TV
        val activeQr = qrPayload

        if (activeQr != null) {
            TvQrCodeModal(
                title = activeQr.first,
                subtitle = activeQr.second,
                url = activeQr.third,
                accentTint = palette.accentGlow,
                onDismiss = { qrPayload = null },
            )
        }

        if (allPermissionsVisible) {
            TvPermissionListModal(
                appName = app.localizedName(language),
                entries = permissionEntries,
                accentTint = palette.accentGlow,
                onDismiss = { allPermissionsVisible = false },
            )
        }

        // Full-screen screenshot lightbox viewer (supports D-pad Left / Right switching)
        val activeShotIdx = viewerIndex
        if (activeShotIdx != null && app.media.screenshots.isNotEmpty()) {
            val shots = app.media.screenshots
            val safeIdx = activeShotIdx.coerceIn(0, shots.lastIndex)
            val currentShot = shots[safeIdx]
            val focusRequester = remember { FocusRequester() }
            val viewerContext = LocalContext.current

            // Extract dominant palette from the currently viewed large screenshot
            var shotPalette by remember(app.id) { mutableStateOf(palette) }
            LaunchedEffect(currentShot.url) {
                runCatching {
                    val request = ImageRequest.Builder(viewerContext)
                        .data(currentShot.url)
                        .size(96, 96)
                        .allowHardware(false)
                        .build()
                    val result = SingletonImageLoader.get(viewerContext).execute(request)
                    if (result is SuccessResult) {
                        val bitmap = result.image.toBitmap()
                        shotPalette = withContext(Dispatchers.Default) {
                            TvArtwork.extractPaletteFromBitmap(bitmap, basePalette)
                        }
                    }
                }
            }

            val viewerAccent by animateColorAsState(
                targetValue = shotPalette.accentGlow,
                animationSpec = tween(durationMillis = 420),
                label = "viewerAccentColor",
            )
            val viewerStart by animateColorAsState(
                targetValue = shotPalette.start,
                animationSpec = tween(durationMillis = 420),
                label = "viewerStartColor",
            )

            BackHandler { viewerIndex = null }
            LaunchedEffect(Unit) {
                focusRequester.requestFocus()
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0A0B0F))
                    .focusRequester(focusRequester)
                    .focusable()
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown) {
                            when (event.key) {
                                Key.DirectionRight -> {
                                    if (shots.size > 1) {
                                        viewerDirection = 1
                                        viewerIndex = (safeIdx + 1) % shots.size
                                    }
                                    true
                                }
                                Key.DirectionLeft -> {
                                    if (shots.size > 1) {
                                        viewerDirection = -1
                                        viewerIndex = (safeIdx - 1 + shots.size) % shots.size
                                    }
                                    true
                                }
                                Key.Back, Key.Escape, Key.DirectionCenter, Key.Enter -> {
                                    viewerIndex = null
                                    true
                                }
                                else -> false
                            }
                        } else {
                            false
                        }
                    }
                    .clickable { viewerIndex = null },
            ) {
                // Full-bleed Gaussian-blurred copy of the current screenshot
                AsyncImage(
                    model = remember(currentShot.url) {
                        ImageRequest.Builder(viewerContext)
                            .data(currentShot.url)
                            .crossfade(true)
                            .build()
                    },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.24f
                            scaleY = 1.24f
                            alpha = 0.62f
                        }
                        .backdropBlurIfSupported(radiusPx = 110f),
                )

                // Dominant-color tinted atmospheric scrim derived from the current large image
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    viewerAccent.copy(alpha = 0.34f),
                                    viewerStart.copy(alpha = 0.60f),
                                    Color.Black.copy(alpha = 0.72f),
                                ),
                                radius = 1200f,
                            ),
                        ),
                )

                AnimatedContent(
                    targetState = safeIdx,
                    transitionSpec = {
                        val enterOffset = if (viewerDirection >= 0) { full: Int -> full / 5 } else { full: Int -> -full / 5 }
                        val exitOffset = if (viewerDirection >= 0) { full: Int -> -full / 5 } else { full: Int -> full / 5 }
                        (slideInHorizontally(
                            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                            initialOffsetX = enterOffset,
                        ) + fadeIn(animationSpec = tween(durationMillis = 280))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                                targetOffsetX = exitOffset,
                            ) + fadeOut(animationSpec = tween(durationMillis = 220)))
                    },
                    label = "screenshotLightboxTransition",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 64.dp, vertical = 72.dp),
                ) { idx ->
                    val shot = shots[idx]
                    var imageLoading by remember(shot.url) { mutableStateOf(true) }
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val w = shot.width
                        val h = shot.height
                        val imageShape = RoundedCornerShape(20.dp)
                        val imageModifier = if (w != null && h != null && w > 0 && h > 0) {
                            Modifier
                                .aspectRatio(w.toFloat() / h.toFloat())
                                .clip(imageShape)
                        } else {
                            Modifier.clip(imageShape)
                        }
                        AsyncImage(
                            model = remember(shot.url) {
                                ImageRequest.Builder(viewerContext)
                                    .data(shot.url)
                                    .crossfade(true)
                                    .build()
                            },
                            contentDescription = strings.previewContentDescription(app.localizedName(language), idx + 1),
                            contentScale = ContentScale.Fit,
                            onLoading = { imageLoading = true },
                            onSuccess = { imageLoading = false },
                            onError = { imageLoading = false },
                            modifier = imageModifier,
                        )
                        if (imageLoading) {
                            Box(
                                modifier = Modifier
                                    .size(88.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.42f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(36.dp),
                                )
                            }
                        }
                    }
                }

                // Top header: app name & counter
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 56.dp, vertical = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = app.localizedName(language),
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "${safeIdx + 1} / ${shots.size}",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                // Bottom hint
                Text(
                    text = if (shots.size > 1) strings.lightboxHintMulti else strings.lightboxHintSingle,
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 13.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 24.dp),
                )
            }
        }
    }
}

private data class FlowPill(
    val label: String,
    val progress: Float?,
    val indeterminate: Boolean,
    val enabled: Boolean,
    val onClick: () -> Unit,
)

@Composable
private fun StatRibbonItem(
    label: String,
    value: String,
    sub: String,
    valueColor: Color = TvColors.OnSurface,
    accentTint: Color = Color(0xFF0A84FF),
    valueFontSize: TextUnit = 21.sp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val interactiveModifier = if (onClick != null) {
        Modifier
            .graphicsLayer {
                val s = if (focused) 1.04f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(RoundedCornerShape(14.dp))
            .background(if (focused) TvColors.FocusFill else Color.Transparent)
            .border(
                width = if (focused) 1.5.dp else 0.dp,
                color = if (focused) TvColors.FocusRing.copy(alpha = 0.88f) else Color.Transparent,
                shape = RoundedCornerShape(14.dp),
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .then(interactiveModifier)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            color = if (focused) TvColors.OnSurface else TvColors.OnSurfaceSubtle,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = valueFontSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = sub,
            color = if (focused) TvColors.OnSurfaceSecondary else TvColors.OnSurfaceMuted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun InfoSpecRow(label: String, value: String) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = TvColors.OnSurfaceMuted,
                fontSize = 13.sp,
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = value,
                color = TvColors.OnSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HairlineDivider()
    }
}

@Composable
private fun HairlineDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(TvColors.Divider),
    )
}

@Composable
private fun VerticalHairline() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(44.dp)
            .background(TvColors.Divider),
    )
}

/** How many permissions the detail card lists before the rest moves into the "More" popup. */
private const val MAX_VISIBLE_PERMISSIONS = 6

private data class PermissionEntry(
    val title: String,
    val description: String,
    val sensitive: Boolean,
)

/** One permission bullet used by both the detail card and the full-list popup. */
@Composable
private fun PermissionRow(title: String, description: String, accent: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(accent),
        )
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                color = TvColors.OnSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = description,
                color = TvColors.OnSurfaceMuted,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
    }
}

/**
 * Full permission list in a two-column layout. The overlay itself owns focus and scrolls
 * with D-pad Up / Down, so a long list can be read completely instead of yanking focus away.
 */
@Composable
private fun TvPermissionListModal(
    appName: String,
    entries: List<PermissionEntry>,
    accentTint: Color,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val focusRequester = remember { FocusRequester() }

    BackHandler(onBack = onDismiss)
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Scrim)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                when {
                    event.type != KeyEventType.KeyDown -> false
                    else -> when (event.key) {
                        Key.Back, Key.Escape, Key.DirectionCenter, Key.Enter -> {
                            onDismiss()
                            true
                        }
                        Key.DirectionDown -> {
                            if (scrollState.value < scrollState.maxValue) {
                                scope.launch { scrollState.animateScrollBy(160f) }
                            }
                            true
                        }
                        Key.DirectionUp -> {
                            if (scrollState.value > 0) {
                                scope.launch { scrollState.animateScrollBy(-160f) }
                            }
                            true
                        }
                        else -> false
                    }
                }
            }
            // Equal margin on all four sides so the popup never hugs a screen edge.
            .padding(40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .tvGlassPlate(
                    shape = RoundedCornerShape(24.dp),
                    ambientTint = accentTint,
                    baseColor = TvColors.GlassModalBase,
                    baseAlpha = TvColors.GlassModalAlpha,
                    tintStrength = 0.05f,
                    borderWidth = 1.dp,
                    elevation = 24.dp,
                )
                .padding(30.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = strings.permissionTitle,
                        color = TvColors.OnSurface,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = strings.permissionCount(appName, entries.size),
                        color = TvColors.OnSurfaceMuted,
                        fontSize = 12.sp,
                    )
                }
                TvPillButton(
                    label = strings.closeButton,
                    compact = true,
                    ambientTint = accentTint,
                    onClick = onDismiss,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                entries.chunked(2).forEach { rowEntries ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(30.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        rowEntries.forEach { entry ->
                            Box(modifier = Modifier.weight(1f)) {
                                PermissionRow(
                                    title = entry.title,
                                    description = entry.description,
                                    accent = accentTint,
                                )
                            }
                        }
                        if (rowEntries.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            Text(
                text = strings.permissionFooterHint,
                color = TvColors.OnSurfaceMuted,
                fontSize = 12.sp,
            )
        }
    }
}
