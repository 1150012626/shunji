package com.shun.app.ui

import android.app.Activity
import android.graphics.Color
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.shun.app.R
import com.shun.app.data.Settings

data class ShunjiPalette(
    val paper: ComposeColor,
    val paperDeep: ComposeColor,
    val surface: ComposeColor,
    val ink: ComposeColor,
    val inkSoft: ComposeColor,
    val accent: ComposeColor,
    val accentDeep: ComposeColor,
    val accentSoft: ComposeColor,
    val sage: ComposeColor,
    val sageSoft: ComposeColor,
    val line: ComposeColor,
    val dark: Boolean,
)

private val LightPalette = ShunjiPalette(
    paper = ComposeColor(0xFFF0F6FB),
    paperDeep = ComposeColor(0xFFE2EEF8),
    surface = ComposeColor(0xFFFFFFFF),
    ink = ComposeColor(0xFF162B40),
    inkSoft = ComposeColor(0xFF5F7387),
    accent = ComposeColor(0xFF2F7FBF),
    accentDeep = ComposeColor(0xFF1E5D94),
    accentSoft = ComposeColor(0xFFDDEEFC),
    sage = ComposeColor(0xFF5C819B),
    sageSoft = ComposeColor(0xFFE2EEF6),
    line = ComposeColor(0xFFD8E4EF),
    dark = false,
)

private val DarkPalette = ShunjiPalette(
    paper = ComposeColor(0xFF0D1824),
    paperDeep = ComposeColor(0xFF142333),
    surface = ComposeColor(0xFF1A2C3F),
    ink = ComposeColor(0xFFECF4FB),
    inkSoft = ComposeColor(0xFFA2B6C9),
    accent = ComposeColor(0xFF68B6EC),
    accentDeep = ComposeColor(0xFF3182BC),
    accentSoft = ComposeColor(0xFF173B56),
    sage = ComposeColor(0xFF8BB7CC),
    sageSoft = ComposeColor(0xFF1D394A),
    line = ComposeColor(0xFF2B4258),
    dark = true,
)

val LocalShunji = staticCompositionLocalOf { LightPalette }

/** 仅用于记录正文和卡片内容；界面文字仍使用清晰的无衬线字体。 */
val WenKaiFontFamily = FontFamily(Font(R.font.lxgw_wenkai, weight = FontWeight.Normal))

private val ShunjiTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = 0.5.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = 1.2.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 29.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 25.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 27.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 14.sp,
        lineHeight = 22.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 12.sp,
        letterSpacing = 0.3.sp,
    ),
)

private val ShunjiShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(34.dp),
)

@Composable
fun ShunjiTheme(
    themeMode: String,
    fontScale: Float,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        Settings.THEME_LIGHT -> false
        Settings.THEME_DARK -> true
        else -> isSystemInDarkTheme()
    }
    val palette = if (dark) DarkPalette else LightPalette
    val density = LocalDensity.current
    val colorScheme = if (dark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = ComposeColor(0xFF071E31),
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.ink,
            secondary = palette.sage,
            onSecondary = ComposeColor(0xFF071E31),
            background = palette.paper,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.paperDeep,
            onSurfaceVariant = palette.inkSoft,
            outline = palette.line,
            outlineVariant = palette.line,
            error = ComposeColor(0xFFE4695E),
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = ComposeColor(0xFFFFFFFF),
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.ink,
            secondary = palette.sage,
            onSecondary = ComposeColor(0xFFFFFFFF),
            background = palette.paper,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.paperDeep,
            onSurfaceVariant = palette.inkSoft,
            outline = palette.line,
            outlineVariant = palette.line,
            error = ComposeColor(0xFFB3261E),
        )
    }

    CompositionLocalProvider(
        LocalShunji provides palette,
        LocalDensity provides Density(
            density.density,
            (density.fontScale * fontScale).coerceIn(0.85f, 1.7f)
        ),
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ShunjiTypography,
            shapes = ShunjiShapes,
            content = content,
        )
    }
}

@Composable
fun ShunjiSystemBars(dark: Boolean) {
    val view = LocalView.current
    SideEffect {
        val activity = view.context as? Activity ?: return@SideEffect
        val window = activity.window
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }
}
