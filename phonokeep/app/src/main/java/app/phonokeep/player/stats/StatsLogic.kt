package app.phonokeep.player.stats

import app.phonokeep.player.data.Track
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * The rules behind the listening-stats page. Everything here is plain Kotlin,
 * so it is unit tested on the JVM; [StatsScreen] only draws what these
 * functions work out.
 *
 * Where the numbers come from:
 * - A range shorter than all time counts the saved [ListenEvent]s whose time
 *   falls inside the range (the newest [MAX_LISTEN_EVENTS] listens are kept).
 * - All time counts the all-time [TrackStat] totals, so listens older than the
 *   event history still show up. Days, streaks and the time-of-day split can
 *   only use the saved events.
 * - A play is a listen that was not skipped; a skip is a listen left before
 *   its skip line; listen time is every millisecond heard, skips included.
 * - Songs that are no longer in the library still count in the totals, but
 *   they cannot appear in the song, artist, album or genre lists.
 */

/** The time ranges of the stats page. [days] is the window length before now; 0 means all time. */
enum class StatRange(val label: String, val days: Long) {
    FourWeeks("4 weeks", 28L),
    SixMonths("6 months", 183L),
    AllTime("All time", 0L);

    /** The first second of this range for a clock at [nowSec]; 0 for [AllTime]. */
    fun fromSec(nowSec: Long): Long = if (days <= 0L) 0L else (nowSec - days * SECONDS_PER_DAY).coerceAtLeast(0L)

    companion object {
        const val SECONDS_PER_DAY = 86_400L
    }
}

/** The totals of one range. */
data class ListeningSummary(
    /** Every millisecond heard in the range, skips included. */
    val listenedMs: Long = 0L,
    /** Listens that were not skipped. */
    val plays: Int = 0,
    /** Listens heard to the end. */
    val completions: Int = 0,
    /** Listens left before their skip line. */
    val skips: Int = 0,
    /** Distinct songs, artists, albums and genres played in the range. */
    val songs: Int = 0,
    val artists: Int = 0,
    val albums: Int = 0,
    val genres: Int = 0,
    /** Days with at least one saved listen in the range. */
    val activeDays: Int = 0,
    /** The longest run of consecutive listening days in the range. */
    val longestStreak: Int = 0,
    /** The run of listening days that ends today, or yesterday when today has no listen yet. */
    val currentStreak: Int = 0,
    /** The day with the most listening time, or null when nothing was heard. */
    val bestDay: LocalDate? = null,
    val bestDayMs: Long = 0L,
) {
    /** True when nothing at all was heard or skipped in the range. */
    val isEmpty: Boolean get() = playedNothing && listenedMs <= 0L

    private val playedNothing: Boolean get() = plays == 0 && completions == 0 && skips == 0

    /** The share of plays heard to the end, 0f..1f. */
    val completionRate: Float get() = if (plays <= 0) 0f else (completions.toFloat() / plays).coerceIn(0f, 1f)

    /** The share of all listens (plays and skips) that were skipped, 0f..1f. */
    val skipRate: Float get() {
        val total = plays + skips
        return if (total <= 0) 0f else (skips.toFloat() / total).coerceIn(0f, 1f)
    }
}

/** One song with its totals in a range. */
data class SongTally(
    val track: Track,
    val plays: Int,
    val completions: Int,
    val skips: Int,
    val listenedMs: Long,
)

/** One artist, album or genre with its totals in a range. */
data class NamedTally(
    val name: String,
    val plays: Int,
    val listenedMs: Long,
    /** How many different songs of this artist, album or genre were played. */
    val songs: Int = 0,
)

/** Minutes heard on one day. */
data class DayMinutes(val day: LocalDate, val minutes: Float, val listenedMs: Long)

/** The four parts of a listening day, with the hours each one covers (local time). */
enum class DayPart(val label: String, val hours: String) {
    Morning("Morning", "5-12"),
    Afternoon("Afternoon", "12-17"),
    Evening("Evening", "17-22"),
    Night("Night", "22-5"),
}

