package app.nacre.player.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.nacre.player.R
import app.nacre.player.ui.glass.DarkGlassPalette
import app.nacre.player.ui.glass.LightGlassPalette
import app.nacre.player.ui.glass.LocalGlassPalette

/** Colour tokens of the rebuilt Nacre interface (iOS-style light and dark palettes). */
@Immutable
data class CodaColors(
    val dark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceStrong: Color,
    val text: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val separator: Color,
    val accent: Color,
    val accentDeep: Color,
    val accentSoft: Color,
    val floatingBar: Color,
    val floatingInactive: Color,
)

val LightCodaColors = CodaColors(
    dark = false,
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFF2F2F7),
    surfaceStrong = Color(0xFFE5E5EA),
    text = Color(0xFF000000),
    textSecondary = Color(0xFF8A8A8E),
    textTertiary = Color(0xFFC7C7CC),
    separator = Color(0xFFE5E5EA),
    accent = Color(0xFFEC4949),
    accentDeep = Color(0xFFC92929),
    accentSoft = Color(0xFFFCE7E7),
    floatingBar = Color(0xFFF6F6F6),
    floatingInactive = Color(0xFF8A8A8E),
)

val DarkCodaColors = CodaColors(
    dark = true,
    background = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    surfaceStrong = Color(0xFF2C2C2E),
    text = Color(0xFFFFFFFF),
    textSecondary = Color(0xFF98989F),
    textTertiary = Color(0xFF5A5A5F),
    separator = Color(0xFF2C2C2E),
    accent = Color(0xFFFF5B52),
    accentDeep = Color(0xFFE0433A),
    accentSoft = Color(0xFF3A1D1D),
    floatingBar = Color(0xFF1E1E20),
    floatingInactive = Color(0xFF8E8E93),
)

val LocalCodaColors = staticCompositionLocalOf { LightCodaColors }

/** Theme entry point: provides the light or dark [CodaColors] and the matching glass palette. */
@Composable
fun CodaTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalCodaColors provides if (dark) DarkCodaColors else LightCodaColors,
        LocalGlassPalette provides if (dark) DarkGlassPalette else LightGlassPalette,
        content = content,
    )
}

/** Access to the current palette: `CodaTheme.colors`. */
object CodaTheme {
    val colors: CodaColors
        @Composable
        @ReadOnlyComposable
        get() = LocalCodaColors.current
}

/** Allo roundness by role: display and titles a little sharper, labels roundest. */
object AlloRound {
    const val Display = 34f
    const val Title = 42f
    const val Body = 48f
    const val Label = 56f
}

/**
 * Allo (https://allo.joshpuckett.me) on one optical size and roundness, from
 * the one bundled variable font. Each weight pins its own wght value (a
 * slightly fuller text weight, a calm medium, a clear semibold, a bold), so
 * Compose never fakes a bold.
 */
private fun alloFamily(opsz: Float, rond: Float): FontFamily {
    fun face(weight: FontWeight, wght: Int) = Font(
        resId = R.font.allo_variable,
        weight = weight,
        style = FontStyle.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(wght),
            FontVariation.Setting("opsz", opsz),
            FontVariation.Setting("ROND", rond),
        ),
    )
    return FontFamily(
        face(FontWeight.Normal, 425),
        face(FontWeight.Medium, 540),
        face(FontWeight.SemiBold, 610),
        face(FontWeight.Bold, 700),
    )
}

/** Optical size for a text size, clamped to Allo's 9..32 range. */
private fun opszFor(size: Float): Float = when {
    size >= 30f -> 32f
    size >= 22f -> 26f
    size >= 18f -> 20f
    size >= 15f -> 16f
    else -> size.coerceAtLeast(9f)
}

/**
 * Allo text style for one size. Optical size follows the font size, roundness
 * follows the role, and tracking stays close to Allo's own spacing. Sizes stay
 * in sp, so Android's font scale changes every style together.
 */
fun alloStyle(
    fontSize: Float,
    lineHeight: Float,
    weight: FontWeight,
    tracking: Float = 0f,
    roundness: Float = AlloRound.Title,
): TextStyle = TextStyle(
    fontFamily = alloFamily(opszFor(fontSize), roundness),
    fontWeight = weight,
    fontSize = fontSize.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.sp,
)

/** Type scale in Allo, close to the iOS Dynamic Type roles the layout follows. */
object CodaType {
    val PageTitle = alloStyle(34f, 42f, FontWeight.Bold, tracking = -0.5f, roundness = AlloRound.Display)
    val SectionTitle = alloStyle(22f, 27f, FontWeight.SemiBold, tracking = -0.1f, roundness = AlloRound.Title)
    val DetailTitle = alloStyle(26f, 32f, FontWeight.Bold, tracking = -0.25f, roundness = AlloRound.Title)
    val CardTitle = alloStyle(17f, 21f, FontWeight.SemiBold, tracking = 0f, roundness = AlloRound.Title)
    val TrackTitle = alloStyle(16f, 20f, FontWeight.Medium, tracking = 0f, roundness = AlloRound.Title)
    val Body = alloStyle(16f, 21f, FontWeight.Normal, tracking = 0.05f, roundness = AlloRound.Body)
    val Secondary = alloStyle(13f, 18f, FontWeight.Normal, tracking = 0.05f, roundness = AlloRound.Body)
    val Caption = alloStyle(12f, 15f, FontWeight.Normal, tracking = 0.15f, roundness = AlloRound.Body)
    val Badge = alloStyle(11f, 14f, FontWeight.Medium, tracking = 0.3f, roundness = AlloRound.Label)
    val TabLabel = alloStyle(10f, 13f, FontWeight.Medium, tracking = 0.25f, roundness = AlloRound.Label)
    val Button = alloStyle(16f, 21f, FontWeight.SemiBold, tracking = 0.1f, roundness = AlloRound.Label)
}
