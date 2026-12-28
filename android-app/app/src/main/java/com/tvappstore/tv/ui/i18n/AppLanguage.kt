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
    val updatePageTitle: String,
    val updateCheckingTitle: String,
    val updateCheckingSubtitle: String,
    val updateNoReleaseTitle: String,
    val updateNoReleaseHint: String,
    val updateUpToDateTitle: String,
    val updateUpToDateVersion: (String) -> String,
    val updateFailedTitle: String,
    val updateRetry: String,
    val updateRecheck: String,
    val updateAvailableSubtitle: (String) -> String,
    val updateCheckNetworkError: String,
    val updateCheckRateLimited: String,
    val updateCheckHttpError: (Int) -> String,
    val updateCheckInvalid: String,
    val updateDownloadAndInstall: String,
    val updateDownloadingStage: String,
    val updateVerifying: String,
    val updateInstall: String,
    val updateCancelDownload: String,
    val updateReadySubtitle: String,
    val updateDownloadFailed: String,
    val updateOpenRelease: String,
    val updateNoApk: String,
    val updatePermissionHint: String,
    val updateInstallLaunchFailed: String,
    val updateOpenReleaseFailed: String,
    val updateReleaseNotesPrefix: String,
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
    updatePageTitle = "软件更新",
    updateCheckingTitle = "正在检查更新…",
    updateCheckingSubtitle = "正在连接 GitHub Releases",
    updateNoReleaseTitle = "暂无可用更新",
    updateNoReleaseHint = "开发者尚未在 GitHub Releases 发布正式版本",
    updateUpToDateTitle = "已是最新版本",
    updateUpToDateVersion = { v -> "TVAppStore v$v 是当前最新版本" },
    updateFailedTitle = "无法检查更新",
    updateRetry = "重试",
    updateRecheck = "重新检查",
    updateAvailableSubtitle = { v -> "发现新版本 · 当前版本 v$v" },
    updateCheckNetworkError = "网络连接失败，请检查网络后重试",
    updateCheckRateLimited = "请求过于频繁，请稍后再试",
    updateCheckHttpError = { code -> "检查更新失败（HTTP $code）" },
    updateCheckInvalid = "更新服务返回异常，请稍后重试",
    updateDownloadAndInstall = "下载并安装",
    updateDownloadingStage = "正在下载更新",
    updateVerifying = "正在校验安装包…",
    updateInstall = "安装更新",
    updateCancelDownload = "取消下载",
    updateReadySubtitle = "更新包已下载完成，可以安装",
    updateDownloadFailed = "下载失败，请重试",
    updateOpenRelease = "打开发布页面",
    updateNoApk = "该版本未提供 APK 安装包",
    updatePermissionHint = "请允许本应用安装未知来源应用后重试",
    updateInstallLaunchFailed = "无法启动安装程序，请打开发布页面手动下载",
    updateOpenReleaseFailed = "无法打开发布页面",
    updateReleaseNotesPrefix = "更新内容",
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
    updatePageTitle = "Software Update",
    updateCheckingTitle = "Checking for Updates…",
    updateCheckingSubtitle = "Contacting GitHub Releases",
    updateNoReleaseTitle = "No Updates Available",
    updateNoReleaseHint = "No release has been published on GitHub Releases yet",
    updateUpToDateTitle = "You're Up to Date",
    updateUpToDateVersion = { v -> "TVAppStore v$v is the latest version" },
    updateFailedTitle = "Unable to Check for Updates",
    updateRetry = "Try Again",
    updateRecheck = "Check Again",
    updateAvailableSubtitle = { v -> "New version available · You have v$v" },
    updateCheckNetworkError = "Network error. Please check your connection and try again",
    updateCheckRateLimited = "Too many requests. Please try again later",
    updateCheckHttpError = { code -> "Update check failed (HTTP $code)" },
    updateCheckInvalid = "The update service returned an invalid response",
    updateDownloadAndInstall = "Download & Install",
    updateDownloadingStage = "Downloading update",
    updateVerifying = "Verifying package…",
    updateInstall = "Install Update",
    updateCancelDownload = "Cancel Download",
    updateReadySubtitle = "Update downloaded and verified. Ready to install",
    updateDownloadFailed = "Download failed. Please try again",
    updateOpenRelease = "Open Release Page",
    updateNoApk = "This release has no APK asset",
    updatePermissionHint = "Allow installing from unknown sources for TVAppStore, then try again",
    updateInstallLaunchFailed = "Could not start the installer. Open the release page to download it manually",
    updateOpenReleaseFailed = "Could not open the release page",
    updateReleaseNotesPrefix = "What's New",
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