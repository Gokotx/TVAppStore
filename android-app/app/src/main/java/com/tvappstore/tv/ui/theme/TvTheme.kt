package com.tvappstore.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import androidx.tv.material3.lightColorScheme

data class TvColorPalette(
    val isDark: Boolean,
    val background: Color,
    val backgroundElevated: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val glassFill: Color,
    val glassBorder: Color,
    val glassOutline: Color,
    val activePillOutline: Color,
    val divider: Color,
    val primary: Color,
    val accentCool: Color,
    val activePillBg: Color,
    val activePillInk: Color,
    val solidFocusBg: Color,
    val solidFocusInk: Color,
    val focusRing: Color,
    val onSurface: Color,
    val onSurfaceSecondary: Color,
    val onSurfaceMuted: Color,
    val onSurfaceSubtle: Color,
    val compatGood: Color,
    val compatWarn: Color,
    val compatBad: Color,
    val glassPanelBase: Color,
    val glassPanelAlpha: Float,
    val glassCardBase: Color,
    val glassCardAlpha: Float,
    val glassBarBase: Color,
    val glassBarAlpha: Float,
    val glassButtonBase: Color,
    val glassButtonAlpha: Float,
    val glassPrimaryButtonBase: Color,
    val glassPrimaryButtonAlpha: Float,
    val glassBackBase: Color,
    val glassBackAlpha: Float,
    val glassModalBase: Color,
    val glassModalAlpha: Float,
    val primaryButtonText: Color,
    val chipFill: Color,
    val chipInk: Color,
    val focusFill: Color,
    val tabUnselectedText: Color,
    val disabledFill: Color,
    val scrim: Color,
    val progressTrack: Color,
    val progressFill: Color,
    val artworkFocusRing: Color,
)

private val DarkTvColors = TvColorPalette(
    isDark = true,
    background = Color(0xFF000000),
    backgroundElevated = Color(0xFF0A0A0C),
    surface = Color(0xFF1C1C1E),
    surfaceElevated = Color(0xFF2C2C2E),
    glassFill = Color(0xFF2A2A2E).copy(alpha = 0.72f),
    glassBorder = Color.White.copy(alpha = 0.14f),
    glassOutline = Color.Transparent,
    activePillOutline = Color.Transparent,
    divider = Color.White.copy(alpha = 0.10f),
    primary = Color(0xFF0A84FF),
    accentCool = Color(0xFF64D2FF),
    activePillBg = Color(0xFFF5F5F7),
    activePillInk = Color(0xFF0A0A0C),
    solidFocusBg = Color(0xFFF5F5F7),
    solidFocusInk = Color(0xFF0A0A0C),
    focusRing = Color(0xFFF5F5F7),
    onSurface = Color(0xFFF5F5F7),
    onSurfaceSecondary = Color(0xFFD1D1D6),
    onSurfaceMuted = Color(0xFFA1A1A6),
    onSurfaceSubtle = Color(0xFF8E8E93),
    compatGood = Color(0xFF30D158),
    compatWarn = Color(0xFFFF9F0A),
    compatBad = Color(0xFFFF453A),
    glassPanelBase = Color(0xFF121620),
    glassPanelAlpha = 0.32f,
    glassCardBase = Color(0xFF14161B),
    glassCardAlpha = 0.72f,
    glassBarBase = Color(0xFF0E1117),
    glassBarAlpha = 0.28f,
    glassButtonBase = Color(0xFF10141C),
    glassButtonAlpha = 0.30f,
    glassPrimaryButtonBase = Color.White,
    glassPrimaryButtonAlpha = 0.18f,
    glassBackBase = Color(0xFF1C1E24),
    glassBackAlpha = 0.72f,
    glassModalBase = Color(0xFF141720),
    glassModalAlpha = 0.94f,
    primaryButtonText = Color(0xFFF5F5F7),
    chipFill = Color.White.copy(alpha = 0.12f),
    chipInk = Color(0xFFF5F5F7),
    focusFill = Color.White.copy(alpha = 0.14f),
    tabUnselectedText = Color(0xFFC7C7CC),
    disabledFill = Color.White.copy(alpha = 0.08f),
    scrim = Color.Black.copy(alpha = 0.78f),
    progressTrack = Color.White.copy(alpha = 0.16f),
    progressFill = Color(0xFFF5F5F7),
    artworkFocusRing = Color.White,
)

