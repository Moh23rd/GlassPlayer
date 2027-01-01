package app.phonokeep.player.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.hintText
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import app.phonokeep.player.data.Track
import app.phonokeep.player.player.PlayerController
import app.phonokeep.player.player.SongSlidePart
import app.phonokeep.player.player.songEntrance
import app.phonokeep.player.player.swipeCommits
import app.phonokeep.player.player.swipeForward
import app.phonokeep.player.player.swipeNeighbour
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized
import app.phonokeep.player.ui.glass.GlassSwitch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Text with a Coda text style and colour. */
@Composable
fun CodaText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = CodaType.Body,
    color: Color = CodaTheme.colors.text,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    textAlign: TextAlign? = null,
) {
    BasicText(
        text = localizedText(text),
        modifier = modifier,
        style = style.copy(color = color, textAlign = textAlign ?: TextAlign.Unspecified),
        maxLines = maxLines,
        overflow = overflow,
    )
}

/** A tinted line icon; [contentDescription] gives an icon-only control its screen-reader label. */
@Composable
fun CodaIcon(
    icon: ImageVector,
    tint: Color = CodaTheme.colors.text,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    strokeScale: Float = 1f,
    contentDescription: String? = null,
) {
    Image(
        imageVector = icon,
        contentDescription = contentDescription?.let { localizedText(it) },
        modifier = modifier.size(size).graphicsLayer { scaleX = strokeScale; scaleY = strokeScale },
        colorFilter = ColorFilter.tint(tint),
    )
}

/**
 * Clickable with a small press-down scale and a soft pop on release, like the
 * iOS buttons. Every tap is a button to screen readers. [onClickLabel] names
 * the action when the visible text alone or the icon does not say it, and
 * [pressedScale] sets how small a finger shrinks the control while it is held.
 * With [onLongClick] the same control also answers a press and hold (the
 * screen reader offers it as a long click action).
 */
@Composable
fun Modifier.tap(onClick: () -> Unit): Modifier = tap(onClick, onClickLabel = null, pressedScale = 0.96f)

/** [tap] with an accessibility action label, a press-down scale and an optional press-and-hold action. */
@Composable
fun Modifier.tap(onClick: () -> Unit, onClickLabel: String? = null, pressedScale: Float = 0.96f, onLongClick: (() -> Unit)? = null): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 700f),
        label = "tap",
    )
    val label = onClickLabel?.let { localizedText(it) }
    val view = LocalView.current
    val click = {
        // Every button in the app gives the same soft tick when Haptic feedback is on.
        CodaHaptics.tick(view)
        onClick()
    }
    val body = if (onLongClick == null) {
        Modifier.clickable(interactionSource = source, indication = null, enabled = true, onClickLabel = label, role = Role.Button, onClick = click)
    } else {
        Modifier.combinedClickable(
            interactionSource = source,
            indication = null,
            enabled = true,
            onClickLabel = label,
            role = Role.Button,
            onLongClickLabel = localizedText("More options"),
            onLongClick = {
                CodaHaptics.tick(view)
                onLongClick()
            },
            onClick = click,
        )
    }
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .then(body)
}

/**
 * A drag offset in px. The finger moves it directly, and one motion runs on it at a time:
 * a new drag, settle or slide cancels the one before it, so a late drag step can never
 * stop a running animation halfway.
 */
@Stable
class DragMotion internal constructor(private val scope: CoroutineScope) {
    var value by mutableFloatStateOf(0f)
        private set
    private var job: Job? = null

    /** The finger takes over at once and moves the value directly, held inside [range]. */
    fun dragBy(delta: Float, range: ClosedFloatingPointRange<Float>) {
        job?.cancel()
        value = (value + delta).coerceIn(range)
    }

    /** Runs [motion] as the only motion, cancelling the one before it. */
    fun launch(motion: suspend DragMotion.() -> Unit) {
        job?.cancel()
        job = scope.launch { motion() }
    }

    /** Stops the running motion, if any, and leaves the value where it is. */
    fun stop() {
        job?.cancel()
    }

