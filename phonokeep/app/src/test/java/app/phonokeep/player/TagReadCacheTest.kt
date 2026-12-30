package app.phonokeep.player

import app.phonokeep.player.data.Track
import app.phonokeep.player.library.CachedTagReads
import app.phonokeep.player.library.ReplayGainTags
import app.phonokeep.player.library.applyCachedTagReads
import app.phonokeep.player.library.decodeTagReads
import app.phonokeep.player.library.encodeTagReads
import app.phonokeep.player.library.isTagReadsCurrent
import app.phonokeep.player.library.tagReadsFor
import app.phonokeep.player.library.withCachedTagReads
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests for the saved tempo and ReplayGain tag reads behind TagReadStore. */
class TagReadCacheTest {
    private fun track(
        id: Long = 7L,
        size: Long = 4_000_000L,
        modified: Long = 1_700_000_000L,
    ) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = "Song",
        artist = "Artist",
        album = "Album",
        durationMs = 180_000L,
        dateAddedSec = 1_600_000_000L,
        sizeBytes = size,
        fileModifiedSec = modified,
    )

    @Test
    fun cacheEntriesSurviveEncoding() {
        val entries = mapOf(
            3L to CachedTagReads(
                sizeBytes = 512L,
                modifiedSec = 99L,
                bpm = 128.5,
                rgTrackGainDb = -6.5,
                rgAlbumGainDb = -5.0,
                rgTrackPeak = 0.97,
                rgAlbumPeak = 1.02,
            ),
            9L to CachedTagReads(sizeBytes = 2048L, modifiedSec = 101L),
            15L to CachedTagReads(sizeBytes = 10L, modifiedSec = 20L, bpm = 95.0, rgTrackGainDb = 1.5),
        )
        val text = encodeTagReads(entries)
        assertEquals(entries, decodeTagReads(text))
        assertEquals(text, encodeTagReads(decodeTagReads(text)))
        // The ids are sorted, so the text does not depend on the map order.
        assertEquals(text, encodeTagReads(entries.entries.reversed().associate { it.key to it.value }))
    }

    @Test
    fun badCacheLinesAreSkipped() {
        val text = "1,100,200,120.0,,,,\n" +
            "broken line\n" +
            "2,100,200,fast,,,,\n" +
            "3,100,200,120.0,loud,,,\n" +
            "4,100,200,120.0,-6.5,,1.0,\n" +
            "5,100,200,120.0,NaN,,,\n" +
            "6,100,200,-5.0,,,,\n" +
            "7,100,200,120.0,,,\n" +
            "8,100,200,0.0,,,,\n"
        val decoded = decodeTagReads(text)
        assertEquals(setOf(1L, 4L, 8L), decoded.keys)
        assertEquals(120.0, decoded.getValue(1L).bpm, 0.0)
        assertNull(decoded.getValue(1L).rgTrackGainDb)
        assertEquals(-6.5, decoded.getValue(4L).rgTrackGainDb!!, 0.0)
        assertNull(decoded.getValue(4L).rgAlbumGainDb)
        assertEquals(1.0, decoded.getValue(4L).rgTrackPeak!!, 0.0)
        assertNull(decoded.getValue(4L).rgAlbumPeak)
        assertEquals(0.0, decoded.getValue(8L).bpm, 0.0)
        assertTrue(decodeTagReads(null).isEmpty())
        assertTrue(decodeTagReads("  ").isEmpty())
        assertTrue(decodeTagReads("junk").isEmpty())
    }

    @Test
    fun aSavedReadIsReusedOnlyWhileTheFileMatches() {
        val song = track(size = 5000L, modified = 1_700_000_100L)
        val saved = CachedTagReads(sizeBytes = 5000L, modifiedSec = 1_700_000_100L, bpm = 120.0)
        assertTrue(isTagReadsCurrent(song, saved))
        assertFalse(isTagReadsCurrent(track(size = 5001L, modified = 1_700_000_100L), saved))
        assertFalse(isTagReadsCurrent(track(size = 5000L, modified = 1_700_000_101L), saved))
        // A zero on either side counts as unknown, the same rule the loudness store uses.
        assertTrue(isTagReadsCurrent(track(size = 0L, modified = 0L), saved))
        assertTrue(isTagReadsCurrent(song, CachedTagReads(sizeBytes = 0L, modifiedSec = 0L)))
    }

    @Test
    fun cachedValuesAreCopiedOntoTheSong() {
        val rg = ReplayGainTags(trackGainDb = -7.25, albumGainDb = -6.0, trackPeak = 0.98, albumPeak = 1.01)
        val saved = tagReadsFor(track(), bpm = 124.0, rg = rg)
        assertEquals(4_000_000L, saved.sizeBytes)
        assertEquals(1_700_000_000L, saved.modifiedSec)
        val withTags = track().withCachedTagReads(saved)
        assertEquals(124.0, withTags.bpm, 0.0)
        assertEquals(-7.25, withTags.rgTrackGainDb!!, 0.0)
        assertEquals(-6.0, withTags.rgAlbumGainDb!!, 0.0)
        assertEquals(0.98, withTags.rgTrackPeak!!, 0.0)
        assertEquals(1.01, withTags.rgAlbumPeak!!, 0.0)
        assertEquals(
            track().copy(
                bpm = 124.0,
                rgTrackGainDb = -7.25,
                rgAlbumGainDb = -6.0,
                rgTrackPeak = 0.98,
                rgAlbumPeak = 1.01,
            ),
            withTags,
        )
    }

    @Test
    fun savedReadsAreReusedAndChangedSongsAreReadAgain() {
        val kept = track(id = 1L, size = 1000L, modified = 50L)
        val resized = track(id = 2L, size = 1001L, modified = 50L)
        val touched = track(id = 3L, size = 1000L, modified = 51L)
        val added = track(id = 4L, size = 1000L, modified = 50L)
        val saved = mapOf(
            1L to CachedTagReads(1000L, 50L, bpm = 120.0),
            2L to CachedTagReads(1000L, 50L, bpm = 120.0),
            3L to CachedTagReads(1000L, 50L, bpm = 120.0),
            9L to CachedTagReads(1000L, 50L, bpm = 120.0),
        )
        val readIds = mutableListOf<Long>()
        val result = applyCachedTagReads(listOf(kept, resized, touched, added), saved) { song ->
            readIds += song.id
            CachedTagReads(song.sizeBytes, song.fileModifiedSec, bpm = 100.0 + song.id)
        }
        assertEquals(listOf(2L, 3L, 4L), readIds)
        assertEquals(120.0, result.tracks[0].bpm, 0.0)
        assertEquals(102.0, result.tracks[1].bpm, 0.0)
        assertEquals(103.0, result.tracks[2].bpm, 0.0)
        assertEquals(104.0, result.tracks[3].bpm, 0.0)
        // The removed song 9 is not saved again, and the changed song 3 keeps its new facts.
        assertEquals(setOf(1L, 2L, 3L, 4L), result.entries.keys)
        assertEquals(51L, result.entries.getValue(3L).modifiedSec)
        assertEquals(1001L, result.entries.getValue(2L).sizeBytes)
    }

    @Test
    fun aFailedReadIsNotSavedAndIsTriedAgainNextTime() {
        val song = track(id = 5L, size = 1000L, modified = 50L)
        val first = applyCachedTagReads(listOf(song), emptyMap()) { null }
        assertTrue(first.entries.isEmpty())
        assertEquals(0.0, first.tracks[0].bpm, 0.0)
        assertNull(first.tracks[0].rgTrackGainDb)
        val retry = applyCachedTagReads(first.tracks, first.entries) { track ->
            CachedTagReads(track.sizeBytes, track.fileModifiedSec, bpm = 128.0)
        }
        assertEquals(128.0, retry.tracks[0].bpm, 0.0)
        assertEquals(setOf(5L), retry.entries.keys)
    }

    @Test
    fun aMissingTempoIsSavedAsUnknown() {
        val noTempo = tagReadsFor(track(), bpm = 0.0, rg = ReplayGainTags())
        assertEquals(0.0, noTempo.bpm, 0.0)
        assertNull(noTempo.rgTrackGainDb)
        assertNull(noTempo.rgAlbumGainDb)
        assertNull(noTempo.rgTrackPeak)
        assertNull(noTempo.rgAlbumPeak)
        val badTempo = tagReadsFor(track(), bpm = Double.NaN, rg = ReplayGainTags())
        assertEquals(0.0, badTempo.bpm, 0.0)
        assertEquals(noTempo, decodeTagReads(encodeTagReads(mapOf(1L to noTempo))).getValue(1L))
    }
}
