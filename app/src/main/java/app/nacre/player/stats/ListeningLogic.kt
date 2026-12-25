package app.nacre.player.stats

import app.nacre.player.data.Track
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * The listening stats rules: what counts as a play, a skip and a completion,
 * how the stats are updated, and how the top songs, artists, albums and
 * genres are worked out. Everything here is plain Kotlin, so it is unit tested
 * on the JVM; [StatsStore] saves the text form in the app settings.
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
 * milliseconds heard. The events feed the monthly and yearly recaps and the
 * top lists; the per-song [TrackStat] keeps the all-time totals and the last
 * position, so a song left part way can offer "Continue listening".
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

/** The newest events kept for the recaps; older events still count in the all-time totals. */
const val MAX_LISTEN_EVENTS = 1200

/** A listen shorter than this is ignored (unless the song ended by itself). */
const val MIN_LISTENED_MS = 1000L

/** Leaving before half the song, or before 30 seconds, counts as a skip. */
const val SKIP_LINE_MAX_MS = 30_000L

/** Hearing the last 5 seconds, or the last 10 %, counts as a completion. */
const val NEAR_END_GAP_MS = 5_000L
const val NEAR_END_FRACTION = 0.9

/** A song left longer than this after its start offers Continue listening. */
const val RESUME_MIN_MS = 10_000L

/** A song left closer than this to its end does not offer Continue listening. */
const val RESUME_END_GAP_MS = 10_000L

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

/** A song left part way, with where it stopped. */
data class ResumePoint(val track: Track, val positionMs: Long)

/**
 * The song to offer for Continue listening: the song played most recently
 * that was left at least [RESUME_MIN_MS] in and at least [RESUME_END_GAP_MS]
 * before its end. Null when no song qualifies.
 */
fun continueListening(stats: ListeningStats, tracks: List<Track>): ResumePoint? {
    val byId = tracks.associateBy { it.id }
    val latest = stats.tracks.values
        .filter { it.lastPlayedAtSec > 0L && it.lastPositionMs >= RESUME_MIN_MS && it.trackId in byId }
        .sortedWith(compareByDescending<TrackStat> { it.lastPlayedAtSec }.thenByDescending { it.lastPositionMs })
    for (stat in latest) {
        val track = byId[stat.trackId] ?: continue
        val tooNearEnd = track.durationMs > 0L && stat.lastPositionMs >= track.durationMs - RESUME_END_GAP_MS
        if (!tooNearEnd) return ResumePoint(track = track, positionMs = stat.lastPositionMs)
    }
    return null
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
    val remaining = tracks.toMutableList()
    val result = ArrayList<Track>(tracks.size)
    while (remaining.isNotEmpty()) {
        val last = result.lastOrNull()?.let { it.artist.trim().lowercase(Locale.ROOT) }
        val index = remaining.indexOfFirst { it.artist.trim().lowercase(Locale.ROOT) != last }
        result.add(remaining.removeAt(if (index >= 0) index else 0))
    }
    return result
}

/** One song with its plays and listened time in a period. */
data class TrackCount(val track: Track, val plays: Int, val listenedMs: Long)

/** One artist, album or genre with its plays and listened time in a period. */
data class NameCount(val name: String, val plays: Int, val listenedMs: Long)

/** The summary of one period (a month, a year or all time). */
data class PeriodStats(
    val fromSec: Long,
    val toSec: Long,
    val listenedMs: Long,
    val plays: Int,
    val skips: Int,
    val completions: Int,
    val uniqueSongs: Int,
    val topSongs: List<TrackCount>,
    val topArtists: List<NameCount>,
    val topAlbums: List<NameCount>,
    val topGenres: List<NameCount>,
) {
    /** Whole minutes listened in the period. */
    val minutes: Long get() = listenedMs / 60_000L

    /** True when nothing was played or skipped in the period. */
    val isEmpty: Boolean get() = plays == 0 && skips == 0

    /** The replay mix: the period's most played songs, best first. */
    val replayMix: List<Track> get() = topSongs.map { it.track }
}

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

