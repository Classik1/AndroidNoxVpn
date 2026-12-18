@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package app.nox.vpn.uikit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CompletableDeferred

enum class NoxThemeMode { System, Light, Dark, Midnight }

val NoxSans = FontFamily(
    Font(R.font.manrope, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.manrope, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.manrope, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.manrope, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    Font(R.font.manrope, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800))),
)

private val NoxTypography = Typography(
    displayLarge = TextStyle(fontFamily = NoxSans, fontWeight = FontWeight.ExtraBold, fontSize = 56.sp, letterSpacing = (-2).sp),
    headlineLarge = TextStyle(fontFamily = NoxSans, fontWeight = FontWeight.ExtraBold, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-1.5).sp),
    headlineMedium = TextStyle(fontFamily = NoxSans, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-1).sp),
    titleLarge = TextStyle(fontFamily = NoxSans, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = NoxSans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 23.sp),
    titleSmall = TextStyle(fontFamily = NoxSans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = NoxSans, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = NoxSans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = NoxSans, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = NoxSans, fontWeight = FontWeight.Bold, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = NoxSans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = NoxSans, fontWeight = FontWeight.Medium, fontSize = 10.sp),
)

data class NoxColors(
    val background: Color, val surface: Color, val text: Color, val muted: Color,
    val line: Color, val accent: Color, val onAccent: Color, val soft: Color, val positive: Color,
    val onPositive: Color = Color.White,
)

val LocalNoxColors = staticCompositionLocalOf {
    NoxColors(Color.White, Color.White, Color.Black, Color.Gray, Color.LightGray,
        Color.Blue, Color.White, Color.LightGray, Color.Green)
}

class NoxRevealOrigin {
    var position: Offset = Offset.Unspecified
    var prepare: (suspend () -> Unit)? = null
    var busy = false
}
val LocalNoxRevealOrigin = staticCompositionLocalOf { NoxRevealOrigin() }
private class ThemeCapture { var ready = false; var image: ImageBitmap? = null }

fun noxPalette(theme: NoxThemeMode, systemDark: Boolean = false): NoxColors {
    val dark = theme == NoxThemeMode.Dark || theme == NoxThemeMode.Midnight ||
        (theme == NoxThemeMode.System && systemDark)
    return when {
        theme == NoxThemeMode.Midnight -> NoxColors(
            Color(0xFF0D1021), Color(0xFF171D34), Color(0xFFF0EEFF), Color(0xFFA3ADC9),
            Color(0xFF303951), Color(0xFFA9BBFF), Color(0xFF101A3A), Color(0xFF232B46),
            Color(0xFF9BE5CE), onPositive = Color(0xFF112B25))
        dark -> NoxColors(
            Color(0xFF101416), Color(0xFF1B2124), Color(0xFFF5F2EB), Color(0xFFADB4B4),
            Color(0xFF343E42), Color(0xFFFF896C), Color(0xFF2C1710), Color(0xFF252D31),
            Color(0xFFB9E6A7), onPositive = Color(0xFF1B2C15))
        else -> NoxColors(
            Color(0xFFEAECE5), Color(0xFFF9FAF3), Color(0xFF1B211F), Color(0xFF626C64),
            Color(0xFFC4CDC2), Color(0xFFFF6544), Color(0xFF291B14), Color(0xFFDBE1D6),
            Color(0xFF306546))
    }
}

@Composable
fun NoxTheme(theme: NoxThemeMode, animateChanges: Boolean = true, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val dark = theme == NoxThemeMode.Dark || theme == NoxThemeMode.Midnight ||
        (theme == NoxThemeMode.System && systemDark)
    val target = noxPalette(theme, systemDark)
    val colors = target
    val origin = remember { NoxRevealOrigin() }
    val captured = remember { ThemeCapture() }
    val snapshot = rememberGraphicsLayer()
    var captureRequest by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    origin.prepare = {
        val request = CompletableDeferred<Unit>()
        captureRequest = request
        try {
            captured.image = runCatching {
                withTimeoutOrNull(96L) {
                    request.await()
                    snapshot.toImageBitmap()
                }
            }.getOrNull()
        } finally { captureRequest = null }
    }
    val preview = LocalInspectionMode.current
    val reveal = remember(target) { Animatable(if (captured.ready && !preview && animateChanges) 0f else 1f) }
    LaunchedEffect(reveal) {
        reveal.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        captured.ready = false
        captured.image = null
    }
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    CompositionLocalProvider(LocalNoxColors provides colors, LocalNoxRevealOrigin provides origin) {
        MaterialTheme(colorScheme = scheme.copy(
            primary = colors.accent, onPrimary = colors.onAccent,
            primaryContainer = colors.soft, onPrimaryContainer = colors.text,
            background = colors.background, onBackground = colors.text,
            surface = colors.surface, onSurface = colors.text,
            surfaceVariant = colors.soft, onSurfaceVariant = colors.muted,
            outline = colors.line, secondary = colors.positive,
            onSecondary = colors.onPositive, outlineVariant = colors.line,
            secondaryContainer = colors.soft, onSecondaryContainer = colors.text,
            tertiary = colors.accent, onTertiary = colors.onAccent,
            tertiaryContainer = colors.soft, onTertiaryContainer = colors.text,
            surfaceContainer = colors.soft, surfaceContainerHigh = colors.soft,
        ), typography = NoxTypography,
            shapes = Shapes(small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                large = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)),
            content = {
                Box(Modifier.drawWithContent {
                    if (reveal.value < 1f && captured.ready) {
                        val old = captured.image
                        if (old != null) drawImage(old) else drawLayer(snapshot)
                        val center = origin.position.takeIf { it != Offset.Unspecified }
                            ?: Offset(size.width * .7f, size.height * .6f)
                        val radius = maxOf(
                            hypot(center.x, center.y), hypot(size.width - center.x, center.y),
                            hypot(center.x, size.height - center.y),
                            hypot(size.width - center.x, size.height - center.y),
                        ) * reveal.value
                        val aperture = Path().apply { addOval(Rect(center, radius)) }
                        clipPath(aperture) { this@drawWithContent.drawContent() }
                    } else if (captureRequest != null) {
                        // Only the theme-change frame takes the offscreen path.
                        snapshot.record { this@drawWithContent.drawContent() }
                        captured.ready = true
                        drawLayer(snapshot)
                        captureRequest?.complete(Unit)
                    } else {
                        // Normal navigation, scrolling and connection animation draw directly.
                        drawContent()
                    }
                }) { content() }
            })
    }
}
