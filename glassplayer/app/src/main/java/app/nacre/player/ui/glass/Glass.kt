package app.nacre.player.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * Liquid Glass for Nacre: a Jetpack Compose port of the surfaces and optics of
 * github.com/bilalgursen/liquid-glass (MIT). It is used for the tab bar and
 * the switches.
 *
 *  - [GlassSurface.Hybrid] is the default: frosted with a bright rim.
 *  - [GlassSurface.Frosted] is the milky one.
 *  - A glass node reads the [GlassBackdropState] of a source drawn before it
 *    ([glassSource]) and blurs and bends that page behind itself.
 */
enum class GlassSurface { Hybrid, Frosted }

/** Corner of a glass body: a pill, or rounded by [radius]. */
sealed interface GlassCorner {
    data object Pill : GlassCorner
    data class Rounded(val radius: Dp) : GlassCorner
}

/** Kit size tokens used by the ported components. */
object GlassTokens {
    /** FROSTED.frost */
    val Frost: Dp = 5.dp
    val TabBarHeight: Dp = 62.dp
}

/**
 * The page content a glass node bends. One state belongs to one source
 * ([glassSource]) and is handed to the glass drawn after it.
 */
class GlassBackdropState {
    // State: glass composed in the same pass as its source reads the layer once it is recorded.
    internal var layer by mutableStateOf<GraphicsLayer?>(null)
    internal var origin by mutableStateOf(Offset.Zero)
}

val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdropState?> { null }
val LocalGlassPalette = staticCompositionLocalOf { LightGlassPalette }

@Composable
fun rememberGlassBackdropState(): GlassBackdropState {
    val layer = rememberGraphicsLayer()
    val state = remember { GlassBackdropState() }
    SideEffect { state.layer = layer }
    return state
}

/**
 * Records everything this node draws into the state's layer and draws it to the
 * screen. Glass siblings drawn later read that layer, so the source must come
 * before them in draw order and must not contain them.
 */
fun Modifier.glassSource(state: GlassBackdropState): Modifier = this
    .onGloballyPositioned { state.origin = it.positionInRoot() }
    .drawWithContent {
        val layer = state.layer
        if (layer != null && size.width >= 1f && size.height >= 1f) {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        } else {
            drawContent()
        }
    }

// --- Palette: the kit's control tokens, light and dark ------------------------------

@Immutable
data class GlassPalette(
    val dark: Boolean,
    val surface: Color,
    val frostCenter: Color,
    val frostEdge: Color,
    val track: Color,
    val sheen: Float,
    val shine: Float,
    val hairline: Float,
    val hairlineCap: Float,
    val tintHybrid: Float,
    val tintFrosted: Float,
    val restingPill: Color,
)

val LightGlassPalette = GlassPalette(
    dark = false,
    surface = Color(0xFFDEDFE2),
    frostCenter = Color(0xFFF9FAFC),
    frostEdge = Color(0xFFE2E4E9),
    track = Color(0xFFC6C5C9),
    sheen = 0.099f,
    shine = 0.198f,
    hairline = 0.38f,
    hairlineCap = 0.30f,
    tintHybrid = 0.60f,
    tintFrosted = 0.66f,
    restingPill = Color(0x13000000),
)

val DarkGlassPalette = GlassPalette(
    dark = true,
    surface = Color(0xFF17181C),
    frostCenter = Color(0xFF2A2C31),
    frostEdge = Color(0xFF1C1D21),
    track = Color(0xFF34353B),
    sheen = 0.0825f,
    shine = 0.275f,
    hairline = 0.46f,
    hairlineCap = 0f,
    tintHybrid = 0.48f,
    tintFrosted = 0.60f,
    restingPill = Color(0x57000000),
)

// --- The glass body -----------------------------------------------------------------

internal fun GlassCorner.shape(): Shape = when (this) {
    GlassCorner.Pill -> RoundedCornerShape(percent = 50)
    is GlassCorner.Rounded -> RoundedCornerShape(radius)
}

internal fun GlassCorner.radiusPx(density: Density, size: Size): Float = when (this) {
    GlassCorner.Pill -> min(size.width, size.height) / 2f
    is GlassCorner.Rounded -> min(with(density) { radius.toPx() }, min(size.width, size.height) / 2f)
}

/**
 * One piece of glass.
 *
 * @param corner pill or fixed radius; the optics follow it.
 * @param surface which of the kit's glasses.
 */
