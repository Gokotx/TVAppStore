package com.tvappstore.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

val LocalIsDarkTheme = staticCompositionLocalOf { true }

object TvColors {
    // Authentic Apple TV (tvOS) App Store dark palette
    val Background = Color(0xFF000000)
    val BackgroundElevated = Color(0xFF0A0A0C)
    val Surface = Color(0xFF1C1C1E)
    val SurfaceElevated = Color(0xFF2C2C2E)
    val GlassFill = Color(0xFF2A2A2E).copy(alpha = 0.72f)
    val GlassBorder = Color.White.copy(alpha = 0.14f)
    val Divider = Color.White.copy(alpha = 0.10f)

    val Primary = Color(0xFF0A84FF)
    val ActivePillBg = Color(0xFFF5F5F7)
    val ActivePillInk = Color(0xFF000000)
    val FocusRing = Color(0xFFF5F5F7)

    val OnSurface = Color(0xFFF5F5F7)
    val OnSurfaceSecondary = Color(0xFFD1D1D6)
    val OnSurfaceMuted = Color(0xFF98989D)
    val OnSurfaceSubtle = Color(0xFF636366)

    val CompatGood = Color(0xFF30D158)
    val CompatWarn = Color(0xFFFF9F0A)
    val CompatBad = Color(0xFFFF453A)
}

private val TvDarkColorScheme = darkColorScheme(
    primary = TvColors.Primary,
    background = TvColors.Background,
    surface = TvColors.Surface,
    surfaceVariant = TvColors.SurfaceElevated,
    onSurface = TvColors.OnSurface,
    onSurfaceVariant = TvColors.OnSurfaceMuted,
)

@Composable
fun TvAppStoreTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalIsDarkTheme provides true) {
        MaterialTheme(
            colorScheme = TvDarkColorScheme,
            content = content,
        )
    }
}