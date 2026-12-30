package com.tvappstore.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tvappstore.tv.ui.theme.LocalIsDarkTheme
import com.tvappstore.tv.ui.theme.TvColors

/**
 * Theme-aware glass plate built on top of the untouched [haloGlassPlate] primitive.
 * Adds a subtle dark outline in light mode so translucent surfaces stay legible on a
 * bright tvOS-style background, while leaving the original white rim in dark mode.
 */
@Composable
fun Modifier.tvGlassPlate(
    shape: Shape = RoundedCornerShape(50),
    ambientTint: Color = TvColors.Primary,
    baseColor: Color,
    baseAlpha: Float,
    tintStrength: Float = 0.12f,
    focused: Boolean = false,
    borderWidth: Dp = 0.75.dp,
    elevation: Dp = 0.dp,
): Modifier {
    val plate = haloGlassPlate(
        shape = shape,
        ambientTint = ambientTint,
        baseDarkColor = baseColor,
        baseAlpha = baseAlpha,
        tintStrength = tintStrength,
        focused = focused,
        borderWidth = borderWidth,
        elevation = elevation,
    )
    val outline = TvColors.GlassOutline
    return if (outline.alpha > 0f) {
        plate.border(borderWidth, outline, shape)
    } else {
        plate
    }
}

/**
 * Light-mode focus halo drawn behind a focused card: a high-contrast dark rounded outline with
 * a small gap around the artwork, so focus is clearly visible on the bright background without
 * changing layout. Only repaints when the focus state changes.
 */
fun Modifier.tvLightFocusHalo(
    focused: Boolean,
    cornerRadius: Dp,
    ringColor: Color,
    enabled: Boolean,
    gap: Dp = 3.dp,
    strokeWidth: Dp = 3.dp,
): Modifier {
    if (!enabled) return this
    return this.drawBehind {
        if (!focused) return@drawBehind
        val outset = gap.toPx()
        val stroke = strokeWidth.toPx()
        val radius = cornerRadius.toPx() + outset
        drawRoundRect(
            color = ringColor,
            topLeft = Offset(-outset, -outset),
            size = Size(size.width + outset * 2f, size.height + outset * 2f),
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(width = stroke),
        )
    }
}

/**
 * Focused/active liquid-glass pill. Dark mode keeps the original white capsule; light mode
 * uses the contrast-inverted dark capsule with white ink so it never washes out on the
 * bright tvOS background (while staying legible over dark artwork thanks to its rim/shadow).
 */
@Composable
fun Modifier.tvActivePill(
    shape: Shape = RoundedCornerShape(50),
    ambientTint: Color = TvColors.Primary,
    elevation: Dp = 0.dp,
): Modifier {
    if (LocalIsDarkTheme.current) {
        val pill = liquidGlassActivePill(
            shape = shape,
            ambientTint = ambientTint,
            elevation = elevation,
        )
        val outline = TvColors.ActivePillOutline
        return if (outline.alpha > 0f) {
            pill.border(1.dp, outline, shape)
        } else {
            pill
        }
    }
    // Match the light-mode Back button focused look exactly: solid dark capsule with soft shadow.
    return this
        .shadow(
            elevation = 12.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.45f),
            spotColor = Color.Black.copy(alpha = 0.45f),
        )
        .clip(shape)
        .background(TvColors.SolidFocusBg, shape)
}
