package app.phonokeep.player.stats

import app.phonokeep.player.data.Track
import java.util.Locale
import java.util.TreeSet

/**
 * The listening stats rules: what counts as a play, a skip and a completion,
 * how the stats are updated, and how the top songs are worked out. Everything
 * here is plain Kotlin, so it is unit tested on the JVM; [StatsStore] saves the
 * text form in the app settings.
 *
 * A listen ends when playback leaves a song (next, previous, another song,
 * the queue cleared, or the song reaching its end). Its outcome is:
 * - [ListenOutcome.Completed] when the song ended by itself, or when the
 *   listener heard at least [nearEndMs] of it.
 * - [ListenOutcome.Skipped] when the listener heard less than [skipLineMs]
 *   (half the song, at most 30 seconds). A skip does not count as a play.
 * - [ListenOutcome.Played] for anything in between: a play without completion.
 *
 * Each listen becomes one [ListenEvent] with its outcome, its time and the
 * milliseconds heard. The per-song [TrackStat] keeps the all-time totals and
 * the last playback position.
 */

/** How a listen ended. [code] is the single-letter form used in the saved text. */
enum class ListenOutcome(val code: Char) {
    /** Left after the skip line but before the near-end line. */
    Played('P'),

    /** Left before the skip line. */
    Skipped('S'),

    /** Heard (nearly) to the end, or the song ended by itself. */
    Completed('C'),
}

/** One finished listen of one song. */
data class ListenEvent(
    val trackId: Long,
    val atSec: Long,
    val listenedMs: Long,
    val outcome: ListenOutcome,
)

/** The all-time totals of one song. */
data class TrackStat(
    val trackId: Long,
    val plays: Int = 0,
    val skips: Int = 0,
    val completions: Int = 0,
    val listenedMs: Long = 0L,
    val lastPlayedAtSec: Long = 0L,
    val lastPositionMs: Long = 0L,
)

/** The saved listening stats: per-song totals and the newest events. */
data class ListeningStats(
    val tracks: Map<Long, TrackStat> = emptyMap(),
    val events: List<ListenEvent> = emptyList(),
) {
    val isEmpty: Boolean get() = events.isEmpty() && tracks.isEmpty()
}

/** The newest events kept in the stats history; older events still count in the all-time totals. */
const val MAX_LISTEN_EVENTS = 1200

/** A listen shorter than this is ignored (unless the song ended by itself). */
const val MIN_LISTENED_MS = 1000L

/** Leaving before half the song, or before 30 seconds, counts as a skip. */
const val SKIP_LINE_MAX_MS = 30_000L

/** Hearing the last 5 seconds, or the last 10 %, counts as a completion. */
const val NEAR_END_GAP_MS = 5_000L
const val NEAR_END_FRACTION = 0.9

/** The default number of songs in a Smart Mix. */
const val SMART_MIX_SIZE = 30

/** A play in the last 14 days adds to a song's Smart Mix score. */
const val SMART_MIX_RECENT_SEC = 14L * 24L * 3600L

/** The listened time under which leaving a song counts as a skip. */
fun skipLineMs(durationMs: Long): Long = minOf(SKIP_LINE_MAX_MS, durationMs.coerceAtLeast(0L) / 2)

/** The listened time from which leaving a song counts as a completion. */
fun nearEndMs(durationMs: Long): Long =
    maxOf(durationMs - NEAR_END_GAP_MS, (durationMs * NEAR_END_FRACTION).toLong())

/**
 * The outcome of a listen, from the milliseconds heard, the song length and
 * whether the song ended by itself ([auto] true).
 */
fun classifyDeparture(listenedMs: Long, durationMs: Long, auto: Boolean): ListenOutcome {
    if (auto) return ListenOutcome.Completed
    if (durationMs <= 0L) return ListenOutcome.Played
    val heard = listenedMs.coerceAtLeast(0L)
    if (heard >= nearEndMs(durationMs)) return ListenOutcome.Completed
    if (heard < skipLineMs(durationMs)) return ListenOutcome.Skipped
    return ListenOutcome.Played
}

/**
 * Adds one finished listen of [trackId] to [stats]. [listenedMs] is the time
 * heard in this stay, [durationMs] the song length and [auto] true when the
 * song ended by itself. A song left before the skip line only adds a skip and
 * clears its saved position; a partial play saves its position for Continue
 * listening; a completion clears it. Listens under [MIN_LISTENED_MS] are
 * ignored unless the song ended by itself.
 */
