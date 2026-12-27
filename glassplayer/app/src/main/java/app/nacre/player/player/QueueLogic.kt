package app.nacre.player.player

import app.nacre.player.data.Track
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
fun addToQueue(state: QueueState, track: Track): QueueState {
    if (state.items.isEmpty()) return QueueState(items = listOf(track), currentIndex = 0)
    return state.copy(items = state.items + track, originalOrder = state.originalOrder?.plus(track))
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
