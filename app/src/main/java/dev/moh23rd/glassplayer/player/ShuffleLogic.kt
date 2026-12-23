package dev.moh23rd.glassplayer.player

import dev.moh23rd.glassplayer.data.Track
import kotlin.random.Random

/** What shuffle mixes when it is turned on. */
enum class ShuffleScope {
    /** Mixes only the songs queued after the current one. */
    CurrentQueue,

    /** Keeps the playing song and puts the whole library after it, shuffled. */
    WholeLibrary,
}

/** The rules shuffle can follow. */
data class ShuffleRules(
    /** Liked songs come earlier and more often. */
    val favorLiked: Boolean = false,
    /** Two songs by the same artist do not play back to back. */
    val spreadArtists: Boolean = false,
)

/**
 * The saved shuffle choices: whether shuffle is on, what it mixes (scope), the
 * rules it follows, and whether the on/off state and the original queue order
 * survive an app or service restart.
 */
data class ShuffleConfig(
    val enabled: Boolean = false,
    val scope: ShuffleScope = ShuffleScope.CurrentQueue,
    val rules: ShuffleRules = ShuffleRules(),
    val persistent: Boolean = true,
)

/** A shuffle scope as it reads in Settings. */
fun shuffleScopeLabel(scope: ShuffleScope): String = when (scope) {
    ShuffleScope.CurrentQueue -> "Current queue"
    ShuffleScope.WholeLibrary -> "Whole library"
}

/** How much more weight a liked song gets when Favor liked songs is on. */
const val LIKED_SHUFFLE_WEIGHT = 3.0

/** The artist name two songs share when they are by the same artist, or null when it is unknown. */
fun artistKey(track: Track): String? = track.artist.trim().lowercase().ifBlank { null }

/**
 * Shuffles [tracks] with the shuffle [rules] and returns the new order.
 *
 * Every song is placed once. With no rules the order is a plain shuffle.
 * - Favor liked songs: songs whose id is in [likedIds] get [LIKED_SHUFFLE_WEIGHT]
 *   times the weight of the others, so they tend to come earlier.
 * - Spread out artists: songs are placed so two songs by the same artist are
 *   not side by side. Each pick takes a song from the artist with the most
 *   songs left, never the artist just placed while another artist is left. If
 *   only one artist is left, its songs play in random order.
 *
 * The same [random] seed and the same inputs always give the same order.
 */
fun shuffledWithRules(
    tracks: List<Track>,
    likedIds: Set<Long> = emptySet(),
    rules: ShuffleRules = ShuffleRules(),
    random: Random = Random.Default,
): List<Track> {
    if (tracks.size <= 1) return tracks.toList()
    val remaining = tracks.toMutableList()
    val result = ArrayList<Track>(tracks.size)
    var lastArtist: String? = null
    while (remaining.isNotEmpty()) {
        val weights = pickWeights(remaining, lastArtist, likedIds, rules)
        val total = weights.sum()
        var target = random.nextDouble() * total
        var pick = remaining.indices.last { weights[it] > 0.0 }
        for (index in remaining.indices) {
            if (weights[index] <= 0.0) continue
            if (target < weights[index]) {
                pick = index
                break
            }
            target -= weights[index]
        }
        val chosen = remaining.removeAt(pick)
        result += chosen
        lastArtist = artistKey(chosen)
    }
    return result
}

/**
 * The pick weight of each song in [remaining] for the next place in the
 * shuffle. A weight of 0 means the song cannot be picked now.
 *
 * With Spread out artists on, a song by [lastArtist] is skipped, and only the
 * artists that still have the most songs left are picked from. That is what
 * keeps two songs by one artist apart whenever such an order exists.
 */
private fun pickWeights(
    remaining: List<Track>,
    lastArtist: String?,
    likedIds: Set<Long>,
    rules: ShuffleRules,
): DoubleArray {
    val weights = DoubleArray(remaining.size) { index -> weightOf(remaining[index], likedIds, rules) }
    if (!rules.spreadArtists || remaining.size <= 1) return weights
    // Named artists share a key; unknown artists get their own key so they never clash.
    val keys = remaining.mapIndexed { index, track -> artistKey(track) ?: "?$index" }
    val allowed = if (lastArtist == null) {
        remaining.indices.toList()
    } else {
        remaining.indices.filter { keys[it] != lastArtist }.ifEmpty { remaining.indices.toList() }
    }
    val counts = HashMap<String, Int>()
    for (key in keys) counts[key] = (counts[key] ?: 0) + 1
    val most = allowed.maxOf { counts.getValue(keys[it]) }
    val keep = allowed.filter { counts.getValue(keys[it]) == most }.toSet()
    for (index in remaining.indices) {
        if (index !in keep) weights[index] = 0.0
    }
    return weights
}

private fun weightOf(track: Track, likedIds: Set<Long>, rules: ShuffleRules): Double =
    if (rules.favorLiked && track.id in likedIds) LIKED_SHUFFLE_WEIGHT else 1.0

