package app.phonokeep.player.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType

/**
 * One line of text that stays still when it fits, and becomes a continuous
 * marquee when it is wider than the room it is given. The line glides from
 * right to left at a steady speed, pauses for a breath at the start of each
 * pass, and a linear-gradient alpha mask dissolves both ends into the
 * background, so a long title never ends in a hard cut.
 *
 * Screen readers get the full line once: the second copy that makes the loop
 * seamless carries no semantics.
 */
@Composable
fun MarqueeText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = CodaType.Body,
    color: Color = CodaTheme.colors.text,
    fadeEdge: Dp = 16.dp,
    gap: Dp = 44.dp,
    speedDpPerSec: Float = 30f,
    holdMs: Int = 1300,
) {
    val spoken = localizedText(text)
    if (spoken.isEmpty()) return
    val textStyle = style.copy(color = color)
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val widthPx = constraints.maxWidth
        val measured = remember(spoken, textStyle, measurer, constraints.maxWidth) {
            measurer.measure(
                text = AnnotatedString(spoken),
                style = textStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                constraints = Constraints(),
            )
        }
        val overflows = constraints.hasBoundedWidth && measured.size.width > widthPx
        if (!overflows) {
            BasicText(text = spoken, style = textStyle, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
            return@BoxWithConstraints
        }

        val gapPx = with(density) { gap.roundToPx() }
        val distance = (measured.size.width + gapPx).coerceAtLeast(1)
        val speedPx = with(density) { speedDpPerSec.dp.toPx() }.coerceAtLeast(1f)
        val scrollMs = ((distance / speedPx) * 1000f).toInt().coerceAtLeast(2400)
        val transition = rememberInfiniteTransition(label = "marquee")
        val travel by transition.animateFloat(
            initialValue = 0f,
            targetValue = distance.toFloat(),
            animationSpec = infiniteRepeatable(
                animation = keyframes {
                    durationMillis = holdMs + scrollMs
                    0f at 0
                    0f at holdMs
                    distance.toFloat() at holdMs + scrollMs using LinearEasing
                },
                repeatMode = RepeatMode.Restart,
            ),
            label = "marqueeTravel",
        )
        val edgePx = with(density) { fadeEdge.roundToPx() }.coerceAtMost(widthPx / 3).coerceAtLeast(1)
        val edgeFraction = edgePx.toFloat() / widthPx.toFloat()
        val fade = remember(edgeFraction) {
            Brush.horizontalGradient(
                0f to Color.Transparent,
                edgeFraction to Color.Black,
                1f - edgeFraction to Color.Black,
                1f to Color.Transparent,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    clip = true
                }
                .drawWithContent {
                    drawContent()
                    // Keep the text only where the gradient is opaque: both ends fade out.
                    drawRect(brush = fade, blendMode = BlendMode.DstIn)
                },
        ) {
            // The row is measured with an unbounded width: each copy keeps its full single-line
            // width, so the loop travels exactly one copy plus the gap and never cuts the text.
            // The window above clips the row to the room it has.
            Row(
                modifier = Modifier
                    .wrapContentWidth(align = Alignment.Start, unbounded = true)
                    .graphicsLayer { translationX = -travel },
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                BasicText(text = spoken, style = textStyle, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
                BasicText(
                    text = spoken,
                    modifier = Modifier.clearAndSetSemantics {},
                    style = textStyle,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}
