package app.phonokeep.player.player

import app.phonokeep.player.data.Track
import kotlin.math.abs
import kotlin.random.Random

/** What happens when the queue runs past its last track. */
enum class RepeatMode {
    Off,
    All,
    One;

    /** Off -> All -> One -> Off. */
    fun next(): RepeatMode = when (this) {
        Off -> All
        All -> One
        One -> Off
    }
}

/**
 * The playback queue: the tracks in play order and which one is current.
 *
 * [items] is always the order ExoPlayer plays in. While [shuffled] is true,
 * [originalOrder] keeps the order from before the shuffle so turning shuffle
 * off puts it back.
 */
data class QueueState(
    val items: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val shuffled: Boolean = false,
    val originalOrder: List<Track>? = null,
) {
    val current: Track? get() = items.getOrNull(currentIndex)
    val isEmpty: Boolean get() = items.isEmpty()
}

/**
 * Starts a queue from [tracks]. Without shuffle, plays [tracks] in order from
 * [startIndex]. With shuffle, the track at [startIndex] plays first and the
 * rest follow shuffled with [rules] (see [shuffledWithRules]).
 */
fun startQueue(
    tracks: List<Track>,
    startIndex: Int = 0,
    shuffle: Boolean = false,
    random: Random = Random.Default,
    rules: ShuffleRules = ShuffleRules(),
    likedIds: Set<Long> = emptySet(),
): QueueState {
    if (tracks.isEmpty()) return QueueState()
    val start = startIndex.coerceIn(0, tracks.lastIndex)
    if (!shuffle) return QueueState(items = tracks, currentIndex = start)
    val first = tracks[start]
    val rest = shuffledWithRules(tracks.filterIndexed { index, _ -> index != start }, likedIds, rules, random)
    return QueueState(
        items = listOf(first) + rest,
        currentIndex = 0,
        shuffled = true,
        originalOrder = tracks,
    )
}

/**
 * Starts a shuffled queue over every track with [rules]. The first song of the
 * new order plays first, so a seeded [random] gives a repeatable order.
 */
fun startShuffledQueue(
    tracks: List<Track>,
    random: Random = Random.Default,
    rules: ShuffleRules = ShuffleRules(),
    likedIds: Set<Long> = emptySet(),
): QueueState {
    if (tracks.isEmpty()) return QueueState()
    return QueueState(
        items = shuffledWithRules(tracks, likedIds, rules, random),
        currentIndex = 0,
        shuffled = true,
        originalOrder = tracks,
    )
}

/** Inserts [track] right after the current track. An empty queue starts playing [track]. */
fun playNext(state: QueueState, track: Track): QueueState {
    if (state.items.isEmpty()) return QueueState(items = listOf(track), currentIndex = 0)
    val insertAt = (state.currentIndex + 1).coerceIn(0, state.items.size)
    val items = state.items.toMutableList().apply { add(insertAt, track) }
    val original = state.originalOrder?.let { order ->
        val currentId = state.current?.id
        val at = order.indexOfFirst { it.id == currentId }
        if (at >= 0) order.toMutableList().apply { add(at + 1, track) } else order + track
    }
    return state.copy(items = items, originalOrder = original)
}

/** Appends [track] to the end of the queue. An empty queue starts playing [track]. */
fun addToQueue(state: QueueState, track: Track): QueueState = addToQueue(state, listOf(track))

/** Appends [tracks] to the end of the queue in order. An empty queue starts playing the first track. */
fun addToQueue(state: QueueState, tracks: List<Track>): QueueState {
    if (tracks.isEmpty()) return state
    if (state.items.isEmpty()) return QueueState(items = tracks, currentIndex = 0)
    return state.copy(items = state.items + tracks, originalOrder = state.originalOrder?.plus(tracks))
}

/** Removes the track at [index]. Removing the current track moves on to the next one. */
fun removeFromQueue(state: QueueState, index: Int): QueueState {
    if (index !in state.items.indices) return state
    val removed = state.items[index]
    val items = state.items.toMutableList().apply { removeAt(index) }
    if (items.isEmpty()) return QueueState(shuffled = state.shuffled)
    val currentIndex = when {
        index < state.currentIndex -> state.currentIndex - 1
        else -> state.currentIndex.coerceAtMost(items.lastIndex)
    }
    return state.copy(
        items = items,
        currentIndex = currentIndex,
        originalOrder = state.originalOrder?.filterNot { it.id == removed.id },
    )
}

