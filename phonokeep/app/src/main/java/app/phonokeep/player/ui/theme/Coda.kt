package app.phonokeep.player.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.phonokeep.player.R
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.ui.glass.DarkGlassPalette
import app.phonokeep.player.ui.glass.LightGlassPalette
import app.phonokeep.player.ui.glass.LocalGlassPalette

/** Colour tokens of the rebuilt Phonokeep interface (iOS-style light and dark palettes). */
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
    floatingInactive = Color(0xFF5E5E63),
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
    floatingInactive = Color(0xFFB9B9C0),
)

/** The heart colour of likes: always red, whatever accent colour is picked in Settings. */
val CodaLikeRed = Color(0xFFFF453A)

/** The three accent shades of one colour: the bright tint, its deep pair and the soft tint behind highlights. */
@Immutable
data class AccentShades(val accent: Color, val deep: Color, val soft: Color)

/** Accent colours a listener can pick in Settings. Red is the original Phonokeep accent. */
enum class CodaAccent(val label: String, val light: AccentShades, val dark: AccentShades) {
    Red(
        "Red",
        AccentShades(Color(0xFFEC4949), Color(0xFFC92929), Color(0xFFFCE7E7)),
        AccentShades(Color(0xFFFF5B52), Color(0xFFE0433A), Color(0xFF3A1D1D)),
    ),
    Orange(
        "Orange",
        AccentShades(Color(0xFFF07A1F), Color(0xFFC95F0A), Color(0xFFFDEDE0)),
        AccentShades(Color(0xFFFF9347), Color(0xFFE5732A), Color(0xFF3B2617)),
    ),
    Green(
        "Green",
        AccentShades(Color(0xFF2FA35A), Color(0xFF1F7F43), Color(0xFFE3F4E9)),
        AccentShades(Color(0xFF4CC477), Color(0xFF33A55C), Color(0xFF17301F)),
    ),
    Teal(
        "Teal",
        AccentShades(Color(0xFF14A3A3), Color(0xFF0C7F80), Color(0xFFDEF4F4)),
        AccentShades(Color(0xFF38C6C6), Color(0xFF22A6A6), Color(0xFF143030)),
    ),
    Blue(
        "Blue",
        AccentShades(Color(0xFF2F7CF6), Color(0xFF1C5FCC), Color(0xFFE3EDFD)),
        AccentShades(Color(0xFF5A9BFF), Color(0xFF3F80EA), Color(0xFF172740)),
    ),
    Purple(
        "Purple",
        AccentShades(Color(0xFF8B5CF6), Color(0xFF6D3FD6), Color(0xFFEEE7FD)),
        AccentShades(Color(0xFFA685FF), Color(0xFF8A64F0), Color(0xFF261D40)),
    ),
    Pink(
        "Pink",
        AccentShades(Color(0xFFE5488E), Color(0xFFC22B70), Color(0xFFFCE4EE)),
        AccentShades(Color(0xFFFF6CA8), Color(0xFFE64C8D), Color(0xFF3D1B2B)),
    ),
    ;

    companion object {
        /** The accent with [name], or Red when the name is missing or unknown. */
        fun fromName(name: String?): CodaAccent = entries.firstOrNull { it.name == name } ?: Red
    }
}

/** Theme choice in Settings: follow the phone, or always light or always dark. */
enum class CodaThemeMode(val label: String) {
    System("System"),
    Light("Light"),
    Dark("Dark"),
    ;

    companion object {
        /** The mode with [name], or System when the name is missing or unknown. */
        fun fromName(name: String?): CodaThemeMode = entries.firstOrNull { it.name == name } ?: System
    }
}

/** This palette with the three shades of [accent]. */
fun CodaColors.withAccent(accent: CodaAccent): CodaColors {
    val shades = if (dark) accent.dark else accent.light
    return copy(accent = shades.accent, accentDeep = shades.deep, accentSoft = shades.soft)
}

val LocalCodaColors = staticCompositionLocalOf { LightCodaColors }

/** Theme entry point: provides the light or dark [CodaColors] with the accent chosen in Settings. */
@Composable
fun CodaTheme(content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (AppSettings.themeModeState) {
        CodaThemeMode.System -> systemDark
        CodaThemeMode.Light -> false
        CodaThemeMode.Dark -> true
    }
    val base = if (dark) DarkCodaColors else LightCodaColors
    val accent = AppSettings.accentColorState
    val colors = remember(base, accent) { base.withAccent(accent) }
    CompositionLocalProvider(
        LocalCodaColors provides colors,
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
    val TabLabel = alloStyle(11f, 14f, FontWeight.SemiBold, tracking = 0.2f, roundness = AlloRound.Label)
    val Button = alloStyle(16f, 21f, FontWeight.SemiBold, tracking = 0.1f, roundness = AlloRound.Label)
}

/**
 * This style at another font size, with its line height in proportion (1.34x). Every script
 * (Latin, Arabic, Cyrillic, CJK, Thai, ...) gets the room its taller glyphs and descenders
 * need, whatever size a screen asks for, and an optional other [weight].
 */
fun TextStyle.sized(fontSize: Float, weight: FontWeight? = null, lineHeight: Float = fontSize * 1.34f): TextStyle =
    copy(
        fontSize = fontSize.sp,
        lineHeight = lineHeight.sp,
        fontWeight = weight ?: fontWeight,
    )
