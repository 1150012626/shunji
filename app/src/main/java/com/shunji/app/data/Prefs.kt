package com.shunji.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Settings(
    val theme: String = THEME_SYSTEM,
    val fontScale: Float = 1f,
    val ballEnabled: Boolean = true,
    val ballSizeDp: Int = 52,
    val ballAlpha: Float = 0.9f,
    val collapseStyle: String = COLLAPSE_STRIP,
    val recentCount: Int = 5,
    val dndEnabled: Boolean = false,
    val dndStart: Int = 23 * 60,
    val dndEnd: Int = 7 * 60,
    val hideOnMedia: Boolean = true,
    val includeMetaOnCopy: Boolean = false,
    val longImageWidth: Int = 1080,
    val onboarded: Boolean = false,
    val ballSide: String = "right",
    val ballYPortrait: Float = 0.72f,
    val ballYLandscape: Float = 0.62f,
    val guardEnabled: Boolean = false,
) {
    companion object {
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"
        const val COLLAPSE_STRIP = "strip"
        const val COLLAPSE_BALL = "ball"
        const val COLLAPSE_HIDDEN = "hidden"
    }
}

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("shunji_settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<Settings> = _state

    val current: Settings get() = _state.value

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        // 设置页、悬浮服务可能各持有一个 Prefs 实例，写入后所有实例都要刷新。
        _state.value = read()
    }

    init {
        sp.registerOnSharedPreferenceChangeListener(listener)
    }

    private fun read(): Settings {
        val defaults = Settings()
        return Settings(
            theme = sp.getString("theme", defaults.theme) ?: defaults.theme,
            fontScale = sp.getFloat("fontScale", defaults.fontScale).coerceIn(0.85f, 1.3f),
            ballEnabled = sp.getBoolean("ballEnabled", defaults.ballEnabled),
            ballSizeDp = sp.getInt("ballSizeDp", defaults.ballSizeDp).coerceIn(40, 64),
            ballAlpha = sp.getFloat("ballAlpha", defaults.ballAlpha).coerceIn(0.3f, 1f),
            collapseStyle = sp.getString("collapseStyle", defaults.collapseStyle) ?: defaults.collapseStyle,
            recentCount = sp.getInt("recentCount", defaults.recentCount).coerceIn(3, 10),
            dndEnabled = sp.getBoolean("dndEnabled", defaults.dndEnabled),
            dndStart = sp.getInt("dndStart", defaults.dndStart),
            dndEnd = sp.getInt("dndEnd", defaults.dndEnd),
            hideOnMedia = sp.getBoolean("hideOnMedia", defaults.hideOnMedia),
            includeMetaOnCopy = sp.getBoolean("includeMetaOnCopy", defaults.includeMetaOnCopy),
            longImageWidth = if (sp.getInt("longImageWidth", defaults.longImageWidth) == 750) 750 else 1080,
            onboarded = sp.getBoolean("onboarded", defaults.onboarded),
            ballSide = sp.getString("ballSide", defaults.ballSide) ?: defaults.ballSide,
            ballYPortrait = sp.getFloat("ballYPortrait", defaults.ballYPortrait).coerceIn(0.08f, 0.92f),
            ballYLandscape = sp.getFloat("ballYLandscape", defaults.ballYLandscape).coerceIn(0.08f, 0.92f),
            guardEnabled = sp.getBoolean("guardEnabled", defaults.guardEnabled),
        )
    }

    private fun update(transform: (Settings) -> Settings) {
        val next = transform(_state.value)
        sp.edit()
            .putString("theme", next.theme)
            .putFloat("fontScale", next.fontScale)
            .putBoolean("ballEnabled", next.ballEnabled)
            .putInt("ballSizeDp", next.ballSizeDp)
            .putFloat("ballAlpha", next.ballAlpha)
            .putString("collapseStyle", next.collapseStyle)
            .putInt("recentCount", next.recentCount)
            .putBoolean("dndEnabled", next.dndEnabled)
            .putInt("dndStart", next.dndStart)
            .putInt("dndEnd", next.dndEnd)
            .putBoolean("hideOnMedia", next.hideOnMedia)
            .putBoolean("includeMetaOnCopy", next.includeMetaOnCopy)
            .putInt("longImageWidth", next.longImageWidth)
            .putBoolean("onboarded", next.onboarded)
            .putString("ballSide", next.ballSide)
            .putFloat("ballYPortrait", next.ballYPortrait)
            .putFloat("ballYLandscape", next.ballYLandscape)
            .putBoolean("guardEnabled", next.guardEnabled)
            .apply()
        _state.value = next
    }

    fun setTheme(value: String) = update { it.copy(theme = value) }
    fun setFontScale(value: Float) = update { it.copy(fontScale = value) }
    fun setBallEnabled(value: Boolean) = update { it.copy(ballEnabled = value) }
    fun setBallSizeDp(value: Int) = update { it.copy(ballSizeDp = value) }
    fun setBallAlpha(value: Float) = update { it.copy(ballAlpha = value) }
    fun setCollapseStyle(value: String) = update { it.copy(collapseStyle = value) }
    fun setRecentCount(value: Int) = update { it.copy(recentCount = value) }
    fun setDndEnabled(value: Boolean) = update { it.copy(dndEnabled = value) }
    fun setDndRange(start: Int, end: Int) = update { it.copy(dndStart = start, dndEnd = end) }
    fun setHideOnMedia(value: Boolean) = update { it.copy(hideOnMedia = value) }
    fun setIncludeMetaOnCopy(value: Boolean) = update { it.copy(includeMetaOnCopy = value) }
    fun setLongImageWidth(value: Int) = update { it.copy(longImageWidth = value) }
    fun setOnboarded(value: Boolean) = update { it.copy(onboarded = value) }
    fun setGuardEnabled(value: Boolean) = update { it.copy(guardEnabled = value) }

    fun setBallSide(side: String, y: Float, landscape: Boolean) = update {
        if (landscape) it.copy(ballSide = side, ballYLandscape = y.coerceIn(0.08f, 0.92f))
        else it.copy(ballSide = side, ballYPortrait = y.coerceIn(0.08f, 0.92f))
    }

    fun ballY(landscape: Boolean): Float =
        if (landscape) _state.value.ballYLandscape else _state.value.ballYPortrait

    fun close() {
        sp.unregisterOnSharedPreferenceChangeListener(listener)
    }
}
