package dev.supergooey.materialglass.glass

import androidx.compose.ui.Modifier
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.traverseAncestors

/**
 * Fades every glass element under this node (its glass, and the content on
 * the glass) by [alpha]: 1 is as laid out, 0 is fully transparent. Use it to
 * fade whole components in and out, e.g. in a screen transition.
 *
 * Ancestor alpha doesn't reach glass (it draws in the [GlassScope]'s
 * overlay), so this is how to fade a component from outside. Fades nest: an
 * element under two of them fades by the product.
 *
 * @param alpha read while drawing, so animate it without recomposing.
 */
fun Modifier.glassAlpha(alpha: () -> Float): Modifier = this then GlassAlphaElement(alpha)

private data class GlassAlphaElement(
    val alpha: () -> Float,
) : ModifierNodeElement<GlassAlphaNode>() {
    override fun create() = GlassAlphaNode(alpha)

    override fun update(node: GlassAlphaNode) {
        node.alpha = alpha
    }
}

private object GlassAlphaKey

internal class GlassAlphaNode(
    var alpha: () -> Float,
) : Modifier.Node(), TraversableNode {
    override val traverseKey: Any = GlassAlphaKey
}

/** The product of the [glassAlpha] values above this node, clamped to 0..1. */
internal fun DelegatableNode.glassAlphaFactor(): Float {
    var alpha = 1f
    traverseAncestors(GlassAlphaKey) { node ->
        alpha *= (node as GlassAlphaNode).alpha()
        true
    }
    return alpha.coerceIn(0f, 1f)
}
