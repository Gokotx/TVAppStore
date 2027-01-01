package com.tvappstore.tv.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.tv.material3.Text
import com.tvappstore.tv.TvAppStoreApp
import com.tvappstore.tv.lan.LanInstallError
import com.tvappstore.tv.lan.LanInstallPhase
import com.tvappstore.tv.lan.LanInstallState
import com.tvappstore.tv.ui.components.TvBackButton
import com.tvappstore.tv.ui.components.TvPillButton
import com.tvappstore.tv.ui.components.generateQrBitmap
import com.tvappstore.tv.ui.components.tvGlassPlate
import com.tvappstore.tv.ui.i18n.AppStrings
import com.tvappstore.tv.ui.i18n.LocalAppStrings
import com.tvappstore.tv.ui.theme.TvColors
import kotlinx.coroutines.launch
import java.util.Locale

private enum class LanServerUiState { STARTING, READY, FAILED_NO_NETWORK, FAILED }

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

    val state by manager.state.collectAsState()
    val serverInfo by manager.serverInfo.collectAsState()
    var serverUi by remember { mutableStateOf(LanServerUiState.STARTING) }
    var resumeTick by remember { mutableIntStateOf(0) }

    val backFocus = remember { FocusRequester() }
    val primaryFocus = remember { FocusRequester() }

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
                    phaseTitle = strings.scanInstallWaiting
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

    val showProgress = serverReady && phase in setOf(
        LanInstallPhase.RECEIVING,
        LanInstallPhase.DOWNLOADING,
        LanInstallPhase.VERIFYING,
        LanInstallPhase.INSTALLING,
        LanInstallPhase.SUCCESS,
    )
    val indeterminate = showProgress && phase != LanInstallPhase.SUCCESS && state.progress == null
    val rawProgress = when {
        phase == LanInstallPhase.SUCCESS -> 1f
        state.progress != null -> state.progress!!.coerceIn(0f, 1f)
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
        LanInstallPhase.SUCCESS -> state.appLabel ?: state.fileName ?: strings.scanInstallSuccess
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

    // --- Action button -------------------------------------------------------
    var primaryKey: String? = null
    var primaryLabel: String? = null
    var primaryAction: (() -> Unit)? = null
    when {
        serverUi == LanServerUiState.FAILED || serverUi == LanServerUiState.FAILED_NO_NETWORK -> {
            primaryKey = "retry"
            primaryLabel = strings.updateRetry
            primaryAction = { startServer() }
        }
        !serverReady -> Unit
        phase.isBusy -> {
            primaryKey = "cancel"
            primaryLabel = strings.scanInstallCancel
            primaryAction = { manager.cancelActive() }
        }
        phase == LanInstallPhase.SUCCESS || phase == LanInstallPhase.FAILED ||
            phase == LanInstallPhase.CANCELLED -> {
            primaryKey = "startover"
            primaryLabel = strings.scanInstallStartOver
            primaryAction = {
                manager.resetState()
                startServer()
            }
        }
    }

    LaunchedEffect(primaryKey) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching {
            if (primaryKey != null) primaryFocus.requestFocus() else backFocus.requestFocus()
        }
    }
    LaunchedEffect(resumeTick) {
        if (resumeTick > 0) {
            scope.launch {
                withFrameNanos { }
                withFrameNanos { }
                runCatching {
                    if (primaryKey != null) primaryFocus.requestFocus() else backFocus.requestFocus()
                }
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
                            TvColors.Primary.copy(alpha = 0.20f),
                            TvColors.Primary.copy(alpha = 0.05f),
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
                            down = if (primaryKey != null) primaryFocus else FocusRequester.Cancel
                        },
                )
                Spacer(modifier = Modifier.width(18.dp))
                Text(
                    text = strings.scanInstallTitle,
                    color = TvColors.OnSurface,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = strings.scanInstallSubtitle,
                    color = TvColors.OnSurfaceMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 940.dp),
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Left: QR + link + hints
                    Column(
                        modifier = Modifier.weight(0.42f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .shadow(
                                    elevation = 22.dp,
                                    shape = RoundedCornerShape(24.dp),
                                    ambientColor = TvColors.Primary.copy(alpha = 0.38f),
                                    spotColor = TvColors.Primary.copy(alpha = 0.38f),
                                )
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color.White)
                                .padding(11.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (qrBitmap != null) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = strings.qrContentDescription,
                                    modifier = Modifier.size(184.dp),
                                )
                            } else {
                                Box(
                                    modifier = Modifier.size(184.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = when (serverUi) {
                                            LanServerUiState.STARTING -> strings.scanInstallServerStarting
                                            LanServerUiState.FAILED_NO_NETWORK -> strings.scanInstallNoWifi
                                            LanServerUiState.FAILED -> strings.scanInstallServerFailed
                                            LanServerUiState.READY -> strings.qrUnavailable
                                        },
                                        color = Color.DarkGray,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                    )
                                }
                            }
                        }

                        if (info != null && serverReady) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 360.dp)
                                    .tvGlassPlate(
                                        shape = RoundedCornerShape(16.dp),
                                        ambientTint = TvColors.Primary,
                                        baseColor = TvColors.GlassCardBase,
                                        baseAlpha = TvColors.GlassCardAlpha,
                                        tintStrength = 0.05f,
                                        borderWidth = 0.75.dp,
                                        elevation = 0.dp,
                                    )
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = strings.scanInstallLinkLabel,
                                    color = TvColors.OnSurfaceMuted,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.8.sp,
                                )
                                Text(
                                    text = info.url,
                                    color = TvColors.OnSurface,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Text(
                            text = strings.scanInstallQrHint,
                            color = TvColors.OnSurfaceSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 360.dp),
                        )
                        Text(
                            text = strings.scanInstallSecurityHint,
                            color = TvColors.OnSurfaceMuted,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 360.dp),
                        )
                    }

                    // Right: live status card
                    Column(
                        modifier = Modifier
                            .weight(0.58f)
                            .tvGlassPlate(
                                shape = RoundedCornerShape(22.dp),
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
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "TVAppStore · LOCAL",
                            color = TvColors.AccentCool,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.4.sp,
                        )
                        Text(
                            text = phaseTitle,
                            color = phaseColor,
                            fontSize = 21.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (phaseDetail.isNotEmpty()) {
                            Text(
                                text = phaseDetail,
                                color = TvColors.OnSurfaceSecondary,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (showProgress) {
                            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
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
                        }

                        val appLabel = state.appLabel
                        val version = state.versionName
                        val packageName = state.packageName
                        val fileName = state.fileName
                        if (appLabel != null || fileName != null || packageName != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                if (appLabel != null) {
                                    Text(
                                        text = appLabel + (if (!version.isNullOrBlank()) " · v" + version else ""),
                                        color = TvColors.OnSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (packageName != null) {
                                    Text(
                                        text = packageName,
                                        color = TvColors.OnSurfaceMuted,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (fileName != null) {
                                    Text(
                                        text = fileName,
                                        color = TvColors.OnSurfaceMuted,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        if (installationHint != null && phase == LanInstallPhase.INSTALLING) {
                            Text(
                                text = installationHint,
                                color = TvColors.CompatWarn,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (serverReady && phase == LanInstallPhase.IDLE) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                LanStepRow(1, strings.scanInstallStepScan)
                                LanStepRow(2, strings.scanInstallStepPush)
                                LanStepRow(3, strings.scanInstallStepInstall)
                            }
                        }

                        val resolvedLabel = primaryLabel
                        val resolvedAction = primaryAction
                        if (resolvedLabel != null && resolvedAction != null) {
                            Row(
                                modifier = Modifier.padding(top = 2.dp),
                                horizontalArrangement = Arrangement.Start,
                            ) {
                                TvPillButton(
                                    label = resolvedLabel,
                                    primary = true,
                                    onClick = resolvedAction,
                                    modifier = Modifier
                                        .widthIn(min = 180.dp)
                                        .focusRequester(primaryFocus)
                                        .focusProperties {
                                            up = backFocus
                                            down = FocusRequester.Cancel
                                            left = FocusRequester.Cancel
                                            right = FocusRequester.Cancel
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LanStepRow(number: Int, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(TvColors.Primary.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number.toString(),
                color = TvColors.AccentCool,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = text,
            color = TvColors.OnSurfaceSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