    /** Moves the value to [target] in one animation, held inside [range] when given. */
    suspend fun animateTo(
        target: Float,
        spec: AnimationSpec<Float>,
        initialVelocity: Float = 0f,
        range: ClosedFloatingPointRange<Float>? = null,
    ) {
        animate(value, target, initialVelocity, spec) { frame, _ ->
            value = if (range != null) frame.coerceIn(range) else frame
        }
    }

    /** Sets the value at once, for example between two slides. */
    fun jumpTo(target: Float) {
        value = target
    }
}

/** Remembers a [DragMotion] whose motions run in this composition's coroutine scope. */
@Composable
fun rememberDragMotion(): DragMotion {
    val scope = rememberCoroutineScope()
    return remember(scope) { DragMotion(scope) }
}

/**
 * State of one horizontal song swipe, shared by the mini player pill and the
 * Now Playing cover: the content slides with the finger, the song on that side
 * waits beside it, and on release the swipe either carries that song into place
 * or springs back. A song that changes from anywhere else slides in from the
 * side of the queue it came from.
 */
@Stable
class SongSwipe internal constructor(internal val motion: DragMotion, private val player: PlayerController) {
    /** Width of the sliding window in px: how far a song travels to land in place. */
    var windowPx by mutableIntStateOf(1)

    // The song a swipe brought in, so its own window needs no entrance slide for it.
    internal var swipedToId: Long? = null

    /** Entrance slide as a share of the window width: +1 right of rest, -1 left of rest, 0 at rest. */
    internal var enter: Animatable<Float, AnimationVector1D> = Animatable(0f)

    /** The song a swipe to the left brings in, or null when the queue has no next song. */
    val next: Track? get() = swipeNeighbour(player.queue, player.repeatMode, player.circularQueue, forward = true)

    /** The song a swipe to the right brings in, or null when the queue has no previous song. */
    val prev: Track? get() = swipeNeighbour(player.queue, player.repeatMode, player.circularQueue, forward = false)

    /** The song a swipe to that side brings in, or null when that side has none. */
    fun neighbour(forward: Boolean): Track? = if (forward) next else prev

    /** Offset in px of the current song: the drag, plus the entrance slide of an outside change. */
    val offset: Float get() = motion.value + enter.value * windowPx
}

/**
 * Remembers a [SongSwipe] for the song [trackId] shown in [part] of the app. A
 * song that changes from outside the swipe gesture (Next and Previous buttons,
 * a queue pick, auto-advance, a skip from the notification or the headphones)
 * slides in from the side of the queue it came from: at once in the window on
 * screen, or once when [part] is built fresh after the change (the player page
 * back from the queue or the lyrics, the pill when the player closes). Each
 * window slides a change in once, so a later rebuild shows the song at rest.
 *
 * While [hold] is true the part is not on screen (the player sits under the
 * lyrics or queue page): a song that changes meanwhile keeps its slide unplayed,
 * and it slides in the moment [hold] turns false, as the part comes back.
 */
@Composable
fun rememberSongSwipe(player: PlayerController, trackId: Long, part: SongSlidePart, hold: Boolean = false): SongSwipe {
    val motion = rememberDragMotion()
    val swipe = remember(motion, player) { SongSwipe(motion, player) }
    // The player makes a new arrival for every song change, so the key sees even
    // the same song coming back (the same song twice in the queue).
    val arrival = player.arrival
    val entrance = remember(arrival) {
        val swipedIn = swipe.swipedToId == trackId
        if (swipedIn) swipe.swipedToId = null
        songEntrance(arrival, trackId, swipedIn, part)
    }
    // The slide that waits for the part to come back on screen; 0 when none waits.
    var waiting by remember(arrival) { mutableFloatStateOf(if (hold) entrance else 0f) }
    swipe.enter = remember(arrival) { Animatable(if (hold) 0f else entrance) }
    LaunchedEffect(arrival, hold) {
        if (hold) {
            // Covered: rest in place, and hold back a slide that has not played yet.
            if (swipe.enter.value != 0f) {
                swipe.enter.snapTo(0f)
                waiting = 0f
            }
        } else {
            if (waiting != 0f) {
                swipe.enter.snapTo(waiting)
                waiting = 0f
            }
            if (swipe.enter.value != 0f) swipe.enter.animateTo(0f, tween(CodaMotion.NORMAL, easing = CodaMotion.Ease))
        }
    }
    return swipe
}

