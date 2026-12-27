package app.nacre.player.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Liquid Glass for Nacre. The glass layers draw with the portable RuneBackdrop
 * glass from LiquidDroid ([RuneBackdrop.kt], Apache 2.0): a blurred, edge-
 * refracting sample of the page behind the glass, a tint and a lit rim. The
 * light and dark glass colours keep the tokens of Nacre's first glass kit
 * (github.com/bilalgursen/liquid-glass, MIT).
 */

/** Corner of a glass body: a pill, or rounded by [radius]. */
sealed interface GlassCorner {
    data object Pill : GlassCorner
    data class Rounded(val radius: Dp) : GlassCorner
}

/** Sizes of the glass parts. */
object GlassTokens {
    /** Blur radius of the frosted glass. */
    val Frost: Dp = 5.dp
    val TabBarHeight: Dp = 62.dp
}

/** The recorded page a glass node bends; filled by [rememberRuneBackdrop] and handed over by [LocalGlassBackdrop]. */
val LocalGlassBackdrop = staticCompositionLocalOf<RuneBackdrop?> { null }
val LocalGlassPalette = staticCompositionLocalOf { LightGlassPalette }

/** Which of the two glasses: Hybrid (default) or Frosted. */
enum class GlassSurface { Hybrid, Frosted }

// --- Palette: light and dark glass colours ------------------------------------------

@Immutable
data class GlassPalette(
    val dark: Boolean,
    val surface: Color,
    val frostCenter: Color,
    val track: Color,
    val tintHybrid: Float,
    val tintFrosted: Float,
    val restingPill: Color,
)

val LightGlassPalette = GlassPalette(
    dark = false,
    surface = Color(0xFFDEDFE2),
    frostCenter = Color(0xFFF9FAFC),
    track = Color(0xFFC6C5C9),
    tintHybrid = 0.60f,
    tintFrosted = 0.66f,
    restingPill = Color(0x13000000),
)

val DarkGlassPalette = GlassPalette(
    dark = true,
    surface = Color(0xFF17181C),
    frostCenter = Color(0xFF2A2C31),
    track = Color(0xFF34353B),
    tintHybrid = 0.48f,
    tintFrosted = 0.60f,
    restingPill = Color(0x57000000),
)

internal fun GlassCorner.shape(): Shape = when (this) {
    GlassCorner.Pill -> RoundedCornerShape(percent = 50)
    is GlassCorner.Rounded -> RoundedCornerShape(radius)
}

/**
 * One piece of glass: the RuneBackdrop glass in the current palette.
 *
 * @param corner pill or a fixed radius; the refraction follows it.
 * @param surface Hybrid (frosted with a bright rim) or Frosted.
 */
@Composable
fun Glass(
    modifier: Modifier = Modifier,
    corner: GlassCorner = GlassCorner.Pill,
    surface: GlassSurface = GlassSurface.Hybrid,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    val tint = when (surface) {
        GlassSurface.Hybrid -> palette.surface.copy(alpha = palette.tintHybrid)
        GlassSurface.Frosted -> palette.frostCenter.copy(alpha = palette.tintFrosted)
    }
    Box(
        modifier = modifier.runeGlass(
            backdrop = LocalGlassBackdrop.current,
            shape = corner.shape(),
            tint = tint,
            fallback = palette.surface,
            blur = GlassTokens.Frost,
        ),
        content = content,
    )
}
