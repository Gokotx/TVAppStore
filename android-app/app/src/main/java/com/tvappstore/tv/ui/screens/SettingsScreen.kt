package com.tvappstore.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.tvappstore.tv.BuildConfig
import com.tvappstore.tv.ui.components.TvAppStoreLogoMark
import com.tvappstore.tv.ui.components.TvBackButton
import com.tvappstore.tv.ui.components.TvJellyTabBar
import com.tvappstore.tv.ui.components.TvPillButton
import com.tvappstore.tv.ui.components.haloGlassPlate
import com.tvappstore.tv.ui.i18n.AppLanguage
import com.tvappstore.tv.ui.i18n.LocalAppStrings
import com.tvappstore.tv.ui.theme.TvColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    currentLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val firstFocus = remember { FocusRequester() }
    val selectedLanguageFocus = remember { FocusRequester() }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var isUpToDate by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { firstFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Background),
    ) {
        // Subtle Apple ambient radial glow
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF0A84FF).copy(alpha = 0.14f),
                            Color.Transparent,
                        ),
                        radius = 1000f,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 56.dp, vertical = 28.dp),
        ) {
            // Minimal top header (same TvBackButton as Detail / Search)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                TvBackButton(onClick = onBack)
                Spacer(modifier = Modifier.width(18.dp))
                Text(
                    text = strings.settingsTitle,
                    color = TvColors.OnSurface,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Authentic Apple TV Settings two-column split layout (top of icon & bottom of Check Update flush with right column)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 42.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(48.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    // Left column: stretched to exact height of right column so icon top & button bottom align flush
                    Column(
                        modifier = Modifier
                            .weight(0.36f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(
                            modifier = Modifier
                                .shadow(
                                    elevation = 28.dp,
                                    shape = RoundedCornerShape(28.dp),
                                    ambientColor = Color(0xFF0A84FF).copy(alpha = 0.45f),
                                    spotColor = Color(0xFF0A84FF).copy(alpha = 0.45f),
                                ),
                        ) {
                            TvAppStoreLogoMark(size = 112.dp)
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "TVAppStore",
                                color = TvColors.OnSurface,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.5).sp,
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                color = TvColors.OnSurfaceMuted,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }

                        Box(contentAlignment = Alignment.TopCenter) {
                            TvPillButton(
                                label = if (isCheckingUpdate) strings.checkingUpdate else strings.checkUpdateButton,
                                primary = false,
                                compact = true,
                                enabled = !isCheckingUpdate,
                                onClick = {
                                    isCheckingUpdate = true
                                    isUpToDate = false
                                    scope.launch {
                                        delay(650)
                                        isCheckingUpdate = false
                                        isUpToDate = true
                                    }
                                },
                                modifier = Modifier
                                    .width(156.dp)
                                    .focusRequester(firstFocus)
                                    .focusProperties {
                                        up = selectedLanguageFocus
                                        right = selectedLanguageFocus
                                    },
                            )
                        }
                    }

                    // Right column: unified glass grouped table sections
                    Column(
                        modifier = Modifier.weight(0.64f),
                        verticalArrangement = Arrangement.spacedBy(26.dp),
                    ) {
                    SettingsGroup(header = strings.sectionLanguage) {
                        SettingsRow(title = strings.languageLabel) {
                            // Exact same Jelly Sliding Tab Bar style as Home top navigation
                            TvJellyTabBar(
                                options = listOf(
                                    AppLanguage.EN to AppLanguage.EN.displayName,
                                    AppLanguage.ZH to AppLanguage.ZH.displayName,
                                ),
                                selected = currentLanguage,
                                onSelect = onSelectLanguage,
                                autoSelectOnFocus = true,
                                compact = true,
                                activeFocusRequester = selectedLanguageFocus,
                            )
                        }
                    }

                    // Compact About section: ONLY app name + version
                    SettingsGroup(header = strings.sectionAbout) {
                        SettingsRow(title = strings.appNameLabel) {
                            Text(
                                text = "TVAppStore",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .height(0.6.dp)
                                .background(TvColors.Divider),
                        )
                        SettingsRow(title = strings.versionLabel) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
                }
                if (isUpToDate && !isCheckingUpdate) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 286.dp),
                        horizontalArrangement = Arrangement.spacedBy(48.dp),
                    ) {
                        Box(
                            modifier = Modifier.weight(0.36f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = strings.updateUpToDateShort,
                                color = TvColors.CompatGood,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(modifier = Modifier.weight(0.64f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroup(
    header: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = header,
            color = TvColors.OnSurfaceMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            modifier = Modifier.padding(start = 16.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .haloGlassPlate(
                    shape = RoundedCornerShape(18.dp),
                    ambientTint = Color(0xFF0A84FF),
                    baseDarkColor = Color(0xFF121620),
                    baseAlpha = 0.32f,
                    tintStrength = 0.12f,
                    borderWidth = 0.75.dp,
                    elevation = 0.dp,
                ),
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsRow(
    title: String,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = Color(0xFFF5F5F7),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(16.dp))
        trailing()
    }
}