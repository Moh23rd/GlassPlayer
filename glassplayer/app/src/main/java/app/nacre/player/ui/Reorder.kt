package app.nacre.player.ui

import android.view.View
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.nacre.player.data.Track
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
 * Drag gesture of a row handle: hold and drag the row up or down. [onHold] hears
 * when the finger touches the handle and when it lifts, so the page around the
 * list can step back while a row is held.
 */
internal fun Modifier.reorderHandleDrag(
    reorder: ReorderState,
    key: Long,
    view: View,
    onHold: ((Boolean) -> Unit)? = null,
): Modifier = pointerInput(reorder, key) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        onHold?.invoke(true)
        var started = false
        try {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                if (!started && abs(change.position.y - down.position.y) > viewConfiguration.touchSlop) {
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
            onHold?.invoke(false)
        }
    }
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
 * reorders.
 */
internal fun LazyItemScope.reorderRowModifier(held: Boolean, reorder: ReorderState): Modifier =
    if (held) {
        Modifier.zIndex(1f).graphicsLayer {
            translationY = reorder.dragOffset
            scaleX = 1.02f
            scaleY = 1.02f
            shape = ReorderRowShape
            shadowElevation = 12.dp.toPx()
        }
    } else {
        Modifier.animateItem()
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
