package app.phonokeep.player

import app.phonokeep.player.data.Track
import app.phonokeep.player.stats.FirstSong
import app.phonokeep.player.stats.ListenEvent
import app.phonokeep.player.stats.ListenOutcome
import app.phonokeep.player.stats.ListeningStats
import app.phonokeep.player.stats.MAX_LISTEN_EVENTS
import app.phonokeep.player.stats.MonthPlays
import app.phonokeep.player.stats.NamedTally
import app.phonokeep.player.stats.UNKNOWN_ALBUM
import app.phonokeep.player.stats.UNKNOWN_ARTIST
import app.phonokeep.player.stats.UNKNOWN_GENRE
import app.phonokeep.player.stats.decodeListeningStats
import app.phonokeep.player.stats.encodeListeningStats
import app.phonokeep.player.stats.monthKey
import app.phonokeep.player.stats.recordListen
import app.phonokeep.player.stats.reportYears
import app.phonokeep.player.stats.yearPlaylistTracks
import app.phonokeep.player.stats.yearReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Tests of the year report and of the small daily, monthly and yearly totals
 * that keep it right for a full year, also after older listens leave the
 * newest-events list.
 */
class YearReportTest {

    private val utc: ZoneOffset = ZoneOffset.UTC

    private fun track(
        id: Long,
        title: String,
        artist: String = "A",
        album: String = "Alb",
        genre: String = "Rock",
        durationMs: Long = 180_000L,
    ) = Track(
        id = id,
        uri = "content://track/$id",
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        dateAddedSec = 0L,
        genre = genre,
    )