/** Points the queue at [index], if it exists. */
fun moveTo(state: QueueState, index: Int): QueueState =
    if (index in state.items.indices) state.copy(currentIndex = index) else state

/**
 * Moves the queue entry at [from] to [to]. The current song stays the current
 * one wherever it lands. A move in a shuffled queue changes the play order
 * only: [QueueState.originalOrder] keeps the order from before the shuffle,
 * so turning shuffle off still puts that order back.
 */
fun reorderQueue(state: QueueState, from: Int, to: Int): QueueState {
    if (from !in state.items.indices || to !in state.items.indices || from == to) return state
    val items = state.items.toMutableList()
    val moved = items.removeAt(from)
    items.add(to, moved)
    val currentIndex = when {
        state.currentIndex == from -> to
        from < state.currentIndex && to >= state.currentIndex -> state.currentIndex - 1
        from > state.currentIndex && to <= state.currentIndex -> state.currentIndex + 1
        else -> state.currentIndex
    }
    return state.copy(items = items, currentIndex = currentIndex)
}

/**
 * The next track to play, or null when playback should stop.
 *
 * @param auto true when the current track ended by itself, false when the
 * listener pressed next. Auto-play repeats the same track in [RepeatMode.One];
 * a manual next always moves on, and wraps at the last track when repeat is on
 * ([RepeatMode.All] or [RepeatMode.One]).
 * @param circular true when the circular queue setting is on. With repeat off,
 * the queue then wraps from the last track back to the first.
 */
fun nextIndex(
    state: QueueState,
    repeat: RepeatMode,
    auto: Boolean,
    circular: Boolean = false,
): Int? = nextIndex(state.currentIndex, state.items.size, repeat, auto, circular)

/**
 * The next track index for a queue of [count] tracks, or null when playback
 * should stop. See the [QueueState] overload for the rules.
 */
fun nextIndex(
    currentIndex: Int,
    count: Int,
    repeat: RepeatMode,
    auto: Boolean,
    circular: Boolean = false,
): Int? {
    if (currentIndex !in 0 until count) return null
    if (repeat == RepeatMode.One && auto) return currentIndex
    val wraps = circular || repeat == RepeatMode.All || (repeat == RepeatMode.One && !auto)
    return when {
        currentIndex < count - 1 -> currentIndex + 1
        wraps -> 0
        else -> null
    }
}

/**
 * The previous track, or null when there is none (the caller restarts the
 * current one). With [circular] on, Previous on the first track wraps to the
 * last track even when repeat is off.
 */
fun previousIndex(state: QueueState, repeat: RepeatMode, circular: Boolean = false): Int? =
    previousIndex(state.currentIndex, state.items.size, repeat, circular)

/**
 * The previous track index for a queue of [count] tracks, or null when there
 * is none (the caller restarts the current one). See the [QueueState]
 * overload for the rules.
 */
fun previousIndex(
    currentIndex: Int,
    count: Int,
    repeat: RepeatMode,
    circular: Boolean = false,
): Int? {
    if (currentIndex !in 0 until count) return null
    return when {
        currentIndex > 0 -> currentIndex - 1
        circular || repeat == RepeatMode.All || repeat == RepeatMode.One -> count - 1
        else -> null
    }
}

/**
 * The song a song swipe brings in: the next one when [forward] is true, the
 * previous one otherwise. It follows the same rules as a manual Next
 * ([nextIndex] with auto = false) and [previousIndex], and is null when there
 * is no other song to bring in (the end of the queue with repeat off, or a
 * queue of one song).
 */
fun swipeNeighbour(state: QueueState, repeat: RepeatMode, circular: Boolean, forward: Boolean): Track? {
    if (state.currentIndex !in state.items.indices) return null
    val target = (if (forward) nextIndex(state, repeat, auto = false, circular = circular) else previousIndex(state, repeat, circular = circular))
        ?: return null
    if (target == state.currentIndex) return null
    return state.items.getOrNull(target)
}