/**
 * Places one song's content for a [SongSwipe]: moves it by [offsetX] px, and
 * hides a neighbour waiting off the window from screen readers.
 */
fun Modifier.songSlide(offsetX: () -> Float, hidden: Boolean = false): Modifier =
    then(if (hidden) Modifier.clearAndSetSemantics {} else Modifier).graphicsLayer { translationX = offsetX() }

/**
 * Drag gesture of a [SongSwipe], attached to the area that takes the swipe (the
 * mini player pill, the Now Playing cover). A side with no song gives a little
 * and springs back; on release the neighbour is carried into place, or the
 * content settles back. Screen readers get Next and Previous song actions for
 * the sides that have a song.
 */
@Composable
fun Modifier.songSwipe(swipe: SongSwipe, player: PlayerController): Modifier {
    val density = LocalDensity.current
    val view = LocalView.current
    val hasNext = swipe.next != null
    val hasPrev = swipe.prev != null
    return pointerInput(swipe, density) {
        val tracker = VelocityTracker()
        val settle = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.5f)
        val carry = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium, visibilityThreshold = 0.5f)
        val minCommit = with(density) { 40.dp.toPx() }
        val flingAt = with(density) { 480.dp.toPx() }
        detectHorizontalDragGestures(
            onDragStart = { tracker.resetTracking() },
            onHorizontalDrag = { change, dragAmount ->
                change.consume()
                tracker.addPosition(change.uptimeMillis, change.position)
                val width = swipe.windowPx.toFloat()
                val motion = swipe.motion
                val forward = motion.value < 0f || (motion.value == 0f && dragAmount < 0f)
                val open = swipe.neighbour(forward) != null
                // A side with no song gives a little and springs back.
                val limit = if (open) width else width * 0.3f
                motion.dragBy(if (open) dragAmount else dragAmount * 0.3f, -limit..limit)
            },
            onDragEnd = {
                val velocity = tracker.calculateVelocity().x
                val motion = swipe.motion
                val distance = motion.value
                val forward = swipeForward(distance, velocity)
                val target = swipe.neighbour(forward)
                val width = swipe.windowPx.toFloat()
                val commitAt = maxOf(width * 0.28f, minCommit)
                if (target != null && swipeCommits(forward, distance, velocity, commitAt, flingAt)) {
                    swipe.swipedToId = target.id
                    CodaHaptics.gesture(view)
                    // The song changes now, so a button or a tap right after the swipe works
                    // on the new song. Shift the drag offset by one window: the song that was
                    // waiting beside the current one carries on from where the finger left it.
                    motion.jumpTo(if (forward) distance + width else distance - width)
                    if (forward) player.next() else player.previousTrack()
                    // The finger's speed carries into the slide when it points the same way.
                    val kick = if (forward) velocity.coerceAtMost(0f) else velocity.coerceAtLeast(0f)
                    motion.launch { animateTo(0f, carry, initialVelocity = kick) }
                } else {
                    motion.launch { animateTo(0f, settle, initialVelocity = velocity) }
                }
            },
            onDragCancel = { swipe.motion.launch { animateTo(0f, settle) } },
        )
    }.semantics {
        val actions = buildList {
            if (hasNext) add(CustomAccessibilityAction("Next song") { player.next(); true })
            if (hasPrev) add(CustomAccessibilityAction("Previous song") { player.previous(); true })
        }
        if (actions.isNotEmpty()) customActions = actions
    }
}

/** Round icon button on a tinted circle. */
@Composable
fun CircleButton(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    background: Color = CodaTheme.colors.background,
    tint: Color = CodaTheme.colors.text,
    iconSize: Dp = 19.dp,
    contentDescription: String? = null,
) {
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(background).tap(onClick),
        contentAlignment = Alignment.Center,
    ) {
        CodaIcon(icon, tint, size = iconSize, contentDescription = contentDescription)
    }
}

/** Small coloured pill button with an optional leading icon; a disabled pill dims and ignores taps. */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    background: Color = CodaTheme.colors.accentSoft,
    foreground: Color = CodaTheme.colors.accent,
    height: Dp = 32.dp,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(background)
            .alpha(if (enabled) 1f else 0.4f)
            .then(if (enabled) Modifier.tap(onClick) else Modifier)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) CodaIcon(icon, foreground, size = 15.dp)
        CodaText(text, style = CodaType.Caption.copy(fontWeight = FontWeight.SemiBold), color = foreground, maxLines = 1)
    }
}

