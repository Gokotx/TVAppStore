package com.tvappstore.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.tv.material3.Text
import com.tvappstore.tv.install.AppInstallController
import com.tvappstore.tv.install.LinkUpdateInstallPhase
import com.tvappstore.tv.ui.i18n.LocalAppStrings
import com.tvappstore.tv.ui.theme.TvColors

/**
 * Confirmation prompt for a link-pushed app whose original page advertises a newer, verified APK.
 */
@Composable
fun TvLinkUpdateDialog(
    appName: String,
    newVersion: String,
    currentVersion: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val primaryFocus = remember { FocusRequester() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            withFrameNanos { }
            runCatching { primaryFocus.requestFocus() }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(TvColors.Scrim),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .tvGlassPlate(
                        shape = RoundedCornerShape(28.dp),
                        ambientTint = TvColors.AccentCool,
                        baseColor = TvColors.GlassModalBase,
                        baseAlpha = TvColors.GlassModalAlpha,
                        tintStrength = 0.05f,
                        borderWidth = 1.dp,
                        elevation = 24.dp,
                    )
                    .padding(horizontal = 36.dp, vertical = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = strings.linkUpdateDialogTitle,
                    color = TvColors.OnSurface,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = strings.linkUpdateDialogMessage(appName, newVersion, currentVersion),
                    color = TvColors.OnSurfaceSecondary,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    textAlign = TextAlign.Center,
                )
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TvPillButton(
                        label = strings.updateDialogLater,
                        neutralGlass = true,
                        onClick = onDismiss,
                    )
                    TvPillButton(
                        label = strings.linkUpdateDialogNow,
                        primary = true,
                        onClick = onConfirm,
                        modifier = Modifier.focusRequester(primaryFocus),
                    )
                }
            }
        }
    }
}

/**
 * Isolated host for link update download/install state. Collects only phase transitions
 * (never per-byte progress), so the Installed grid does not recompose while downloading.
 */
@Composable
fun LinkUpdateInstallHost(installController: AppInstallController) {
    val updates by installController.linkUpdates.collectAsState()
    val current = updates.values.firstOrNull { it.phase == LinkUpdateInstallPhase.FAILED }
        ?: updates.values.firstOrNull()
        ?: return
    val strings = LocalAppStrings.current
    val actionFocus = remember { FocusRequester() }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, installController) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                for (packageName in installController.linkUpdates.value.keys) {
                    installController.onLinkUpdateResumed(packageName)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val phase = current.phase
    LaunchedEffect(phase, current.packageName) {
        if (phase == LinkUpdateInstallPhase.INSTALLING) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        runCatching { actionFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = {
            when (phase) {
                LinkUpdateInstallPhase.DOWNLOADING -> installController.cancelLinkUpdate(current.packageName)
                LinkUpdateInstallPhase.FAILED -> installController.dismissLinkUpdateFailure(current.packageName)
                LinkUpdateInstallPhase.INSTALLING -> Unit
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = phase != LinkUpdateInstallPhase.INSTALLING,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(TvColors.Scrim),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 440.dp)
                    .tvGlassPlate(
                        shape = RoundedCornerShape(26.dp),
                        ambientTint = TvColors.AccentCool,
                        baseColor = TvColors.GlassModalBase,
                        baseAlpha = TvColors.GlassModalAlpha,
                        tintStrength = 0.05f,
                        borderWidth = 1.dp,
                        elevation = 24.dp,
                    )
                    .padding(horizontal = 32.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = when (phase) {
                        LinkUpdateInstallPhase.DOWNLOADING -> strings.linkUpdateDownloading
                        LinkUpdateInstallPhase.INSTALLING -> strings.installInstalling
                        LinkUpdateInstallPhase.FAILED -> strings.linkUpdateDownloadFailed
                    },
                    color = TvColors.OnSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 23.sp,
                    textAlign = TextAlign.Center,
                )
                when (phase) {
                    LinkUpdateInstallPhase.DOWNLOADING -> TvPillButton(
                        label = strings.updateCancelDownload,
                        neutralGlass = true,
                        onClick = { installController.cancelLinkUpdate(current.packageName) },
                        modifier = Modifier.focusRequester(actionFocus),
                    )
                    LinkUpdateInstallPhase.FAILED -> TvPillButton(
                        label = strings.closeButton,
                        primary = true,
                        onClick = { installController.dismissLinkUpdateFailure(current.packageName) },
                        modifier = Modifier.focusRequester(actionFocus),
                    )
                    LinkUpdateInstallPhase.INSTALLING -> Unit
                }
            }
        }
    }
}
