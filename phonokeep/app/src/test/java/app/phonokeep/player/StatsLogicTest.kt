package app.phonokeep.player

import app.phonokeep.player.data.Track
import app.phonokeep.player.stats.DayPart
import app.phonokeep.player.stats.DayPartMinutes
import app.phonokeep.player.stats.ListenEvent
import app.phonokeep.player.stats.ListenOutcome
import app.phonokeep.player.stats.ListeningStats
import app.phonokeep.player.stats.StatRange
import app.phonokeep.player.stats.TrackStat
import app.phonokeep.player.stats.currentStreak
import app.phonokeep.player.stats.dailyMinutes
import app.phonokeep.player.stats.dayPartForHour
import app.phonokeep.player.stats.dayPartMinutes
import app.phonokeep.player.stats.daysLabel
import app.phonokeep.player.stats.formatListenTime
import app.phonokeep.player.stats.listeningSummary
import app.phonokeep.player.stats.longestStreak
import app.phonokeep.player.stats.mostCompleted
import app.phonokeep.player.stats.mostRepeated
import app.phonokeep.player.stats.mostSkipped
import app.phonokeep.player.stats.percentLabel
import app.phonokeep.player.stats.rangeEvents
import app.phonokeep.player.stats.rangeStats
import app.phonokeep.player.stats.recordListen
import app.phonokeep.player.stats.topAlbumsIn
import app.phonokeep.player.stats.topArtistsIn
import app.phonokeep.player.stats.topGenresIn
import app.phonokeep.player.stats.topSongsIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class StatsLogicTest {
    private val utc: ZoneId = ZoneId.of("UTC")
    private val berlin: ZoneId = ZoneId.of("Europe/Berlin")
    private val day: LocalDate = LocalDate.of(2026, 6, 15)

    /** Epoch seconds of [hour]:[minute] on [day] plus [dayOffset] days, in UTC. */
    private fun at(dayOffset: Long, hour: Int, minute: Int = 0): Long =
        day.plusDays(dayOffset).atTime(hour, minute).atZone(utc).toEpochSecond()

    /** Noon UTC on the test day. */
    private val now: Long = at(0, 12)

    private fun track(
        id: Long,
        title: String = "Song $id",
        artist: String = "Artist $id",
        album: String = "Album $id",
        genre: String = "",
    ) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = album,
        durationMs = 180_000,
        dateAddedSec = 1_000,
        genre = genre,
    )

    private fun ListeningStats.complete(id: Long, atSec: Long, listenedMs: Long = 180_000) =
        recordListen(this, id, atSec, listenedMs, 180_000, auto = true)

    private fun ListeningStats.partial(id: Long, atSec: Long, heardMs: Long = 60_000) =
        recordListen(this, id, atSec, heardMs, 180_000)

    private fun ListeningStats.skip(id: Long, atSec: Long, heardMs: Long = 5_000) =
        recordListen(this, id, atSec, heardMs, 180_000)

    private fun assertMinutes(expected: Float, actual: Float, message: String = "") {
        assertEquals(message, expected, actual, 0.0001f)
    }

    // --- Ranges ------------------------------------------------------------------

    @Test
    fun statRange_labelsWindowsAndClampToZero() {
        assertEquals("4 weeks", StatRange.FourWeeks.label)
        assertEquals("6 months", StatRange.SixMonths.label)
        assertEquals("All time", StatRange.AllTime.label)
        assertEquals(now - 28 * 86_400L, StatRange.FourWeeks.fromSec(now))
        assertEquals(now - 183 * 86_400L, StatRange.SixMonths.fromSec(now))
        assertEquals(0L, StatRange.AllTime.fromSec(now))
        // A clock before the window starts never gives a negative start.
        assertEquals(0L, StatRange.SixMonths.fromSec(1_000L))
        assertEquals(0L, StatRange.FourWeeks.fromSec(0L))
    }

    @Test
    fun rangeEvents_keepOnlyTheListensInsideTheRange() {
        var stats = ListeningStats()
        stats = stats.complete(1, now - 10 * 86_400L)
        stats = stats.complete(1, now - 20 * 86_400L)
        stats = stats.complete(1, now - 40 * 86_400L)
        assertEquals(2, rangeEvents(stats, StatRange.FourWeeks, now).size)
        assertEquals(3, rangeEvents(stats, StatRange.SixMonths, now).size)
        assertEquals(3, rangeEvents(stats, StatRange.AllTime, now).size)
        // Both ends are inside: a listen at now or at the first second of the window counts.
        var edge = ListeningStats()
        edge = edge.complete(1, now)
        edge = edge.complete(1, StatRange.FourWeeks.fromSec(now))
        edge = edge.complete(1, StatRange.FourWeeks.fromSec(now) - 1)
        assertEquals(2, rangeEvents(edge, StatRange.FourWeeks, now).size)
    }

    // --- Empty stats -------------------------------------------------------------

    @Test
    fun emptyStats_givesEmptyButValidResults() {
        val tracks = listOf(track(1), track(2))
        val summary = listeningSummary(ListeningStats(), tracks, StatRange.FourWeeks, now, utc)
        assertTrue(summary.isEmpty)
        assertEquals(0L, summary.listenedMs)
        assertEquals(0, summary.plays)
        assertEquals(0, summary.songs)
        assertEquals(0, summary.artists)
        assertEquals(0, summary.activeDays)
        assertEquals(0, summary.longestStreak)
        assertEquals(0, summary.currentStreak)
        assertNull(summary.bestDay)
        assertEquals(0f, summary.completionRate, 0f)
        assertEquals(0f, summary.skipRate, 0f)
        assertTrue(summary.isEmpty)
        assertTrue(listeningSummary(ListeningStats(), tracks, StatRange.AllTime, now, utc).isEmpty)

        val daily = dailyMinutes(ListeningStats(), now, 28, utc)
        assertEquals(28, daily.size)
        assertTrue(daily.all { it.listenedMs == 0L && it.minutes == 0f })
        assertTrue(dailyMinutes(ListeningStats(), now, 0, utc).isEmpty())
        assertTrue(dailyMinutes(ListeningStats(), now, -3, utc).isEmpty())

        val parts = dayPartMinutes(ListeningStats(), StatRange.AllTime, now, utc)
        assertEquals(4, parts.size)
        assertTrue(parts.all { it.listenedMs == 0L && it.minutes == 0f && it.share(0L) == 0f })

        assertTrue(topSongsIn(ListeningStats(), tracks, StatRange.FourWeeks, now).isEmpty())
        assertTrue(topArtistsIn(ListeningStats(), tracks, StatRange.FourWeeks, now).isEmpty())
        assertTrue(topAlbumsIn(ListeningStats(), tracks, StatRange.FourWeeks, now).isEmpty())
        assertTrue(topGenresIn(ListeningStats(), tracks, StatRange.FourWeeks, now).isEmpty())
        assertNull(mostRepeated(ListeningStats(), tracks, StatRange.FourWeeks, now))
        assertNull(mostCompleted(ListeningStats(), tracks, StatRange.FourWeeks, now))
        assertNull(mostSkipped(ListeningStats(), tracks, StatRange.FourWeeks, now))

        val bundle = rangeStats(ListeningStats(), tracks, StatRange.FourWeeks, now, utc)
        assertTrue(bundle.summary.isEmpty)
        assertTrue(bundle.songs.isEmpty() && bundle.artists.isEmpty() && bundle.albums.isEmpty() && bundle.genres.isEmpty())
        assertEquals(4, bundle.parts.size)
        assertNull(bundle.mostRepeated)
        assertNull(bundle.mostCompleted)
        assertNull(bundle.mostSkipped)
    }

    // --- Summary -----------------------------------------------------------------

    @Test
    fun listeningSummary_countsPlaysCompletionsSkipsAndRates() {
        val tracks = listOf(
            track(1, "Alpha", artist = "Alpha", album = "Shared", genre = "Rock"),
            track(2, "Bravo", artist = "Beta", album = "Shared", genre = "Pop"),
            track(3, "Charlie", artist = "Gamma", album = "Other", genre = "Jazz"),
        )
        var stats = ListeningStats()
        stats = stats.complete(1, at(-1, 9))
        stats = stats.complete(1, at(-1, 10))
        stats = stats.partial(2, at(-1, 11), 60_000)
        stats = stats.partial(2, at(-1, 12), 60_000)
        stats = stats.skip(3, at(-1, 13), 5_000)

        val summary = listeningSummary(stats, tracks, StatRange.FourWeeks, now, utc)
        assertFalse(summary.isEmpty)
        // Two full listens, two partial plays and one skip.
        assertEquals(4, summary.plays)
        assertEquals(2, summary.completions)
        assertEquals(1, summary.skips)
        assertEquals(180_000L * 2 + 60_000L * 2 + 5_000L, summary.listenedMs)
        assertEquals(2, summary.songs)
        // The skipped song (Charlie, by Gamma) is not a play, so it adds no artist, album or genre.
        assertEquals(2, summary.artists)
        assertEquals(1, summary.albums)
        assertEquals(2, summary.genres)
        assertEquals(0.5f, summary.completionRate, 0.0001f)
        assertEquals(0.2f, summary.skipRate, 0.0001f)
        assertEquals(1, summary.activeDays)
        assertEquals(1, summary.longestStreak)
        assertEquals(day.minusDays(1), summary.bestDay)
        assertEquals(180_000L * 2 + 60_000L * 2 + 5_000L, summary.bestDayMs)
    }

    @Test
    fun listeningSummary_usesBlocksForUnknownArtistAlbumAndGenre() {
        val tracks = listOf(track(1, "Plain", artist = " ", album = "", genre = "  "))
        val stats = ListeningStats().complete(1, at(-1, 9))
        val summary = listeningSummary(stats, tracks, StatRange.FourWeeks, now, utc)
        assertEquals(1, summary.artists)
        assertEquals(1, summary.albums)
        assertEquals(1, summary.genres)
        assertEquals("Unknown artist", topArtistsIn(stats, tracks, StatRange.FourWeeks, now).single().name)
        assertEquals("Unknown album", topAlbumsIn(stats, tracks, StatRange.FourWeeks, now).single().name)
        assertEquals("Unknown genre", topGenresIn(stats, tracks, StatRange.FourWeeks, now).single().name)
    }

    @Test
    fun listeningSummary_countsDaysStreaksAndTheBestDay() {
        val tracks = listOf(track(1), track(2))
        var stats = ListeningStats()
        stats = stats.complete(1, at(-5, 10))
        stats = stats.complete(1, at(-4, 10))
        stats = stats.complete(1, at(-3, 10))
        stats = stats.partial(1, at(-1, 9), 60_000)

        val before = listeningSummary(stats, tracks, StatRange.FourWeeks, now, utc)
        assertEquals(4, before.activeDays)
        assertEquals(3, before.longestStreak)
        // Today has no listen yet: the streak still counts back from yesterday.
        assertEquals(1, before.currentStreak)
        // Every full listen ties at 3 minutes; the earliest day wins.
        assertEquals(day.minusDays(5), before.bestDay)
        assertEquals(180_000L, before.bestDayMs)

        val withToday = stats.complete(2, at(0, 8))
        val after = listeningSummary(withToday, tracks, StatRange.FourWeeks, now, utc)
        assertEquals(5, after.activeDays)
        assertEquals(3, after.longestStreak)
        assertEquals(2, after.currentStreak)
        assertEquals(day.minusDays(5), after.bestDay)
    }

    // --- All time against the event history --------------------------------------

    @Test
    fun allTime_usesTrackTotalsBeyondTheEventHistory() {
        val tracks = listOf(
            track(1, "One", artist = "A", album = "Alb", genre = "Rock"),
            track(2, "Two", artist = "B", album = "Alb2", genre = "Pop"),
        )
        // Song 1 has old all-time totals with no events left; song 99 is no longer in the library.
        val stats = ListeningStats(
            tracks = mapOf(
                1L to TrackStat(trackId = 1, plays = 10, completions = 8, skips = 2, listenedMs = 1_800_000, lastPlayedAtSec = now - 60L * 86_400L),
                99L to TrackStat(trackId = 99, plays = 5, completions = 0, skips = 0, listenedMs = 500_000),
            ),
            events = listOf(ListenEvent(trackId = 2, atSec = now - 3_600L, listenedMs = 120_000, outcome = ListenOutcome.Played)),
        )

        val all = listeningSummary(stats, tracks, StatRange.AllTime, now, utc)
        assertEquals(1_800_000L + 500_000L, all.listenedMs)
        assertEquals(15, all.plays)
        assertEquals(8, all.completions)
        assertEquals(2, all.skips)
        // Song 1 and the missing song 99 count; the library lists only know song 1.
        assertEquals(2, all.songs)
        assertEquals(1, all.artists)
        assertEquals(1, all.albums)
        assertEquals(1, all.genres)
        assertEquals(1, all.activeDays)
        assertEquals(day, all.bestDay)
        assertEquals(120_000L, all.bestDayMs)

        val top = topSongsIn(stats, tracks, StatRange.AllTime, now)
        assertEquals(listOf(1L), top.map { it.track.id })
        assertEquals(10, top.single().plays)
        assertEquals(8, top.single().completions)
        assertEquals(2, top.single().skips)
        assertEquals(1_800_000L, top.single().listenedMs)
        assertEquals(10, mostRepeated(stats, tracks, StatRange.AllTime, now)?.count)
        assertEquals(1L, mostRepeated(stats, tracks, StatRange.AllTime, now)?.track?.id)
        assertEquals(8, mostCompleted(stats, tracks, StatRange.AllTime, now)?.count)
        assertEquals(2, mostSkipped(stats, tracks, StatRange.AllTime, now)?.count)

        // The 4-week window only knows the one saved event.
        val recent = listeningSummary(stats, tracks, StatRange.FourWeeks, now, utc)
        assertEquals(1, recent.plays)
        assertEquals(0, recent.completions)
        assertEquals(0, recent.skips)
        assertEquals(120_000L, recent.listenedMs)
        assertEquals(1, recent.songs)
        assertEquals(1, recent.artists)
        assertEquals("B", recent.let { topArtistsIn(stats, tracks, StatRange.FourWeeks, now).single().name })
        assertEquals(listOf(2L), topSongsIn(stats, tracks, StatRange.FourWeeks, now).map { it.track.id })
        assertEquals(1, mostRepeated(stats, tracks, StatRange.FourWeeks, now)?.count)
        assertNull(mostSkipped(stats, tracks, StatRange.FourWeeks, now))
        assertNull(mostCompleted(stats, tracks, StatRange.FourWeeks, now))
    }

    // --- Top songs, artists, albums, genres --------------------------------------

    @Test
    fun topSongsIn_ordersByPlaysThenTimeAndHonoursTheLimit() {
        val tracks = (1L..4L).map { track(it, "Song $it") }
        var stats = ListeningStats()
        // Song 1: 3 plays of 1 minute each; song 2: 3 full plays; song 3: 1 play; song 99 is gone.
        stats = stats.partial(1, at(-3, 10), 60_000)
        stats = stats.partial(1, at(-2, 10), 60_000)
        stats = stats.partial(1, at(-1, 10), 60_000)
        stats = stats.complete(2, at(-3, 11))
        stats = stats.complete(2, at(-2, 11))
        stats = stats.complete(2, at(-1, 11))
        stats = stats.complete(3, at(-1, 12))
        stats = stats.complete(99, at(-1, 13))

        val top = topSongsIn(stats, tracks, StatRange.FourWeeks, now)
        assertEquals(listOf(2L, 1L, 3L), top.map { it.track.id })
        assertEquals(3, top[0].plays)
        assertEquals(540_000L, top[0].listenedMs)
        assertEquals(3, top[1].plays)
        assertEquals(180_000L, top[1].listenedMs)
        assertEquals(listOf(2L, 1L), topSongsIn(stats, tracks, StatRange.FourWeeks, now, limit = 2).map { it.track.id })
        assertTrue(topSongsIn(stats, tracks, StatRange.FourWeeks, now, limit = 0).isEmpty())
    }

    @Test
    fun topArtistsAlbumsGenres_groupByIgnoringCaseAndCountSongs() {
        val tracks = listOf(
            track(1, "A1", artist = "Alpha", album = "Shared", genre = "Rock"),
            track(2, "A2", artist = "Alpha", album = "Shared", genre = "Rock"),
            track(3, "A3", artist = "alpha", album = " shared ", genre = "rock"),
            track(4, "B1", artist = "Beta", album = "Other", genre = "Jazz"),
        )
        var stats = ListeningStats()
        stats = stats.complete(1, at(-4, 10))
        stats = stats.complete(1, at(-3, 10))
        stats = stats.complete(2, at(-2, 10))
        stats = stats.complete(3, at(-1, 10))
        stats = stats.complete(4, at(-3, 11))
        stats = stats.complete(4, at(-2, 11))
        stats = stats.complete(4, at(-1, 11))
        stats = stats.partial(4, at(0, 9), 60_000)

        // Alpha: 4 plays across 3 songs; Beta: 4 plays across 1 song. A tie on plays and time is
        // broken by name, so Alpha comes first.
        val artists = topArtistsIn(stats, tracks, StatRange.FourWeeks, now)
        assertEquals(listOf("Alpha", "Beta"), artists.map { it.name })
        assertEquals(4, artists[0].plays)
        assertEquals(3, artists[0].songs)
        assertEquals(4 * 180_000L, artists[0].listenedMs)
        assertEquals(1, artists[1].songs)
        assertEquals(180_000L * 3 + 60_000L, artists[1].listenedMs)
        assertEquals(listOf("Alpha"), topArtistsIn(stats, tracks, StatRange.FourWeeks, now, limit = 1).map { it.name })

        // Shared: 4 plays over 3 songs (12 minutes); Other: 4 plays over 1 song (10 minutes). The tie
        // on plays is broken by the time heard, so Shared comes first; its name is the first seen.
        val albums = topAlbumsIn(stats, tracks, StatRange.FourWeeks, now)
        assertEquals(listOf("Shared", "Other"), albums.map { it.name })
        assertEquals(3, albums[0].songs)
        assertEquals(1, albums[1].songs)
        assertEquals(4 * 180_000L, albums[0].listenedMs)
        assertEquals(180_000L * 3 + 60_000L, albums[1].listenedMs)

        val genres = topGenresIn(stats, tracks, StatRange.FourWeeks, now)
        assertEquals(listOf("Rock", "Jazz"), genres.map { it.name })
        assertEquals(3, genres[0].songs)
        assertEquals(1, genres[1].songs)
        assertTrue(topGenresIn(stats, tracks, StatRange.FourWeeks, now, limit = 0).isEmpty())
    }

    // --- Daily series and parts of the day ---------------------------------------

    @Test
    fun dailyMinutes_keepsOneSlotPerDayOldestFirstAndBucketsByDay() {
        var stats = ListeningStats()
        stats = stats.complete(1, at(0, 9))
        stats = stats.partial(2, at(0, 10), 60_000)
        stats = stats.complete(1, at(-1, 20))
        stats = stats.complete(1, at(-30, 20))

        val daily = dailyMinutes(stats, now, 28, utc)
        assertEquals(28, daily.size)
        assertEquals(day.minusDays(27), daily.first().day)
        assertEquals(day, daily.last().day)
        // Today: 3 minutes + 1 minute. Yesterday: 3 minutes. The listen 30 days ago is outside.
        assertEquals(240_000L, daily.last().listenedMs)
        assertMinutes(4f, daily.last().minutes)
        assertEquals(180_000L, daily[26].listenedMs)
        assertMinutes(3f, daily[26].minutes)
        assertTrue(daily.dropLast(2).all { it.listenedMs == 0L && it.minutes == 0f })
        assertEquals(day, daily[27].day)

        // A one-day series holds today only.
        val oneDay = dailyMinutes(stats, now, 1, utc)
        assertEquals(1, oneDay.size)
        assertEquals(day, oneDay.single().day)
        assertEquals(240_000L, oneDay.single().listenedMs)
    }

    @Test
    fun dailyMinutes_usesTheLocalTimeZoneForTheDayBoundary() {
        // 23:30 UTC on June 14 is 01:30 on June 15 in Berlin (summer time is UTC+2).
        var stats = ListeningStats()
        stats = stats.complete(1, at(-1, 23, 30))

        val inUtc = dailyMinutes(stats, now, 3, utc)
        assertEquals(listOf(day.minusDays(2), day.minusDays(1), day), inUtc.map { it.day })
        assertEquals(180_000L, inUtc[1].listenedMs)
        assertEquals(0L, inUtc[2].listenedMs)
        assertEquals(day.minusDays(1), listeningSummary(stats, listOf(track(1)), StatRange.FourWeeks, now, utc).bestDay)

        val inBerlin = dailyMinutes(stats, now, 3, berlin)
        assertEquals(0L, inBerlin[1].listenedMs)
        assertEquals(180_000L, inBerlin[2].listenedMs)
        assertEquals(day, listeningSummary(stats, listOf(track(1)), StatRange.FourWeeks, now, berlin).bestDay)
    }

    @Test
    fun dayPartForHour_coversEveryHourOnce() {
        assertEquals(DayPart.Night, dayPartForHour(0))
        assertEquals(DayPart.Night, dayPartForHour(4))
        assertEquals(DayPart.Morning, dayPartForHour(5))
        assertEquals(DayPart.Morning, dayPartForHour(11))
        assertEquals(DayPart.Afternoon, dayPartForHour(12))
        assertEquals(DayPart.Afternoon, dayPartForHour(16))
        assertEquals(DayPart.Evening, dayPartForHour(17))
        assertEquals(DayPart.Evening, dayPartForHour(21))
        assertEquals(DayPart.Night, dayPartForHour(22))
        assertEquals(DayPart.Night, dayPartForHour(23))
        // Out-of-range hours are clamped instead of crashing.
        assertEquals(DayPart.Night, dayPartForHour(-1))
        assertEquals(DayPart.Night, dayPartForHour(24))
        assertEquals(listOf("Morning", "Afternoon", "Evening", "Night"), DayPart.entries.map { it.label })
        assertEquals(listOf("5-12", "12-17", "17-22", "22-5"), DayPart.entries.map { it.hours })
    }

    @Test
    fun dayPartMinutes_sumsMinutesIntoFourPartsAndShares() {
        var stats = ListeningStats()
        stats = stats.partial(1, at(-1, 7), 60_000)
        stats = stats.partial(1, at(-1, 13), 60_000)
        stats = stats.partial(1, at(-1, 19), 60_000)
        stats = stats.partial(1, at(-1, 23), 60_000)
        stats = stats.partial(1, at(-1, 3), 60_000)

        val parts = dayPartMinutes(stats, StatRange.FourWeeks, now, utc)
        assertEquals(listOf(DayPart.Morning, DayPart.Afternoon, DayPart.Evening, DayPart.Night), parts.map { it.part })
        assertEquals(60_000L, parts[0].listenedMs)
        assertEquals(60_000L, parts[1].listenedMs)
        assertEquals(60_000L, parts[2].listenedMs)
        assertEquals(120_000L, parts[3].listenedMs)
        assertMinutes(1f, parts[0].minutes)
        assertMinutes(2f, parts[3].minutes)
        val total = parts.sumOf { it.listenedMs }
        assertEquals(300_000L, total)
        assertEquals(0.2f, parts[0].share(total), 0.0001f)
        assertEquals(0.4f, parts[3].share(total), 0.0001f)
        assertEquals(0f, DayPartMinutes(DayPart.Morning, 0f, 0L).share(0L), 0f)

        // A range without these listens has four empty parts.
        val empty = dayPartMinutes(stats, StatRange.FourWeeks, at(-10, 0), utc)
        assertTrue(empty.all { it.listenedMs == 0L })
        assertEquals(4, empty.size)
    }

    // --- Streaks -----------------------------------------------------------------

    @Test
    fun longestStreak_countsConsecutiveDays() {
        assertEquals(0, longestStreak(emptyList()))
        assertEquals(1, longestStreak(listOf(day)))
        assertEquals(3, longestStreak(listOf(day, day.minusDays(1), day.minusDays(2))))
        assertEquals(3, longestStreak(listOf(day.minusDays(2), day, day.minusDays(1))))
        // Two runs of two and one: the longest wins.
        assertEquals(2, longestStreak(listOf(day.minusDays(6), day.minusDays(5), day.minusDays(3), day.minusDays(2), day)))
        // Repeated days only count once.
        assertEquals(2, longestStreak(listOf(day, day, day.minusDays(1))))
    }

    @Test
    fun currentStreak_countsBackFromTodayOrYesterday() {
        // Listened today, yesterday and the day before.
        assertEquals(3, currentStreak(listOf(day, day.minusDays(1), day.minusDays(2)), day))
        // No listen yet today: the run ends yesterday and still counts.
        assertEquals(2, currentStreak(listOf(day.minusDays(1), day.minusDays(2)), day))
        // The run ended two days ago.
        assertEquals(0, currentStreak(listOf(day.minusDays(2), day.minusDays(3)), day))
        assertEquals(0, currentStreak(emptyList(), day))
        // A gap breaks the current run even when today and older days exist.
        assertEquals(1, currentStreak(listOf(day, day.minusDays(2), day.minusDays(3)), day))
    }

    // --- Insights ----------------------------------------------------------------

    @Test
    fun insights_pickTheSongsThatStandOut() {
        val tracks = listOf(track(1, "Alpha"), track(2, "Bravo"), track(3, "Charlie"))
        var stats = ListeningStats()
        stats = stats.complete(1, at(-3, 10))
        stats = stats.complete(1, at(-2, 10))
        stats = stats.complete(1, at(-1, 10))
        stats = stats.skip(2, at(-2, 11))
        stats = stats.skip(2, at(-1, 11))
        stats = stats.partial(3, at(-2, 12), 60_000)
        stats = stats.complete(3, at(-1, 12))

        val repeated = mostRepeated(stats, tracks, StatRange.FourWeeks, now)
        assertEquals(1L, repeated?.track?.id)
        assertEquals(3, repeated?.count)
        val completed = mostCompleted(stats, tracks, StatRange.FourWeeks, now)
        assertEquals(1L, completed?.track?.id)
        assertEquals(3, completed?.count)
        val skipped = mostSkipped(stats, tracks, StatRange.FourWeeks, now)
        assertEquals(2L, skipped?.track?.id)
        assertEquals(2, skipped?.count)

        // A range before the first listen has no insights.
        val earlier = mostRepeated(stats, tracks, StatRange.FourWeeks, at(-10, 0))
        assertNull(earlier)
        assertNull(mostCompleted(stats, tracks, StatRange.FourWeeks, at(-10, 0)))
        assertNull(mostSkipped(stats, tracks, StatRange.FourWeeks, at(-10, 0)))
    }

    @Test
    fun insights_breakTiesByTitle() {
        val tracks = listOf(track(1, "Zulu"), track(2, "Bravo"))
        var stats = ListeningStats()
        stats = stats.complete(1, at(-1, 10))
        stats = stats.complete(2, at(-1, 11))
        assertEquals(2L, mostRepeated(stats, tracks, StatRange.FourWeeks, now)?.track?.id)
    }

    // --- Bundle ------------------------------------------------------------------

    @Test
    fun rangeStats_worksOutTheWholePageInOneCall() {
        val tracks = listOf(
            track(1, "Alpha", artist = "A", album = "Alb1", genre = "Rock"),
            track(2, "Bravo", artist = "B", album = "Alb2", genre = "Jazz"),
            track(3, "Charlie", artist = "C", album = "Alb3", genre = "Rock"),
        )
        var stats = ListeningStats()
        stats = stats.complete(1, at(-2, 8))
        stats = stats.complete(1, at(-1, 8))
        stats = stats.complete(2, at(-1, 9))
        stats = stats.skip(3, at(-1, 10))
        stats = stats.complete(3, at(0, 8))

        val bundle = rangeStats(stats, tracks, StatRange.AllTime, now, utc, topLimit = 2)
        assertEquals(StatRange.AllTime, bundle.range)
        assertEquals(listeningSummary(stats, tracks, StatRange.AllTime, now, utc), bundle.summary)
        assertEquals(2, bundle.songs.size)
        // Two plays for song 1; songs 2 and 3 tie at one play, and song 3 heard longer (its skip counts
        // as time heard), so song 3 takes the second place.
        assertEquals(listOf(1L, 3L), bundle.songs.map { it.track.id })
        assertEquals(topArtistsIn(stats, tracks, StatRange.AllTime, now, limit = 2), bundle.artists)
        assertEquals(topAlbumsIn(stats, tracks, StatRange.AllTime, now, limit = 2), bundle.albums)
        assertEquals(topGenresIn(stats, tracks, StatRange.AllTime, now, limit = 2), bundle.genres)
        assertEquals(dayPartMinutes(stats, StatRange.AllTime, now, utc), bundle.parts)
        assertEquals(mostRepeated(stats, tracks, StatRange.AllTime, now), bundle.mostRepeated)
        assertEquals(mostCompleted(stats, tracks, StatRange.AllTime, now), bundle.mostCompleted)
        assertEquals(mostSkipped(stats, tracks, StatRange.AllTime, now), bundle.mostSkipped)

        // A top limit of zero keeps the summary and the parts but no lists or insights.
        val bare = rangeStats(stats, tracks, StatRange.FourWeeks, now, utc, topLimit = 0)
        assertTrue(bare.songs.isEmpty() && bare.artists.isEmpty() && bare.albums.isEmpty() && bare.genres.isEmpty())
        assertEquals(4, bare.parts.size)
        // Two plays for song 1, one for song 2 and one for song 3; the skip adds no play.
        assertEquals(4, bare.summary.plays)
        assertEquals(1, bare.summary.skips)
        assertNull(bare.mostRepeated)
        assertNull(bare.mostCompleted)
        assertNull(bare.mostSkipped)
    }

    // --- Labels ------------------------------------------------------------------

    @Test
    fun formatListenTime_readsNaturally() {
        assertEquals("0 min", formatListenTime(0L))
        assertEquals("0 min", formatListenTime(-5_000L))
        assertEquals("<1 min", formatListenTime(30_000L))
        assertEquals("<1 min", formatListenTime(59_999L))
        assertEquals("1 min", formatListenTime(60_000L))
        assertEquals("42 min", formatListenTime(42 * 60_000L + 30_000L))
        assertEquals("59 min", formatListenTime(59 * 60_000L + 59_000L))
        assertEquals("1 h 00 min", formatListenTime(3_600_000L))
        assertEquals("3 h 05 min", formatListenTime(3 * 3_600_000L + 5 * 60_000L + 59_000L))
        assertEquals("10 h 30 min", formatListenTime(10 * 3_600_000L + 30 * 60_000L))
    }

    @Test
    fun percentLabel_andDaysLabel() {
        assertEquals("0%", percentLabel(0f))
        assertEquals("47%", percentLabel(0.47f))
        assertEquals("100%", percentLabel(1f))
        // Out-of-range shares are clamped.
        assertEquals("100%", percentLabel(1.5f))
        assertEquals("0%", percentLabel(-0.2f))
        assertEquals("33%", percentLabel(0.325f))
        assertEquals("1 day", daysLabel(1))
        assertEquals("0 days", daysLabel(0))
        assertEquals("5 days", daysLabel(5))
        assertEquals("0 days", daysLabel(-2))
    }
}
