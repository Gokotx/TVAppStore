package com.tvappstore.tv.ui.i18n

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

private const val PREFS_NAME = "tvappstore_prefs"
private const val KEY_LANGUAGE = "app_language"

enum class AppLanguage(val code: String, val displayName: String) {
    EN("en", "English"),
    ZH("zh", "简体中文"),
    ;

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: EN
    }
}

/**
 * Automatically adapt to the TV system language; falls back to English.
 */
fun detectSystemLanguage(): AppLanguage {
    val lang = Locale.getDefault().language.lowercase(Locale.ROOT)
    return if (lang.startsWith("zh")) AppLanguage.ZH else AppLanguage.EN
}

data class AppStrings(
    val tabHome: String,
    val tabCategories: String,
    val tabSearch: String,
    val back: String,
    val settingsTitle: String,
    val sectionLanguage: String,
    val languageLabel: String,
    val sectionAbout: String,
    val appNameLabel: String,
    val versionLabel: String,
    val checkUpdateButton: String,
    val checkingUpdate: String,
    val updateUpToDateShort: String,
    val shelfEditorial: String,
    val shelfCharts: String,
    val shelfChartsSubtitle: String,
    val shelfMedia: String,
    val shelfTools: String,
    val shelfAll: String,
    val appsCountSuffix: (Int) -> String,
    val matchingApps: (Int) -> String,
)

val zhAppStrings = AppStrings(
    tabHome = "探索",
    tabCategories = "分类",
    tabSearch = "搜索",
    back = "返回",
    settingsTitle = "设置",
    sectionLanguage = "通用",
    languageLabel = "界面语言",
    sectionAbout = "关于应用",
    appNameLabel = "应用名称",
    versionLabel = "版本",
    checkUpdateButton = "检查更新",
    checkingUpdate = "检查中…",
    updateUpToDateShort = "已是最新",
    shelfEditorial = "编辑精选",
    shelfCharts = "排行榜",
    shelfChartsSubtitle = "热门开源电视应用",
    shelfMedia = "影音与大屏娱乐",
    shelfTools = "桌面与效率工具",
    shelfAll = "全部应用",
    appsCountSuffix = { n -> "$n 款" },
    matchingApps = { n -> "匹配应用（$n）" },
)

val enAppStrings = AppStrings(
    tabHome = "Discover",
    tabCategories = "Categories",
    tabSearch = "Search",
    back = "Back",
    settingsTitle = "Settings",
    sectionLanguage = "General",
    languageLabel = "Language",
    sectionAbout = "About",
    appNameLabel = "App Name",
    versionLabel = "Version",
    checkUpdateButton = "Check Update",
    checkingUpdate = "Checking…",
    updateUpToDateShort = "Up to date",
    shelfEditorial = "Editorial Picks",
    shelfCharts = "Top Charts",
    shelfChartsSubtitle = "Popular Open-Source TV Apps",
    shelfMedia = "Media & Entertainment",
    shelfTools = "Launchers & Tools",
    shelfAll = "All Apps",
    appsCountSuffix = { n -> "$n apps" },
    matchingApps = { n -> "Matching Apps ($n)" },
)

fun stringsFor(language: AppLanguage): AppStrings =
    when (language) {
        AppLanguage.ZH -> zhAppStrings
        AppLanguage.EN -> enAppStrings
    }

val LocalAppStrings = staticCompositionLocalOf { enAppStrings }

fun loadSavedLanguage(context: Context): AppLanguage {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val saved = prefs.getString(KEY_LANGUAGE, null)
    return if (saved != null) AppLanguage.fromCode(saved) else detectSystemLanguage()
}

fun saveLanguage(context: Context, language: AppLanguage) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_LANGUAGE, language.code)
        .apply()
}