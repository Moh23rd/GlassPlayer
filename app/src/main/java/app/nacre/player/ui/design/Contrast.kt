package app.nacre.player.ui.design

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Colour maths for the rebuild's contrast rules (spec 3.3): WCAG 2.x luminance
 * and contrast ratio, and a helper that darkens or lightens a colour until it
 * passes a minimum ratio against a background.
 */
fun relativeLuminance(color: Color): Float {
    fun channel(value: Float): Float =
        if (value <= 0.04045f) value / 12.92f else ((value + 0.055f) / 1.055f).pow(2.4f)

    return 0.2126f * channel(color.red) +
        0.7152f * channel(color.green) +
        0.0722f * channel(color.blue)
}

/** [foreground] drawn over an opaque [background]; the result is opaque. */
fun compositeOver(foreground: Color, background: Color): Color {
    val alpha = foreground.alpha
    if (alpha >= 1f) return foreground
    return Color(
        red = foreground.red * alpha + background.red * (1f - alpha),
        green = foreground.green * alpha + background.green * (1f - alpha),
        blue = foreground.blue * alpha + background.blue * (1f - alpha),
    )
}

/**
 * WCAG contrast ratio from 1 (same) to 21 (black on white). A translucent
 * colour is first drawn over the other one, so 60% black on white is scored
 * as the grey it looks like.
 */
fun contrastRatio(first: Color, second: Color): Float {
    val a = if (first.alpha < 1f) compositeOver(first, second) else first
    val b = if (second.alpha < 1f) compositeOver(second, first) else second
    val lighter = max(relativeLuminance(a), relativeLuminance(b)) + 0.05f
    val darker = min(relativeLuminance(a), relativeLuminance(b)) + 0.05f
    return lighter / darker
}

/** [first] mixed toward [second] by [amount] (0 = first, 1 = second). */
fun mixColors(first: Color, second: Color, amount: Float): Color {
    val t = amount.coerceIn(0f, 1f)
    return Color(
        red = first.red + (second.red - first.red) * t,
        green = first.green + (second.green - first.green) * t,
        blue = first.blue + (second.blue - first.blue) * t,
        alpha = first.alpha + (second.alpha - first.alpha) * t,
    )
}

/**
 * [color] moved toward black (on a light background) or white (on a dark one)
 * by the smallest amount that gives at least [minimum] contrast against
 * [background]. Returns [color] unchanged when it already passes.
 */
fun ensureContrast(color: Color, background: Color, minimum: Float = 4.5f): Color {
    if (contrastRatio(color, background) >= minimum) return color
    val target = if (relativeLuminance(background) > 0.5f) Color.Black else Color.White
    var low = 0f
    var high = 1f
    var best = target
    repeat(14) {
        val mid = (low + high) / 2f
        val mixed = mixColors(color, target, mid)
        if (contrastRatio(mixed, background) >= minimum) {
            best = mixed
            high = mid
        } else {
            low = mid
        }
    }
    return best
}