/** Minutes heard in one part of the day. */
data class DayPartMinutes(val part: DayPart, val minutes: Float, val listenedMs: Long) {
    /** The share of [totalMs] heard in this part of the day, 0f..1f. */
    fun share(totalMs: Long): Float = if (totalMs <= 0L) 0f else (listenedMs.toFloat() / totalMs).coerceIn(0f, 1f)
}

/** A song picked out as an insight ("Most repeated", "Most skipped", …) with its count. */
data class SongInsight(val track: Track, val count: Int)

/** Everything the stats page shows for one range, worked out in one pass. */
data class RangeStats(
    val range: StatRange,
    val summary: ListeningSummary,
    val songs: List<SongTally>,
    val artists: List<NamedTally>,
    val albums: List<NamedTally>,
    val genres: List<NamedTally>,
    val parts: List<DayPartMinutes>,
    val mostRepeated: SongInsight?,
    val mostCompleted: SongInsight?,
    val mostSkipped: SongInsight?,
)

// --- Small helpers ---------------------------------------------------------------

internal const val UNKNOWN_ARTIST = "Unknown artist"
internal const val UNKNOWN_ALBUM = "Unknown album"
internal const val UNKNOWN_GENRE = "Unknown genre"

internal fun artistOf(track: Track): String = track.artist.trim().ifEmpty { UNKNOWN_ARTIST }

internal fun albumOf(track: Track): String = track.album.trim().ifEmpty { UNKNOWN_ALBUM }

internal fun genreOf(track: Track): String = track.genre.trim().ifEmpty { UNKNOWN_GENRE }

/** The local calendar day of a moment given in epoch seconds. */
private fun localDay(atSec: Long, zone: ZoneId): LocalDate = Instant.ofEpochSecond(atSec).atZone(zone).toLocalDate()

/** The saved listens that count in [range] for a clock at [nowSec]. */
fun rangeEvents(stats: ListeningStats, range: StatRange, nowSec: Long): List<ListenEvent> {
    if (range == StatRange.AllTime) return stats.events
    val from = range.fromSec(nowSec)
    return stats.events.filter { it.atSec in from..nowSec }
}

/** Which part of the day [hour] (0..23, local time) belongs to. */
fun dayPartForHour(hour: Int): DayPart = when (hour.coerceIn(0, 23)) {
    in 5..11 -> DayPart.Morning
    in 12..16 -> DayPart.Afternoon
    in 17..21 -> DayPart.Evening
    else -> DayPart.Night
}

/** The longest run of consecutive calendar days in [days]. */
fun longestStreak(days: Collection<LocalDate>): Int {
    var best = 0
    var run = 0
    var previous: LocalDate? = null
    for (day in days.distinct().sorted()) {
        run = if (previous != null && day == previous.plusDays(1)) run + 1 else 1
        if (run > best) best = run
        previous = day
    }
    return best
}

/**
 * The run of listening days that ends at [today]. When [today] has no listen
 * yet the run may still end yesterday; a run that ended earlier is over.
 */
fun currentStreak(days: Collection<LocalDate>, today: LocalDate): Int {
    val heard = days.toHashSet()
    var cursor = if (today in heard) today else today.minusDays(1)
    var count = 0
    while (cursor in heard) {
        count++
        cursor = cursor.minusDays(1)
    }
    return count
}

// --- Tallies per song ------------------------------------------------------------

