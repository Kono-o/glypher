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
import java.io.File

/**
 * Colours of Nothing's own Glyph screens (Glyph app, Always-on Glyph Toy picker): OLED black,
 * charcoal grouped cards, white text, grey secondary text, and red used sparingly for "live".
 */
object GlypherColors {
    val Black = Color(0xFF000000)
    /** Grouped-list and tile background. */
    val Card = Color(0xFF191919)
    val CardPressed = Color(0xFF303030)
    val Outline = Color(0xFF333333)
    /** Buttons on a pressed or selected card. */
    val Raised = Color(0xFF474747)
    val White = Color(0xFFFFFFFF)
    val Muted = Color(0xFFB3B3B3)
    val Faint = Color(0xFF8D8D8D)
    val Red = Color(0xFFF63535)

    /** Unlit LED in previews, as in Nothing's own toy thumbnails. */
    val LedOff = Color(0xFF1F1F1F)
    val LedOn = Color(0xFFFFFFFF)

    // Kept for older call sites.
    val Surface = Card
}

/**
 * Nothing OS ships its typefaces as world-readable system fonts. Glypher uses them where they
 * exist (never bundling them) and falls back to platform fonts elsewhere:
 * NType82 Headline for page titles, Ndot 57 for dot-matrix numerals, Lettera Mono for data.
 */
object NothingFonts {
    private fun load(name: String): FontFamily? = try {
        val file = File("/system/fonts", name)
        if (file.canRead()) FontFamily(android.graphics.Typeface.createFromFile(file)) else null
    } catch (e: RuntimeException) {
        null
    }

    val headline: FontFamily = load("NType82-Headline.otf") ?: FontFamily.Serif
    val dot: FontFamily = load("Ndot-57.otf") ?: FontFamily.Monospace
    val mono: FontFamily = load("LetteraMonoLL-Regular.otf") ?: FontFamily.Monospace
    val body: FontFamily = FontFamily.Default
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
    surfaceVariant = GlypherColors.Card,
    onSurfaceVariant = GlypherColors.Muted,
    surfaceContainer = GlypherColors.Card,
    surfaceContainerHigh = GlypherColors.Card,
    surfaceContainerHighest = GlypherColors.CardPressed,
    outline = GlypherColors.Outline,
    outlineVariant = GlypherColors.Outline,
    error = GlypherColors.Red,
)

private val typography = Typography(
    // Page titles: "Always-on Glyph Toy", "Flip to Glyph".
    displaySmall = TextStyle(fontFamily = NothingFonts.headline, fontSize = 42.sp, lineHeight = 48.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = NothingFonts.headline, fontSize = 26.sp, lineHeight = 32.sp),
    // List and tile titles.
    titleLarge = TextStyle(fontFamily = NothingFonts.body, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = NothingFonts.body, fontSize = 17.sp, lineHeight = 22.sp),
    // Secondary lines under titles.
    bodyLarge = TextStyle(fontFamily = NothingFonts.body, fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontFamily = NothingFonts.body, fontSize = 14.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontFamily = NothingFonts.body, fontSize = 13.sp, lineHeight = 18.sp),
    // Section headers: "System", "Tools", "Triggers".
    labelLarge = TextStyle(fontFamily = NothingFonts.body, fontSize = 14.sp, lineHeight = 19.sp),
    labelMedium = TextStyle(fontFamily = NothingFonts.mono, fontSize = 12.sp, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontFamily = NothingFonts.mono, fontSize = 11.sp, letterSpacing = 0.6.sp),
)

/** Dot-matrix numerals and short labels (Ndot 57), e.g. priority numbers and percentages. */
val DotStyle = TextStyle(fontFamily = NothingFonts.dot, fontSize = 22.sp, fontWeight = FontWeight.Normal, letterSpacing = 1.sp)

@Composable
fun GlypherTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
