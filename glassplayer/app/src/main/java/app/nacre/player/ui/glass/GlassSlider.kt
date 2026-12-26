package app.nacre.player.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nacre.player.ui.theme.CodaTheme

/**
 * The kit's RangeSlider: a small pill at rest that opens into a clear lens
 * while you hold it. The lens bends what lies beneath it (the liquid surface),
 * squashes and stretches a little while it moves, and springs back to the
 * white pill when released.
 *
 * Design units from the kit (RangeSlider.tsx): the track is 32 units tall, the
 * rest thumb 132 × 68 units and the held lens 245 × 120 units; `trackHeight`
 * (8, 12, 18 or 26 dp, the kit's sm/md/lg/xl) scales them all.
 */
@Composable
fun GlassRangeSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null,
    activeColor: Color = CodaTheme.colors.accent,
    trackColor: Color = LocalGlassPalette.current.track,
    trackHeight: Dp = 12.dp,
    startIcon: ImageVector? = null,
    endIcon: ImageVector? = null,
    iconTint: Color = Color.White.copy(alpha = 0.9f),
    enabled: Boolean = true,
) {
    val restW = trackHeight * (132f / 32f)
    val restH = trackHeight * (68f / 32f)
    val lensW = trackHeight * (245f / 32f)
    val lensH = trackHeight * (120f / 32f)
    val areaH = lensH + 2.dp
    val iconSize = maxOf(16.dp, trackHeight + 6.dp)
    val fraction = value.coerceIn(0f, 1f)

    Row(
        modifier = modifier.alpha(if (enabled) 1f else 0.45f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (startIcon != null) {
            Image(startIcon, contentDescription = null, modifier = Modifier.size(iconSize), colorFilter = ColorFilter.tint(iconTint))
        }
        SliderTrack(
            fraction = fraction,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            activeColor = activeColor,
            trackColor = trackColor,
            trackHeight = trackHeight,
            restW = restW,
            restH = restH,
            lensW = lensW,
            lensH = lensH,
            areaH = areaH,
            enabled = enabled,
            modifier = Modifier.weight(1f),
        )
        if (endIcon != null) {
            Image(endIcon, contentDescription = null, modifier = Modifier.size(iconSize), colorFilter = ColorFilter.tint(iconTint))
        }
    }
}

/** Kit pressSpeed / pressBounce: the spring that opens and closes the lens. */
private val LensSpring = spring<Float>(dampingRatio = 0.62f, stiffness = 16f * 16f)

@Composable
private fun SliderTrack(
    fraction: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)?,
    activeColor: Color,
    trackColor: Color,
    trackHeight: Dp,
    restW: Dp,
    restH: Dp,
    lensW: Dp,
    lensH: Dp,
    areaH: Dp,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val restWPx = with(density) { restW.toPx() }
    val restHPx = with(density) { restH.toPx() }
    val lensWPx = with(density) { lensW.toPx() }
    val lensHPx = with(density) { lensH.toPx() }
    var widthPx by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }
    val open = remember { Animatable(0f) }
    LaunchedEffect(held) {
        open.animateTo(if (held) 1f else 0f, LensSpring)
    }
    val fracAt: (Float) -> Float = { x ->
        if (widthPx > restWPx) ((x - restWPx / 2f) / (widthPx - restWPx)).coerceIn(0f, 1f) else 0f
    }
    // The gesture handler outlives recompositions, so it calls the latest callbacks.
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

    Box(
        modifier = modifier
            .height(areaH)
            .fillMaxWidth()
            .onSizeChanged { widthPx = it.width }
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) }
            .pointerInput(enabled, widthPx) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    held = true
                    currentOnValueChange(fracAt(down.position.x))
                    drag(down.id) { change ->
                        currentOnValueChange(fracAt(change.position.x))
                        change.consume()
                    }
                    held = false
                    currentOnValueChangeFinished?.invoke()
                }
            }
    ) {
        // Track: inactive pill, active fill up to the thumb's centre.
        Box(
            Modifier.matchParentSize().drawBehind {
                val cy = size.height / 2f
                val th = trackHeight.toPx()
                val r = CornerRadius(th / 2f, th / 2f)
                val top = cy - th / 2f
                drawRoundRect(trackColor, topLeft = Offset(0f, top), size = Size(size.width, th), cornerRadius = r)
                val cx = restWPx / 2f + fraction * (size.width - restWPx)
                if (cx > 0f) drawRoundRect(activeColor, topLeft = Offset(0f, top), size = Size(cx, th), cornerRadius = r)
            }
        )
        // Thumb: white pill at rest, clear lens while held. One layer, scaled between the two.
        Box(
            Modifier
                .size(lensW, lensH)
                .graphicsLayer {
                    transformOrigin = TransformOrigin.Center
                    val o = open.value.coerceIn(0f, 1f)
                    val kx = restWPx / lensWPx
                    val ky = restHPx / lensHPx
                    scaleX = kx + (1f - kx) * o
                    scaleY = ky + (1f - ky) * o
                    val cx = restWPx / 2f + fraction * (widthPx - restWPx)
                    translationX = cx - lensWPx / 2f
                    translationY = (areaH.toPx() - lensHPx) / 2f
                }
        ) {
            // Resting thumb: a white pill in both themes.
            Box(
                Modifier.matchParentSize().graphicsLayer { alpha = 1f - open.value }.drawBehind {
                    val r = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFE9EBEF)), startY = 0f, endY = size.height),
                        size = size,
                        cornerRadius = r,
                    )
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.08f),
                        topLeft = Offset(0.5f, 0.5f),
                        size = Size(size.width - 1f, size.height - 1f),
                        cornerRadius = r,
                        style = Stroke(1f),
                    )
                }
            )
            // Held: clear glass that bends the track and the fill beneath it.
            Glass(
                modifier = Modifier.matchParentSize().graphicsLayer { alpha = open.value.coerceIn(0f, 1f) },
                corner = GlassCorner.Pill,
                surface = GlassSurface.Liquid,
                tint = 0.10f,
            ) {}
        }
    }
}