/** Large action pill: "Play" on detail pages. */
@Composable
fun PlayPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    background: Color = CodaTheme.colors.text,
    foreground: Color = CodaTheme.colors.background,
    icon: ImageVector? = CodaIcons.Play,
) {
    Row(
        modifier = modifier.height(50.dp).clip(RoundedCornerShape(50)).background(background).tap(onClick).padding(horizontal = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            CodaIcon(icon, foreground, size = 19.dp)
            Box(Modifier.width(8.dp))
        }
        CodaText(text, style = CodaType.Button, color = foreground, maxLines = 1)
    }
}

/**
 * A slider drawn from scratch: works on the light and on the blurred dark backdrop.
 * Screen readers get a slider with [label] and [valueText] that can be moved with
 * the accessibility actions.
 */
@Composable
fun CodaSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null,
    activeColor: Color = Color.White,
    inactiveColor: Color = Color.White.copy(alpha = 0.28f),
    height: Dp = 26.dp,
    trackHeight: Dp = 4.dp,
    thumbRadius: Dp = 0.dp,
    label: String? = null,
    valueText: String? = null,
) {
    var widthPx by remember { mutableIntStateOf(1) }
    val set: (Float) -> Unit = { raw -> onValueChange(raw.coerceIn(0f, 1f)) }
    val spokenLabel = if (label != null) localizedText(label) else null
    val view = LocalView.current
    Box(
        modifier = modifier
            .height(height)
            .fillMaxWidth()
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .semantics {
                if (spokenLabel != null) contentDescription = spokenLabel
                if (valueText != null) stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f)
                setProgress { target ->
                    set(target)
                    onValueChangeFinished?.invoke()
                    true
                }
            }
            .pointerInput(widthPx) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // One soft tick when the finger grabs the slider; no buzzing while it moves.
                    CodaHaptics.tick(view)
                    set(down.position.x / widthPx)
                    drag(down.id) { change ->
                        set(change.position.x / widthPx)
                        change.consume()
                    }
                    onValueChangeFinished?.invoke()
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val th = trackHeight.toPx()
            val radius = CornerRadius(th / 2f, th / 2f)
            drawRoundRect(inactiveColor, topLeft = Offset(0f, cy - th / 2f), size = Size(size.width, th), cornerRadius = radius)
            val w = size.width * value.coerceIn(0f, 1f)
            if (w > 0f) {
                drawRoundRect(activeColor, topLeft = Offset(0f, cy - th / 2f), size = Size(w, th), cornerRadius = radius)
            }
            if (thumbRadius > 0.dp) {
                drawCircle(activeColor, radius = thumbRadius.toPx(), center = Offset(w.coerceIn(0f, size.width), cy))
            }
        }
    }
}

