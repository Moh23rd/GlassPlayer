package app.phonokeep.player.ui

import android.view.View
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.phonokeep.player.data.Track
import kotlinx.coroutines.flow.filterNotNull
import kotlin.math.abs

/** Shape of a reorderable row: its fill, its clip and the shadow of a row lifted by a drag. */
internal val ReorderRowShape = RoundedCornerShape(14.dp)

/** A song row as a reorderable list shows it: the song, a stable key for the move animations and whether it plays now. */
internal class ReorderEntry(val track: Track, val key: Long, val active: Boolean)

/**
 * Drag-to-reorder state of a lazy song list (the queue, a playlist). While a drag
 * runs the rows move in [entries] at once, so the list follows the finger without
 * waiting for the store behind it; the store takes the new order when the finger
 * lifts. The held row stays under the finger: [fingerY] is where the finger holds
 * the row's middle, and the row's offset from its slot is taken again whenever the
 * list reorders, scrolls or lays out.
 *
 * [firstRowItem] is the item index of the first entry in the LazyColumn; the items
 * before it are the list header (title, cover, actions).
 */
@Stable
internal class ReorderState(
    private val entries: SnapshotStateList<ReorderEntry>,
    private val listState: LazyListState,
    val firstRowItem: Int,
    private val onStep: () -> Unit,
    private val onDrop: (from: Int, to: Int) -> Unit,
) {
    /** Key of the row held by the finger, or null when no drag runs. */
    var draggingKey by mutableStateOf<Long?>(null)
        private set

    /** Vertical offset of the held row from its slot, in px. */
    var dragOffset by mutableFloatStateOf(0f)
        private set

    /** Index of the held row in [entries]; it changes as the row passes its neighbours. */
    var dragIndex by mutableIntStateOf(-1)
        private set

    /** Where the finger holds the row, in the list viewport: the row's middle in px. */
    var fingerY by mutableFloatStateOf(0f)
        private set

    private var fromIndex = -1

    // The list area that the drag gesture listens on, and where the handle of each row is on
    // screen, in root px: the gesture runs on the list's container, so it needs both.
    private var container: LayoutCoordinates? = null
    private val handleBounds = HashMap<Long, Rect>()

    /** Remembers the list area that the drag gesture listens on. */
    fun onContainerPositioned(coords: LayoutCoordinates) {
        container = coords
    }

    /** Remembers where the handle of row [key] is on screen. */
    fun onHandlePositioned(key: Long, coords: LayoutCoordinates) {
        handleBounds[key] = coords.boundsInRoot()
    }

    /** Forgets the handle of row [key], which left the list. */
    fun forgetHandle(key: Long) {
        handleBounds.remove(key)
    }

    /** The key of the row whose handle is at [point], in the list container's px, or null. */
    fun handleKeyAt(point: Offset): Long? {
        val root = container?.localToRoot(point) ?: return null
        return entries.firstOrNull { entry -> handleBounds[entry.key]?.contains(root) == true }?.key
    }

    // The rows start at item [firstRowItem]: the items before them are the list header.
    private fun slotOf(index: Int): LazyListItemInfo? =
        listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index + firstRowItem }

    /** Starts dragging the row with [key]. */
    fun start(key: Long) {
        val index = entries.indexOfFirst { it.key == key }
        val slot = slotOf(index) ?: return
        fromIndex = index
        dragIndex = index
        draggingKey = key
        fingerY = slot.offset + slot.size / 2f
        dragOffset = 0f
    }

    /** Moves the finger by [dy] px. */
    fun drag(dy: Float) {
        if (draggingKey == null) return
        fingerY += dy
        followSlot()
        passNeighbours()
    }

    /** Puts the row back under the finger after the list scrolled or changed its layout. */
    fun followSlot() {
        if (draggingKey == null) return
        val slot = slotOf(dragIndex) ?: return
        dragOffset = fingerY - (slot.offset + slot.size / 2f)
    }

    /** Moves the held row past its neighbours when its middle passes theirs. */
    fun passNeighbours() {
        if (draggingKey == null) return
        val rows = listState.layoutInfo.visibleItemsInfo.filter { it.index >= firstRowItem }
        if (rows.isEmpty()) return
        val center = fingerY
        val target = rows.firstOrNull { center >= it.offset && center < it.offset + it.size }
            ?: if (center < rows.first().offset) rows.first() else rows.last()
        val targetIndex = (target.index - firstRowItem).coerceIn(0, entries.lastIndex)
        if (targetIndex == dragIndex) return
        entries.add(targetIndex, entries.removeAt(dragIndex))
        dragIndex = targetIndex
        onStep()
    }

    /**
     * Lifts the finger. The list takes the new order at once when the row moved;
     * a cancelled drag keeps the order shown as well.
     */
    fun finish() {
        val key = draggingKey
        val from = fromIndex
        val to = dragIndex
        draggingKey = null
        dragOffset = 0f
        dragIndex = -1
        fromIndex = -1
        if (key != null && from >= 0 && to >= 0 && from != to) onDrop(from, to)
    }

    /** Moves the row with [key] by [direction] places (-1 up, +1 down), for the screen-reader actions. */
    fun move(key: Long, direction: Int) {
        if (draggingKey != null) return
        val from = entries.indexOfFirst { it.key == key }
        val to = from + direction
        if (from !in entries.indices || to !in entries.indices) return
        entries.add(to, entries.removeAt(from))
        onDrop(from, to)
    }
}