/** The per-song tallies of [range] for the songs that are still in the library. */
private fun talliesFor(stats: ListeningStats, tracks: List<Track>, range: StatRange, nowSec: Long): List<SongTally> {
    val byId = tracks.associateBy { it.id }
    if (range == StatRange.AllTime) {
        return stats.tracks.values.mapNotNull { stat ->
            val track = byId[stat.trackId] ?: return@mapNotNull null
            SongTally(
                track = track,
                plays = stat.plays.coerceAtLeast(0),
                completions = stat.completions.coerceAtLeast(0),
                skips = stat.skips.coerceAtLeast(0),
                listenedMs = stat.listenedMs.coerceAtLeast(0L),
            )
        }
    }
    val grouped = LinkedHashMap<Long, MutableList<ListenEvent>>()
    for (event in rangeEvents(stats, range, nowSec)) {
        grouped.getOrPut(event.trackId) { ArrayList() }.add(event)
    }
    return grouped.mapNotNull { (id, events) ->
        val track = byId[id] ?: return@mapNotNull null
        SongTally(
            track = track,
            plays = events.count { it.outcome != ListenOutcome.Skipped },
            completions = events.count { it.outcome == ListenOutcome.Completed },
            skips = events.count { it.outcome == ListenOutcome.Skipped },
            listenedMs = events.sumOf { it.listenedMs.coerceAtLeast(0L) },
        )
    }
}

internal fun List<SongTally>.played(): List<SongTally> = filter { it.plays > 0 }

internal fun groupTallies(played: List<SongTally>, nameOf: (Track) -> String, limit: Int): List<NamedTally> {
    if (limit <= 0 || played.isEmpty()) return emptyList()
    val groups = LinkedHashMap<String, MutableList<SongTally>>()
    for (tally in played) {
        val name = nameOf(tally.track)
        groups.getOrPut(name.lowercase(Locale.ROOT)) { ArrayList() }.add(tally)
    }
    return groups.values
        .map { group ->
            NamedTally(
                name = nameOf(group.first().track),
                plays = group.sumOf { it.plays },
                listenedMs = group.sumOf { it.listenedMs },
                songs = group.size,
            )
        }
        .sortedWith(
            compareByDescending<NamedTally> { it.plays }
                .thenByDescending { it.listenedMs }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
        )
        .take(limit)
}

// --- Top lists -------------------------------------------------------------------

/** The songs played in [range], best first: most plays, then most time heard, then title. */
fun topSongsIn(
    stats: ListeningStats,
    tracks: List<Track>,
    range: StatRange,
    nowSec: Long,
    limit: Int = 5,
): List<SongTally> {
    if (limit <= 0) return emptyList()
    return talliesFor(stats, tracks.distinctBy { it.id }, range, nowSec)
        .played()
        .sortedWith(
            compareByDescending<SongTally> { it.plays }
                .thenByDescending { it.listenedMs }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.track.title }
                .thenBy { it.track.id },
        )
        .take(limit)
}

/** The artists played most in [range]: most plays, then most time heard. */
fun topArtistsIn(stats: ListeningStats, tracks: List<Track>, range: StatRange, nowSec: Long, limit: Int = 5): List<NamedTally> =
    groupTallies(talliesFor(stats, tracks.distinctBy { it.id }, range, nowSec).played(), ::artistOf, limit)

/** The albums played most in [range]: most plays, then most time heard. */
fun topAlbumsIn(stats: ListeningStats, tracks: List<Track>, range: StatRange, nowSec: Long, limit: Int = 5): List<NamedTally> =
    groupTallies(talliesFor(stats, tracks.distinctBy { it.id }, range, nowSec).played(), ::albumOf, limit)

/** The genres played most in [range]: most plays, then most time heard. */
fun topGenresIn(stats: ListeningStats, tracks: List<Track>, range: StatRange, nowSec: Long, limit: Int = 5): List<NamedTally> =
    groupTallies(talliesFor(stats, tracks.distinctBy { it.id }, range, nowSec).played(), ::genreOf, limit)

// --- Summary ---------------------------------------------------------------------

private data class Totals(
    val listenedMs: Long,
    val plays: Int,
    val completions: Int,
    val skips: Int,
    val songs: Int,
)

/**
 * The totals of [range] for a clock at [nowSec]. Days, streaks and the best
 * day are read from the saved events in the local time of [zone].
 */