/** Groups [counts] by [name] and sums their plays and listened time, best first. */
fun aggregateNames(counts: List<TrackCount>, name: (Track) -> String): List<NameCount> {
    val plays = HashMap<String, Int>()
    val listened = HashMap<String, Long>()
    for (count in counts) {
        val key = name(count.track)
        plays[key] = (plays[key] ?: 0) + count.plays
        listened[key] = (listened[key] ?: 0L) + count.listenedMs
    }
    return plays.keys
        .map { NameCount(name = it, plays = plays.getValue(it), listenedMs = listened.getValue(it)) }
        .sortedWith(
            compareByDescending<NameCount> { it.plays }
                .thenByDescending { it.listenedMs }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
        )
}

/** The top artists in [fromSec, toSec); a blank artist shows as "Unknown artist". */
fun topArtists(
    stats: ListeningStats,
    tracks: List<Track>,
    fromSec: Long,
    toSec: Long,
    limit: Int = 5,
): List<NameCount> = aggregateNames(trackTotals(stats, tracks, fromSec, toSec)) {
    it.artist.trim().ifBlank { "Unknown artist" }
}.take(limit.coerceAtLeast(0))

/** The top albums in [fromSec, toSec); a blank album shows as "Unknown album". */
fun topAlbums(
    stats: ListeningStats,
    tracks: List<Track>,
    fromSec: Long,
    toSec: Long,
    limit: Int = 5,
): List<NameCount> = aggregateNames(trackTotals(stats, tracks, fromSec, toSec)) {
    it.album.trim().ifBlank { "Unknown album" }
}.take(limit.coerceAtLeast(0))

/** The top genres in [fromSec, toSec); songs without a genre are left out. */
fun topGenres(
    stats: ListeningStats,
    tracks: List<Track>,
    fromSec: Long,
    toSec: Long,
    limit: Int = 5,
): List<NameCount> = aggregateNames(
    trackTotals(stats, tracks, fromSec, toSec).filter { it.track.genre.isNotBlank() },
) { it.genre.trim() }.take(limit.coerceAtLeast(0))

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

/** The full summary of a period from [fromSec] to [toSec], with up to [limit] top songs. */
fun periodStats(
    stats: ListeningStats,
    tracks: List<Track>,
    fromSec: Long,
    toSec: Long,
    limit: Int = 25,
): PeriodStats {
    val events = eventsInRange(stats, fromSec, toSec)
    val totals = trackTotals(stats, tracks, fromSec, toSec)
    return PeriodStats(
        fromSec = fromSec,
        toSec = toSec,
        listenedMs = events.sumOf { it.listenedMs },
        plays = events.count { it.outcome != ListenOutcome.Skipped },
        skips = events.count { it.outcome == ListenOutcome.Skipped },
        completions = events.count { it.outcome == ListenOutcome.Completed },
        uniqueSongs = totals.size,
        topSongs = totals.take(limit.coerceAtLeast(0)),
        topArtists = aggregateNames(totals) { it.artist.trim().ifBlank { "Unknown artist" } }.take(5),
        topAlbums = aggregateNames(totals) { it.album.trim().ifBlank { "Unknown album" } }.take(5),
        topGenres = aggregateNames(totals.filter { it.track.genre.isNotBlank() }) { it.genre.trim() }.take(5),
    )
}

/**
 * The all-time summary from the per-song totals. Unlike [periodStats], this
 * keeps counting after the newest [MAX_LISTEN_EVENTS] events fill the recap
 * history.
 */
fun allTimeStats(stats: ListeningStats, tracks: List<Track>, limit: Int = 25): PeriodStats {
    val byId = tracks.associateBy { it.id }
    val counts = stats.tracks.values
        .filter { it.trackId in byId && it.plays > 0 }
        .map { stat ->
            TrackCount(
                track = byId.getValue(stat.trackId),
                plays = stat.plays,
                listenedMs = stat.listenedMs,
            )
        }
        .sortedWith(
            compareByDescending<TrackCount> { it.plays }
                .thenByDescending { it.listenedMs }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.track.title },
        )
    val values = stats.tracks.values
    return PeriodStats(
        fromSec = 0L,
        toSec = Long.MAX_VALUE,
        listenedMs = values.sumOf { it.listenedMs },
        plays = values.sumOf { it.plays },
        skips = values.sumOf { it.skips },
        completions = values.sumOf { it.completions },
        uniqueSongs = counts.size,
        topSongs = counts.take(limit.coerceAtLeast(0)),
        topArtists = aggregateNames(counts) { it.artist.trim().ifBlank { "Unknown artist" } }.take(5),
        topAlbums = aggregateNames(counts) { it.album.trim().ifBlank { "Unknown album" } }.take(5),
        topGenres = aggregateNames(counts.filter { it.track.genre.isNotBlank() }) { it.genre.trim() }.take(5),
    )
}