/**
 * Turns shuffle on or off without interrupting the current song.
 *
 * Turning it on keeps the songs already played and the current song in place.
 * With [ShuffleScope.CurrentQueue] the songs ahead are shuffled with [rules].
 * With [ShuffleScope.WholeLibrary] the whole [library] follows the current
 * song in shuffled order, without repeating a song already in the queue.
 * [state] is kept as the original order so turning shuffle off puts it back.
 *
 * Turning it off restores [QueueState.originalOrder], keeps the current song
 * current, and leaves songs added while shuffled at the end.
 */
fun withShuffle(
    state: QueueState,
    enabled: Boolean,
    random: Random = Random.Default,
    scope: ShuffleScope = ShuffleScope.CurrentQueue,
    rules: ShuffleRules = ShuffleRules(),
    likedIds: Set<Long> = emptySet(),
    library: List<Track> = emptyList(),
): QueueState {
    if (enabled == state.shuffled) return state
    if (state.items.isEmpty()) return state.copy(shuffled = enabled)
    val current = state.current
    if (enabled) {
        val keep = (state.currentIndex + 1).coerceIn(0, state.items.size)
        val played = state.items.take(keep)
        val playedIds = played.map { it.id }.toSet()
        val upcoming = if (scope == ShuffleScope.WholeLibrary) {
            val pool = (library + state.items.drop(keep))
                .distinctBy { it.id }
                .filter { it.id !in playedIds }
            shuffledWithRules(pool, likedIds, rules, random)
        } else {
            shuffledWithRules(state.items.drop(keep), likedIds, rules, random)
        }
        return state.copy(items = played + upcoming, shuffled = true, originalOrder = state.items)
    }
    val order = state.originalOrder ?: return state.copy(shuffled = false)
    val knownIds = order.map { it.id }.toSet()
    val extras = state.items.filter { it.id !in knownIds }
    val restored = order + extras
    val index = restored.indexOfFirst { it.id == current?.id }.coerceAtLeast(0)
    return QueueState(items = restored, currentIndex = index, shuffled = false, originalOrder = null)
}

/**
 * Starts a shuffled queue from [tracks] with the song at [startIndex] as the
 * current song. The rest is shuffled with [rules]; with
 * [ShuffleScope.WholeLibrary] the whole [library] follows instead of the rest
 * of [tracks]. [tracks] is kept as the original order.
 */
fun shuffleStartQueue(
    tracks: List<Track>,
    startIndex: Int = 0,
    scope: ShuffleScope = ShuffleScope.CurrentQueue,
    rules: ShuffleRules = ShuffleRules(),
    likedIds: Set<Long> = emptySet(),
    library: List<Track> = emptyList(),
    random: Random = Random.Default,
): QueueState {
    if (tracks.isEmpty()) return QueueState(shuffled = true)
    val start = startIndex.coerceIn(0, tracks.lastIndex)
    val first = tracks[start]
    val pool = if (scope == ShuffleScope.WholeLibrary) {
        (library + tracks).distinctBy { it.id }.filter { it.id != first.id }
    } else {
        tracks.filterIndexed { index, _ -> index != start }
    }
    return QueueState(
        items = listOf(first) + shuffledWithRules(pool, likedIds, rules, random),
        currentIndex = 0,
        shuffled = true,
        originalOrder = tracks,
    )
}

/**
 * "Shuffle all": shuffles [tracks] with [rules] and starts at the first song
 * of the new order. With [ShuffleScope.WholeLibrary] the whole [library] is
 * shuffled instead. [tracks] is kept as the original order.
 */
fun shuffleAllQueue(
    tracks: List<Track>,
    scope: ShuffleScope = ShuffleScope.CurrentQueue,
    rules: ShuffleRules = ShuffleRules(),
    likedIds: Set<Long> = emptySet(),
    library: List<Track> = emptyList(),
    random: Random = Random.Default,
): QueueState {
    if (tracks.isEmpty()) return QueueState(shuffled = true)
    val pool = if (scope == ShuffleScope.WholeLibrary) {
        (library + tracks).distinctBy { it.id }
    } else {
        tracks
    }
    return QueueState(
        items = shuffledWithRules(pool, likedIds, rules, random),
        currentIndex = 0,
        shuffled = true,
        originalOrder = tracks,
    )
}

/** Saves a list of track ids as text, e.g. "12,7,30". */
fun encodeTrackIds(ids: List<Long>): String = ids.joinToString(",")

/** Reads the text written by [encodeTrackIds]. Missing or bad pieces are skipped. */
fun decodeTrackIds(text: String?): List<Long> =
    text.orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }

/**
 * Rebuilds a saved original queue order from [items], the songs now in the
 * queue. Saved ids that are no longer in the queue are ignored. Returns null
 * when none of the saved songs are left.
 */
fun restoreOriginalOrder(items: List<Track>, savedIds: List<Long>): List<Track>? {
    if (savedIds.isEmpty()) return null
    val byId = items.associateBy { it.id }
    return savedIds.mapNotNull { byId[it] }.ifEmpty { null }
}
