package com.tvappstore.tv.ui.i18n

import com.tvappstore.tv.data.model.AppEntry

/**
 * Resolves catalog fields that exist in both Chinese and English.
 *
 * Contract:
 * - `name` / `summary` / `description` hold Chinese copy when a real Chinese source exists,
 *   otherwise they fall back to the English source text.
 * - `nameEn` / `summaryEn` / `descriptionEn` hold the English copy when available.
 * Nothing is machine-translated; a missing language simply falls back to the other one.
 */
fun AppEntry.localizedName(language: AppLanguage): String = when (language) {
    AppLanguage.ZH -> name.ifBlank { nameEn.orEmpty() }
    AppLanguage.EN -> nameEn?.takeIf { it.isNotBlank() } ?: name
}

/** Secondary name shown next to the developer when it differs from the primary one. */
fun AppEntry.localizedSecondaryName(language: AppLanguage): String? = when (language) {
    AppLanguage.ZH -> nameEn?.takeIf { it.isNotBlank() && it != name }
    AppLanguage.EN -> name.takeIf { it.isNotBlank() && it != localizedName(language) && !it.containsCjk() }
}

fun AppEntry.localizedSummary(language: AppLanguage): String = when (language) {
    AppLanguage.ZH -> summary
    AppLanguage.EN -> summaryEn?.takeIf { it.isNotBlank() } ?: summary
}

fun AppEntry.localizedDescription(language: AppLanguage): String = when (language) {
    AppLanguage.ZH -> description
    AppLanguage.EN -> descriptionEn?.takeIf { it.isNotBlank() } ?: description
}

fun String.containsCjk(): Boolean = any { ch ->
    ch in '\u4e00'..'\u9fff' || ch in '\u3400'..'\u4dbf'
}

val categoryOrder: List<String> = listOf(
    "all",
    "media-center",
    "video-player",
    "streaming",
    "iptv",
    "launcher",
    "browser",
    "file-manager",
    "games",
    "system-tools",
)

private val categoryLabelsZh = mapOf(
    "all" to "全部",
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

private val categoryLabelsEn = mapOf(
    "all" to "All",
    "media-center" to "Media Center",
    "video-player" to "Video Player",
    "streaming" to "Streaming",
    "iptv" to "IPTV",
    "launcher" to "Launcher",
    "browser" to "TV Browser",
    "file-manager" to "File Manager",
    "games" to "Games",
    "system-tools" to "System Tools",
    "music" to "Music",
)

/** Single source of truth for category labels in both languages. */
fun localizedCategoryLabel(categoryId: String?, language: AppLanguage): String {
    val labels = if (language == AppLanguage.ZH) categoryLabelsZh else categoryLabelsEn
    return labels[categoryId] ?: stringsFor(language).categoryFallback
}