/** The kind of a recap: one month or one year. */
enum class RecapKind { Month, Year }

/** A monthly or yearly recap period. */
data class RecapPeriod(val kind: RecapKind, val year: Int, val month: Int = 1) {
    /** The period name: "December 2026" for a month, "2026" for a year. */
    fun label(): String = when (kind) {
        RecapKind.Month -> "${Month.of(month).getDisplayName(TextStyle.FULL, Locale.US)} $year"
        RecapKind.Year -> year.toString()
    }

    /** The first second of the period in [zone]. */
    fun fromSec(zone: ZoneId = ZoneId.systemDefault()): Long = when (kind) {
        RecapKind.Month -> LocalDate.of(year, month, 1).atStartOfDay(zone).toEpochSecond()
        RecapKind.Year -> LocalDate.of(year, 1, 1).atStartOfDay(zone).toEpochSecond()
    }

    /** The first second after the period in [zone]. */
    fun toSec(zone: ZoneId = ZoneId.systemDefault()): Long = when (kind) {
        RecapKind.Month -> YearMonth.of(year, month).plusMonths(1).atDay(1).atStartOfDay(zone).toEpochSecond()
        RecapKind.Year -> LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toEpochSecond()
    }

    /** The seconds of the period in [zone] as a range. */
    fun range(zone: ZoneId = ZoneId.systemDefault()): LongRange = fromSec(zone)..(toSec(zone) - 1L)

    companion object {
        fun ofMonth(year: Int, month: Int): RecapPeriod = RecapPeriod(RecapKind.Month, year, month.coerceIn(1, 12))

        fun ofYear(year: Int): RecapPeriod = RecapPeriod(RecapKind.Year, year)
    }
}

/** The months with listening events, newest first, at most [limit]. */
fun recapMonths(stats: ListeningStats, zone: ZoneId = ZoneId.systemDefault(), limit: Int = 6): List<RecapPeriod> {
    if (stats.events.isEmpty() || limit <= 0) return emptyList()
    return stats.events
        .map { Instant.ofEpochSecond(it.atSec).atZone(zone).toLocalDate() }
        .map { YearMonth.from(it) }
        .distinct()
        .sortedDescending()
        .take(limit)
        .map { RecapPeriod.ofMonth(it.year, it.monthValue) }
}

/** The years with listening events, newest first, at most [limit]. */
fun recapYears(stats: ListeningStats, zone: ZoneId = ZoneId.systemDefault(), limit: Int = 5): List<RecapPeriod> {
    if (stats.events.isEmpty() || limit <= 0) return emptyList()
    return stats.events
        .map { Instant.ofEpochSecond(it.atSec).atZone(zone).year }
        .distinct()
        .sortedDescending()
        .take(limit)
        .map { RecapPeriod.ofYear(it) }
}

/** Every recap on offer: the months first, then the years, newest first. */
fun recapPeriods(stats: ListeningStats, zone: ZoneId = ZoneId.systemDefault()): List<RecapPeriod> =
    recapMonths(stats, zone) + recapYears(stats, zone)

/** The big heading of a recap: "Your December 2026" or "Your 2026 in music". */
fun recapHeading(period: RecapPeriod): String = when (period.kind) {
    RecapKind.Month -> "Your ${period.label()}"
    RecapKind.Year -> "Your ${period.year} in music"
}

/** The small label of a recap: "Monthly Recap" or "Yearly Recap". */
fun recapKindLabel(period: RecapPeriod): String = when (period.kind) {
    RecapKind.Month -> "Monthly Recap"
    RecapKind.Year -> "Yearly Recap"
}

/** Whole minutes as "45 min", "2 h" or "2 h 5 min". */
fun formatListeningMinutes(minutes: Long): String {
    val m = minutes.coerceAtLeast(0L)
    if (m < 60L) return "$m min"
    val h = m / 60L
    val rest = m % 60L
    return if (rest == 0L) "$h h" else "$h h $rest min"
}

/** "1 play" or "N plays". */
fun playsLabel(plays: Int): String = if (plays == 1) "1 play" else "${plays.coerceAtLeast(0)} plays"

/** "1 skip" or "N skips". */
fun skipsLabel(skips: Int): String = if (skips == 1) "1 skip" else "${skips.coerceAtLeast(0)} skips"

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