@Composable
fun Glass(
    modifier: Modifier = Modifier,
    corner: GlassCorner = GlassCorner.Pill,
    surface: GlassSurface = GlassSurface.Hybrid,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    val backdrop = LocalGlassBackdrop.current
    val shape = corner.shape()
    var offset by remember { mutableStateOf(Offset.Unspecified) }
    val cover = if (surface == GlassSurface.Frosted) palette.tintFrosted else palette.tintHybrid

    Box(
        modifier = modifier
            .then(
                if (backdrop != null) {
                    Modifier.onGloballyPositioned { coords ->
                        val o = coords.positionInRoot() - backdrop.origin
                        if (o != offset) offset = o
                    }
                } else Modifier
            )
            .graphicsLayer {
                clip = true
                this.shape = shape
            }
    ) {
        if (backdrop?.layer != null) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        this.shape = shape
                        clip = true
                        val sigma = with(this) { GlassTokens.Frost.toPx() }.coerceAtLeast(1f)
                        renderEffect = BlurEffect(sigma, sigma, TileMode.Clamp)
                    }
                    .drawBehind {
                        val layer = backdrop.layer ?: return@drawBehind
                        val off = if (offset == Offset.Unspecified) Offset.Zero else offset
                        drawFrozen(surface, palette, layer, off, cover)
                    }
            )
        } else {
            // Painted fallback where there is nothing to bend.
            Box(Modifier.matchParentSize().drawBehind { drawRect(palette.surface) })
        }
        // Optics: sheen, rim light and hairline, drawn sharp over the frozen layer.
        Box(
            Modifier.matchParentSize().drawBehind {
                drawOptics(corner.radiusPx(this, size), surface, palette)
            }
        )
        content()
    }
}

private fun DrawScope.drawFrozen(
    surface: GlassSurface,
    p: GlassPalette,
    layer: GraphicsLayer,
    offset: Offset,
    cover: Float,
) {
    // Under any part the backdrop does not cover, the glass shows its own surface.
    drawRect(p.surface)
    translate(left = -offset.x, top = -offset.y) {
        drawLayer(layer)
    }
    // The kit's backdrop grade toward the glass tone, then the surface colour.
    when (surface) {
        GlassSurface.Hybrid -> {
            if (p.dark) drawRect(Color.Black.copy(alpha = 0.14f)) else drawRect(Color.White.copy(alpha = 0.24f))
            if (cover > 0f) drawRect(p.surface.copy(alpha = cover))
        }
        GlassSurface.Frosted -> {
            if (p.dark) drawRect(Color.Black.copy(alpha = 0.20f)) else drawRect(Color.White.copy(alpha = 0.32f))
            if (cover > 0f) drawRect(Brush.verticalGradient(listOf(p.frostCenter.copy(alpha = cover), p.frostEdge.copy(alpha = cover))))
        }
    }
}

private fun DrawScope.drawOptics(cornerPx: Float, surface: GlassSurface, p: GlassPalette) {
    val w = size.width
    val h = size.height
    val r = CornerRadius(cornerPx, cornerPx)
    val hybrid = surface == GlassSurface.Hybrid
    // HYBRID { shine: 1.5 }: hybrid is the frosted glass with the brighter rim.
    val sheen = if (hybrid) p.sheen * 1.5f else p.sheen
    val shine = if (hybrid) p.shine * 1.5f else p.shine * 0.8f
    val bottom = if (hybrid) 0.10f else p.hairline * 0.35f + p.hairlineCap * 0.12f
    if (sheen > 0f && h > 0f) {
        drawRoundRect(
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = sheen),
                0.55f to Color.White.copy(alpha = 0f),
                startY = 0f,
                endY = h * 0.62f,
            ),
            size = size,
            cornerRadius = r,
        )
    }
    val rim = (if (hybrid) 1.5.dp else 0.8.dp).toPx()
    val inset = rim / 2f
    if (w > rim && h > rim) {
        drawRoundRect(
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = shine.coerceIn(0f, 1f)),
                0.35f to Color.White.copy(alpha = 0.05f),
                0.72f to Color.White.copy(alpha = 0.02f),
                1f to Color.White.copy(alpha = bottom.coerceIn(0f, 1f)),
                startY = 0f,
                endY = h,
            ),
            topLeft = Offset(inset, inset),
            size = Size(w - rim, h - rim),
            cornerRadius = CornerRadius((cornerPx - inset).coerceAtLeast(0f), (cornerPx - inset).coerceAtLeast(0f)),
            style = Stroke(rim),
        )
    }
}