/** A title row: section title, chevron and optional trailing buttons. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.then(if (onClick != null) Modifier.clip(RoundedCornerShape(8.dp)).tap(onClick) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CodaText(title, style = CodaType.SectionTitle, maxLines = 1)
            if (onClick != null) CodaIcon(CodaIcons.ChevronRight, CodaTheme.colors.text.copy(alpha = 0.55f), size = 20.dp)
        }
        Box(Modifier.weight(1f))
        if (trailing != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = trailing)
        }
    }
}

/**
 * Rounded search field; read-only when [onTap] is set (opens the search page).
 * Screen readers name the field with [label], or with the placeholder when it is null.
 */
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onTap: (() -> Unit)? = null,
    background: Color = CodaTheme.colors.surface,
    textColor: Color = CodaTheme.colors.text,
    placeholderColor: Color = CodaTheme.colors.textSecondary,
    height: Dp = 40.dp,
    onSearch: (() -> Unit)? = null,
    label: String? = null,
) {
    Row(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(11.dp))
            .background(background)
            .then(if (onTap != null) Modifier.tap(onTap, onClickLabel = label ?: placeholder) else Modifier)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CodaIcon(CodaIcons.Search, placeholderColor, size = 18.dp)
        if (onTap != null) {
            CodaText(placeholder, style = CodaType.Body.sized(16f), color = placeholderColor, maxLines = 1, modifier = Modifier.weight(1f))
        } else {
            val spokenLabel = localizedText(label ?: placeholder)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                // The placeholder shows only while the field is empty; the label names the field.
                if (value.isEmpty()) {
                    CodaText(
                        placeholder,
                        style = CodaType.Body.sized(16f),
                        color = placeholderColor,
                        maxLines = 1,
                        modifier = Modifier.semantics { hideFromAccessibility() },
                    )
                }
                val focusRequester = remember { FocusRequester() }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = CodaType.Body.copy(color = textColor),
                    cursorBrush = SolidColor(CodaTheme.colors.accent),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onSearch?.invoke() }),
                    // The hint names the field to screen readers while it is empty.
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).semantics { hintText = spokenLabel },
                )
            }
            if (value.isNotEmpty()) {
                Box(Modifier.size(22.dp).clip(CircleShape).tap { onValueChange("") }, contentAlignment = Alignment.Center) {
                    CodaIcon(CodaIcons.Close, CodaTheme.colors.textSecondary, size = 15.dp, contentDescription = "Clear")
                }
            }
        }
    }
}

/** Outlined small badge, like the quality tag under the progress bar. */
@Composable
fun OutlinedBadge(text: String, modifier: Modifier = Modifier, color: Color = Color.White.copy(alpha = 0.85f)) {
    Row(
        modifier = modifier
            .height(26.dp)
            .clip(RoundedCornerShape(50))
            .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CodaText(text, style = CodaType.Caption, color = color, maxLines = 1)
    }
}

/**
 * Bottom sheet panel with rounded top corners. The sheet layer in the app root fades
 * the scrim and slides it. On wide screens the panel stays a comfortable reading
 * width in the middle, and a sheet taller than the screen (landscape, small phones,
 * large text) scrolls inside the panel, so no row is ever cut off.
 *
 * The grabber at the top is a real handle: pull it down and the panel [drag]s with
 * the finger. Let go after a short distance, or flick it down, and [onDismiss] closes
 * the sheet from there; let go earlier and the panel glides back to rest.
 */
@Composable
fun CodaSheet(
    drag: DragMotion? = null,
    onDismiss: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CodaTheme.colors
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val view = LocalView.current
    val closeAtPx = with(density) { 92.dp.toPx() }
    val flingAtPx = with(density) { 650.dp.toPx() }
    // How far a pull may carry the panel; well past any screen height.
    val maxPullPx = with(density) { 1400.dp.toPx() }
    val pullable = drag != null && onDismiss != null
    val handleModifier = if (pullable) {
        Modifier.fillMaxWidth().height(32.dp).pointerInput(drag, onDismiss) {
            val tracker = VelocityTracker()
            val settle = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.5f)
            val leave = tween<Float>(170, easing = CodaMotion.Leave)
            detectVerticalDragGestures(
                onDragStart = { tracker.resetTracking() },
                onVerticalDrag = { change, amount ->
                    // Only a downward pull moves the panel; the sheet never goes above its rest place.
                    if (amount > 0f || drag!!.value > 0f) {
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        drag!!.dragBy(amount, 0f..maxPullPx)
                    }
                },
                onDragEnd = {
                    val velocity = tracker.calculateVelocity().y
                    val active = drag ?: return@detectVerticalDragGestures
                    CodaHaptics.tick(view)
                    if (active.value > closeAtPx || velocity > flingAtPx) {
                        // Carry on off the screen, then close: the sheet leaves from where the finger let go.
                        active.launch {
                            animateTo(maxPullPx, leave, initialVelocity = velocity.coerceAtLeast(0f))
                            onDismiss?.invoke()
                        }
                    } else {
                        active.launch { animateTo(0f, settle, initialVelocity = velocity) }
                    }
                },
                onDragCancel = { drag?.launch { animateTo(0f, settle) } },
            )
        }
    } else {
        Modifier.fillMaxWidth()
    }
    Column(
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            // The pull of the grabber moves the whole panel, clip and all.
            .graphicsLayer { translationY = drag?.value ?: 0f }
            .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
            .background(colors.background)
            // Swallow touches so they never reach the scrim behind the panel. A plain tap
            // detector, not clickable: clickable would merge all sheet text into one
            // no-op button for screen readers.
            .pointerInput(Unit) { detectTapGestures { } }
            // A sheet with a text field rises above the keyboard; otherwise it keeps clear of the navigation bar.
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom))
            .cutoutSidePadding()
            // When one sheet hands over to a shorter or taller body, the panel height glides.
            .animateContentSize(animationSpec = CodaMotion.settle(stiffness = 420f)),
    ) {
        // The handle stays put while the rows scroll inside the panel. Its touch band is taller
        // than the drawn grip so the pull is easy to catch.
        Box(handleModifier, contentAlignment = Alignment.Center) {
            Box(Modifier.width(38.dp).height(5.dp).clip(RoundedCornerShape(50)).background(colors.textTertiary))
        }
        Spacer(Modifier.height(8.dp))
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(scroll).padding(bottom = 18.dp),
            content = content,
        )
    }
}