private val LightTvColors = TvColorPalette(
    isDark = false,
    background = Color(0xFFF2F2F7),
    backgroundElevated = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFE9E9EE),
    glassFill = Color(0xFFFFFFFF).copy(alpha = 0.86f),
    glassBorder = Color(0xFF1C1C1E).copy(alpha = 0.14f),
    glassOutline = Color(0xFF1C1C1E).copy(alpha = 0.18f),
    activePillOutline = Color.White.copy(alpha = 0.24f),
    divider = Color(0xFF1C1C1E).copy(alpha = 0.12f),
    primary = Color(0xFF0066CC),
    accentCool = Color(0xFF0071A4),
    activePillBg = Color(0xFF1C1C1E),
    activePillInk = Color(0xFFFFFFFF),
    solidFocusBg = Color(0xFF1C1C1E),
    solidFocusInk = Color(0xFFFFFFFF),
    focusRing = Color(0xFF1C1C1E),
    onSurface = Color(0xFF1C1C1E),
    onSurfaceSecondary = Color(0xFF3A3A3C),
    onSurfaceMuted = Color(0xFF5A5A5F),
    onSurfaceSubtle = Color(0xFF6E6E73),
    compatGood = Color(0xFF1B7F37),
    compatWarn = Color(0xFFB25000),
    compatBad = Color(0xFFC62828),
    glassPanelBase = Color(0xFFFFFFFF),
    glassPanelAlpha = 0.86f,
    glassCardBase = Color(0xFFFFFFFF),
    glassCardAlpha = 0.88f,
    glassBarBase = Color(0xFFE5E5EA),
    glassBarAlpha = 0.72f,
    glassButtonBase = Color(0xFFE5E5EA),
    glassButtonAlpha = 0.82f,
    glassPrimaryButtonBase = Color(0xFF0066CC),
    glassPrimaryButtonAlpha = 0.92f,
    glassBackBase = Color(0xFFFFFFFF),
    glassBackAlpha = 0.82f,
    glassModalBase = Color(0xFFFFFFFF),
    glassModalAlpha = 0.96f,
    primaryButtonText = Color.White,
    chipFill = Color(0xFF1C1C1E).copy(alpha = 0.10f),
    chipInk = Color(0xFF1C1C1E),
    focusFill = Color(0xFF1C1C1E).copy(alpha = 0.10f),
    tabUnselectedText = Color(0xFF3A3A3C),
    disabledFill = Color(0xFF1C1C1E).copy(alpha = 0.10f),
    scrim = Color.Black.copy(alpha = 0.45f),
    progressTrack = Color(0xFF1C1C1E).copy(alpha = 0.16f),
    progressFill = Color(0xFF1C1C1E),
    artworkFocusRing = Color(0xFF1C1C1E),
)

val LocalIsDarkTheme = staticCompositionLocalOf { true }
val LocalTvColors = staticCompositionLocalOf { DarkTvColors }

/**
 * Dynamic tvOS-inspired palette. All properties are composition-local backed, so
 * changing Dark / Light updates every screen without restarting the activity.
 */
object TvColors {
    val Background: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.background
    val BackgroundElevated: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.backgroundElevated
    val Surface: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.surface
    val SurfaceElevated: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.surfaceElevated
    val GlassFill: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassFill
    val GlassBorder: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassBorder
    val GlassOutline: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassOutline
    val ActivePillOutline: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.activePillOutline
    val Divider: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.divider

    val Primary: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.primary
    val AccentCool: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.accentCool
    val ActivePillBg: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.activePillBg
    val ActivePillInk: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.activePillInk
    val SolidFocusBg: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.solidFocusBg
    val SolidFocusInk: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.solidFocusInk
    val FocusRing: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.focusRing

    val OnSurface: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.onSurface
    val OnSurfaceSecondary: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.onSurfaceSecondary
    val OnSurfaceMuted: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.onSurfaceMuted
    val OnSurfaceSubtle: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.onSurfaceSubtle

    val CompatGood: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.compatGood
    val CompatWarn: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.compatWarn
    val CompatBad: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.compatBad

    val GlassPanelBase: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassPanelBase
    val GlassPanelAlpha: Float
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassPanelAlpha
    val GlassCardBase: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassCardBase
    val GlassCardAlpha: Float
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassCardAlpha
    val GlassBarBase: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassBarBase
    val GlassBarAlpha: Float
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassBarAlpha
    val GlassButtonBase: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassButtonBase
    val GlassButtonAlpha: Float
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassButtonAlpha
    val GlassPrimaryButtonBase: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassPrimaryButtonBase
    val GlassPrimaryButtonAlpha: Float
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassPrimaryButtonAlpha
    val GlassBackBase: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassBackBase
    val GlassBackAlpha: Float
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassBackAlpha
    val GlassModalBase: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassModalBase
    val GlassModalAlpha: Float
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.glassModalAlpha
    val PrimaryButtonText: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.primaryButtonText
    val ChipFill: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.chipFill
    val ChipInk: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.chipInk
    val FocusFill: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.focusFill
    val TabUnselectedText: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.tabUnselectedText
    val DisabledFill: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.disabledFill
    val Scrim: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.scrim
    val ProgressTrack: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.progressTrack
    val ProgressFill: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.progressFill

    /** Focus ring drawn directly over artwork: white in dark mode, inverted to ink in light mode. */
    val ArtworkFocusRing: Color
        @Composable @ReadOnlyComposable get() = LocalTvColors.current.artworkFocusRing
}

private val TvDarkColorScheme = darkColorScheme(
    primary = DarkTvColors.primary,
    background = DarkTvColors.background,
    surface = DarkTvColors.surface,
    surfaceVariant = DarkTvColors.surfaceElevated,
    onBackground = DarkTvColors.onSurface,
    onSurface = DarkTvColors.onSurface,
    onSurfaceVariant = DarkTvColors.onSurfaceMuted,
)

private val TvLightColorScheme = lightColorScheme(
    primary = LightTvColors.primary,
    background = LightTvColors.background,
    surface = LightTvColors.surface,
    surfaceVariant = LightTvColors.surfaceElevated,
    onBackground = LightTvColors.onSurface,
    onSurface = LightTvColors.onSurface,
    onSurfaceVariant = LightTvColors.onSurfaceMuted,
)

@Composable
fun TvAppStoreTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkTvColors else LightTvColors
    CompositionLocalProvider(
        LocalIsDarkTheme provides darkTheme,
        LocalTvColors provides palette,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) TvDarkColorScheme else TvLightColorScheme,
            content = content,
        )
    }
}