/** The direction a released swipe heads to: true for the next song (dragged left), false for the previous one. */
fun swipeForward(distance: Float, velocity: Float): Boolean = distance < 0f || (distance == 0f && velocity < 0f)

/**
 * True when a released swipe carries the song on its side in: the drag passed
 * [commitAt] px, or the finger flicked toward that side at [flingAt] px/s or
 * more. [distance] and [velocity] are negative toward the next song. A quick
 * flick back the other way is not a flick for this side, so the content only
 * springs back.
 */
fun swipeCommits(forward: Boolean, distance: Float, velocity: Float, commitAt: Float, flingAt: Float): Boolean {
    val flick = if (forward) -velocity > flingAt else velocity > flingAt
    return abs(distance) > commitAt || flick
}

/**
 * True when a released upward drag on the mini player opens the player: the
 * pill rose past [liftAt] px, or the finger flicked up at [flingAt] px/s or
 * more. [lift] is positive upward and [velocityY] is negative upward. A
 * downward flick on a short lift does not count, so the pill only springs back.
 */
fun miniPlayerLiftCommits(lift: Float, velocityY: Float, liftAt: Float, flingAt: Float): Boolean =
    lift > liftAt || -velocityY > flingAt

/** The side of the queue a song came in from: Left means an earlier row, Right a later one. */
enum class SongSide { Left, Right }

/** The parts of the app that slide a changed song in: the Now Playing page and the mini player pill. */
enum class SongSlidePart { NowPlaying, Pill }

/**
 * One song change, as the views that slide songs see it: the new song, the side
 * of the queue it came from (null when it did not come from a side, such as a
 * new queue), and the parts that have already slid it in. A new object is made
 * for every change, so even the same song coming back (the same song twice in
 * the queue) reads as a change, and each part slides it in once.
 */
class SongArrival(val trackId: Long, val side: SongSide?) {
    private val slidParts = mutableSetOf<SongSlidePart>()

    /** True the first time [part] asks for it, and marks [part] as slid. */
    fun slideInto(part: SongSlidePart): Boolean = slidParts.add(part)
}

/**
 * The side the song at index [to] comes in from when the player moves from index
 * [from] in a queue of [count] songs, for a change the app did not label itself
 * (a skip from the notification, the lock screen or the headphones, or a
 * crossfade in the service). A step forward, including the wrap from the last
 * song to the first, comes from the right; a step back, including the wrap the
 * other way, comes from the left; any other jump follows the queue order.
 * With two songs the wrap both ways is the same step, so the queue order decides.
 */
fun moveSide(from: Int, to: Int, count: Int): SongSide {
    if (count <= 2) return if (to > from) SongSide.Right else SongSide.Left
    val forward = if (from == count - 1) 0 else from + 1
    val back = if (from == 0) count - 1 else from - 1
    return when (to) {
        forward -> SongSide.Right
        back -> SongSide.Left
        else -> if (to > from) SongSide.Right else SongSide.Left
    }
}

/**
 * The entrance of a view that shows [trackId] in [part]: -1 for a window to the
 * left of rest, 1 for a window to the right, 0 for no slide. A view slides a
 * change in once, from the side [arrival] came from; a swipe that brought the
 * song in ([swipedIn]) needs no slide, but still counts as shown.
 */
fun songEntrance(arrival: SongArrival?, trackId: Long, swipedIn: Boolean, part: SongSlidePart): Float {
    if (arrival == null || arrival.trackId != trackId || !arrival.slideInto(part)) return 0f
    if (swipedIn) return 0f
    return when (arrival.side) {
        SongSide.Left -> -1f
        SongSide.Right -> 1f
        null -> 0f
    }
}

/**
 * The repeat mode the player should really use. With the circular queue on,
 * Repeat Off plays like Repeat All so the player wraps at the end of the queue,
 * and the queue also wraps when the app is closed and the screen is off. The
 * repeat button still shows the listener's choice from [repeat].
 */
fun effectiveRepeatMode(repeat: RepeatMode, circular: Boolean): RepeatMode =
    if (circular && repeat == RepeatMode.Off) RepeatMode.All else repeat

/** The queue with [index] as current and, if needed, a new position. */
fun seekToIndex(state: QueueState, index: Int): QueueState = moveTo(state, index)
