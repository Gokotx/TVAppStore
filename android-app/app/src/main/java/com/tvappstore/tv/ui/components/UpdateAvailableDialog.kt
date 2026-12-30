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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import com.tvappstore.tv.update.AppUpdateRelease
import com.tvappstore.tv.ui.i18n.LocalAppStrings
import com.tvappstore.tv.ui.theme.TvColors

/**
 * Startup update prompt shown when the background update check finds a newer release.
 * Choosing the primary action navigates to the full update page; dismissing only hides
 * the prompt for the current session.
 */
@Composable
fun TvUpdateAvailableDialog(
    release: AppUpdateRelease,
    currentVersion: String,
    onViewUpdate: () -> Unit,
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
                TvAppStoreLogoMark(size = 52.dp)
                Text(
                    text = "TVAppStore",
                    color = TvColors.OnSurfaceMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                )
                Text(
                    text = strings.updateDialogTitle,
                    color = TvColors.OnSurface,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = strings.updateDialogMessage(release.versionName, currentVersion),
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
                        label = strings.updateDialogView,
                        primary = true,
                        onClick = onViewUpdate,
                        modifier = Modifier.focusRequester(primaryFocus),
                    )
                }
            }
        }
    }
}
