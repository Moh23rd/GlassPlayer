package app.nacre.player.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nacre.player.R
import app.nacre.player.ui.design.NacreHaptics
import app.nacre.player.ui.design.NacreMotion
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.design.capsuleShape
import app.nacre.player.ui.icons.GenIcons

/**
 * The search field (spec section 5): a 44 dp capsule on `fill` with an 18 dp
 * magnifier, 17 sp text and a clear button while there is text. The keyboard
 * shows the Search key; submitting runs [onSearch] and closes the keyboard.
 * Apply the page margin outside.
 */
@Composable
fun AmSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: (() -> Unit)? = null,
    clearDescription: String? = null,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    val haptics = rememberAmHaptics()
    val focusManager = LocalFocusManager.current
    val clearLabel = clearDescription ?: stringResource(R.string.am_clear)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(capsuleShape())
            .background(colors.fill)
            .padding(start = NacreSpace.m, end = NacreSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = GenIcons.Rounded.Search,
            contentDescription = null,
            tint = colors.label2,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(NacreSpace.s))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = type.body,
                    color = colors.label3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                textStyle = type.body.copy(color = colors.label),
                singleLine = true,
                cursorBrush = SolidColor(colors.accentText),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        onSearch?.invoke()
                        focusManager.clearFocus()
                    },
                ),
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClickLabel = clearLabel,
                        onClick = {
                            haptics(NacreHaptics.Kind.Selection)
                            onQueryChange("")
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = GenIcons.Rounded.Close,
                    contentDescription = clearLabel,
                    tint = colors.label2,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            Spacer(Modifier.width(NacreSpace.s))
        }
    }
}

/**
 * A segmented capsule control (spec section 5): 36 dp tall on `fill`, with a
 * `surface` thumb that slides to the selected segment with
 * [NacreMotion.snappy]. Labels are 13 sp; the selected one is semibold.
 * Selecting gives a Selection haptic. With an empty [options] list it draws
 * nothing.
 */
@Composable
fun AmSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (options.isEmpty()) return
    val colors = NacreTheme.colors
    val reduced = NacreTheme.reducedMotion
    val haptics = rememberAmHaptics()
    val index = selectedIndex.coerceIn(0, options.lastIndex)
    BoxWithConstraints(
        modifier = modifier
            .height(36.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .clip(capsuleShape())
            .background(colors.fill)
            .padding(2.dp),
    ) {
        val segment = maxWidth / options.size
        val offset by animateDpAsState(
            targetValue = segment * index,
            animationSpec = NacreMotion.snappy(reduced),
            label = "amSegmentedThumb",
        )
        Box(
            modifier = Modifier
                .offset(x = offset)
                .width(segment)
                .fillMaxHeight()
                .clip(capsuleShape())
                .background(colors.surface),
        )
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEachIndexed { i, label ->
                val selected = i == index
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = selected,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = enabled,
                            role = Role.Tab,
                            onClick = {
                                haptics(NacreHaptics.Kind.Selection)
                                onSelect(i)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = if (selected) NacreTheme.type.footnoteEmphasized else NacreTheme.type.footnote,
                        color = if (selected) colors.label else colors.label2,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * A 44 dp slider on the token track: 4 dp `label4` rail, accent fill and no
 * thumb at rest. On touch the rail thickens to 6 dp, a white 14 dp knob with
 * an accent ring fades in, and the value follows the finger 1:1. A tap jumps
 * to that value. [steps] snaps to equal steps (0 = continuous).
 */
@Composable
fun AmSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    description: String? = null,
) {
    val colors = NacreTheme.colors
    val reduced = NacreTheme.reducedMotion
    val haptics = rememberAmHaptics()
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val currentHaptics by rememberUpdatedState(haptics)
    var dragging by remember { mutableStateOf(false) }
    val fraction = sliderFraction(value, valueRange)
    val trackHeight by animateDpAsState(
        targetValue = if (dragging) 6.dp else 4.dp,
        animationSpec = NacreMotion.quick(reduced),
        label = "amSliderTrack",
    )
    val thumbAlpha by animateFloatAsState(
        targetValue = if (dragging) 1f else 0f,
        animationSpec = NacreMotion.snappy(reduced),
        label = "amSliderThumb",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .semantics { if (description != null) contentDescription = description }
            .pointerInput(enabled, valueRange, steps) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    dragging = true
                    currentHaptics(NacreHaptics.Kind.Selection)
                    val width = size.width.toFloat()
                    if (width > 0f) {
                        currentOnValueChange(sliderValueAt(down.position.x / width, valueRange, steps))
                    }
                    drag(down.id) { change ->
                        change.consume()
                        if (width > 0f) {
                            currentOnValueChange(sliderValueAt(change.position.x / width, valueRange, steps))
                        }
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
                color = colors.label4,
                topLeft = Offset(inset, centerY - height / 2f),
                size = Size(width, height),
                cornerRadius = corner,
            )
            val filled = width * fraction
            if (filled > 0f) {
                drawRoundRect(
                    color = colors.accent,
                    topLeft = Offset(inset, centerY - height / 2f),
                    size = Size(filled, height),
                    cornerRadius = corner,
                )
            }
            if (thumbAlpha > 0f) {
                val radius = 7.dp.toPx() * thumbAlpha
                val center = Offset(inset + filled, centerY)
                drawCircle(color = Color.White, radius = radius, center = center)
                drawCircle(
                    color = colors.accent,
                    radius = radius - 1.dp.toPx(),
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
    }
}

private fun sliderFraction(value: Float, range: ClosedFloatingPointRange<Float>): Float {
    val span = range.endInclusive - range.start
    if (span <= 0f) return 0f
    return ((value - range.start) / span).coerceIn(0f, 1f)
}

private fun sliderValueAt(fraction: Float, range: ClosedFloatingPointRange<Float>, steps: Int): Float {
    val span = range.endInclusive - range.start
    val raw = range.start + fraction.coerceIn(0f, 1f) * span
    if (steps <= 0) return raw
    val stepSize = span / (steps + 1)
    if (stepSize <= 0f) return raw
    val snapped = kotlin.math.round((raw - range.start) / stepSize) * stepSize + range.start
    return snapped.coerceIn(range.start, range.endInclusive)
}