fun recordListen(
    stats: ListeningStats,
    trackId: Long,
    atSec: Long,
    listenedMs: Long,
    durationMs: Long,
    auto: Boolean = false,
    positionMs: Long = listenedMs.coerceAtLeast(0L),
): ListeningStats {
    val heard = listenedMs.coerceAtLeast(0L)
    if (!auto && heard < MIN_LISTENED_MS) return stats
    val outcome = classifyDeparture(heard, durationMs, auto)
    val old = stats.tracks[trackId] ?: TrackStat(trackId)
    val updated = when (outcome) {
        ListenOutcome.Completed -> old.copy(
            plays = old.plays + 1,
            completions = old.completions + 1,
            listenedMs = old.listenedMs + heard,
            lastPlayedAtSec = atSec,
            lastPositionMs = 0L,
        )

        ListenOutcome.Played -> old.copy(
            plays = old.plays + 1,
            listenedMs = old.listenedMs + heard,
            lastPlayedAtSec = atSec,
            lastPositionMs = positionMs.coerceAtLeast(0L),
        )

        ListenOutcome.Skipped -> old.copy(
            skips = old.skips + 1,
            listenedMs = old.listenedMs + heard,
            lastPositionMs = 0L,
        )
    }
    val event = ListenEvent(trackId = trackId, atSec = atSec, listenedMs = heard, outcome = outcome)
    return ListeningStats(
        tracks = stats.tracks + (trackId to updated),
        events = (stats.events + event).takeLast(MAX_LISTEN_EVENTS),
    )
}

/** The songs played most recently (songs with at least one play), newest first. */
fun recentlyPlayed(stats: ListeningStats, tracks: List<Track>, limit: Int = 12): List<Track> {
    if (limit <= 0) return emptyList()
    val byId = tracks.associateBy { it.id }
    return stats.tracks.values
        .filter { (it.plays > 0 || it.completions > 0) && it.lastPlayedAtSec > 0L && it.trackId in byId }
        .sortedWith(compareByDescending<TrackStat> { it.lastPlayedAtSec }.thenByDescending { it.plays })
        .mapNotNull { byId[it.trackId] }
        .take(limit)
}

/**
 * The Smart Mix score of one song: 3 per play, 2 per completion, 4 when
 * liked, 2 more when played in the last 14 days, and minus 2 per skip. A
 * never-played song scores 4 when liked and 0 otherwise.
 */
fun smartMixScore(stat: TrackStat?, liked: Boolean, nowSec: Long): Int {
    if (stat == null) return if (liked) 4 else 0
    var score = stat.plays * 3 + stat.completions * 2 + (if (liked) 4 else 0) - stat.skips * 2
    if (stat.lastPlayedAtSec > 0L && nowSec - stat.lastPlayedAtSec in 0..SMART_MIX_RECENT_SEC) score += 2
    return score
}

/**
 * The Smart Mix: up to [limit] songs, best scores first (top plays, likes and
 * recent listening) and then the newest songs the listener has not played.
 * Songs left early drop down the list. The order is then spread so two songs
 * by the same artist sit next to each other as little as possible.
 */
fun smartMix(
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long>,
    nowSec: Long,
    limit: Int = SMART_MIX_SIZE,
): List<Track> {
    if (limit <= 0 || tracks.isEmpty()) return emptyList()
    val pool = tracks.distinctBy { it.id }
    val ranked = pool
        .map { track -> track to smartMixScore(stats.tracks[track.id], track.id in likedIds, nowSec) }
        .sortedWith(
            compareByDescending<Pair<Track, Int>> { it.second }
                .thenByDescending { it.first.dateAddedSec }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.first.title },
        )
        .take(limit)
        .map { it.first }
    return spreadByArtist(ranked)
}

/** Reorders [tracks] so a song by the same artist as the previous one is picked only when no other is left. */
fun spreadByArtist(tracks: List<Track>): List<Track> {
    val count = tracks.size
    if (count < 2) return tracks
    // One queue of list positions per artist (each in list order) and a sorted set
    // holding the next position of every queue. The next song is the first
    // remaining one by another artist, or the first remaining one when only the
    // previous artist is left. The sorted heads find it without rescanning the
    // list, which keeps the order the same as a scan and costs O(n log n).
    val positions = HashMap<String, ArrayDeque<Int>>()
    val keys = arrayOfNulls<String>(count)
    for (index in 0 until count) {
        val key = tracks[index].artist.trim().lowercase(Locale.ROOT)
        keys[index] = key
        positions.getOrPut(key) { ArrayDeque() }.addLast(index)
    }
    if (positions.size == 1) return tracks
    val heads = TreeSet<Int>()
    for (queue in positions.values) heads.add(queue.first())
    val result = ArrayList<Track>(count)
    var last: String? = null
    while (heads.isNotEmpty()) {
        val first = heads.first()
        val pick = if (keys[first] != last) first else (heads.higher(first) ?: first)
        val key = keys[pick]!!
        result.add(tracks[pick])
        val queue = positions.getValue(key)
        queue.removeFirst()
        heads.remove(pick)
        if (queue.isNotEmpty()) heads.add(queue.first())
        last = key
    }
    return result
}

