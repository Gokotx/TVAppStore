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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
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
import com.tvappstore.tv.ui.components.FocusAttachment
import com.tvappstore.tv.ui.components.TvAppStoreLogoMark
import com.tvappstore.tv.ui.components.TvBackButton
import com.tvappstore.tv.ui.components.TvJellyTabBar
import com.tvappstore.tv.ui.components.TvPillButton
import com.tvappstore.tv.ui.components.tvGlassPlate
import com.tvappstore.tv.ui.i18n.AppLanguage
import com.tvappstore.tv.ui.i18n.LocalAppStrings
import com.tvappstore.tv.ui.theme.AppThemeMode
import com.tvappstore.tv.ui.theme.TvColors

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SettingsScreen(
    currentLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    currentThemeMode: AppThemeMode,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onOpenUpdate: () -> Unit,
    onOpenScanInstall: () -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val firstFocus = remember { FocusRequester() }
    val scanFocus = remember { FocusRequester() }
    val selectedLanguageFocus = remember { FocusRequester() }
    val selectedThemeFocus = remember { FocusRequester() }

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
                            TvColors.Primary.copy(alpha = 0.12f),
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
                Spacer(modifier = Modifier.weight(1f))
                TvPillButton(
                    label = strings.scanInstallEntry,
                    primary = false,
                    compact = true,
                    onClick = onOpenScanInstall,
                    modifier = Modifier
                        .focusRequester(scanFocus)
                        .focusProperties {
                            down = FocusAttachment.orDefault(selectedLanguageFocus)
                            left = firstFocus
                            up = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                        },
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Authentic Apple TV Settings two-column split layout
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
                    // Left column: app identity + entry to the Software Update page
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
                                    ambientColor = TvColors.Primary.copy(alpha = 0.45f),
                                    spotColor = TvColors.Primary.copy(alpha = 0.45f),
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
                                text = "v" + BuildConfig.VERSION_NAME,
                                color = TvColors.OnSurfaceMuted,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }

                        TvPillButton(
                            label = strings.checkUpdateButton,
                            primary = true,
                            onClick = onOpenUpdate,
                            modifier = Modifier
                                .widthIn(min = 168.dp)
                                .focusRequester(firstFocus)
                                .focusProperties {
                                    up = scanFocus
                                    right = FocusAttachment.orDefault(selectedLanguageFocus)
                                },
                        )
                    }

                    // Right column: unified glass grouped table sections
                    Column(
                        modifier = Modifier.weight(0.64f),
                        verticalArrangement = Arrangement.spacedBy(26.dp),
                    ) {
                        SettingsGroup(header = strings.sectionLanguage) {
                            SettingsRow(title = strings.languageLabel) {
                                // Exact same Jelly Sliding Tab Bar style as Home top navigation.
                                // Focus moves only highlight a tab; the selection changes on Enter/click.
                                TvJellyTabBar(
                                    options = listOf(
                                        AppLanguage.EN to AppLanguage.EN.displayName,
                                        AppLanguage.ZH to AppLanguage.ZH.displayName,
                                    ),
                                    selected = currentLanguage,
                                    onSelect = onSelectLanguage,
                                    autoSelectOnFocus = false,
                                    compact = true,
                                    activeFocusRequester = selectedLanguageFocus,
                                    downFocusRequester = selectedThemeFocus,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                                    .height(0.6.dp)
                                    .background(TvColors.Divider),
                            )
                            SettingsRow(title = strings.themeLabel) {
                                TvJellyTabBar(
                                    options = listOf(
                                        AppThemeMode.DARK to strings.themeDark,
                                        AppThemeMode.LIGHT to strings.themeLight,
                                        AppThemeMode.AUTO to strings.themeAuto,
                                    ),
                                    selected = currentThemeMode,
                                    onSelect = onSelectThemeMode,
                                    autoSelectOnFocus = false,
                                    compact = true,
                                    activeFocusRequester = selectedThemeFocus,
                                    upFocusRequester = selectedLanguageFocus,
                                )
                            }
                        }

                        // Compact About section: ONLY app name + version
                        SettingsGroup(header = strings.sectionAbout) {
                            SettingsRow(title = strings.appNameLabel) {
                                Text(
                                    text = "TVAppStore",
                                    color = TvColors.OnSurface,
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
                                    text = "v" + BuildConfig.VERSION_NAME,
                                    color = TvColors.OnSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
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
                .tvGlassPlate(
                    shape = RoundedCornerShape(18.dp),
                    ambientTint = TvColors.Primary,
                    baseColor = TvColors.GlassPanelBase,
                    baseAlpha = TvColors.GlassPanelAlpha,
                    tintStrength = 0.08f,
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
            color = TvColors.OnSurface,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(16.dp))
        trailing()
    }
}
