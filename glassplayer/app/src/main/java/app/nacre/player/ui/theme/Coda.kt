package app.nacre.player.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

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
    val onAccent: Color = Color.White,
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

/** Theme entry point: provides the light or dark [CodaColors]. */
@Composable
fun CodaTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalCodaColors provides if (dark) DarkCodaColors else LightCodaColors,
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

/** Type scale, close to the iOS Dynamic Type roles the layout follows. */
object CodaType {
    val PageTitle = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp)
    val SectionTitle = TextStyle(fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp)
    val DetailTitle = TextStyle(fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp)
    val CardTitle = TextStyle(fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp)
    val TrackTitle = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp)
    val Body = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.1.sp)
    val Secondary = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.1.sp)
    val Caption = TextStyle(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.1.sp)
    val Badge = TextStyle(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp)
    val TabLabel = TextStyle(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp)
    val Button = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp)
    val BigIcon = TextStyle(fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
}
