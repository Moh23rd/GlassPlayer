package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.stats.ListenOutcome
import dev.moh23rd.glassplayer.stats.ListeningStats
import dev.moh23rd.glassplayer.stats.MAX_LISTEN_EVENTS
import dev.moh23rd.glassplayer.stats.RecapKind
import dev.moh23rd.glassplayer.stats.RecapPeriod
import dev.moh23rd.glassplayer.stats.TrackStat
import dev.moh23rd.glassplayer.stats.classifyDeparture
import dev.moh23rd.glassplayer.stats.continueListening
import dev.moh23rd.glassplayer.stats.decodeListeningStats
import dev.moh23rd.glassplayer.stats.encodeListeningStats
import dev.moh23rd.glassplayer.stats.formatListeningMinutes
import dev.moh23rd.glassplayer.stats.nearEndMs
import dev.moh23rd.glassplayer.stats.periodStats
import dev.moh23rd.glassplayer.stats.playsLabel
import dev.moh23rd.glassplayer.stats.recapHeading
import dev.moh23rd.glassplayer.stats.recapKindLabel
import dev.moh23rd.glassplayer.stats.recapMonths
import dev.moh23rd.glassplayer.stats.recapPeriods
import dev.moh23rd.glassplayer.stats.recapYears
import dev.moh23rd.glassplayer.stats.recentlyPlayed
import dev.moh23rd.glassplayer.stats.recordListen
import dev.moh23rd.glassplayer.stats.skipLineMs
import dev.moh23rd.glassplayer.stats.skipsLabel
import dev.moh23rd.glassplayer.stats.smartMix
import dev.moh23rd.glassplayer.stats.smartMixScore
import dev.moh23rd.glassplayer.stats.songsLabel
import dev.moh23rd.glassplayer.stats.spreadByArtist
import dev.moh23rd.glassplayer.stats.topAlbums
import dev.moh23rd.glassplayer.stats.topArtists
import dev.moh23rd.glassplayer.stats.topGenres
import dev.moh23rd.glassplayer.stats.topSongs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ListeningLogicTest {
    private val utc = ZoneOffset.UTC

    private fun track(
        id: Long,
        title: String = "Song $id",
        artist: String = "Artist $id",
        album: String = "Album $id",
        genre: String = "",
        durationMs: Long = 180_000L,
        dateAddedSec: Long = 1_000L,
    ) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        dateAddedSec = dateAddedSec,
        genre = genre,
    )

    private fun ListeningStats.complete(id: Long, atSec: Long, durationMs: Long = 180_000L) =
        recordListen(this, id, atSec, durationMs, durationMs, auto = true)

    private fun ListeningStats.partial(id: Long, atSec: Long, heardMs: Long, durationMs: Long = 180_000L) =
        recordListen(this, id, atSec, heardMs, durationMs, auto = false)

    private fun ListeningStats.skip(id: Long, atSec: Long, heardMs: Long = 5_000L, durationMs: Long = 180_000L) =
        recordListen(this, id, atSec, heardMs, durationMs, auto = false)

    /** Alpha (artist A, album Alb1, Rock) and Delta (artist B, album Alb1, Rock) twice, Bravo and Charlie once, Echo skipped. */
    private fun sampleStats(): ListeningStats {
        var stats = ListeningStats()
        stats = stats.complete(1, 1_000)
        stats = stats.complete(1, 1_100)
        stats = stats.complete(2, 1_200)
        stats = stats.complete(3, 1_300)
        stats = stats.complete(4, 1_400)
        stats = stats.complete(4, 1_500)
        stats = stats.skip(5, 1_600)
        return stats
    }

    private fun sampleTracks() = listOf(
        track(1, "Alpha", artist = "A", album = "Alb1", genre = "Rock"),
        track(2, "Bravo", artist = "A", album = "Alb2", genre = "Jazz"),
        track(3, "Charlie", artist = "", album = "", genre = ""),
        track(4, "Delta", artist = "B", album = "Alb1", genre = "Rock"),
        track(5, "Echo", artist = "C", album = "Alb3", genre = "Pop"),
    )

    // --- Outcomes ----------------------------------------------------------------

    @Test
    fun classifyDeparture_threeMinuteSong() {
        assertEquals(ListenOutcome.Completed, classifyDeparture(179_000, 180_000, auto = false))
        assertEquals(ListenOutcome.Completed, classifyDeparture(175_000, 180_000, auto = false))
        assertEquals(ListenOutcome.Played, classifyDeparture(174_999, 180_000, auto = false))
        assertEquals(ListenOutcome.Played, classifyDeparture(60_000, 180_000, auto = false))
        assertEquals(ListenOutcome.Played, classifyDeparture(30_000, 180_000, auto = false))
        assertEquals(ListenOutcome.Skipped, classifyDeparture(29_999, 180_000, auto = false))
        assertEquals(ListenOutcome.Skipped, classifyDeparture(-5, 180_000, auto = false))
    }

    @Test
    fun classifyDeparture_autoAndUnknownDuration() {
        assertEquals(ListenOutcome.Completed, classifyDeparture(5_000, 180_000, auto = true))
        assertEquals(ListenOutcome.Completed, classifyDeparture(60_000, 0, auto = true))
        assertEquals(ListenOutcome.Played, classifyDeparture(60_000, 0, auto = false))
    }

    @Test
    fun classifyDeparture_shortSongLines() {
        assertEquals(10_000L, skipLineMs(20_000))
        assertEquals(18_000L, nearEndMs(20_000))
        assertEquals(ListenOutcome.Skipped, classifyDeparture(9_999, 20_000, auto = false))
        assertEquals(ListenOutcome.Played, classifyDeparture(10_000, 20_000, auto = false))
        assertEquals(ListenOutcome.Completed, classifyDeparture(18_000, 20_000, auto = false))
        assertEquals(30_000L, skipLineMs(600_000))
        assertEquals(595_000L, nearEndMs(600_000))
    }

    // --- Recording ---------------------------------------------------------------

    @Test
    fun recordListen_ignoresTinyListens() {
        val stats = recordListen(ListeningStats(), 1, 100, 500, 180_000, auto = false)
        assertTrue(stats.isEmpty)
    }

    @Test
    fun recordListen_partialPlaySavesPosition() {
        val stats = recordListen(ListeningStats(), 7, 1_000, 60_000, 180_000)
        val stat = stats.tracks.getValue(7)
        assertEquals(1, stat.plays)
        assertEquals(0, stat.completions)
        assertEquals(0, stat.skips)
        assertEquals(60_000L, stat.listenedMs)
        assertEquals(1_000L, stat.lastPlayedAtSec)
        assertEquals(60_000L, stat.lastPositionMs)
        assertEquals(1, stats.events.size)
        assertEquals(ListenOutcome.Played, stats.events[0].outcome)
        assertEquals(60_000L, stats.events[0].listenedMs)
    }

    @Test
    fun recordListen_nearEndIsCompleteAndClearsPosition() {
        val stats = recordListen(ListeningStats(), 7, 1_000, 176_000, 180_000)
        val stat = stats.tracks.getValue(7)
        assertEquals(1, stat.plays)
        assertEquals(1, stat.completions)
        assertEquals(0L, stat.lastPositionMs)
        assertEquals(ListenOutcome.Completed, stats.events[0].outcome)
    }

    @Test
    fun recordListen_autoEndIsComplete() {
        val stats = recordListen(ListeningStats(), 7, 1_000, 5_000, 180_000, auto = true)
        val stat = stats.tracks.getValue(7)
        assertEquals(1, stat.plays)
        assertEquals(1, stat.completions)
        assertEquals(0L, stat.lastPositionMs)
        assertEquals(ListenOutcome.Completed, stats.events[0].outcome)
        assertEquals(5_000L, stats.events[0].listenedMs)
    }

    @Test
    fun recordListen_skipDoesNotCountAsPlay() {
        val stats = recordListen(ListeningStats(), 7, 1_000, 10_000, 180_000)
        val stat = stats.tracks.getValue(7)
        assertEquals(0, stat.plays)
        assertEquals(1, stat.skips)
        assertEquals(0, stat.completions)
        assertEquals(10_000L, stat.listenedMs)
        assertEquals(0L, stat.lastPlayedAtSec)
        assertEquals(0L, stat.lastPositionMs)
        assertEquals(ListenOutcome.Skipped, stats.events[0].outcome)
    }

    @Test
    fun recordListen_addsUpAcrossListens() {
        var stats = recordListen(ListeningStats(), 7, 1_000, 60_000, 180_000)
        stats = recordListen(stats, 7, 2_000, 176_000, 180_000)
        val stat = stats.tracks.getValue(7)
        assertEquals(2, stat.plays)
        assertEquals(1, stat.completions)
        assertEquals(236_000L, stat.listenedMs)
        assertEquals(2_000L, stat.lastPlayedAtSec)
        assertEquals(0L, stat.lastPositionMs)
        assertEquals(2, stats.events.size)
    }

    @Test
    fun recordListen_skipClearsResumePositionButKeepsLastPlay() {
        var stats = recordListen(ListeningStats(), 7, 1_000, 60_000, 180_000)
        stats = recordListen(stats, 7, 2_000, 5_000, 180_000)
        val stat = stats.tracks.getValue(7)
        assertEquals(1, stat.plays)
        assertEquals(1, stat.skips)
        assertEquals(65_000L, stat.listenedMs)
        assertEquals(1_000L, stat.lastPlayedAtSec)
        assertEquals(0L, stat.lastPositionMs)
    }

    @Test
    fun recordListen_keepsOnlyNewestEvents() {
        var stats = ListeningStats()
        for (i in 1..MAX_LISTEN_EVENTS + 10) {
            stats = stats.skip(1, atSec = i.toLong())
        }
        assertEquals(MAX_LISTEN_EVENTS, stats.events.size)
        assertEquals(11L, stats.events.first().atSec)
        assertEquals((MAX_LISTEN_EVENTS + 10).toLong(), stats.events.last().atSec)
        assertEquals(MAX_LISTEN_EVENTS + 10, stats.tracks.getValue(1).skips)
    }

    // --- Continue listening and recently played ----------------------------------

    @Test
    fun continueListening_picksTheLatestLeftPartWay() {
        val tracks = listOf(track(1, durationMs = 180_000), track(2, durationMs = 200_000))
        var stats = ListeningStats()
        stats = stats.partial(1, 1_000, 60_000, 180_000)
        stats = stats.partial(2, 2_000, 90_000, 200_000)
        val resume = continueListening(stats, tracks)!!
        assertEquals(2L, resume.track.id)
        assertEquals(90_000L, resume.positionMs)
    }

    @Test
    fun continueListening_skipsSongsLeftTooNearTheEnd() {
        val tracks = listOf(track(1, durationMs = 180_000), track(2, durationMs = 600_000))
        var stats = ListeningStats()
        stats = stats.partial(1, 1_000, 60_000, 180_000)
        // 592 s of 600 s is a partial play (before 595 s) but within 10 s of the end.
        stats = stats.partial(2, 2_000, 592_000, 600_000)
        val resume = continueListening(stats, tracks)!!
        assertEquals(1L, resume.track.id)
        assertEquals(60_000L, resume.positionMs)
    }

    @Test
    fun continueListening_ignoresShortListensAndMissingSongs() {
        var stats = ListeningStats()
        stats = stats.partial(1, 1_000, 5_000, 180_000)
        assertNull(continueListening(stats, listOf(track(1))))
        var other = ListeningStats()
        other = other.partial(99, 1_000, 60_000, 180_000)
        assertNull(continueListening(other, listOf(track(1))))
        assertNull(continueListening(ListeningStats(), listOf(track(1))))
    }

    @Test
    fun recentlyPlayed_newestPlayedFirstAndSkipsLeftOut() {
        val tracks = listOf(track(1), track(2), track(3), track(4))
        var stats = ListeningStats()
        stats = stats.partial(1, 1_000, 60_000)
        stats = stats.partial(2, 2_000, 60_000)
        stats = stats.partial(2, 2_500, 60_000)
        stats = stats.partial(4, 2_000, 60_000)
        stats = stats.skip(3, 3_000)
        assertEquals(listOf(2L, 4L, 1L), recentlyPlayed(stats, tracks).map { it.id })
        assertEquals(listOf(2L, 4L), recentlyPlayed(stats, tracks, limit = 2).map { it.id })
        assertEquals(emptyList<Long>(), recentlyPlayed(stats, tracks, limit = 0).map { it.id })
    }

    // --- Smart Mix ---------------------------------------------------------------

    @Test
    fun smartMixScore_weighsPlaysLikesRecencyAndSkips() {
        assertEquals(0, smartMixScore(null, liked = false, nowSec = 1_000_000))
        assertEquals(4, smartMixScore(null, liked = true, nowSec = 1_000_000))
        val now = 5_000_000L
        val stat = TrackStat(trackId = 1, plays = 2, skips = 1, completions = 1, lastPlayedAtSec = 4_990_000)
        // 6 + 2 + 0 - 2 + 2 recent = 8
        assertEquals(8, smartMixScore(stat, liked = false, nowSec = now))
        assertEquals(12, smartMixScore(stat, liked = true, nowSec = now))
        val old = stat.copy(lastPlayedAtSec = 100)
        assertEquals(6, smartMixScore(old, liked = false, nowSec = now))
    }

    @Test
    fun smartMix_prefersTopSongsThenLikesThenNewSongs() {
        val now = 1_000_000L
        val tracks = listOf(
            track(1, "Top", artist = "A", dateAddedSec = 100),
            track(2, "Liked", artist = "B", dateAddedSec = 200),
            track(3, "New", artist = "C", dateAddedSec = 5_000),
            track(4, "Disliked", artist = "D", dateAddedSec = 9_000),
        )
        var stats = ListeningStats()
        stats = stats.partial(1, now - 10_000, 60_000)
        stats = stats.partial(1, now - 9_000, 60_000)
        stats = stats.partial(1, now - 8_000, 60_000)
        stats = stats.skip(4, now - 7_000)
        stats = stats.skip(4, now - 6_000)
        stats = stats.skip(4, now - 5_000)
        val mix = smartMix(tracks, stats, likedIds = setOf(2L), nowSec = now, limit = 3)
        assertEquals(listOf(1L, 2L, 3L), mix.map { it.id })
    }

    @Test
    fun smartMix_spreadsArtists() {
        val same = "Same"
        val a = track(1, "A", artist = same, dateAddedSec = 3_000)
        val b = track(2, "B", artist = same, dateAddedSec = 2_000)
        val c = track(3, "C", artist = same, dateAddedSec = 1_000)
        val d = track(4, "D", artist = "Other", dateAddedSec = 500)
        val mix = smartMix(listOf(a, b, c, d), ListeningStats(), emptySet(), nowSec = 1_000, limit = 4)
        // The newest songs come first, then the first song by another artist is moved up.
        assertEquals(listOf(1L, 4L, 2L, 3L), mix.map { it.id })
        assertEquals(listOf(4L, 1L, 2L, 3L), spreadByArtist(listOf(d, a, b, c)).map { it.id })
    }

    @Test
    fun smartMix_handlesEmptyAndLimits() {
        val tracks = listOf(track(1, dateAddedSec = 2_000), track(2, dateAddedSec = 1_000))
        assertTrue(smartMix(tracks, ListeningStats(), emptySet(), 1_000, limit = 0).isEmpty())
        assertTrue(smartMix(emptyList(), ListeningStats(), emptySet(), 1_000).isEmpty())
        // With no history, the newest song comes first.
        assertEquals(listOf(1L), smartMix(tracks, ListeningStats(), emptySet(), 1_000, limit = 1).map { it.id })
        assertEquals(listOf(1L, 2L), smartMix(tracks, ListeningStats(), emptySet(), 1_000, limit = 10).map { it.id })
        assertEquals(listOf(1L, 2L), smartMix(tracks.reversed(), ListeningStats(), emptySet(), 1_000, limit = 10).map { it.id })
    }

    // --- Top lists and period stats ----------------------------------------------

    @Test
    fun topSongs_ordersByPlaysAndFiltersByTime() {
        val tracks = sampleTracks()
        val stats = sampleStats()
        val all = topSongs(stats, tracks, 0L, 10_000L, limit = 10)
        assertEquals(listOf(1L, 4L, 2L, 3L), all.map { it.track.id })
        assertEquals(2, all[0].plays)
        assertEquals(360_000L, all[0].listenedMs)
        assertTrue(all.none { it.track.id == 5L })
        assertEquals(4, topSongs(stats, tracks, 0L, 10_000L, limit = 4).size)
        assertEquals(2, topSongs(stats, tracks, 0L, 10_000L, limit = 2).size)

        // From 1_200 to 1_499 only Bravo, Charlie and Delta ended once each; a tie sorts by title.
        val early = topSongs(stats, tracks, 1_200L, 1_500L, limit = 10)
        assertEquals(listOf(2L, 3L, 4L), early.map { it.track.id })
        assertEquals(1, early[0].plays)
        assertEquals(180_000L, early[0].listenedMs)
    }

    @Test
    fun topArtistsAlbumsGenres_groupAndSort() {
        val tracks = sampleTracks()
        val stats = sampleStats()
        val artists = topArtists(stats, tracks, 0L, 10_000L)
        assertEquals(listOf("A", "B", "Unknown artist"), artists.map { it.name })
        assertEquals(3, artists[0].plays)
        assertEquals(540_000L, artists[0].listenedMs)
        assertEquals(2, artists[1].plays)
        assertEquals(1, artists[2].plays)

        val albums = topAlbums(stats, tracks, 0L, 10_000L)
        assertEquals(listOf("Alb1", "Alb2", "Unknown album"), albums.map { it.name })
        assertEquals(4, albums[0].plays)
        assertEquals(720_000L, albums[0].listenedMs)

        val genres = topGenres(stats, tracks, 0L, 10_000L)
        assertEquals(listOf("Rock", "Jazz"), genres.map { it.name })
        assertEquals(4, genres[0].plays)
        assertEquals(720_000L, genres[0].listenedMs)
        assertEquals(1, topGenres(stats, tracks, 0L, 10_000L, limit = 1).size)
    }

    @Test
    fun periodStats_totalsAndReplayMix() {
        val tracks = sampleTracks()
        val stats = sampleStats()
        val summary = periodStats(stats, tracks, 0L, 10_000L)
        assertEquals(1_085_000L, summary.listenedMs)
        assertEquals(18L, summary.minutes)
        assertEquals(6, summary.plays)
        assertEquals(6, summary.completions)
        assertEquals(1, summary.skips)
        assertEquals(4, summary.uniqueSongs)
        assertFalse(summary.isEmpty)
        assertEquals(listOf(1L, 4L, 2L, 3L), summary.replayMix.map { it.id })
        assertEquals(listOf("A", "B", "Unknown artist"), summary.topArtists.map { it.name })
        assertEquals(listOf("Alb1", "Alb2", "Unknown album"), summary.topAlbums.map { it.name })
        assertEquals(listOf("Rock", "Jazz"), summary.topGenres.map { it.name })

        val small = periodStats(stats, tracks, 0L, 10_000L, limit = 2)
        assertEquals(listOf(1L, 4L), small.replayMix.map { it.id })
    }

    @Test
    fun periodStats_emptyPeriod() {
        val summary = periodStats(sampleStats(), sampleTracks(), 50_000L, 60_000L)
        assertTrue(summary.isEmpty)
        assertEquals(0L, summary.minutes)
        assertTrue(summary.replayMix.isEmpty())
        assertTrue(summary.topSongs.isEmpty())
        assertTrue(summary.topArtists.isEmpty())
        assertTrue(summary.topAlbums.isEmpty())
        assertTrue(summary.topGenres.isEmpty())
    }

    // --- Recaps ------------------------------------------------------------------

    @Test
    fun recapPeriod_rangeAndLabels() {
        val month = RecapPeriod.ofMonth(2026, 12)
        assertEquals(LocalDate.of(2026, 12, 1).atStartOfDay(utc).toEpochSecond(), month.fromSec(utc))
        assertEquals(LocalDate.of(2027, 1, 1).atStartOfDay(utc).toEpochSecond(), month.toSec(utc))
        assertEquals(month.toSec(utc) - 1L, month.range(utc).last)
        assertEquals("December 2026", month.label())
        assertEquals("Your December 2026", recapHeading(month))
        assertEquals("Monthly Recap", recapKindLabel(month))

        val year = RecapPeriod.ofYear(2026)
        assertEquals(LocalDate.of(2026, 1, 1).atStartOfDay(utc).toEpochSecond(), year.fromSec(utc))
        assertEquals(LocalDate.of(2027, 1, 1).atStartOfDay(utc).toEpochSecond(), year.toSec(utc))
        assertEquals("2026", year.label())
        assertEquals("Your 2026 in music", recapHeading(year))
        assertEquals("Yearly Recap", recapKindLabel(year))
        assertEquals(12, month.month)
        assertEquals(RecapKind.Month, month.kind)
        assertEquals(RecapKind.Year, year.kind)
        assertEquals(12, RecapPeriod.ofMonth(2026, 15).month)
        assertEquals(1, RecapPeriod.ofMonth(2026, 0).month)
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int = 0): Long =
        LocalDate.of(year, month, day).atStartOfDay(utc).toEpochSecond() + hour * 3600L

    @Test
    fun recapMonthsAndYears_listNewestFirst() {
        var stats = ListeningStats()
        stats = stats.complete(1, at(2026, 12, 10, 12))
        stats = stats.complete(1, at(2026, 12, 1, 0))
        stats = stats.complete(2, at(2026, 11, 15, 0))
        stats = stats.complete(3, at(2025, 6, 1, 0))

        assertEquals(
            listOf(RecapPeriod.ofMonth(2026, 12), RecapPeriod.ofMonth(2026, 11), RecapPeriod.ofMonth(2025, 6)),
            recapMonths(stats, utc),
        )
        assertEquals(listOf(RecapPeriod.ofYear(2026), RecapPeriod.ofYear(2025)), recapYears(stats, utc))
        assertEquals(5, recapPeriods(stats, utc).size)
        assertEquals(listOf(RecapPeriod.ofMonth(2026, 12)), recapMonths(stats, utc, limit = 1))
        assertEquals(listOf(RecapPeriod.ofYear(2026)), recapYears(stats, utc, limit = 1))
        assertTrue(recapMonths(ListeningStats(), utc).isEmpty())
        assertTrue(recapYears(ListeningStats(), utc).isEmpty())
        assertTrue(recapPeriods(ListeningStats(), utc).isEmpty())
    }

    @Test
    fun recapPeriod_filtersEventsAndBuildsReplayMix() {
        val tracks = sampleTracks()
        var stats = ListeningStats()
        // November: Bravo twice. December: Alpha four times, Echo once.
        stats = stats.complete(2, at(2026, 11, 5))
        stats = stats.complete(2, at(2026, 11, 6))
        stats = stats.complete(1, at(2026, 12, 1))
        stats = stats.complete(1, at(2026, 12, 2))
        stats = stats.complete(1, at(2026, 12, 3))
        stats = stats.complete(1, at(2026, 12, 4))
        stats = stats.complete(5, at(2026, 12, 5))

        val december = RecapPeriod.ofMonth(2026, 12)
        val dec = periodStats(stats, tracks, december.fromSec(utc), december.toSec(utc), limit = 25)
        assertEquals(5, dec.plays)
        assertEquals(5, dec.completions)
        assertEquals(0, dec.skips)
        assertEquals(2, dec.uniqueSongs)
        assertEquals(listOf(1L, 5L), dec.replayMix.map { it.id })
        assertEquals("A", dec.topArtists.first().name)
        assertEquals(4, dec.topArtists.first().plays)

        val nov = RecapPeriod.ofMonth(2026, 11)
        val november = periodStats(stats, tracks, nov.fromSec(utc), nov.toSec(utc))
        assertEquals(listOf(2L), november.replayMix.map { it.id })

        val year = RecapPeriod.ofYear(2026)
        val all2026 = periodStats(stats, tracks, year.fromSec(utc), year.toSec(utc))
        assertEquals(7, all2026.plays)
        assertEquals(listOf(1L, 2L, 5L), all2026.replayMix.map { it.id })

        val empty = RecapPeriod.ofYear(2024)
        assertTrue(periodStats(stats, tracks, empty.fromSec(utc), empty.toSec(utc)).isEmpty)
    }

    // --- Saved text and labels ---------------------------------------------------

    @Test
    fun encodeDecode_roundTrip() {
        val stats = sampleStats()
        assertEquals(stats, decodeListeningStats(encodeListeningStats(stats)))
        assertEquals(ListeningStats(), decodeListeningStats(encodeListeningStats(ListeningStats())))
        assertEquals(ListeningStats(), decodeListeningStats(null))
        assertEquals(ListeningStats(), decodeListeningStats(""))
        assertEquals(ListeningStats(), decodeListeningStats("garbage\nmore garbage"))
    }

    @Test
    fun decode_skipsBadLinesAndCapsEvents() {
        val text = buildString {
            append("v1\n")
            append("X|1|2\n")
            append("T|a|b\n")
            append("E|1|2|3|Z\n")
            append("T|7|2|1|1|60000|1000|0\n")
            append("E|7|notanumber|5000|P\n")
            append("E|7|2000|60000|P\n")
        }
        val stats = decodeListeningStats(text)
        val stat = stats.tracks.getValue(7)
        assertEquals(2, stat.plays)
        assertEquals(1, stat.skips)
        assertEquals(1, stat.completions)
        assertEquals(60_000L, stat.listenedMs)
        assertEquals(1_000L, stat.lastPlayedAtSec)
        assertEquals(1, stats.events.size)
        assertEquals(ListenOutcome.Played, stats.events[0].outcome)
        assertEquals(2_000L, stats.events[0].atSec)

        val many = (1..MAX_LISTEN_EVENTS + 100).joinToString("\n") { "E|1|$it|1000|P" }
        val capped = decodeListeningStats(many)
        assertEquals(MAX_LISTEN_EVENTS, capped.events.size)
        assertEquals(101L, capped.events.first().atSec)
    }

    @Test
    fun formatHelpers() {
        assertEquals("0 min", formatListeningMinutes(0))
        assertEquals("45 min", formatListeningMinutes(45))
        assertEquals("1 h", formatListeningMinutes(60))
        assertEquals("2 h 5 min", formatListeningMinutes(125))
        assertEquals("0 min", formatListeningMinutes(-3))
        assertEquals("0 plays", playsLabel(0))
        assertEquals("1 play", playsLabel(1))
        assertEquals("3 plays", playsLabel(3))
        assertEquals("1 skip", skipsLabel(1))
        assertEquals("5 skips", skipsLabel(5))
        assertEquals("1 song", songsLabel(1))
        assertEquals("4 songs", songsLabel(4))
    }
}
