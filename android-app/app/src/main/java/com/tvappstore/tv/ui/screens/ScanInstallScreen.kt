package com.tvappstore.tv.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.asImageBitmap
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
import com.tvappstore.tv.TvAppStoreApp
import com.tvappstore.tv.lan.LanInstallPhase
import com.tvappstore.tv.lan.LanInstallState
import com.tvappstore.tv.ui.components.TvBackButton
import com.tvappstore.tv.ui.components.TvPillButton
import com.tvappstore.tv.ui.components.generateQrBitmap
import com.tvappstore.tv.ui.components.tvGlassPlate
import com.tvappstore.tv.ui.i18n.LocalAppStrings
import com.tvappstore.tv.ui.theme.LocalIsDarkTheme
import com.tvappstore.tv.ui.theme.TvColors
import kotlinx.coroutines.launch
import java.util.Locale

private enum class LanServerUiState { STARTING, READY, FAILED_NO_NETWORK, FAILED }

private data class LanUiAction(
    val key: String,
    val label: String,
    val primary: Boolean,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ScanInstallScreen(
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val app = context.applicationContext as TvAppStoreApp
    val manager = app.lanInstallManager
    val scope = rememberCoroutineScope()
    val darkTheme = LocalIsDarkTheme.current

    val state by manager.state.collectAsState()
    val serverInfo by manager.serverInfo.collectAsState()
    val scanned by manager.scanned.collectAsState()
    var serverUi by remember { mutableStateOf(LanServerUiState.STARTING) }
    var resumeTick by remember { mutableIntStateOf(0) }

    val backFocus = remember { FocusRequester() }
    val firstActionFocus = remember { FocusRequester() }
    val secondActionFocus = remember { FocusRequester() }

    fun startServer() {
        serverUi = LanServerUiState.STARTING
        val info = manager.startServer()
        serverUi = when {
            info != null -> LanServerUiState.READY
            !manager.hasLocalNetwork() -> LanServerUiState.FAILED_NO_NETWORK
            else -> LanServerUiState.FAILED
        }
    }

    LaunchedEffect(Unit) {
        startServer()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                manager.onResume()
                resumeTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            manager.stopServer()
        }
    }

    val serverReady = serverUi == LanServerUiState.READY && serverInfo != null
    val phase = state.phase
    val info = serverInfo
    val serverFailed = serverUi == LanServerUiState.FAILED ||
        serverUi == LanServerUiState.FAILED_NO_NETWORK
    // Step 1 is deliberately just the QR code. The status page only appears after the
    // phone really opened the scanned page (or a push already arrived through the token).
    val qrStep = !scanned && phase == LanInstallPhase.IDLE

    // --- Derived status text -------------------------------------------------
    val phaseTitle: String
    val phaseDetail: String
    val phaseColor: Color
    when (serverUi) {
        LanServerUiState.STARTING -> {
            phaseTitle = strings.scanInstallServerStarting
            phaseDetail = ""
            phaseColor = TvColors.OnSurfaceMuted
        }
        LanServerUiState.FAILED_NO_NETWORK -> {
            phaseTitle = strings.scanInstallNoWifi
            phaseDetail = strings.scanInstallServerFailed
            phaseColor = TvColors.CompatBad
        }
        LanServerUiState.FAILED -> {
            phaseTitle = strings.scanInstallServerFailed
            phaseDetail = ""
            phaseColor = TvColors.CompatBad
        }
        LanServerUiState.READY -> {
            val message = manager.statusMessage(state, strings)
            when (phase) {
                LanInstallPhase.IDLE -> {
                    phaseTitle = strings.scanInstallWaitingPush
                    phaseDetail = ""
                    phaseColor = TvColors.OnSurface
                }
                LanInstallPhase.RECEIVING -> {
                    phaseTitle = strings.scanInstallReceiving
                    phaseDetail = ""
                    phaseColor = TvColors.OnSurface
                }
                LanInstallPhase.DOWNLOADING -> {
                    phaseTitle = strings.scanInstallDownloading
                    phaseDetail = ""
                    phaseColor = TvColors.OnSurface
                }
                LanInstallPhase.VERIFYING -> {
                    phaseTitle = strings.scanInstallVerifying
                    phaseDetail = ""
                    phaseColor = TvColors.OnSurface
                }
                LanInstallPhase.INSTALLING -> {
                    phaseTitle = message
                    phaseDetail = ""
                    phaseColor = TvColors.OnSurface
                }
                LanInstallPhase.SUCCESS -> {
                    phaseTitle = strings.scanInstallSuccess
                    phaseDetail = ""
                    phaseColor = TvColors.CompatGood
                }
                LanInstallPhase.FAILED -> {
                    phaseTitle = strings.scanInstallFailed
                    phaseDetail = message.takeIf { it != strings.scanInstallFailed }.orEmpty()
                    phaseColor = TvColors.CompatBad
                }
                LanInstallPhase.CANCELLED -> {
                    phaseTitle = strings.scanInstallCancelled
                    phaseDetail = ""
                    phaseColor = TvColors.OnSurfaceMuted
                }
            }
        }
    }

    val showProgress = serverReady && !qrStep && phase in setOf(
        LanInstallPhase.RECEIVING,
        LanInstallPhase.DOWNLOADING,
        LanInstallPhase.VERIFYING,
        LanInstallPhase.INSTALLING,
    )
    val indeterminate = showProgress && state.progress == null
    val rawProgress = when {
        state.progress != null -> state.progress!!.coerceIn(0f, 1f)
        phase == LanInstallPhase.SUCCESS -> 1f
        else -> 0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 240),
        label = "lanInstallProgress",
    )
    val progressPercent = (rawProgress * 100f).toInt().coerceIn(0, 100)
    val progressLeft = when (phase) {
        LanInstallPhase.RECEIVING, LanInstallPhase.DOWNLOADING -> {
            val total = state.totalBytes
            if (total != null && total > 0L) {
                formatLanBytes(state.receivedBytes.coerceAtMost(total)) + " / " + formatLanBytes(total)
            } else {
                formatLanBytes(state.receivedBytes)
            }
        }
        LanInstallPhase.INSTALLING -> strings.scanInstallInstalling
        else -> ""
    }

    val vendorHint = manager.installVendorHint(strings)
    val installPhase = state.installPhase
    val installationHint: String? = when {
        !serverReady || phase != LanInstallPhase.INSTALLING -> null
        installPhase == com.tvappstore.tv.install.InstallSessionPhase.AWAITING_SYSTEM_INSTALLER ->
            strings.installHintSystemInstaller
        installPhase == com.tvappstore.tv.install.InstallSessionPhase.AWAITING_PERMISSION ||
            installPhase == com.tvappstore.tv.install.InstallSessionPhase.AWAITING_CONFIRM ||
            installPhase == com.tvappstore.tv.install.InstallSessionPhase.PREPARING -> vendorHint
        else -> vendorHint
    }

    // --- Action buttons ------------------------------------------------------
    val actions: List<LanUiAction> = buildList {
        when {
            serverFailed -> {
                add(
                    LanUiAction(
                        key = "retry",
                        label = strings.updateRetry,
                        primary = true,
                        onClick = { startServer() },
                    ),
                )
            }
            !serverReady || qrStep -> Unit
            phase.isBusy -> {
                add(
                    LanUiAction(
                        key = "cancel",
                        label = strings.scanInstallCancel,
                        primary = true,
                        onClick = { manager.cancelActive() },
                    ),
                )
            }
            phase == LanInstallPhase.SUCCESS -> {
                val installedPackage = state.packageName
                val canOpen = !installedPackage.isNullOrBlank()
                add(
                    LanUiAction(
                        key = "open",
                        label = strings.scanInstallOpen,
                        primary = true,
                        enabled = canOpen,
                        onClick = { installedPackage?.let { app.installController.openApp(it) } },
                    ),
                )
                add(
                    LanUiAction(
                        key = "continue",
                        label = strings.scanInstallContinue,
                        primary = false,
                        onClick = {
                            manager.resetState()
                            startServer()
                        },
                    ),
                )
            }
            phase == LanInstallPhase.FAILED || phase == LanInstallPhase.CANCELLED -> {
                add(
                    LanUiAction(
                        key = "startover",
                        label = strings.scanInstallStartOver,
                        primary = true,
                        onClick = {
                            manager.resetState()
                            startServer()
                        },
                    ),
                )
            }
        }
    }
    val focusableActionIndex = actions.indexOfFirst { it.enabled }
    val defaultActionFocus: FocusRequester? = when (focusableActionIndex) {
        0 -> firstActionFocus
        1 -> secondActionFocus
        else -> null
    }
    val focusKey = when {
        serverFailed -> "retry"
        !serverReady -> "starting"
        qrStep -> "qr"
        phase.isBusy -> "busy-" + phase.name
        phase == LanInstallPhase.SUCCESS -> "success-" + focusableActionIndex
        phase == LanInstallPhase.FAILED || phase == LanInstallPhase.CANCELLED -> "restart"
        else -> "waiting"
    }

    fun requestDefaultFocus() {
        runCatching {
            when (focusableActionIndex) {
                0 -> firstActionFocus.requestFocus()
                1 -> secondActionFocus.requestFocus()
                else -> backFocus.requestFocus()
            }
        }
    }

    LaunchedEffect(focusKey) {
        withFrameNanos { }
        withFrameNanos { }
        requestDefaultFocus()
    }
    LaunchedEffect(resumeTick) {
        if (resumeTick > 0) {
            scope.launch {
                withFrameNanos { }
                withFrameNanos { }
                requestDefaultFocus()
            }
        }
    }

    val qrBitmap = remember(info?.url) {
        info?.url?.let { generateQrBitmap(it, 480) }
    }

    // --- Layout --------------------------------------------------------------
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Background),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            TvColors.Primary.copy(alpha = if (darkTheme) 0.16f else 0.10f),
                            TvColors.Primary.copy(alpha = if (darkTheme) 0.04f else 0.03f),
                            Color.Transparent,
                        ),
                        radius = 900f,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 56.dp, vertical = 24.dp),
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
                            down = defaultActionFocus ?: FocusRequester.Cancel
                        },
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = strings.scanInstallTitle,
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
                if (qrStep) {
                    if (serverReady && qrBitmap != null) {
                        // Step 1: only the QR code, nothing else.
                        val shape = RoundedCornerShape(32.dp)
                        Box(
                            modifier = Modifier
                                .shadow(
                                    elevation = if (darkTheme) 26.dp else 18.dp,
                                    shape = shape,
                                    ambientColor = Color.Black.copy(alpha = if (darkTheme) 0.42f else 0.14f),
                                    spotColor = Color.Black.copy(alpha = if (darkTheme) 0.42f else 0.14f),
                                )
                                .clip(shape)
                                .background(Color.White)
                                .border(
                                    width = 1.dp,
                                    color = Color.Black.copy(alpha = if (darkTheme) 0f else 0.06f),
                                    shape = shape,
                                )
                                .padding(26.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = strings.qrContentDescription,
                                modifier = Modifier.size(236.dp),
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 440.dp)
                                .tvGlassPlate(
                                    shape = RoundedCornerShape(24.dp),
                                    ambientTint = if (serverFailed) TvColors.CompatBad else TvColors.Primary,
                                    baseColor = TvColors.GlassCardBase,
                                    baseAlpha = TvColors.GlassCardAlpha,
                                    tintStrength = 0.06f,
                                    borderWidth = 0.75.dp,
                                    elevation = 0.dp,
                                )
                                .padding(horizontal = 28.dp, vertical = 26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = phaseTitle,
                                color = phaseColor,
                                fontSize = 20.sp,
                                lineHeight = 25.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (phaseDetail.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = phaseDetail,
                                    color = TvColors.OnSurfaceSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (actions.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(20.dp))
                                LanActionsRow(
                                    actions = actions,
                                    firstActionFocus = firstActionFocus,
                                    secondActionFocus = secondActionFocus,
                                    backFocus = backFocus,
                                )
                            }
                        }
                    }
                } else {
                    // Step 2: phone is already connected; show only the live push/install status.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                            .height(300.dp)
                            .tvGlassPlate(
                                shape = RoundedCornerShape(24.dp),
                                ambientTint = when {
                                    phase == LanInstallPhase.SUCCESS -> TvColors.CompatGood
                                    phase == LanInstallPhase.FAILED -> TvColors.CompatBad
                                    else -> TvColors.Primary
                                },
                                baseColor = TvColors.GlassCardBase,
                                baseAlpha = TvColors.GlassCardAlpha,
                                tintStrength = 0.06f,
                                borderWidth = 0.75.dp,
                                elevation = 0.dp,
                            )
                            .padding(horizontal = 32.dp, vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = phaseTitle,
                            color = phaseColor,
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (phaseDetail.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = phaseDetail,
                                color = TvColors.OnSurfaceSecondary,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (showProgress) {
                            Spacer(modifier = Modifier.height(20.dp))
                            if (indeterminate) {
                                LanIndeterminateBar(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp),
                                )
                            } else {
                                LanCapsuleProgressBar(
                                    progress = animatedProgress,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp),
                                )
                                Spacer(modifier = Modifier.height(9.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = progressLeft,
                                        color = TvColors.OnSurfaceMuted,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = progressPercent.toString() + "%",
                                        color = TvColors.OnSurface,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }

                        val appLabel = state.appLabel
                        val version = state.versionName
                        if (!appLabel.isNullOrBlank() &&
                            (phase == LanInstallPhase.VERIFYING ||
                                phase == LanInstallPhase.INSTALLING ||
                                phase == LanInstallPhase.SUCCESS)
                        ) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = appLabel + (if (!version.isNullOrBlank()) " · v" + version else ""),
                                color = TvColors.OnSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (installationHint != null && phase == LanInstallPhase.INSTALLING) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = installationHint,
                                color = TvColors.CompatWarn,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (actions.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(18.dp))
                            LanActionsRow(
                                actions = actions,
                                firstActionFocus = firstActionFocus,
                                secondActionFocus = secondActionFocus,
                                backFocus = backFocus,
                            )
                        }
                    }
                }
            }

            Text(
                text = strings.scanInstallQrHint,
                color = TvColors.OnSurfaceMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp),
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun LanActionsRow(
    actions: List<LanUiAction>,
    firstActionFocus: FocusRequester,
    secondActionFocus: FocusRequester,
    backFocus: FocusRequester,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actions.forEachIndexed { index, action ->
            val requester = if (index == 0) firstActionFocus else secondActionFocus
            val previousEnabled = index > 0 && actions[index - 1].enabled
            val nextEnabled = index < actions.lastIndex && actions[index + 1].enabled
            TvPillButton(
                label = action.label,
                primary = action.primary,
                enabled = action.enabled,
                onClick = action.onClick,
                modifier = Modifier
                    .widthIn(min = 128.dp)
                    .focusRequester(requester)
                    .focusProperties {
                        up = backFocus
                        down = FocusRequester.Cancel
                        left = if (previousEnabled) firstActionFocus else FocusRequester.Cancel
                        right = if (nextEnabled) secondActionFocus else FocusRequester.Cancel
                    },
            )
        }
    }
}

@Composable
private fun LanCapsuleProgressBar(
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
private fun LanIndeterminateBar(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "lanInstallIndeterminate")
    val head by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = LinearEasing),
        ),
        label = "lanInstallIndeterminateHead",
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

private fun formatLanBytes(bytes: Long): String {
    val mb = 1024.0 * 1024.0
    val kb = 1024.0
    return when {
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / kb)
        else -> bytes.toString() + " B"
    }
}
