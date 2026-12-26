package app.nacre.player.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nacre.player.R
import app.nacre.player.ui.design.NacreHaptics
import app.nacre.player.ui.design.NacreMotion
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.design.tabular
import app.nacre.player.ui.icons.GenIcons
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.glass.GlassScope
import kotlin.math.PI
import kotlin.math.sin

/**
 * The playback scrubber (spec section 5): a 4 dp capsule rail with a 7 dp
 * inset at both ends, accent fill (white on the stage), elapsed left and
 * remaining right in 12 sp tabular type. No thumb at rest; while dragging the
 * rail thickens to 10 dp, a white 14 dp knob fades in, the elapsed label
 * switches to 15 sp semibold, and position follows the finger. Tapping the
 * rail seeks there. [onSeek] receives a 0..1 fraction continuously while
 * dragging; [onSeekFinished] runs on release. [onDragTick] receives the same
 * fraction on each move (for example, to tick on a lyric line).
 *
 * On the Now Playing stage set [onStage] = true for white ink and the clear
 * track colour.
 */
@Composable
fun AmScrubber(
    position: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    elapsed: String? = null,
    remaining: String? = null,
    onStage: Boolean = false,
    enabled: Boolean = true,
    onSeekFinished: (() -> Unit)? = null,
    onDragTick: ((Float) -> Unit)? = null,
    description: String? = null,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    val reduced = NacreTheme.reducedMotion
    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentOnFinished by rememberUpdatedState(onSeekFinished)
    val currentOnTick by rememberUpdatedState(onDragTick)
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val shown = if (dragging) dragFraction else position.coerceIn(0f, 1f)
    val trackHeight by animateDpAsState(
        targetValue = if (dragging) 10.dp else 4.dp,
        animationSpec = NacreMotion.quick(reduced),
        label = "amScrubberTrack",
    )
    val knobAlpha by animateFloatAsState(
        targetValue = if (dragging) 1f else 0f,
        animationSpec = NacreMotion.snappy(reduced),
        label = "amScrubberKnob",
    )
    val trackColor = if (onStage) Color.White.copy(alpha = 0.25f) else colors.label4
    val fillColor = if (onStage) colors.onStage else colors.accent
    val labelColor = if (onStage) colors.onStage2 else colors.label2

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
                .semantics {
                    if (description != null) contentDescription = description
                    progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f)
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        val width = size.width.toFloat()
                        if (width <= 0f) return@awaitEachGesture
                        dragging = true
                        dragFraction = (down.position.x / width).coerceIn(0f, 1f)
                        currentOnSeek(dragFraction)
                        currentOnTick?.invoke(dragFraction)
                        drag(down.id) { change ->
                            change.consume()
                            val f = (change.position.x / width).coerceIn(0f, 1f)
                            dragFraction = f
                            currentOnSeek(f)
                            currentOnTick?.invoke(f)
                        }
                        dragging = false
                        currentOnFinished?.invoke()
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val inset = 7.dp.toPx()
                val width = size.width - inset * 2
                if (width <= 0f) return@Canvas
                val centerY = size.height / 2f
                val height = trackHeight.toPx()
                val corner = CornerRadius(height / 2f, height / 2f)
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(inset, centerY - height / 2f),
                    size = Size(width, height),
                    cornerRadius = corner,
                )
                val filled = width * shown
                if (filled > 0f) {
                    drawRoundRect(
                        color = fillColor,
                        topLeft = Offset(inset, centerY - height / 2f),
                        size = Size(filled, height),
                        cornerRadius = corner,
                    )
                }
                if (knobAlpha > 0f) {
                    val radius = 7.dp.toPx() * knobAlpha
                    drawCircle(color = Color.White, radius = radius, center = Offset(inset + filled, centerY))
                }
            }
        }
        if (elapsed != null || remaining != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = elapsed ?: "",
                    style = (if (dragging) type.subheadEmphasized else type.footnote).tabular(),
                    color = if (dragging) {
                        if (onStage) colors.onStage else colors.label
                    } else {
                        labelColor
                    },
                    maxLines = 1,
                )
                Text(
                    text = remaining ?: "",
                    style = type.footnote.tabular(),
                    color = labelColor,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * The transport row (spec section 5): Previous, Play/Pause and Next, centred
 * with equal space on the sides. Call it inside a [GlassScope].
 *
 * With [stage] = true (Now Playing) Previous and Next are 56 dp clear-stage
 * glass circles and Play/Pause is a solid white 76 dp circle with a 34 dp
 * dark glyph. With [stage] = false Play/Pause is a 64 dp accent circle and
 * the side controls are plain 48 dp icon buttons (queue strip, widgets).
 * The glyph swaps with a 140 ms cross-fade and a small scale; Reduce Motion
 * keeps only the cross-fade off and swaps at once.
 */
@Composable
fun GlassScope.AmTransport(
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    previousEnabled: Boolean = true,
    nextEnabled: Boolean = true,
    stage: Boolean = true,
    @StringRes playLabelRes: Int = R.string.am_play,
    @StringRes pauseLabelRes: Int = R.string.am_pause,
    @StringRes previousDescriptionRes: Int = R.string.am_previous,
    @StringRes nextDescriptionRes: Int = R.string.common_next,
) {
    val colors = NacreTheme.colors
    val reduced = NacreTheme.reducedMotion
    val haptics = rememberAmHaptics()
    val playLabel = stringResource(playLabelRes)
    val pauseLabel = stringResource(pauseLabelRes)
    val previousDescription = stringResource(previousDescriptionRes)
    val nextDescription = stringResource(nextDescriptionRes)
    val playSize = if (stage) 76.dp else 64.dp
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (stage) {
                AmGlassIconButton(
                    icon = GenIcons.Rounded.SkipPrevious,
                    contentDescription = previousDescription,
                    onClick = {
                        haptics(NacreHaptics.Kind.Press)
                        onPrevious()
                    },
                    buttonSize = GlassButtonSize.Medium,
                    kind = AmGlassKind.Stage,
                    enabled = previousEnabled,
                )
            } else {
                AmIconButton(
                    icon = GenIcons.Rounded.SkipPrevious,
                    contentDescription = previousDescription,
                    onClick = {
                        haptics(NacreHaptics.Kind.Press)
                        onPrevious()
                    },
                    enabled = previousEnabled,
                    size = 48.dp,
                    iconSize = 28.dp,
                )
            }
        }
        Box(modifier = Modifier.weight(1.4f), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(playSize)
                    .clip(CircleShape)
                    .background(if (stage) Color.White else colors.accent)
                    .amPressable(
                        onClick = {
                            haptics(NacreHaptics.Kind.Press)
                            onPlayPause()
                        },
                        scaleOnPress = true,
                        pressedScale = 0.94f,
                        pressedFill = false,
                        pressFill = if (stage) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val glyphScale by animateFloatAsState(
                    targetValue = if (isPlaying) 1f else 0.92f,
                    animationSpec = NacreMotion.snappy(reduced),
                    label = "amPlayGlyph",
                )
                Crossfade(
                    targetState = isPlaying,
                    modifier = Modifier.graphicsLayer {
                        scaleX = glyphScale
                        scaleY = glyphScale
                    },
                    animationSpec = NacreMotion.quick(reduced),
                    label = "amPlayGlyphSwap",
                ) { playing ->
                    Icon(
                        imageVector = if (playing) GenIcons.Rounded.Pause else GenIcons.Rounded.PlayArrow,
                        contentDescription = if (playing) pauseLabel else playLabel,
                        tint = if (stage) Color(0xFF101010) else colors.accentInk,
                        modifier = Modifier.size(if (stage) 34.dp else 30.dp),
                    )
                }
            }
        }
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (stage) {
                AmGlassIconButton(
                    icon = GenIcons.Rounded.SkipNext,
                    contentDescription = nextDescription,
                    onClick = {
                        haptics(NacreHaptics.Kind.Press)
                        onNext()
                    },
                    buttonSize = GlassButtonSize.Medium,
                    kind = AmGlassKind.Stage,
                    enabled = nextEnabled,
                )
            } else {
                AmIconButton(
                    icon = GenIcons.Rounded.SkipNext,
                    contentDescription = nextDescription,
                    onClick = {
                        haptics(NacreHaptics.Kind.Press)
                        onNext()
                    },
                    enabled = nextEnabled,
                    size = 48.dp,
                    iconSize = 28.dp,
                )
            }
        }
    }
}

