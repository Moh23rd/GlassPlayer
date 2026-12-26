package app.nacre.player

import app.nacre.player.data.Track
import app.nacre.player.library.ArtistParsing
import app.nacre.player.library.LibraryFilter
import app.nacre.player.library.applyLibraryFilters
import app.nacre.player.playback.bs1770ChannelWeights
import app.nacre.player.playback.crossfadeProgress
import app.nacre.player.stats.ListeningStats
import app.nacre.player.stats.TrackStat
import app.nacre.player.stats.allTimeStats
import app.nacre.player.stats.recordListen
import app.nacre.player.system.playMusicTileState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression tests for bugs found in the full-app audit. */
class AuditRegressionTest {
    private fun track(
        id: Long,
        title: String = "Song $id",
        artist: String = "Artist $id",
        album: String = "Album $id",
        durationMs: Long = 200_000L,
    ) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        dateAddedSec = 1_000L,
    )

    @Test
    fun crossfadeProgress_followsOutgoingMediaPosition() {
        assertEquals(0f, crossfadeProgress(90_000L, 100_000L, 90_000L), 0.0001f)
        assertEquals(0.25f, crossfadeProgress(90_000L, 100_000L, 92_500L), 0.0001f)
        assertEquals(0.5f, crossfadeProgress(90_000L, 100_000L, 95_000L), 0.0001f)
        assertEquals(1f, crossfadeProgress(90_000L, 100_000L, 120_000L), 0.0001f)
        assertEquals(0f, crossfadeProgress(90_000L, 100_000L, 10_000L), 0.0001f)
        assertEquals(1f, crossfadeProgress(100_000L, 100_000L, 50_000L), 0.0001f)
    }

    @Test
    fun recordListen_partialPlaySavesTheRealPosition() {
        // A listener who seeks ahead and leaves after 60 s heard should resume at 120 s, not 60 s.
        val stats = recordListen(
            stats = ListeningStats(),
            trackId = 1L,
            atSec = 100L,
            listenedMs = 60_000L,
            durationMs = 180_000L,
            auto = false,
            positionMs = 120_000L,
        )
        assertEquals(120_000L, stats.tracks.getValue(1L).lastPositionMs)
        // Without an explicit position the old behaviour stays: the time heard is saved.
        val old = recordListen(ListeningStats(), 1L, 100L, 60_000L, 180_000L)
        assertEquals(60_000L, old.tracks.getValue(1L).lastPositionMs)
    }

    @Test
    fun allTimeStats_keepsCountingAfterTheEventCap() {
        val song = track(1, title = "Evergreen")
        val stat = TrackStat(
            trackId = 1L,
            plays = 1_300,
            completions = 1_250,
            skips = 4,
            listenedMs = 260_000_000L,
        )
        val stats = ListeningStats(tracks = mapOf(1L to stat))
        val summary = allTimeStats(stats, listOf(song), limit = 10)
        assertEquals(1_300, summary.plays)
        assertEquals(1_250, summary.completions)
        assertEquals(4, summary.skips)
        assertEquals(1, summary.uniqueSongs)
        assertEquals(260_000_000L, summary.listenedMs)
        assertEquals(listOf("Evergreen"), summary.topSongs.map { it.track.title })
        assertTrue(allTimeStats(stats, listOf(song), limit = 0).topSongs.isEmpty())
        assertTrue(allTimeStats(ListeningStats(), listOf(song)).topSongs.isEmpty())
    }

    @Test
    fun playMusicTileState_endedTrackShowsPausedAndNotActive() {
        val ended = playMusicTileState(
            isPlaying = false,
            playWhenReady = false,
            hasQueue = true,
            hasLastQueue = true,
            ended = true,
        )
        assertEquals("Paused", ended.subtitle)
        assertFalse(ended.active)
        assertTrue(ended.available)
        // When a track is merely paused, the tile stays available and inactive as before.
        val paused = playMusicTileState(false, false, hasQueue = true, hasLastQueue = true)
        assertEquals("Paused", paused.subtitle)
        assertFalse(paused.active)
    }

    @Test
    fun bs1770Weights_ignoreLfeAndBoostSurroundChannels() {
        // 5.1 layout: FL, FR, FC, LFE, BL, BR.
        val mask = 0x4 or 0x8 or 0x10 or 0x20 or 0x40 or 0x80
        assertArrayEquals(
            doubleArrayOf(1.0, 1.0, 1.0, 0.0, 1.41, 1.41),
            bs1770ChannelWeights(mask, 6),
            1e-9,
        )
        assertArrayEquals(doubleArrayOf(1.0, 1.0), bs1770ChannelWeights(0, 2), 1e-9)
        // A mask whose channel count does not match falls back to the channel count's layout.
        assertArrayEquals(
            doubleArrayOf(1.0, 1.0, 1.0, 0.0, 1.41, 1.41),
            bs1770ChannelWeights(0x4, 6),
            1e-9,
        )
    }

    @Test
    fun libraryFilters_followArtistParsingAndAlbumGrouping() {
        val tracks = listOf(
            track(1, artist = "A; B"),
            track(2, artist = "A"),
            track(3, artist = "B"),
            track(4, artist = "C"),
        )
        val split = ArtistParsing(splitSeparators = true)
        // With splitting, A has 2 songs (t1, t2) and B has 2 (t1, t3); C has 1.
        assertEquals(
            listOf(1L, 2L, 3L),
            applyLibraryFilters(tracks, LibraryFilter(minArtistTracks = 2), split).map { it.id },
        )
        // Without splitting, each exact artist string has one song, so all are hidden.
        assertTrue(applyLibraryFilters(tracks, LibraryFilter(minArtistTracks = 2)).isEmpty())

        // Same album name by two artists stays apart when albumArtistGrouping is on.
        val albumTracks = listOf(
            track(10, artist = "A", album = "Shared"),
            track(11, artist = "B", album = "Shared"),
        )
        val grouped = ArtistParsing(albumArtistGrouping = true)
        assertEquals(
            listOf(10L, 11L),
            applyLibraryFilters(albumTracks, LibraryFilter(minAlbumTracks = 2)).map { it.id },
        )
        assertTrue(
            applyLibraryFilters(albumTracks, LibraryFilter(minAlbumTracks = 2), grouped).isEmpty(),
        )
    }
}