fun listeningSummary(
    stats: ListeningStats,
    tracks: List<Track>,
    range: StatRange,
    nowSec: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): ListeningSummary {
    val library = tracks.distinctBy { it.id }
    val events = rangeEvents(stats, range, nowSec)
    val played = talliesFor(stats, library, range, nowSec).played()
    val totals = if (range == StatRange.AllTime) {
        val all = stats.tracks.values
        Totals(
            listenedMs = all.sumOf { it.listenedMs.coerceAtLeast(0L) },
            plays = all.sumOf { it.plays.coerceAtLeast(0) },
            completions = all.sumOf { it.completions.coerceAtLeast(0) },
            skips = all.sumOf { it.skips.coerceAtLeast(0) },
            songs = all.count { it.plays > 0 },
        )
    } else {
        Totals(
            listenedMs = events.sumOf { it.listenedMs.coerceAtLeast(0L) },
            plays = events.count { it.outcome != ListenOutcome.Skipped },
            completions = events.count { it.outcome == ListenOutcome.Completed },
            skips = events.count { it.outcome == ListenOutcome.Skipped },
            songs = events.filter { it.outcome != ListenOutcome.Skipped }.map { it.trackId }.distinct().size,
        )
    }
    val dayTotals = HashMap<LocalDate, Long>()
    for (event in events) {
        val day = localDay(event.atSec, zone)
        dayTotals[day] = (dayTotals[day] ?: 0L) + event.listenedMs.coerceAtLeast(0L)
    }
    // The best day: most time heard; on a tie the earlier day wins.
    val best = dayTotals.entries.maxWithOrNull(
        compareBy<Map.Entry<LocalDate, Long>> { it.value }.thenByDescending { it.key },
    )
    val days = dayTotals.keys
    val today = localDay(nowSec, zone)
    return ListeningSummary(
        listenedMs = totals.listenedMs,
        plays = totals.plays,
        completions = totals.completions,
        skips = totals.skips,
        songs = totals.songs,
        artists = played.map { artistOf(it.track).lowercase(Locale.ROOT) }.distinct().size,
        albums = played.map { albumOf(it.track).lowercase(Locale.ROOT) }.distinct().size,
        genres = played.map { genreOf(it.track).lowercase(Locale.ROOT) }.distinct().size,
        activeDays = days.size,
        longestStreak = longestStreak(days),
        currentStreak = currentStreak(days, today),
        bestDay = best?.key,
        bestDayMs = best?.value ?: 0L,
    )
}

// --- Daily series and parts of the day -------------------------------------------

/**
 * Minutes heard on each of the last [days] days that end at [nowSec]'s day,
 * oldest first. Days without a listen are kept with zero minutes, so the
 * result always holds exactly [days] entries (none when [days] is zero or less).
 */
fun dailyMinutes(
    stats: ListeningStats,
    nowSec: Long,
    days: Int = 28,
    zone: ZoneId = ZoneId.systemDefault(),
): List<DayMinutes> {
    if (days <= 0) return emptyList()
    val today = localDay(nowSec, zone)
    val first = today.minusDays((days - 1).toLong())
    val firstSec = first.atStartOfDay(zone).toEpochSecond()
    val totals = HashMap<LocalDate, Long>()
    for (event in stats.events) {
        if (event.atSec < firstSec || event.atSec > nowSec) continue
        val day = localDay(event.atSec, zone)
        totals[day] = (totals[day] ?: 0L) + event.listenedMs.coerceAtLeast(0L)
    }
    return (0 until days).map { offset ->
        val day = first.plusDays(offset.toLong())
        val ms = totals[day] ?: 0L
        DayMinutes(day = day, minutes = ms / 60_000f, listenedMs = ms)
    }
}

