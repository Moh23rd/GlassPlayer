package app.phonokeep.player.stats

import app.phonokeep.player.data.Track
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The rules behind the year report page. Everything here is plain Kotlin, so
 * it is unit tested on the JVM; [app.phonokeep.player.ui.YearReportScreen]
 * only draws what these functions work out.
 *
 * The numbers come from the totals kept for every listen (see
 * [ListeningStats.days], [ListeningStats.months] and
 * [ListeningStats.yearTracks]), not from the newest events, so a full year
 * stays right also when the listener plays more than [MAX_LISTEN_EVENTS]
 * times in it.
 *
 * - Listening time, plays, completions and skips of a year come from its
 *   monthly totals, so songs that left the library still count.
 * - Active days and the best day come from the daily totals of the year in the
 *   local time zone they were saved in.
 * - Top songs, artists, albums and genres and the first song of the year only
 *   list songs that are still in the library.
 * - A play is a listen that was not skipped, as on the stats page.
 */

/** The plays and listening time of one month of a year. [month] is 1 (January) to 12. */
data class MonthPlays(
    val month: Int,
    val plays: Int,
    val listenedMs: Long,
) {
    val minutes: Float get() = listenedMs / 60_000f
}

/** The first song heard in a year, with the moment it was heard (epoch seconds). */
data class FirstSong(val track: Track, val atSec: Long)

/** Everything the year report page shows for one year. */
data class YearReport(
    val year: Int,
    val listenedMs: Long = 0L,
    val plays: Int = 0,
    val completions: Int = 0,
    val skips: Int = 0,
    /** Distinct songs played in the year, including songs no longer in the library. */
    val songs: Int = 0,
    /** Days of the year with at least one saved listen. */
    val activeDays: Int = 0,
    /** The 12 months, January first; a month without a listen has zero. */
    val months: List<MonthPlays> = emptyList(),
    /** The month with the most listening time (a tie goes to the earlier month), or null when nothing was heard. */
    val bestMonth: MonthPlays? = null,
    /** The day with the most listening time (a tie goes to the earlier day), or null when nothing was heard. */
    val bestDay: LocalDate? = null,
    val bestDayMs: Long = 0L,
    /** The songs played in the year, best first: most plays, then most time heard, then title. */
    val topSongs: List<SongTally> = emptyList(),
    val topArtists: List<NamedTally> = emptyList(),
    val topAlbums: List<NamedTally> = emptyList(),
    val topGenres: List<NamedTally> = emptyList(),
    /** The first song heard in the year, or null when nothing was heard or the song left the library. */
    val firstSong: FirstSong? = null,
) {
    /** True when nothing at all was heard or skipped in the year. */
    val isEmpty: Boolean get() = listenedMs <= 0L && plays == 0 && completions == 0 && skips == 0
}

/** The local calendar year of a moment given in epoch seconds. */
private fun localYear(atSec: Long, zone: ZoneId): Int = Instant.ofEpochSecond(atSec).atZone(zone).year

/**
 * The years the year report offers: every year with saved totals, plus the
 * year of [nowSec] (even before anything was played in it). Newest first.
 */
fun reportYears(stats: ListeningStats, nowSec: Long, zone: ZoneId = ZoneId.systemDefault()): List<Int> {
    val years = HashSet<Int>()
    years += localYear(nowSec, zone)
    stats.months.keys.forEach { years += it / 100 }
    stats.yearTracks.keys.forEach { years += it }
    stats.days.keys.forEach { years += LocalDate.ofEpochDay(it).year }
    return years.sortedDescending()
}

/**
 * The songs played in [year] that are still in [tracks], best first: most
 * plays, then most time heard, then title. Skips alone do not count.
 */
private fun yearSongTallies(stats: ListeningStats, tracks: List<Track>, year: Int): List<SongTally> {
    val byId = tracks.distinctBy { it.id }.associateBy { it.id }
    return stats.yearTracks[year].orEmpty().values.mapNotNull { stat ->
        val track = byId[stat.trackId] ?: return@mapNotNull null
        if (stat.plays <= 0) return@mapNotNull null
        SongTally(
            track = track,
            plays = stat.plays,
            completions = stat.completions.coerceAtLeast(0),
            skips = stat.skips.coerceAtLeast(0),
            listenedMs = stat.listenedMs.coerceAtLeast(0L),
        )
    }.sortedWith(
        compareByDescending<SongTally> { it.plays }
            .thenByDescending { it.listenedMs }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.track.title }
            .thenBy { it.track.id },
    )
}

/**
 * The songs to put in the playlist saved from the year report: every song
 * played in [year] that is still in [tracks], best first (see
 * [yearSongTallies]). Songs that were only skipped, songs of other years and
 * songs no longer in the library are left out.
 */
fun yearPlaylistTracks(stats: ListeningStats, tracks: List<Track>, year: Int): List<Track> =
    yearSongTallies(stats, tracks, year).map { it.track }

/**
 * Everything the year report shows for [year]. [topLimit] caps the song,
 * artist, album and genre lists; zero or less leaves them empty. The months
 * list always holds 12 entries.
 */
fun yearReport(
    stats: ListeningStats,
    tracks: List<Track>,
    year: Int,
    topLimit: Int = 5,
): YearReport {
    val monthTotals = (1..12).map { stats.months[monthKey(year, it)] }
    val months = monthTotals.mapIndexed { index, total ->
        MonthPlays(month = index + 1, plays = total?.plays ?: 0, listenedMs = total?.listenedMs ?: 0L)
    }
    val bestMonth = months
        .filter { it.listenedMs > 0L }
        .maxWithOrNull(compareBy<MonthPlays> { it.listenedMs }.thenByDescending { it.month })

    val days = stats.days.values.filter { LocalDate.ofEpochDay(it.day).year == year }
    val bestDay = days
        .filter { it.listenedMs > 0L }
        .maxWithOrNull(compareBy<DayTotal> { it.listenedMs }.thenByDescending { it.day })

    val yearStats = stats.yearTracks[year].orEmpty().values
    val played = yearSongTallies(stats, tracks, year)
    val limit = topLimit.coerceAtLeast(0)

    val library = tracks.distinctBy { it.id }
    val libraryIds = library.map { it.id }.toSet()
    val first = yearStats
        .filter { it.firstAtSec > 0L && it.trackId in libraryIds }
        .sortedWith(compareBy<YearTrackStat> { it.firstAtSec }.thenBy { it.trackId })
        .firstOrNull()
    val firstTrack = first?.let { stat -> library.firstOrNull { it.id == stat.trackId } }

    return YearReport(
        year = year,
        listenedMs = months.sumOf { it.listenedMs },
        plays = months.sumOf { it.plays },
        completions = monthTotals.sumOf { it?.completions ?: 0 },
        skips = monthTotals.sumOf { it?.skips ?: 0 },
        songs = yearStats.count { it.plays > 0 },
        activeDays = days.count { it.listenedMs > 0L || it.plays > 0 || it.skips > 0 },
        months = months,
        bestMonth = bestMonth,
        bestDay = bestDay?.let { LocalDate.ofEpochDay(it.day) },
        bestDayMs = bestDay?.listenedMs ?: 0L,
        topSongs = played.take(limit),
        topArtists = groupTallies(played, ::artistOf, limit),
        topAlbums = groupTallies(played, ::albumOf, limit),
        topGenres = groupTallies(played, ::genreOf, limit),
        firstSong = if (first != null && firstTrack != null) FirstSong(firstTrack, first.firstAtSec) else null,
    )
}
