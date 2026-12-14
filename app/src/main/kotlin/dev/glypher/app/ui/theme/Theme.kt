package dev.glypher.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Monochrome, OLED-black, one red accent: in the spirit of the hardware it drives. */
object GlypherColors {
    val Black = Color(0xFF000000)
    val Surface = Color(0xFF111111)
    val SurfaceHigh = Color(0xFF1C1C1C)
    val Outline = Color(0xFF2E2E2E)
    val White = Color(0xFFF2F2F2)
    val Muted = Color(0xFF8A8A8A)
    val Red = Color(0xFFD71921)

    /** Unlit LED, from Nothing's preview spec (#1C1C1C). */
    val LedOff = Color(0xFF1C1C1C)
    val LedOn = Color(0xFFFFFFFF)
}

private val colors = darkColorScheme(
    primary = GlypherColors.White,
    onPrimary = GlypherColors.Black,
    secondary = GlypherColors.Red,
    onSecondary = GlypherColors.White,
    tertiary = GlypherColors.Red,
    background = GlypherColors.Black,
    onBackground = GlypherColors.White,
    surface = GlypherColors.Black,
    onSurface = GlypherColors.White,
    surfaceVariant = GlypherColors.Surface,
    onSurfaceVariant = GlypherColors.Muted,
    surfaceContainer = GlypherColors.Surface,
    surfaceContainerHigh = GlypherColors.SurfaceHigh,
    outline = GlypherColors.Outline,
    error = GlypherColors.Red,
)

private val mono = FontFamily.Monospace

private val typography = Typography(
    headlineMedium = TextStyle(fontFamily = mono, fontWeight = FontWeight.Medium, fontSize = 26.sp, letterSpacing = 1.sp),
    titleLarge = TextStyle(fontFamily = mono, fontWeight = FontWeight.Medium, fontSize = 20.sp, letterSpacing = 0.5.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 16.sp),
    labelSmall = TextStyle(fontFamily = mono, fontSize = 11.sp, letterSpacing = 1.sp),
    labelMedium = TextStyle(fontFamily = mono, fontSize = 12.sp, letterSpacing = 0.8.sp),
)

@Composable
fun GlypherTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
