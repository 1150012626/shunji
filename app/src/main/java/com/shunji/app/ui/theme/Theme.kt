package com.shunji.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shunji.app.R

@Immutable
data class ShunjiColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val surfaceStrong: Color,
    val card: Color,
    val cardBorder: Color,
    val primary: Color,
    val primaryDeep: Color,
    val onPrimary: Color,
    val accentSoft: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val outline: Color,
    val outlineStrong: Color,
    val success: Color,
    val warning: Color
)

private val LightColors = ShunjiColors(
    isDark = false,
    background = Color(0xFFF7F2E8),
    surface = Color(0xFFFFFDF9),
    surfaceAlt = Color(0xFFF2EADF),
    surfaceStrong = Color(0xFFEBE0D1),
    card = Color(0xFFFFFEFB),
    cardBorder = Color(0xFFECE3D5),
    primary = Color(0xFFB85C38),
    primaryDeep = Color(0xFF9B4A2B),
    onPrimary = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFFBEDE4),
    textPrimary = Color(0xFF2C2520),
    textSecondary = Color(0xFF63584F),
    textMuted = Color(0xFF8E8277),
    outline = Color(0xFFE7DCCB),
    outlineStrong = Color(0xFFD8C8B3),
    success = Color(0xFF4E7D64),
    warning = Color(0xFFB97A24)
)

private val DarkColors = ShunjiColors(
    isDark = true,
    background = Color(0xFF17120F),
    surface = Color(0xFF201A16),
    surfaceAlt = Color(0xFF2A231D),
    surfaceStrong = Color(0xFF332A23),
    card = Color(0xFF211B17),
    cardBorder = Color(0xFF372D25),
    primary = Color(0xFFE59A72),
    primaryDeep = Color(0xFFC97C54),
    onPrimary = Color(0xFF2A1309),
    accentSoft = Color(0xFF36251C),
    textPrimary = Color(0xFFF5ECE1),
    textSecondary = Color(0xFFC8B8A6),
    textMuted = Color(0xFF988A7B),
    outline = Color(0xFF3A3028),
    outlineStrong = Color(0xFF4B3D32),
    success = Color(0xFF7FB398),
    warning = Color(0xFFE1A85B)
)

val LocalShunjiColors = staticCompositionLocalOf { LightColors }

object AppTheme {
    val colors: ShunjiColors
        @Composable get() = LocalShunjiColors.current
}

/** 霞鹜文楷只用于笔记正文、卡片内容与悬浮输入区；其余界面使用系统无衬线字体。 */
val WenKaiFontFamily = FontFamily(
    Font(R.font.lxgw_wenkai, weight = FontWeight.Normal, style = androidx.compose.ui.text.font.FontStyle.Normal)
)

val NoteBodyStyle = TextStyle(
    fontFamily = WenKaiFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 18.sp,
    lineHeight = 29.sp,
    letterSpacing = 0.2.sp
)

fun categoryAccent(category: String, isDark: Boolean): Color = when (category) {
    "灵感" -> if (isDark) Color(0xFFE9A26B) else Color(0xFFC47742)
    "待办" -> if (isDark) Color(0xFF93B4D8) else Color(0xFF58799E)
    "生活" -> if (isDark) Color(0xFF9BC28D) else Color(0xFF66885B)
    "工作" -> if (isDark) Color(0xFFB9A2DE) else Color(0xFF8265A6)
    else -> if (isDark) Color(0xFFB7A999) else Color(0xFF7B6E62)
}

@Composable
fun ShunjiTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val colors = if (darkTheme) DarkColors else LightColors
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = colors.primary,
            onPrimary = colors.onPrimary,
            primaryContainer = colors.accentSoft,
            onPrimaryContainer = colors.textPrimary,
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.surface,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceAlt,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.outlineStrong,
            secondary = colors.success
        )
    } else {
        lightColorScheme(
            primary = colors.primary,
            onPrimary = colors.onPrimary,
            primaryContainer = colors.accentSoft,
            onPrimaryContainer = colors.textPrimary,
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.surface,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceAlt,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.outlineStrong,
            secondary = colors.success
        )
    }
    MaterialTheme(
        colorScheme = scheme,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(10.dp),
            small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp)
        )
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalShunjiColors provides colors,
            content = content
        )
    }
}