/** One song with its plays and listened time in a time range. */
data class TrackCount(val track: Track, val plays: Int, val listenedMs: Long)

/** The events that ended in [fromSec, toSec). */
fun eventsInRange(stats: ListeningStats, fromSec: Long, toSec: Long): List<ListenEvent> =
    stats.events.filter { it.atSec in fromSec until toSec }

/**
 * The songs heard in [fromSec, toSec) with at least one play (skips alone do
 * not count), best first: most plays, then most time heard, then title.
 */
fun topSongs(
    stats: ListeningStats,
    tracks: List<Track>,
    fromSec: Long,
    toSec: Long,
    limit: Int = 5,
): List<TrackCount> = trackTotals(stats, tracks, fromSec, toSec).take(limit.coerceAtLeast(0))

/** Every song heard in [fromSec, toSec) with at least one play, best first. */
private fun trackTotals(
    stats: ListeningStats,
    tracks: List<Track>,
    fromSec: Long,
    toSec: Long,
): List<TrackCount> {
    val byId = tracks.associateBy { it.id }
    val grouped = HashMap<Long, MutableList<ListenEvent>>()
    for (event in eventsInRange(stats, fromSec, toSec)) {
        if (event.trackId in byId) grouped.getOrPut(event.trackId) { ArrayList() }.add(event)
    }
    val result = ArrayList<TrackCount>(grouped.size)
    for ((id, events) in grouped) {
        val plays = events.count { it.outcome != ListenOutcome.Skipped }
        if (plays == 0) continue
        result.add(TrackCount(track = byId.getValue(id), plays = plays, listenedMs = events.sumOf { it.listenedMs }))
    }
    return result.sortedWith(
        compareByDescending<TrackCount> { it.plays }
            .thenByDescending { it.listenedMs }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.track.title },
    )
}

/** "1 play" or "N plays". */
fun playsLabel(plays: Int): String = if (plays == 1) "1 play" else "${plays.coerceAtLeast(0)} plays"

/** "1 song" or "N songs". */
fun songsLabel(count: Int): String = if (count == 1) "1 song" else "${count.coerceAtLeast(0)} songs"

/** Writes [stats] as plain text for the app settings. */
fun encodeListeningStats(stats: ListeningStats): String {
    val sb = StringBuilder("v1")
    stats.tracks.values.sortedBy { it.trackId }.forEach { s ->
        sb.append('\n').append("T|")
            .append(s.trackId).append('|')
            .append(s.plays).append('|')
            .append(s.skips).append('|')
            .append(s.completions).append('|')
            .append(s.listenedMs).append('|')
            .append(s.lastPlayedAtSec).append('|')
            .append(s.lastPositionMs)
    }
    stats.events.forEach { e ->
        sb.append('\n').append("E|")
            .append(e.trackId).append('|')
            .append(e.atSec).append('|')
            .append(e.listenedMs).append('|')
            .append(e.outcome.code)
    }
    return sb.toString()
}

/** Reads the text written by [encodeListeningStats]. Bad lines are skipped. */
fun decodeListeningStats(text: String?): ListeningStats {
    if (text.isNullOrBlank()) return ListeningStats()
    val tracks = LinkedHashMap<Long, TrackStat>()
    val events = ArrayList<ListenEvent>()
    text.lineSequence().forEach { line ->
        val parts = line.split('|')
        if (parts[0] == "T" && parts.size == 8) {
            val id = parts[1].toLongOrNull() ?: return@forEach
            tracks[id] = TrackStat(
                trackId = id,
                plays = (parts[2].toIntOrNull() ?: 0).coerceAtLeast(0),
                skips = (parts[3].toIntOrNull() ?: 0).coerceAtLeast(0),
                completions = (parts[4].toIntOrNull() ?: 0).coerceAtLeast(0),
                listenedMs = (parts[5].toLongOrNull() ?: 0L).coerceAtLeast(0L),
                lastPlayedAtSec = (parts[6].toLongOrNull() ?: 0L).coerceAtLeast(0L),
                lastPositionMs = (parts[7].toLongOrNull() ?: 0L).coerceAtLeast(0L),
            )
        } else if (parts[0] == "E" && parts.size == 5) {
            val id = parts[1].toLongOrNull() ?: return@forEach
            val atSec = (parts[2].toLongOrNull() ?: return@forEach).coerceAtLeast(0L)
            val listened = (parts[3].toLongOrNull() ?: return@forEach).coerceAtLeast(0L)
            val outcome = ListenOutcome.entries.firstOrNull { it.code.toString() == parts[4] } ?: return@forEach
            events.add(ListenEvent(trackId = id, atSec = atSec, listenedMs = listened, outcome = outcome))
        }
    }
    return ListeningStats(tracks = tracks, events = events.takeLast(MAX_LISTEN_EVENTS))
}
