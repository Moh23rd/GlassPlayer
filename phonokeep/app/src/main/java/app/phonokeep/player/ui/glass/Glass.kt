package app.phonokeep.player.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Liquid Glass for Phonokeep: a pill of the portable RuneBackdrop glass from
 * LiquidDroid ([RuneBackdrop.kt], Apache 2.0). RuneBackdrop draws the blurred,
 * edge-refracting sample, the tint and the lit rim; this file adds Phonokeep's light
 * and dark glass colours, which keep the tokens of Phonokeep's first glass kit
 * (github.com/bilalgursen/liquid-glass, MIT).
 */

/** Sizes of the glass parts. */
object GlassTokens {
    /** Blur radius of the glass sample behind the tint. */
    val Blur: Dp = 5.dp
    val TabBarHeight: Dp = 62.dp
}

/**
 * The recorded page a glass node bends; filled by [rememberRuneBackdrop] and
 * handed over by [LocalGlassBackdrop]. `null` means no page is recorded, and
 * the glass draws its flat fallback colour instead.
 */
val LocalGlassBackdrop = staticCompositionLocalOf<RuneBackdrop?> { null }
val LocalGlassPalette = staticCompositionLocalOf { LightGlassPalette }

// --- Palette: light and dark glass colours ------------------------------------------

@Immutable
data class GlassPalette(
    val dark: Boolean,
    val surface: Color,
    val track: Color,
    val tint: Float,
    val restingPill: Color,
)

val LightGlassPalette = GlassPalette(
    dark = false,
    surface = Color(0xFFDEDFE2),
    track = Color(0xFFC6C5C9),
    tint = 0.60f,
    restingPill = Color(0x13000000),
)

val DarkGlassPalette = GlassPalette(
    dark = true,
    surface = Color(0xFF17181C),
    track = Color(0xFF34353B),
    tint = 0.48f,
    restingPill = Color(0x57000000),
)

/**
 * One pill of glass: the RuneBackdrop glass in the current palette. It bends
 * the page recorded in [LocalGlassBackdrop], or draws the flat [GlassPalette.surface]
 * colour when there is none.
 */
@Composable
fun Glass(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    Box(
        modifier = modifier.runeGlass(
            backdrop = LocalGlassBackdrop.current,
            shape = RoundedCornerShape(percent = 50),
            tint = palette.surface.copy(alpha = palette.tint),
            fallback = palette.surface,
            blur = GlassTokens.Blur,
        ),
        content = content,
    )
}
