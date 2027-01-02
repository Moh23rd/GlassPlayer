package app.phonokeep.player.ui.glass

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import java.util.Random

/**
 * The frosted look of the bottom chrome: the tab bar and the mini player share
 * one static glass. It is a calm blur of the page behind, a milky tint and a
 * flat rim (no lens and no shine), with a fine film grain over it, so the two
 * pills read as the same etched glass.
 */
private val FrostBlur = 26.dp
private val FrostShadow = 14.dp

/** Blur radius of the tab bar and the mini player. */
internal val FrostedBlur = FrostBlur

// --- Shared frosted surface: tab bar and mini player ---------------------------------

/** The fine film grain of the frosted chrome, made once and reused by both pills. */
@Composable
internal fun rememberGrain(): ShaderBrush = remember { grainBrush() }

/** How strongly the grain shows on the frosted glass of [palette]. */
internal fun grainAlphaFor(palette: GlassPalette): Float = if (palette.dark) 0.42f else 0.36f

/**
 * The shared frosted glass: a static blur (no lens, no refraction), a milky tint
 * with a light wash of the app's [accent], and one flat rim colour. The content
 * behind stays calm and soft.
 */
@Composable
internal fun Modifier.frostedSurface(backdrop: RuneBackdrop?, shape: Shape, palette: GlassPalette, accent: Color): Modifier {
    // A light wash of the accent in the glass keeps the tab bar and the mini player in the app's colour.
    val surface = lerp(palette.surface, accent, if (palette.dark) 0.10f else 0.06f)
    return runeGlass(
        backdrop = backdrop,
        shape = shape,
        tint = surface.copy(alpha = if (palette.dark) 0.62f else 0.58f),
        fallback = surface,
        blur = FrostBlur,
        refract = false,
        rim = if (palette.dark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.60f),
    )
}

/** A soft, low shadow that lifts a frosted pill off the page. */
internal fun Modifier.frostedShadow(shape: Shape): Modifier = shadow(
    FrostShadow,
    shape,
    clip = false,
    ambientColor = Color.Black.copy(alpha = 0.14f),
    spotColor = Color.Black.copy(alpha = 0.14f),
)

/** Draws the fine grain over a frosted surface. */
internal fun Modifier.grainOverlay(grain: ShaderBrush, alpha: Float): Modifier =
    drawWithCache { onDrawBehind { drawRect(brush = grain, alpha = alpha) } }

/**
 * A small tile of film grain: soft two-pixel clumps with a fine per-pixel jitter,
 * light and dark specks mixed together. Strong specks are rare, so the grain
 * shows as an even etch and never as digital noise. The tile repeats with no seam.
 */
private fun grainBrush(): ShaderBrush {
    val size = 128
    val half = size / 2
    val random = Random(23)
    val clumps = FloatArray(half * half) { random.nextFloat() }
    val pixels = IntArray(size * size)
    for (y in 0 until size) {
        for (x in 0 until size) {
            val clump = clumps[(y / 2) * half + (x / 2)]
            val fine = random.nextFloat()
            val v = (clump * 0.58f + fine * 0.42f) * 2f - 1f
            val light = v > 0f
            val s = v * v * v * (if (light) 0.36f else 0.32f)
            val alpha = (s * 255f).toInt().coerceIn(0, 255)
            pixels[y * size + x] = (alpha shl 24) or if (light) 0xFFFFFF else 0x000000
        }
    }
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
    return ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}
