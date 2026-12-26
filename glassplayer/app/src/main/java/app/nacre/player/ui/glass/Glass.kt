package app.nacre.player.ui.glass

import android.graphics.RenderEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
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
import app.nacre.player.ui.theme.CodaTheme
import kotlin.math.min

/**
 * Liquid Glass for Nacre: a Jetpack Compose port of the surfaces, optics and
 * motion numbers of github.com/bilalgursen/liquid-glass (MIT).
 *
 * The kit's rules kept here:
 *  - Three surfaces: [GlassSurface.Hybrid] (default; frosted with a bright rim),
 *    [GlassSurface.Frosted] (milky) and [GlassSurface.Liquid] (clear, bends the
 *    backdrop at its rim through [LENS_AGSL]).
 *  - Glass sits on the controls; the page behind is what it bends. A glass node
 *    reads the [GlassBackdropState] of a source drawn before it ([glassSource]).
 *  - Heights come from one scale ([GlassButtonSize]): 32, 40, 48 or 64 dp.
 *  - Tinted glass takes its own colour ([Glass] `tone`) and adds light and shadow.
 */
enum class GlassSurface { Hybrid, Liquid, Frosted }

/** Corner of a glass body: a pill, or rounded by [radius]. */
sealed interface GlassCorner {
    data object Pill : GlassCorner
    data class Rounded(val radius: Dp) : GlassCorner
}