    /** Epoch seconds of a moment in UTC. */
    private fun at(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long =
        LocalDate.of(year, month, day).atTime(hour, minute).toEpochSecond(ZoneOffset.UTC)

    private fun ListeningStats.complete(id: Long, atSec: Long, lengthMs: Long = 180_000L) =
        recordListen(this, id, atSec, lengthMs, lengthMs, auto = true, zone = utc)

    private fun ListeningStats.partial(id: Long, atSec: Long, heardMs: Long, lengthMs: Long = 180_000L) =
        recordListen(this, id, atSec, heardMs, lengthMs, zone = utc)

    private fun ListeningStats.skip(id: Long, atSec: Long, heardMs: Long = 5_000L, lengthMs: Long = 180_000L) =
        recordListen(this, id, atSec, heardMs, lengthMs, zone = utc)

    @Test
    fun aFullYearStaysRightAfterOlderListensLeaveTheEventHistory() {
        val song = track(1, "Alpha")
        var stats = ListeningStats()
        // 1,250 completions across the 12 months of 2026: more than the saved event history keeps.
        val perMonth = IntArray(13)
        val perDay = HashMap<LocalDate, Int>()
        for (i in 0 until 1_250) {
            val month = 1 + i % 12
            val day = 1 + (i / 12) % 2
            stats = stats.complete(song.id, at(2026, month, day, hour = 12 + (i / 12) % 6, minute = i % 60))
            perMonth[month]++
            val date = LocalDate.of(2026, month, day)
            perDay[date] = (perDay[date] ?: 0) + 1
        }
        assertEquals("only the newest events are kept", MAX_LISTEN_EVENTS, stats.events.size)
        // The first 50 listens (i = 0..49) dropped out: the oldest kept one is i = 50, March 1 at 16:50.
        assertEquals("the oldest listens dropped out of the events", at(2026, 3, 1, 16, 50), stats.events.first().atSec)

        val report = yearReport(stats, listOf(song), 2026)
        assertEquals(1_250, report.plays)
        assertEquals(1_250, report.completions)
        assertEquals(0, report.skips)
        assertEquals(1_250L * 180_000L, report.listenedMs)
        assertEquals(1, report.songs)
        assertEquals(perDay.size, report.activeDays)
        assertEquals(12, report.months.size)
        for (month in 1..12) assertEquals("month $month plays", perMonth[month], report.months[month - 1].plays)
        // January and February tie on plays and time (105 each): the earlier month wins.
        assertEquals(105, perMonth[1])
        assertEquals(105, perMonth[2])
        assertEquals(MonthPlays(1, 105, 105L * 180_000L), report.bestMonth)
        val bestDay = perDay.entries.maxWith(compareBy<Map.Entry<LocalDate, Int>> { it.value }.thenByDescending { it.key })
        assertEquals(bestDay.key, report.bestDay)
        assertEquals(bestDay.value * 180_000L, report.bestDayMs)
        assertEquals(listOf(song.id), report.topSongs.map { it.track.id })
        assertEquals(1_250, report.topSongs.first().plays)
        assertEquals(FirstSong(song, at(2026, 1, 1, 12, 0)), report.firstSong)
        assertEquals(listOf(song), yearPlaylistTracks(stats, listOf(song), 2026))

        // The totals sit next to the newest events and the all-time song totals.
        assertEquals(perDay.size, stats.days.size)
        assertEquals(12, stats.months.size)
        for (month in 1..12) assertEquals(perMonth[month] * 180_000L, stats.months.getValue(monthKey(2026, month)).listenedMs)
        // The year list offers the current year plus every year with totals, newest first.
        assertEquals(listOf(2027, 2026), reportYears(stats, at(2027, 1, 1), utc))
        assertEquals(listOf(2026), reportYears(stats, at(2026, 6, 1), utc))
        // A year without totals is empty while the year report of 2026 has everything.
        assertTrue(yearReport(stats, listOf(song), 2027).isEmpty)
    }

    @Test
    fun yearReportWorksOutTheYear() {
        val alpha = track(1, "Alpha", artist = "A", album = "Alb1", genre = "Rock")
        val bravo = track(2, "Bravo", artist = "A", album = "Alb2", genre = "Jazz")
        val charlie = track(3, "Charlie", artist = "", album = "", genre = "")
        val delta = track(4, "Delta", artist = "B", album = "Alb1", genre = "Rock")
        val echo = track(5, "Echo", artist = "C", album = "Alb3", genre = "Pop")
        val tracks = listOf(alpha, bravo, charlie, delta, echo)

        var stats = ListeningStats()
        stats = stats.skip(echo.id, at(2026, 1, 5, 9)) // 5 s, skipped: heard but not a play
        stats = stats.complete(bravo.id, at(2026, 2, 3, 12))
        stats = stats.complete(alpha.id, at(2026, 3, 10, 10))
        stats = stats.complete(alpha.id, at(2026, 3, 10, 11))
        stats = stats.partial(alpha.id, at(2026, 3, 12, 14), heardMs = 60_000) // a play, not finished
        stats = stats.complete(delta.id, at(2026, 4, 1, 8), lengthMs = 100_000)
        stats = stats.complete(charlie.id, at(2025, 12, 31, 23))

        val report = yearReport(stats, tracks, 2026)
        assertFalse(report.isEmpty)
        assertEquals(2026, report.year)
        assertEquals(705_000L, report.listenedMs)
        assertEquals(5, report.plays)
        assertEquals(4, report.completions)
        assertEquals(1, report.skips)
        // Echo was only skipped, so three distinct songs were played.
        assertEquals(3, report.songs)
        assertEquals(5, report.activeDays)

        assertEquals(12, report.months.size)
        assertEquals(MonthPlays(1, 0, 5_000L), report.months[0])
        assertEquals(MonthPlays(2, 1, 180_000L), report.months[1])
        assertEquals(MonthPlays(3, 3, 420_000L), report.months[2])
        assertEquals(MonthPlays(4, 1, 100_000L), report.months[3])
        assertTrue(report.months.drop(4).all { it.plays == 0 && it.listenedMs == 0L })
        assertEquals(MonthPlays(3, 3, 420_000L), report.bestMonth)
        assertEquals(LocalDate.of(2026, 3, 10), report.bestDay)
        assertEquals(360_000L, report.bestDayMs)

        assertEquals(listOf(alpha.id, bravo.id, delta.id), report.topSongs.map { it.track.id })
        assertEquals(listOf(3, 1, 1), report.topSongs.map { it.plays })
        assertEquals(listOf(2, 1, 1), report.topSongs.map { it.completions })
        assertEquals(listOf(420_000L, 180_000L, 100_000L), report.topSongs.map { it.listenedMs })

        assertEquals(listOf(NamedTally("A", plays = 4, listenedMs = 600_000L, songs = 2), NamedTally("B", plays = 1, listenedMs = 100_000L, songs = 1)), report.topArtists)
        assertEquals(listOf(NamedTally("Alb1", plays = 4, listenedMs = 520_000L, songs = 2), NamedTally("Alb2", plays = 1, listenedMs = 180_000L, songs = 1)), report.topAlbums)
        assertEquals(listOf(NamedTally("Rock", plays = 4, listenedMs = 520_000L, songs = 2), NamedTally("Jazz", plays = 1, listenedMs = 180_000L, songs = 1)), report.topGenres)

        // The first song heard in the year is the skipped one of January 5, the earliest listen.
        assertEquals(FirstSong(echo, at(2026, 1, 5, 9)), report.firstSong)
        // The saved playlist holds the played songs of the year, best first: no skips, no other years.
        assertEquals(listOf(alpha, bravo, delta), yearPlaylistTracks(stats, tracks, 2026))

        // The year before keeps its own totals.
        val before = yearReport(stats, tracks, 2025)
        assertEquals(1, before.plays)
        assertEquals(1, before.completions)
        assertEquals(180_000L, before.listenedMs)
        assertEquals(1, before.activeDays)
        assertEquals(1, before.songs)
        assertEquals(MonthPlays(12, 1, 180_000L), before.bestMonth)
        assertEquals(LocalDate.of(2025, 12, 31), before.bestDay)
        assertEquals(listOf(charlie.id), before.topSongs.map { it.track.id })
        assertEquals(listOf(NamedTally(UNKNOWN_ARTIST, plays = 1, listenedMs = 180_000L, songs = 1)), before.topArtists)
        assertEquals(listOf(NamedTally(UNKNOWN_ALBUM, plays = 1, listenedMs = 180_000L, songs = 1)), before.topAlbums)
        assertEquals(listOf(NamedTally(UNKNOWN_GENRE, plays = 1, listenedMs = 180_000L, songs = 1)), before.topGenres)
        assertEquals(FirstSong(charlie, at(2025, 12, 31, 23)), before.firstSong)
        assertEquals(listOf(charlie), yearPlaylistTracks(stats, tracks, 2025))
        assertEquals(listOf(2026, 2025), reportYears(stats, at(2026, 1, 2), utc))
    }

    @Test
    fun anEmptyYearAndSongsThatLeftTheLibrary() {
        val alpha = track(1, "Alpha")
        val empty = yearReport(ListeningStats(), listOf(alpha), 2026)
        assertTrue(empty.isEmpty)
        assertEquals(12, empty.months.size)
        assertTrue(empty.months.all { it.plays == 0 && it.listenedMs == 0L })
        assertNull(empty.bestMonth)
        assertNull(empty.bestDay)
        assertEquals(0L, empty.bestDayMs)
        assertTrue(empty.topSongs.isEmpty())
        assertTrue(empty.topArtists.isEmpty())
        assertTrue(empty.topAlbums.isEmpty())
        assertTrue(empty.topGenres.isEmpty())
        assertNull(empty.firstSong)
        assertTrue(yearPlaylistTracks(ListeningStats(), listOf(alpha), 2026).isEmpty())

        // A song that left the library still counts in the totals and in the song count, but is not listed.
        val gone = ListeningStats().complete(99, at(2026, 5, 5))
        val report = yearReport(gone, listOf(alpha), 2026)
        assertFalse(report.isEmpty)
        assertEquals(1, report.plays)
        assertEquals(180_000L, report.listenedMs)
        assertEquals(1, report.songs)
        assertTrue(report.topSongs.isEmpty())
        assertTrue(report.topArtists.isEmpty())
        assertNull(report.firstSong)
        assertEquals(MonthPlays(5, 1, 180_000L), report.bestMonth)
        assertEquals(LocalDate.of(2026, 5, 5), report.bestDay)
        assertTrue(yearPlaylistTracks(gone, listOf(alpha), 2026).isEmpty())

        // The limit caps the lists; zero leaves them empty and keeps the totals.
        val bravo = track(2, "Bravo", artist = "B")
        val two = ListeningStats().complete(1, at(2026, 2, 2)).complete(2, at(2026, 2, 2, 13), lengthMs = 120_000)
        val limited = yearReport(two, listOf(alpha, bravo), 2026, topLimit = 1)
        assertEquals(listOf(alpha.id), limited.topSongs.map { it.track.id })
        assertEquals(1, limited.topArtists.size)
        assertEquals(1, limited.topAlbums.size)
        assertEquals(1, limited.topGenres.size)
        assertEquals(2, limited.plays)
        val bare = yearReport(two, listOf(alpha, bravo), 2026, topLimit = 0)
        assertEquals(2, bare.plays)
        assertEquals(300_000L, bare.listenedMs)
        assertTrue(bare.topSongs.isEmpty())
        assertTrue(bare.topArtists.isEmpty())
        assertTrue(bare.topAlbums.isEmpty())
        assertTrue(bare.topGenres.isEmpty())
    }

    @Test
    fun dailyMonthlyAndYearlyTotalsSurviveTheSavedText() {
        var stats = ListeningStats()
        stats = stats.complete(1, at(2026, 3, 10, 10))
        stats = stats.partial(1, at(2026, 3, 10, 11), heardMs = 60_000)
        stats = stats.skip(2, at(2026, 1, 5, 9))
        stats = stats.complete(1, at(2025, 12, 31, 23))
        val text = encodeListeningStats(stats)
        assertTrue("daily totals should be saved", text.contains("\nD|"))
        assertTrue("monthly totals should be saved", text.contains("\nM|"))
        assertTrue("yearly song totals should be saved", text.contains("\nY|"))

        val decoded = decodeListeningStats(text, utc)
        assertEquals(stats, decoded)
        val january = decoded.days.getValue(LocalDate.of(2026, 1, 5).toEpochDay())
        assertEquals(5_000L, january.listenedMs)
        assertEquals(0, january.plays)
        assertEquals(1, january.skips)
        val march = decoded.months.getValue(monthKey(2026, 3))
        assertEquals(240_000L, march.listenedMs)
        // A finished listen and a partial listen past the skip line: two plays, one completion.
        assertEquals(2, march.plays)
        assertEquals(1, march.completions)
        val marchSong = decoded.yearTracks.getValue(2026).getValue(1)
        assertEquals(2, marchSong.plays)
        // The yearly song total keeps the whole time heard in the year: 180 s and 60 s.
        assertEquals(240_000L, marchSong.listenedMs)
        assertEquals(at(2026, 3, 10, 10), marchSong.firstAtSec)
        assertEquals(at(2026, 3, 10, 11), marchSong.lastAtSec)

        // Bad lines are skipped and the good ones still load.
        val day = LocalDate.of(2026, 2, 3).toEpochDay()
        val mixed = buildString {
            append("v1\n")
            append("D|notaday|1|2|3|4\n")
            append("M|2026|13|1000|1|0|0\n")
            append("Y|0|1|1|0|0|1000|0|0\n")
            append("M|2026|2|120000|2|1|0\n")
            append("D|$day|120000|2|1|0\n")
            append("Y|2026|7|2|1|0|120000|1000|2000\n")
        }
        val parsed = decodeListeningStats(mixed, utc)
        assertEquals(listOf(monthKey(2026, 2)), parsed.months.keys.toList())
        assertEquals(120_000L, parsed.months.getValue(monthKey(2026, 2)).listenedMs)
        assertEquals(120_000L, parsed.days.getValue(day).listenedMs)
        assertEquals(2, parsed.days.getValue(day).plays)
        assertEquals(2, parsed.yearTracks.getValue(2026).getValue(7).plays)
        assertEquals(1, parsed.yearTracks.getValue(2026).getValue(7).completions)
        assertEquals(1_000L, parsed.yearTracks.getValue(2026).getValue(7).firstAtSec)
        assertEquals(2_000L, parsed.yearTracks.getValue(2026).getValue(7).lastAtSec)

        // A year requested with topLimit keeps the yearly totals in a fresh report.
        val reread = yearReport(decoded, listOf(track(1, "Alpha")), 2026)
        assertEquals(2, reread.plays)
        assertEquals(1, reread.completions)
        assertEquals(1, reread.skips)
        assertEquals(245_000L, reread.listenedMs)
    }

    @Test
    fun statsFromAnOlderVersionFillTheTotalsFromTheirSavedEvents() {
        val when1 = at(2026, 7, 4, 10)
        val when2 = at(2026, 7, 4, 11)
        // Text from before the daily, monthly and yearly totals existed: only songs and events.
        val legacy = "v1\nT|1|1|0|1|180000|$when1|0\nE|1|$when1|180000|C\nE|2|$when2|180000|C\nE|9|$when2|5000|S"
        val decoded = decodeListeningStats(legacy, utc)
        assertEquals(365_000L, decoded.months.getValue(monthKey(2026, 7)).listenedMs)
        assertEquals(2, decoded.months.getValue(monthKey(2026, 7)).plays)
        assertEquals(1, decoded.months.getValue(monthKey(2026, 7)).skips)
        assertEquals(1, decoded.days.size)
        assertEquals(2, decoded.days.values.single().plays)
        assertEquals(1, decoded.yearTracks.getValue(2026).getValue(1).plays)
        assertEquals(when1, decoded.yearTracks.getValue(2026).getValue(1).firstAtSec)

        // A new listen adds to the totals filled from the older events.
        val later = recordListen(decoded, 1, when2 + 86_400, 180_000, 180_000, auto = true, zone = utc)
        assertEquals(3, later.months.getValue(monthKey(2026, 7)).plays)
        assertEquals(2, later.days.size)
        assertEquals(2, later.yearTracks.getValue(2026).getValue(1).plays)
        assertEquals(545_000L, later.months.getValue(monthKey(2026, 7)).listenedMs)

        // The same happens when a listen is recorded on stats built from events alone.
        val handBuilt = ListeningStats(events = listOf(ListenEvent(1, when1, 180_000, ListenOutcome.Completed)))
        val grown = recordListen(handBuilt, 1, when1 + 60, 60_000, 180_000, zone = utc)
        val year = yearReport(grown, listOf(track(1, "Alpha")), 2026)
        assertEquals(2, year.plays)
        assertEquals(240_000L, year.listenedMs)
        assertEquals(1, year.songs)
    }
}