/**
 * The playing indicator (spec section 5): three rounded bars that rise and
 * fall over a 660 ms loop in accent (or any [tint]). When [animating] is
 * false or Reduce Motion is on, the bars hold still at fixed heights.
 */
@Composable
fun AmBars(
    modifier: Modifier = Modifier,
    tint: Color = NacreTheme.colors.accent,
    animating: Boolean = true,
    barCount: Int = 3,
    barWidth: Dp = 2.5.dp,
    height: Dp = 12.dp,
) {
    val reduced = NacreTheme.reducedMotion
    val active = animating && !reduced
    val phase: Float = if (active) {
        val transition = rememberInfiniteTransition(label = "amBars")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 660, easing = NacreMotion.Linear),
                repeatMode = RepeatMode.Restart,
            ),
            label = "amBarsPhase",
        )
        value
    } else {
        0f
    }
    val width = barWidth * barCount + 2.dp * (barCount - 1).coerceAtLeast(0)
    Canvas(modifier = modifier.size(width = width, height = height)) {
        val gap = 2.dp.toPx()
        val bar = barWidth.toPx()
        val statics = floatArrayOf(0.55f, 1f, 0.70f, 0.85f)
        for (i in 0 until barCount) {
            val wave = if (active) {
                val angle = (phase * 2f * PI.toFloat()) + i * 2.1f
                (0.36f + 0.64f * (0.5f + 0.5f * sin(angle))).coerceIn(0.25f, 1f)
            } else {
                statics[i % statics.size]
            }
            val h = size.height * wave
            drawRoundRect(
                color = tint,
                topLeft = Offset(i * (bar + gap), (size.height - h) / 2f),
                size = Size(bar, h),
                cornerRadius = CornerRadius(bar / 2f, bar / 2f),
            )
        }
    }
}

/**
 * A 2 dp progress line for the mini player and tiles: an optional translucent
 * [track] under a rounded [tint] fill clipped to [progress] (0..1).
 */
@Composable
fun AmProgressLine(
    progress: Float,
    modifier: Modifier = Modifier,
    tint: Color = NacreTheme.colors.accent,
    track: Color = Color.Transparent,
) {
    val fraction = progress.coerceIn(0f, 1f)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp),
    ) {
        val corner = CornerRadius(size.height / 2f, size.height / 2f)
        if (track.alpha > 0f) {
            drawRoundRect(color = track, size = size, cornerRadius = corner)
        }
        val filled = size.width * fraction
        if (filled > 0f) {
            drawRoundRect(color = tint, size = Size(filled, size.height), cornerRadius = corner)
        }
    }
}
