package app.phonokeep.player.ui.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import app.phonokeep.player.ui.CodaMotion
import app.phonokeep.player.ui.theme.CodaTheme
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Kit PRESS: {omega 16, zeta 0.6}, the swell of the knob while held. */
private val GlassPress = spring<Float>(dampingRatio = 0.6f, stiffness = 16f * 16f)

/**
 * The kit's Switch: an on/off toggle whose knob swells into a wider lens while
 * it crosses the track, then settles. Tap to flip, or hold the knob and drag
 * it across; a drag past the middle lands on that side.
 *
 * Design units from the kit (Switch.tsx): track 137 × 60, knob 81 × 51, pad
 * (60 − 51) / 2; the held lens is 1.55 × the knob. md height 28 dp: track
 * 64 × 28 dp, knob 38 × 24 dp.
 */
@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = CodaTheme.colors.accent,
) {
    val palette = LocalGlassPalette.current
    val scope = rememberCoroutineScope()
    // Gesture handlers below outlive a recomposition, so they read the latest values.
    val currentChecked by rememberUpdatedState(checked)
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    // Release spring: {omega 15, zeta 1 - knobBounce (0.3)}.
    val settle = remember { spring<Float>(dampingRatio = 0.7f, stiffness = 15f * 15f) }
    val pos = remember { Animatable(if (checked) 1f else 0f) }
    var dragValue by remember { mutableStateOf<Float?>(null) }
    var held by remember { mutableStateOf(false) }
    val swell = remember { Animatable(0f) }
    val track by animateColorAsState(
        targetValue = if (checked) color else palette.track,
        animationSpec = tween(220, easing = CodaMotion.Ease),
        label = "glassSwitchTrack",
    )
    LaunchedEffect(checked) {
        if (dragValue == null) pos.animateTo(if (checked) 1f else 0f, settle)
    }
    LaunchedEffect(held) {
        swell.animateTo(if (held) 1f else 0f, GlassPress)
    }
    val state = when {
        dragValue != null -> if (dragValue!! > 0.5f) ToggleableState.On else ToggleableState.Off
        checked -> ToggleableState.On
        else -> ToggleableState.Off
    }
    Box(
        modifier = modifier
            .size(64.dp, 40.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .semantics {
                role = SemanticsRole.Switch
                toggleableState = state
                if (enabled) {
                    // Screen readers toggle the switch through the click action; the drag gesture stays.
                    onClick {
                        currentOnCheckedChange(!currentChecked)
                        true
                    }
                } else {
                    disabled()
                }
            }
            .drawBehind {
                val cy = size.height / 2f
                val th = 28.dp.toPx()
                val tw = 64.dp.toPx()
                val pad = 2.dp.toPx()
                val kw = 38.dp.toPx()
                val kh = 24.dp.toPx()
                val travel = tw - kw - 2f * pad
                val p = (dragValue ?: pos.value).coerceIn(0f, 1f)
                val s = swell.value.coerceIn(0f, 1f)

                drawRoundRect(track, topLeft = Offset(0f, cy - th / 2f), size = Size(tw, th), cornerRadius = CornerRadius(th / 2f, th / 2f))

                // Knob: 38 × 24 dp at rest, opening to the 1.55× lens while held.
                val w = kw * (1f + 0.55f * s)
                val h = kh * (1f + 0.55f * s)
                val cx = pad + kw / 2f + p * travel
                val top = cy - h / 2f
                val r = CornerRadius(h / 2f, h / 2f)
                drawRoundRect(
                    Color.Black.copy(alpha = 0.16f),
                    topLeft = Offset(cx - w / 2f, top + 2.dp.toPx()),
                    size = Size(w, h),
                    cornerRadius = r,
                )
                val clear = 0.50f * s
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 1f - clear), Color(0xFFE9EBEF).copy(alpha = 1f - clear)),
                        startY = top,
                        endY = top + h,
                    ),
                    topLeft = Offset(cx - w / 2f, top),
                    size = Size(w, h),
                    cornerRadius = r,
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.6f),
                    topLeft = Offset(cx - w / 2f + 0.5f, top + 0.5f),
                    size = Size(w - 1f, h - 1f),
                    cornerRadius = CornerRadius((h - 1f) / 2f, (h - 1f) / 2f),
                    style = Stroke(1.dp.toPx()),
                )
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val padPx = 2.dp.toPx()
                val kwPx = 38.dp.toPx()
                val travelPx = 64.dp.toPx() - kwPx - 2f * padPx
                val slop = viewConfiguration.touchSlop
                val startAt: (Float) -> Float = { x -> ((x - padPx - kwPx / 2f) / travelPx).coerceIn(0f, 1f) }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    held = true
                    var dragged = false
                    val startX = down.position.x
                    drag(down.id) { change ->
                        if (!dragged && abs(change.position.x - startX) > slop) dragged = true
                        if (dragged) {
                            dragValue = startAt(change.position.x)
                            change.consume()
                        }
                    }
                    held = false
                    val current = dragValue ?: pos.value
                    dragValue = null
                    val on = if (dragged) current > 0.5f else !currentChecked
                    scope.launch {
                        pos.snapTo(current)
                        pos.animateTo(if (on) 1f else 0f, settle)
                    }
                    if (on != currentChecked) currentOnCheckedChange(on)
                }
            }
    )
}
