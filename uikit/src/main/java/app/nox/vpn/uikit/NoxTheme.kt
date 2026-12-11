package app.nox.vpn.uikit

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color

enum class NoxThemeMode { System, Light, Dark, Midnight }

data class NoxColors(
    val background: Color, val surface: Color, val text: Color, val muted: Color,
    val line: Color, val accent: Color, val onAccent: Color, val soft: Color, val positive: Color,
    val onPositive: Color = Color.White,
)

val LocalNoxColors = staticCompositionLocalOf {
    NoxColors(Color.White, Color.White, Color.Black, Color.Gray, Color.LightGray,
        Color.Blue, Color.White, Color.LightGray, Color.Green)
}

fun noxPalette(theme: NoxThemeMode, systemDark: Boolean = false): NoxColors {
    val dark = theme == NoxThemeMode.Dark || theme == NoxThemeMode.Midnight ||
        (theme == NoxThemeMode.System && systemDark)
    return when {
        theme == NoxThemeMode.Midnight -> NoxColors(
            Color(0xFF111327), Color(0xFF1A1E36), Color(0xFFF0F2FF), Color(0xFF9DA5C4),
            Color(0xFF353B59), Color(0xFF79DEFF), Color(0xFF101626), Color(0xFF252A45),
            Color(0xFF96E6D0), onPositive = Color(0xFF101626))
        dark -> NoxColors(
            Color(0xFF111110), Color(0xFF1C1C1A), Color(0xFFF1F0E9), Color(0xFFA6A49B),
            Color(0xFF383833), Color(0xFFFF754D), Color(0xFF18130F), Color(0xFF292925),
            Color(0xFFB3E191), onPositive = Color(0xFF142010))
        else -> NoxColors(
            Color(0xFFF0EEE6), Color(0xFFFAF8F1), Color(0xFF191A17), Color(0xFF706F65),
            Color(0xFFD4D2C7), Color(0xFFFF6440), Color(0xFF20140F), Color(0xFFE4E2D6),
            Color(0xFF276443))
    }
}

@Composable
fun NoxTheme(theme: NoxThemeMode, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val dark = theme == NoxThemeMode.Dark || theme == NoxThemeMode.Midnight ||
        (theme == NoxThemeMode.System && systemDark)
    val target = noxPalette(theme, systemDark)
    val background by animateColorAsState(target.background, tween(280), label = "theme-background")
    val surface by animateColorAsState(target.surface, tween(280), label = "theme-surface")
    val colors = target.copy(background = background, surface = surface)
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    CompositionLocalProvider(LocalNoxColors provides colors) {
        MaterialTheme(colorScheme = scheme.copy(
            primary = colors.accent, onPrimary = colors.onAccent,
            background = colors.background, onBackground = colors.text,
            surface = colors.surface, onSurface = colors.text,
            surfaceVariant = colors.soft, onSurfaceVariant = colors.muted,
            outline = colors.line, secondary = colors.positive,
        ), content = content)
    }
}
