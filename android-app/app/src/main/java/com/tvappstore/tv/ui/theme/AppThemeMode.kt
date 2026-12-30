package com.tvappstore.tv.ui.theme

import android.content.Context

private const val PREFS_NAME = "tvappstore_prefs"
private const val KEY_THEME_MODE = "app_theme_mode"

enum class AppThemeMode(val code: String) {
    DARK("dark"),
    LIGHT("light"),
    AUTO("auto"),
    ;

    companion object {
        fun fromCode(code: String?): AppThemeMode =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: AUTO
    }
}

fun loadSavedThemeMode(context: Context): AppThemeMode {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    return AppThemeMode.fromCode(prefs.getString(KEY_THEME_MODE, null))
}

fun saveThemeMode(context: Context, mode: AppThemeMode) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_THEME_MODE, mode.code)
        .apply()
}