/** Kit spacing and size tokens used by the ported components. */
object GlassTokens {
    /** Never closer than this between two glass buttons (the kit melts them under 6 px). */
    val Gap: Dp = 8.dp
    val RowGap: Dp = 12.dp
    /** FROSTED.frost */
    val Frost: Dp = 5.dp
    val TabBarHeight: Dp = 62.dp
    val SwitchHeight: Dp = 28.dp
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
val LocalGlassSurface = staticCompositionLocalOf { GlassSurface.Hybrid }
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

/** Kit shadow tokens: control {y 7, sigma 2.2}, panel {8, 12}, floating {8, 24}. */
enum class GlassShadow(val y: Dp, val blur: Dp, val alpha: Float, val alphaDark: Float) {
    Control(7.dp, 6.dp, 0.06f, 0.14f),
    Panel(8.dp, 14.dp, 0.06f, 0.16f),
    Floating(8.dp, 24.dp, 0.12f, 0.20f),
}

@Composable
fun Modifier.glassShadow(shape: Shape, shadow: GlassShadow = GlassShadow.Floating): Modifier {
    val dark = CodaTheme.colors.dark
    return dropShadow(shape = shape) {
        radius = shadow.blur.toPx()
        spread = 0f
        color = Color.Black.copy(alpha = if (dark) shadow.alphaDark else shadow.alpha)
        offset = Offset(0f, shadow.y.toPx())
        alpha = 1f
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
    val text: Color,
    val muted: Color,
    val sheen: Float,
    val shine: Float,
    val hairline: Float,
    val hairlineCap: Float,
    val gainHybrid: Float,
    val liftHybrid: Float,
    val gainFrosted: Float,
    val liftFrosted: Float,
    val saturation: Float,
    val tintHybrid: Float,
    val tintFrosted: Float,
    val tintLiquid: Float,
    val liquidRim: Float,
    val liquidRefract: Float,
    val liquidBezel: Float,
    val restingPill: Color,
)

val LightGlassPalette = GlassPalette(
    dark = false,
    surface = Color(0xFFDEDFE2),
    frostCenter = Color(0xFFF9FAFC),
    frostEdge = Color(0xFFE2E4E9),
    track = Color(0xFFC6C5C9),
    text = Color(0xFF1D1D1F),
    muted = Color(0xFF6E6E75),
    sheen = 0.099f,
    shine = 0.198f,
    hairline = 0.38f,
    hairlineCap = 0.30f,
    gainHybrid = 0.55f,
    liftHybrid = 0.46f,
    gainFrosted = 0.48f,
    liftFrosted = 0.52f,
    saturation = 1.2f,
    tintHybrid = 0.50f,
    tintFrosted = 0.58f,
    tintLiquid = 0.28f,
    liquidRim = 0.55f,
    liquidRefract = 0.9f,
    liquidBezel = 0.24f,
    restingPill = Color(0x13000000),
)

val DarkGlassPalette = GlassPalette(
    dark = true,
    surface = Color(0xFF17181C),
    frostCenter = Color(0xFF2A2C31),
    frostEdge = Color(0xFF1C1D21),
    track = Color(0xFF34353B),
    text = Color(0xFFF5F5F7),
    muted = Color(0xFF8D8D95),
    sheen = 0.0825f,
    shine = 0.275f,
    hairline = 0.46f,
    hairlineCap = 0f,
    gainHybrid = 0.66f,
    liftHybrid = 0.14f,
    gainFrosted = 0.60f,
    liftFrosted = 0.17f,
    saturation = 1.3f,
    tintHybrid = 0.48f,
    tintFrosted = 0.60f,
    tintLiquid = 0.26f,
    liquidRim = 0.55f,
    liquidRefract = 0.9f,
    liquidBezel = 0.24f,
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
 * @param corner pill or fixed radius; the optics and the lens follow it.
 * @param surface which of the kit's three glasses (the nearest [LocalGlassSurface] by default).
 * @param tint how much the glass's own colour covers the backdrop (0–1); NaN = the surface's default.
 * @param tone a colour for tinted glass: the glass is painted in it and adds light and
 *   shadow instead of bending the backdrop.
 * @param light 0–1 press light laid over the glass (the kit's LIGHT).
 */
@Composable
fun Glass(
    modifier: Modifier = Modifier,
    corner: GlassCorner = GlassCorner.Pill,
    surface: GlassSurface = LocalGlassSurface.current,
    tint: Float = Float.NaN,
    tone: Color? = null,
    frost: Dp = GlassTokens.Frost,
    light: Float = 0f,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    val backdrop = LocalGlassBackdrop.current
    val shape = corner.shape()
    var offset by remember { mutableStateOf(Offset.Unspecified) }
    val layers = surface
    val shader = if (backdrop?.layer != null && tone == null && surface == GlassSurface.Liquid) rememberLensShader() else null
    val lensUniforms = remember { LensUniforms() }
    val cover = when {
        !tint.isNaN() -> tint
        surface == GlassSurface.Liquid -> palette.tintLiquid
        surface == GlassSurface.Frosted -> palette.tintFrosted
        else -> palette.tintHybrid
    }
    val useBackdrop = backdrop?.layer != null && tone == null

    Box(
        modifier = modifier
            .then(
                if (backdrop != null) {
                    Modifier                    .onGloballyPositioned { coords ->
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
        if (useBackdrop) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        this.shape = shape
                        clip = true
                        val r = corner.radiusPx(this, size)
                        // The effect must be built after the uniforms are set: it holds the
                        // shader's values as they are at creation.
                        val liquid = if (layers == GlassSurface.Liquid && shader != null) {
                            lensUniforms.apply(shader, size, r, this, cover, palette.surface, palette)
                            runCatching { RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect() }.getOrNull()
                        } else null
                        renderEffect = liquid ?: run {
                            val sigma = with(this) { frost.toPx() }.coerceAtLeast(1f)
                            BlurEffect(sigma, sigma, TileMode.Clamp)
                        }
                    }
                    .drawBehind {
                        val layer = backdrop?.layer ?: return@drawBehind
                        val off = if (offset == Offset.Unspecified) Offset.Zero else offset
                        drawFrozen(layers, palette, layer, off, cover)
                    }
            )
        } else {
            // Painted glass: tinted in its own colour ([tone]) or the flat surface fallback
            // where there is nothing to bend.
            val fill = tone ?: palette.surface
            Box(
                Modifier.matchParentSize().drawBehind {
                    drawRoundRect(fill)
                    if (tone != null) {
                        drawRect(
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.10f),
                                0.5f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.12f),
                            )
                        )
                    }
                }
            )
        }
        // Optics: sheen, rim light and hairline, drawn sharp over the frozen layer.
        Box(
            Modifier.matchParentSize().drawBehind {
                drawOptics(corner.radiusPx(this, size), surface, tone != null, palette, light)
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
    // The kit's backdrop grade toward the glass tone: gain and lift, then the surface colour.
    when (surface) {
        GlassSurface.Hybrid -> {
            if (p.dark) drawRect(Color.Black.copy(alpha = 0.14f)) else drawRect(Color.White.copy(alpha = 0.16f))
            if (cover > 0f) drawRect(p.surface.copy(alpha = cover))
        }
        GlassSurface.Frosted -> {
            if (p.dark) drawRect(Color.Black.copy(alpha = 0.20f)) else drawRect(Color.White.copy(alpha = 0.28f))
            if (cover > 0f) drawRect(Brush.verticalGradient(listOf(p.frostCenter.copy(alpha = cover), p.frostEdge.copy(alpha = cover))))
        }
        GlassSurface.Liquid -> Unit
    }
}

private fun DrawScope.drawOptics(cornerPx: Float, surface: GlassSurface, tinted: Boolean, p: GlassPalette, light: Float) {
    val w = size.width
    val h = size.height
    val r = CornerRadius(cornerPx, cornerPx)
    val hybrid = surface == GlassSurface.Hybrid
    // HYBRID { shine: 1.5 }: hybrid is the frosted glass with the brighter rim.
    val sheen = when {
        tinted -> 0.22f
        hybrid -> p.sheen * 1.5f
        else -> p.sheen
    }
    val shine = when {
        tinted -> 0.34f
        hybrid -> p.shine * 1.5f
        else -> p.shine * 0.8f
    }
    val bottom = if (tinted || hybrid) 0.10f else p.hairline * 0.35f + p.hairlineCap * 0.12f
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
    if (light > 0f) {
        drawRoundRect(Color.White.copy(alpha = 0.20f * light.coerceIn(0f, 1f)), size = size, cornerRadius = r)
    }
    val rim = (if (tinted || hybrid) 1.5.dp else 0.8.dp).toPx()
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
    if (tinted && h > 0f) {
        // Bottom inner shadow, so a coloured capsule sits in the page.
        drawRoundRect(
            brush = Brush.verticalGradient(
                0.62f to Color.Transparent,
                1f to Color.Black.copy(alpha = 0.14f),
                startY = 0f,
                endY = h,
            ),
            size = size,
            cornerRadius = r,
        )
    }
}
