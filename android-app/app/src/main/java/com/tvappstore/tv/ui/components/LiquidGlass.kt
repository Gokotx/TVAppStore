package com.tvappstore.tv.ui.components

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Lightweight HaloTV-inspired transparent frosted glass modifier tuned for 60fps on Android TV:
 * - Calm, genuinely transparent dark-tinted glass plate so ambient color flows smoothly through it.
 * - Subtle hairline top-to-bottom specular edge when unfocused; crisp rim when focused.
 * - ZERO heavy per-control drop shadows or drawWithContent radial shaders (keeps low-end TVs smooth).
 */
@Composable
fun Modifier.haloGlassPlate(
    shape: Shape = RoundedCornerShape(50),
    ambientTint: Color = Color(0xFF0A84FF),
    baseDarkColor: Color = Color(0xFF10131A),
    baseAlpha: Float = 0.30f,
    tintStrength: Float = 0.14f,
    focused: Boolean = false,
    borderWidth: Dp = 0.75.dp,
    elevation: Dp = 0.dp,
): Modifier {
    val plateColor = remember(ambientTint, baseDarkColor, baseAlpha, tintStrength, focused) {
        val alpha = if (focused) (baseAlpha + 0.16f).coerceAtMost(0.68f) else baseAlpha
        Color(
            red = (baseDarkColor.red * (1f - tintStrength) + ambientTint.red * tintStrength).coerceIn(0f, 1f),
            green = (baseDarkColor.green * (1f - tintStrength) + ambientTint.green * tintStrength).coerceIn(0f, 1f),
            blue = (baseDarkColor.blue * (1f - tintStrength) + ambientTint.blue * tintStrength).coerceIn(0f, 1f),
            alpha = alpha,
        )
    }

    val rimBrush = remember(focused) {
        if (focused) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.72f),
                1.0f to Color.White.copy(alpha = 0.28f),
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.22f),
                0.55f to Color.White.copy(alpha = 0.08f),
                1.0f to Color.White.copy(alpha = 0.12f),
            )
        }
    }

    return this
        .clip(shape)
        .background(plateColor)
        .border(
            width = if (focused) 1.4.dp else borderWidth,
            brush = rimBrush,
            shape = shape,
        )
}

/**
 * Clean, lightweight active/focused white pill matching HaloTV / tvOS minimalism.
 */
@Composable
fun Modifier.liquidGlassActivePill(
    shape: Shape = RoundedCornerShape(50),
    ambientTint: Color = Color(0xFF0A84FF),
    elevation: Dp = 0.dp,
): Modifier {
    val rimBrush = remember {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.90f),
            1.0f to Color.White.copy(alpha = 0.55f),
        )
    }
    return this
        .clip(shape)
        .background(Color(0xFFF5F5F7))
        .border(width = 0.75.dp, brush = rimBrush, shape = shape)
}

/**
 * Real optical GPU Gaussian blur for static/lightbox ambient layers on Android 12+ (API 31+).
 * Falls back cleanly to unchanged rendering on older devices (API 26–30).
 */
fun Modifier.backdropBlurIfSupported(radiusPx: Float = 84f): Modifier {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        this.graphicsLayer {
            renderEffect = RenderEffect
                .createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
                .asComposeRenderEffect()
        }
    } else {
        this
    }
}