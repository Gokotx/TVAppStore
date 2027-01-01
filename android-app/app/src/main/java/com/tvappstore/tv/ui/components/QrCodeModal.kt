package com.tvappstore.tv.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.tvappstore.tv.ui.i18n.LocalAppStrings
import com.tvappstore.tv.ui.theme.LocalIsDarkTheme
import com.tvappstore.tv.ui.theme.TvColors

@Composable
fun TvInfoIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 24.dp,
) {
    var focused by remember { mutableStateOf(false) }
    val darkTheme = LocalIsDarkTheme.current
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val s = if (focused) 1.15f else 1f
                scaleX = s
                scaleY = s
            }
            .then(
                when {
                    focused -> Modifier
                        .shadow(12.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.45f))
                        .clip(CircleShape)
                        .background(TvColors.SolidFocusBg)
                    !darkTheme -> Modifier.tvGlassPlate(
                        shape = CircleShape,
                        ambientTint = Color(0xFF0A84FF),
                        baseColor = TvColors.GlassBackBase,
                        baseAlpha = TvColors.GlassBackAlpha,
                        tintStrength = 0.14f,
                        borderWidth = 0.85.dp,
                    )
                    else -> Modifier
                        .clip(CircleShape)
                        .background(TvColors.ChipFill)
                        .border(0.75.dp, TvColors.GlassBorder, CircleShape)
                },
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "i",
            color = if (focused) TvColors.SolidFocusInk else TvColors.ChipInk,
            fontSize = (size.value * 0.54f).sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun TvQrCodeModal(
    title: String,
    subtitle: String,
    url: String,
    accentTint: Color = Color(0xFF0A84FF),
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val focusRequester = remember { FocusRequester() }
    val qrBitmap = remember(url) { generateQrBitmap(url, sizePx = 420) }

    BackHandler(onBack = onDismiss)
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Scrim)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    event.key in setOf(Key.Back, Key.Escape, Key.DirectionCenter, Key.Enter)
                ) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .tvGlassPlate(
                    shape = RoundedCornerShape(24.dp),
                    ambientTint = accentTint,
                    baseColor = TvColors.GlassModalBase,
                    baseAlpha = TvColors.GlassModalAlpha,
                    tintStrength = 0.05f,
                    borderWidth = 1.dp,
                    elevation = 24.dp,
                )
                .padding(horizontal = 32.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = title,
                color = TvColors.OnSurface,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = subtitle,
                color = TvColors.OnSurfaceSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
            )
            Box(
                modifier = Modifier
                    .size(212.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White)
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (qrBitmap != null) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = strings.qrContentDescription,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(strings.qrUnavailable, color = Color.DarkGray, fontSize = 13.sp)
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = strings.closeHint,
                    color = TvColors.OnSurfaceMuted,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

internal fun generateQrBitmap(content: String, sizePx: Int): Bitmap? {
    return runCatching {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 1,
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (matrix.get(x, y)) AndroidColor.BLACK else AndroidColor.WHITE
            }
        }
        Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        }
    }.getOrNull()
}