/** Minutes heard in each part of the day (local time of [zone]) for [range]. */
fun dayPartMinutes(
    stats: ListeningStats,
    range: StatRange,
    nowSec: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): List<DayPartMinutes> {
    val totals = LongArray(DayPart.entries.size)
    for (event in rangeEvents(stats, range, nowSec)) {
        val hour = Instant.ofEpochSecond(event.atSec).atZone(zone).hour
        totals[dayPartForHour(hour).ordinal] += event.listenedMs.coerceAtLeast(0L)
    }
    return DayPart.entries.map { part ->
        val ms = totals[part.ordinal]
        DayPartMinutes(part = part, minutes = ms / 60_000f, listenedMs = ms)
    }
}

// --- Insights --------------------------------------------------------------------

private fun insight(
    tallies: List<SongTally>,
    count: (SongTally) -> Int,
): SongInsight? = tallies
    .filter { count(it) > 0 }
    .sortedWith(
        compareByDescending<SongTally> { count(it) }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.track.title }
            .thenBy { it.track.id },
    )
    .firstOrNull()
    ?.let { SongInsight(track = it.track, count = count(it)) }

/** The song heard most often in [range] (skips do not count as plays), with its play count. */
fun mostRepeated(stats: ListeningStats, tracks: List<Track>, range: StatRange, nowSec: Long): SongInsight? =
    insight(talliesFor(stats, tracks.distinctBy { it.id }, range, nowSec)) { it.plays }

/** The song heard to the end most often in [range], with its completion count. */
fun mostCompleted(stats: ListeningStats, tracks: List<Track>, range: StatRange, nowSec: Long): SongInsight? =
    insight(talliesFor(stats, tracks.distinctBy { it.id }, range, nowSec)) { it.completions }

/** The song left early most often in [range], with its skip count. */
fun mostSkipped(stats: ListeningStats, tracks: List<Track>, range: StatRange, nowSec: Long): SongInsight? =
    insight(talliesFor(stats, tracks.distinctBy { it.id }, range, nowSec)) { it.skips }

// --- One call for the whole page -------------------------------------------------

/**
 * Works out everything the stats page shows for [range] in one pass. [topLimit]
 * caps the song, artist, album and genre lists and the insights; zero or less
 * keeps the summary, the parts of the day and the daily numbers but leaves the
 * lists and insights empty.
 */
fun rangeStats(
    stats: ListeningStats,
    tracks: List<Track>,
    range: StatRange,
    nowSec: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    topLimit: Int = 5,
): RangeStats {
    val library = tracks.distinctBy { it.id }
    val tallies = talliesFor(stats, library, range, nowSec)
    val played = tallies.played()
    val withDetails = topLimit > 0
    return RangeStats(
        range = range,
        summary = listeningSummary(stats, library, range, nowSec, zone),
        songs = topSongsIn(stats, library, range, nowSec, topLimit),
        artists = groupTallies(played, ::artistOf, topLimit),
        albums = groupTallies(played, ::albumOf, topLimit),
        genres = groupTallies(played, ::genreOf, topLimit),
        parts = dayPartMinutes(stats, range, nowSec, zone),
        mostRepeated = if (withDetails) insight(tallies) { it.plays } else null,
        mostCompleted = if (withDetails) insight(tallies) { it.completions } else null,
        mostSkipped = if (withDetails) insight(tallies) { it.skips } else null,
    )
}

// --- Labels ----------------------------------------------------------------------

/**
 * A total listening time in short words: "0 min", "<1 min", "42 min" or
 * "3 h 05 min". Negative values read as "0 min".
 */
fun formatListenTime(ms: Long): String {
    if (ms <= 0L) return "0 min"
    val totalMinutes = ms / 60_000L
    if (totalMinutes <= 0L) return "<1 min"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0L) "$hours h ${minutes.toString().padStart(2, '0')} min" else "$totalMinutes min"
}

/** A share 0f..1f as a whole percent: "47%". */
fun percentLabel(rate: Float): String = "${Math.round(rate.coerceIn(0f, 1f) * 100f)}%"

/** "1 day" or "N days". */
fun daysLabel(days: Int): String = if (days == 1) "1 day" else "${days.coerceAtLeast(0)} days"
