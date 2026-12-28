package com.tvappstore.tv.ui

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import com.tvappstore.tv.data.model.AppEntry

data class ArtworkPalette(
    val start: Color,
    val mid: Color,
    val end: Color,
    val accentGlow: Color,
    val monogram: String,
    val categoryLabel: String,
)

object TvArtwork {
    private val categoryNames = mapOf(
        "media-center" to "媒体中心",
        "video-player" to "视频播放",
        "streaming" to "在线串流",
        "iptv" to "IPTV 直播",
        "launcher" to "桌面启动器",
        "browser" to "电视浏览器",
        "file-manager" to "文件管理",
        "games" to "游戏串流",
        "system-tools" to "系统工具",
        "music" to "影音音乐",
    )

    fun categoryLabel(categoryId: String?): String =
        categoryNames[categoryId] ?: "开源应用"

    fun primaryCategoryId(app: AppEntry): String? =
        app.categories.firstOrNull { it.isPrimary }?.id ?: app.categories.firstOrNull()?.id

    /**
     * Extract a balanced Apple TV-style dark ambient palette directly from the app icon bitmap.
     * Uses HSV hue-bucket scoring weighted by saturation and value so white/black backgrounds
     * do not drown out the icon's signature color.
     */
    fun extractPaletteFromBitmap(
        bitmap: Bitmap,
        fallback: ArtworkPalette,
    ): ArtworkPalette {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return fallback

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val buckets = 36 // 10-degree hue bins
        val binWeight = FloatArray(buckets)
        val binHueSum = FloatArray(buckets)
        val binSatSum = FloatArray(buckets)
        val binValSum = FloatArray(buckets)
        var totalChromaticWeight = 0f
        var validPixels = 0

        val hsv = FloatArray(3)
        for (px in pixels) {
            val alpha = AndroidColor.alpha(px)
            if (alpha < 180) continue
            validPixels++
            AndroidColor.colorToHSV(px, hsv)
            val h = hsv[0] // 0..360
            val s = hsv[1] // 0..1
            val v = hsv[2] // 0..1

            // Skip near-white, near-black, and neutral gray pixels when voting for hue
            if (s < 0.18f || v < 0.16f || (s < 0.25f && v > 0.90f)) continue

            val w = s * s * (0.4f + 0.6f * v) * (alpha / 255f)
            val bin = ((h / 10f).toInt()).coerceIn(0, buckets - 1)
            binWeight[bin] += w
            binHueSum[bin] += h * w
            binSatSum[bin] += s * w
            binValSum[bin] += v * w
            totalChromaticWeight += w
        }

        // If icon is genuinely monochrome (or empty), return a neutral dark charcoal palette
        if (validPixels == 0 || totalChromaticWeight < 0.5f) {
            return fallback.copy(
                start = Color(0xFF2E3138),
                mid = Color(0xFF1A1C21),
                end = Color(0xFF0C0D10),
                accentGlow = Color(0xFF8E95A5),
            )
        }

        var bestBin = 0
        var bestScore = -1f
        for (i in 0 until buckets) {
            // Smooth across neighboring hue bins so colors sitting on a boundary merge properly
            val prev = binWeight[(i - 1 + buckets) % buckets] * 0.45f
            val next = binWeight[(i + 1) % buckets] * 0.45f
            val score = binWeight[i] + prev + next
            if (score > bestScore && binWeight[i] > 0f) {
                bestScore = score
                bestBin = i
            }
        }

        val wSum = binWeight[bestBin]
        if (wSum <= 0f) return fallback

        val hue = (binHueSum[bestBin] / wSum).mod(360f)
        val rawSat = (binSatSum[bestBin] / wSum).coerceIn(0f, 1f)
        val rawVal = (binValSum[bestBin] / wSum).coerceIn(0f, 1f)

        val accent = Color(AndroidColor.HSVToColor(floatArrayOf(hue, rawSat.coerceIn(0.50f, 0.88f), rawVal.coerceIn(0.76f, 0.96f))))
        val start = Color(AndroidColor.HSVToColor(floatArrayOf(hue, rawSat.coerceIn(0.42f, 0.72f), 0.44f)))
        val mid = Color(AndroidColor.HSVToColor(floatArrayOf(hue, rawSat.coerceIn(0.38f, 0.65f), 0.22f)))
        val end = Color(AndroidColor.HSVToColor(floatArrayOf(hue, rawSat.coerceIn(0.32f, 0.55f), 0.09f)))

        return fallback.copy(
            start = start,
            mid = mid,
            end = end,
            accentGlow = accent,
        )
    }

    fun paletteFor(app: AppEntry): ArtworkPalette {
        val catId = primaryCategoryId(app)
        val catName = categoryLabel(catId)
        val key = app.id.lowercase()
        val monogram = when {
            "jellyfin" in key -> "JF"
            "smarttube" in key -> "ST"
            "nova" in key -> "NV"
            "moonlight" in key -> "ML"
            "tv-bro" in key -> "TB"
            "aerial" in key -> "AV"
            "just-player" in key -> "JP"
            "mpv" in key -> "MPV"
            "mytv" in key -> "TV"
            "halo" in key -> "HT"
            "amaze" in key -> "AZ"
            else -> (app.nameEn ?: app.name).take(2).uppercase()
        }

        // Neutral initial fallback while the icon loads (avoids flashing blue before real sampling)
        return when {
            "jellyfin" in key -> ArtworkPalette(
                start = Color(0xFF4A2A7A),
                mid = Color(0xFF241645),
                end = Color(0xFF0D091A),
                accentGlow = Color(0xFFAA5CC3),
                monogram = monogram,
                categoryLabel = catName,
            )
            "smarttube" in key -> ArtworkPalette(
                start = Color(0xFF8C1D24),
                mid = Color(0xFF470E14),
                end = Color(0xFF190608),
                accentGlow = Color(0xFFFF453A),
                monogram = monogram,
                categoryLabel = catName,
            )
            "just-player" in key -> ArtworkPalette(
                start = Color(0xFF7D4512),
                mid = Color(0xFF3E2209),
                end = Color(0xFF160B04),
                accentGlow = Color(0xFFFF9F0A),
                monogram = monogram,
                categoryLabel = catName,
            )
            "mpv" in key -> ArtworkPalette(
                start = Color(0xFF5A2D6E),
                mid = Color(0xFF2D163B),
                end = Color(0xFF120818),
                accentGlow = Color(0xFFBF5AF2),
                monogram = monogram,
                categoryLabel = catName,
            )
            else -> ArtworkPalette(
                start = Color(0xFF2E3138),
                mid = Color(0xFF1A1C21),
                end = Color(0xFF0C0D10),
                accentGlow = Color(0xFF8E95A5),
                monogram = monogram,
                categoryLabel = catName,
            )
        }
    }
}