/** One row inside a sheet menu. */
@Composable
fun SheetAction(
    icon: ImageVector,
    label: String,
    tint: Color = CodaTheme.colors.text,
    destructive: Boolean = false,
    detail: String? = null,
    onClick: () -> Unit,
) {
    val colors = CodaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().tap(onClick).padding(horizontal = 22.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CodaIcon(icon, tint, size = 21.dp)
        CodaText(label, style = CodaType.Body.sized(17f), color = if (destructive) colors.accent else tint, modifier = Modifier.weight(1f), maxLines = 1)
        if (detail != null) CodaText(detail, style = CodaType.Body.sized(16f), color = colors.textSecondary, maxLines = 1)
    }
}

/** On/off switch: the glass kit's GlassSwitch, so it matches the tab bar. A switch flip gives a soft tick. */
@Composable
fun CodaSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val view = LocalView.current
    GlassSwitch(
        checked = checked,
        onCheckedChange = { value ->
            CodaHaptics.tick(view)
            onCheckedChange(value)
        },
        modifier = modifier,
        enabled = enabled,
    )
}

/**
 * Text field row used by small sheets (playlist name, backup passphrase, smart playlist
 * rules, edit tags). Screen readers name the field with [label], or with the placeholder
 * when it is null.
 */
@Composable
fun CodaInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    label: String? = null,
) {
    val colors = CodaTheme.colors
    val spokenLabel = localizedText(label ?: placeholder)
    Box(
        modifier = modifier.height(46.dp).clip(RoundedCornerShape(12.dp)).background(colors.surface).padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        // The placeholder shows only while the field is empty; the label names the field.
        if (value.isEmpty()) {
            CodaText(
                placeholder,
                style = CodaType.Body,
                color = colors.textSecondary,
                maxLines = 1,
                modifier = Modifier.semantics { hideFromAccessibility() },
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = CodaType.Body.copy(color = colors.text),
            cursorBrush = SolidColor(colors.accent),
            visualTransformation = visualTransformation,
            // The hint names the field to screen readers while it is empty.
            modifier = Modifier.fillMaxWidth().semantics { hintText = spokenLabel },
        )
    }
}

/** Small coloured chip used for genres and recent searches. */
@Composable
fun CodaChip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    CodaText(
        text = text,
        modifier = modifier.clip(RoundedCornerShape(50)).background(colors.accentSoft).tap(onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        style = CodaType.Secondary.copy(fontWeight = FontWeight.Medium),
        color = colors.accent,
        maxLines = 1,
    )
}

/** Empty-state block used by pages and sections. */
@Composable
fun EmptyState(icon: ImageVector, title: String, subtitle: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val colors = CodaTheme.colors
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(colors.surface), contentAlignment = Alignment.Center) {
            CodaIcon(icon, colors.textSecondary, size = 28.dp)
        }
        Box(Modifier.height(4.dp))
        CodaText(title, style = CodaType.CardTitle, textAlign = TextAlign.Center)
        CodaText(subtitle, style = CodaType.Secondary, color = colors.textSecondary, textAlign = TextAlign.Center)
        if (action != null) {
            Box(Modifier.height(8.dp))
            action()
        }
    }
}
