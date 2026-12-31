package com.shunji.app.util

import android.content.Context
import android.content.res.Configuration

object AppPrefs {
    const val NAME = "shunji_settings"
    const val KEY_THEME_MODE = "theme_mode"
    const val THEME_SYSTEM = "system"
    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"

    fun themeMode(context: Context): String =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .getString(KEY_THEME_MODE, THEME_SYSTEM) ?: THEME_SYSTEM

    fun isDark(context: Context, mode: String = themeMode(context)): Boolean = when (mode) {
        THEME_DARK -> true
        THEME_LIGHT -> false
        else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }
}
