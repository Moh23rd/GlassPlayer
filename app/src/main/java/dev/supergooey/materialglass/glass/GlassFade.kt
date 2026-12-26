package dev.supergooey.materialglass.glass

import android.graphics.RenderEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.blur.BlurRadiusSpec
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor

/**
 * A soft frosted band over the scope's backdrop: the area behind the node's
 * bounds is blurred through a progressive blur that is [blurRadius] strong at
 * the top edge and fades to no blur at the bottom edge, then [tint] is laid
 * over it and fades to clear toward the bottom. [tint]'s alpha is its strength;
 * [tint] with no alpha gives blur only.
 *
 * The node's own content (for example a page title) is not part of the
 * backdrop: it is recorded and drawn on top of the band, so it stays crisp
 * while the content that scrolls underneath dissolves into blur and tint.
 */
data class GlassFade(
    val blurRadius: Dp = 32.dp,
    val tint: Color = Color.Transparent,
)

/**
 * Adds a [GlassFade] over the node's bounds to the enclosing [GlassScope].
 * The scope draws the blurred backdrop and the tint above its scrolling
 * content, then the node's own content on top, and its glass elements above
 * that. Give the node a size and position: the band covers its whole bounds.
 */
fun GlassScope.backdropFade(
    blurRadius: Dp = 32.dp,
    tint: Color = Color.Transparent,
): Modifier = backdropFade(GlassFade(blurRadius, tint))

/** [backdropFade] with a full [GlassFade] spec. */
fun GlassScope.backdropFade(fade: GlassFade): Modifier =
    (this as GlassScopeImpl).let { scope -> GlassFadeElement(scope, fade) }

internal data class GlassFadeElement(
    val scope: GlassScopeImpl,
    val fade: GlassFade,
) : ModifierNodeElement<GlassFadeNode>() {
    override fun create() = GlassFadeNode(scope, fade)

    override fun update(node: GlassFadeNode) = node.update(scope, fade)
}

/**
 * One backdrop fade region: records its bounds, registers with its scope and
 * records its own content into a layer. The scope's root draws the band and
 * then that layer on top; nothing is drawn in place.
 */
internal class GlassFadeNode(
    scope: GlassScopeImpl,
    fade: GlassFade,
) : Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    var scope: GlassScopeImpl = scope
        private set
    var fade: GlassFade = fade
        private set
    var coordinates: LayoutCoordinates? = null
        private set
    var contentLayer: GraphicsLayer? = null
        private set

    override fun onAttach() {
        scope.registerFade(this)
    }

    override fun onDetach() {
        scope.unregisterFade(this)
        coordinates = null
        contentLayer?.let { currentValueOf(LocalGraphicsContext).releaseGraphicsLayer(it) }
        contentLayer = null
    }

    fun update(scope: GlassScopeImpl, fade: GlassFade) {
        if (scope !== this.scope) {
            this.scope.unregisterFade(this)
            this.scope = scope
            scope.registerFade(this)
        }
        this.fade = fade
        scope.invalidate()
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        scope.invalidate()
    }

    override fun ContentDrawScope.draw() {
        val layer = contentLayer
            ?: currentValueOf(LocalGraphicsContext).createGraphicsLayer().also { contentLayer = it }
        // Recorded, not drawn: the scope draws it above the fade band.
        layer.record { this@draw.drawContent() }
    }

    /**
     * The part of this node's box that is inside the scope, in scope pixels,
     * or null when it is not attached or not visible.
     */
    fun memberIn(root: LayoutCoordinates, scopeBounds: IntRect): GlassFadeMember? {
        val coords = coordinates?.takeIf { it.isAttached } ?: return null
        val topLeft = root.localPositionOf(coords, Offset.Zero)
        val left = floor(topLeft.x).toInt()
        val top = floor(topLeft.y).toInt()
        val right = ceil(topLeft.x + coords.size.width).toInt()
        val bottom = ceil(topLeft.y + coords.size.height).toInt()
        val bounds = IntRect(left, top, right, bottom).intersect(scopeBounds)
        if (bounds.width <= 0 || bounds.height <= 0) return null
        return GlassFadeMember(this, bounds, topLeft)
    }
}

internal class GlassFadeMember(
    val node: GlassFadeNode,
    val bounds: IntRect,
    /** Where the node's own content layer sits in the scope. */
    val topLeft: Offset,
)

/**
 * Draws one fade band: the backdrop under its bounds through a vertical
 * progressive blur, then the tint gradient. The render effect is cached per
 * bounds size and blur radius.
 */
internal class GlassFadeRenderer(private val surface: GlassBackdrop.Surface) {
    private var effectKey: Any? = null
    private var effect: RenderEffect? = null

    fun ContentDrawScope.draw(member: GlassFadeMember) {
        val fade = member.node.fade
        val bounds = member.bounds
        val width = bounds.width.toFloat()
        val height = bounds.height.toFloat()
        val key = listOf(width, height, fade.blurRadius.value)
        val current = effect
        val active = if (current != null && key == effectKey) {
            current
        } else {
            val spec = BlurRadiusSpec.verticalGradient(startRadius = fade.blurRadius, endRadius = 0.dp)
            spec.createRenderEffect(Size(width, height), this, TileMode.Clamp).asAndroidRenderEffect().also {
                effect = it
                effectKey = key
            }
        }
        clipRect(
            left = bounds.left.toFloat(),
            top = bounds.top.toFloat(),
            right = bounds.right.toFloat(),
            bottom = bounds.bottom.toFloat(),
        ) {
            with(surface) { draw(bounds, active) }
            if (fade.tint.alpha > 0f) {
                val top = bounds.top.toFloat()
                val bottom = bounds.bottom.toFloat()
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to fade.tint,
                        0.55f to fade.tint.copy(alpha = fade.tint.alpha * 0.4f),
                        0.88f to fade.tint.copy(alpha = 0f),
                        1f to fade.tint.copy(alpha = 0f),
                        startY = top,
                        endY = bottom,
                    ),
                    topLeft = Offset(bounds.left.toFloat(), top),
                    size = Size(width, height),
                )
            }
        }
    }

    fun release() = surface.release()
}

private fun IntRect.intersect(other: IntRect): IntRect = IntRect(
    left = maxOf(left, other.left),
    top = maxOf(top, other.top),
    right = minOf(right, other.right),
    bottom = minOf(bottom, other.bottom),
)
