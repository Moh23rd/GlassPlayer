package app.phonokeep.player

import app.phonokeep.player.data.Track
import app.phonokeep.player.stats.ListenOutcome
import app.phonokeep.player.stats.ListeningStats
import app.phonokeep.player.stats.MAX_LISTEN_EVENTS
import app.phonokeep.player.stats.TrackStat
import app.phonokeep.player.stats.classifyDeparture
import app.phonokeep.player.stats.decodeListeningStats
import app.phonokeep.player.stats.encodeListeningStats
import app.phonokeep.player.stats.nearEndMs
import app.phonokeep.player.stats.playsLabel
import app.phonokeep.player.stats.recentlyPlayed
import app.phonokeep.player.stats.recordListen
import app.phonokeep.player.stats.skipLineMs
import app.phonokeep.player.stats.smartMix
import app.phonokeep.player.stats.smartMixScore
import app.phonokeep.player.stats.songsLabel
import app.phonokeep.player.stats.spreadByArtist
import app.phonokeep.player.stats.topSongs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningLogicTest {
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

    // --- Recently played --------------------------------------------------------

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

    // --- Top songs ----------------------------------------------------------------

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
        assertEquals("0 plays", playsLabel(0))
        assertEquals("1 play", playsLabel(1))
        assertEquals("3 plays", playsLabel(3))
        assertEquals("1 song", songsLabel(1))
        assertEquals("4 songs", songsLabel(4))
    }
}