/**
 * Drag gesture of a row handle: hold and drag the row up or down.
 *
 * The gesture listens on the list's container, not on the handles. The list moves its rows
 * while a drag runs, and a gesture that lived in a row would end with that row when the list
 * lays it out again. It reads the events on the initial pass and consumes the drag there,
 * before the list's own scroll sees them, so the list stays still under a held row and the
 * page never pulls down on it.
 */
internal fun Modifier.reorderHandleDrag(
    reorder: ReorderState,
    view: View,
): Modifier = onGloballyPositioned { reorder.onContainerPositioned(it) }
    .pointerInput(reorder) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val key = reorder.handleKeyAt(down.position) ?: return@awaitEachGesture
            val downY = down.position.y
            var started = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    if (!started && abs(change.position.y - downY) > viewConfiguration.touchSlop) {
                        started = true
                        reorder.start(key)
                        CodaHaptics.tick(view)
                    }
                    if (started) {
                        reorder.drag(change.positionChange().y)
                        change.consume()
                    }
                }
            } finally {
                if (started) {
                    CodaHaptics.gesture(view)
                    reorder.finish()
                }
            }
        }
    }

/**
 * Marks the box of the drag handle of row [key] for the list-level drag gesture, and drops
 * the mark when the row leaves the list.
 */
@Composable
internal fun rememberReorderHandleModifier(reorder: ReorderState, key: Long): Modifier {
    DisposableEffect(reorder, key) { onDispose { reorder.forgetHandle(key) } }
    return Modifier.onGloballyPositioned { reorder.onHandlePositioned(key, it) }
}

/**
 * Drag handle of a reorderable row: hold and drag the row to a new place; a screen
 * reader moves the row with the two actions. [tint] colours the grip icon.
 */
@Composable
internal fun ReorderHandle(
    title: String,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    modifier: Modifier = Modifier,
    tint: Color = Color.White.copy(alpha = 0.42f),
) {
    Box(
        modifier = modifier
            .size(46.dp)
            .clip(CircleShape)
            .semantics(mergeDescendants = true) {
                contentDescription = "Reorder $title"
                val actions = buildList {
                    if (onMoveUp != null) add(CustomAccessibilityAction("Move up") { onMoveUp(); true })
                    if (onMoveDown != null) add(CustomAccessibilityAction("Move down") { onMoveDown(); true })
                }
                if (actions.isNotEmpty()) customActions = actions
            },
        contentAlignment = Alignment.Center,
    ) {
        CodaIcon(CodaIcons.DragHandle, tint, size = 20.dp)
    }
}

/**
 * Row look while a reorder runs: the held row floats over its neighbours with a
 * shadow and follows the finger; the rows it passes glide aside as the list
 * reorders. The lift (scale and shadow) grows and fades on its own layer, so the
 * rows below keep their own colours and the card blends back into the list on drop.
 * The layer is clipped to the row shape, so the shadow and the row fill always
 * share the same outline.
 */
@Composable
internal fun LazyItemScope.reorderRowModifier(held: Boolean, reorder: ReorderState): Modifier {
    val lift = animateFloatAsState(
        targetValue = if (held) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 520f, visibilityThreshold = 0.01f),
        label = "reorderLift",
    )
    val density = LocalDensity.current
    val elevation = with(density) { 12.dp.toPx() }
    val layer = Modifier
        .zIndex(if (held) 1f else 0f)
        .graphicsLayer {
            val lifted = lift.value
            translationY = if (held) reorder.dragOffset else 0f
            val scale = 1f + 0.032f * lifted
            scaleX = scale
            scaleY = scale
            shape = ReorderRowShape
            clip = held || lifted > 0.001f
            shadowElevation = elevation * lifted
        }
    return if (held) layer else layer.then(Modifier.animateItem())
}

/**
 * Keeps a held row working while a drag runs: the row stays under the finger as
 * the list moves, and the list scrolls on its own near [topEdgePx] and
 * [bottomEdgePx] (the list's viewport, in px), so a long list can be reordered too.
 */
@Composable
internal fun ReorderEffects(
    reorder: ReorderState,
    listState: LazyListState,
    dragging: Boolean,
    topEdgePx: Float,
    bottomEdgePx: Float,
) {
    val density = LocalDensity.current
    LaunchedEffect(reorder, dragging) {
        if (!dragging) return@LaunchedEffect
        val zone = with(density) { 72.dp.toPx() }
        val maxStep = with(density) { 18.dp.toPx() }
        while (true) {
            withFrameNanos { }
            val center = reorder.fingerY
            val up = ((topEdgePx + zone - center) / zone).coerceIn(0f, 1f)
            val down = ((center - (bottomEdgePx - zone)) / zone).coerceIn(0f, 1f)
            val step = if (up > 0f) -maxStep * up else maxStep * down
            if (step != 0f) {
                listState.scrollBy(step)
                reorder.followSlot()
                reorder.passNeighbours()
            }
        }
    }
    // A swap, a scroll or a new layout moves the held row's slot: follow it there.
    LaunchedEffect(reorder) {
        snapshotFlow {
            val index = reorder.dragIndex
            if (reorder.draggingKey == null || index < 0) {
                null
            } else {
                listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index + reorder.firstRowItem }?.let { it.offset to it.size }
            }
        }.filterNotNull().collect {
            reorder.followSlot()
            reorder.passNeighbours()
        }
    }
}
