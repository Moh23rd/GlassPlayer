package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.SortOrder
import dev.moh23rd.glassplayer.library.filterTracks
import dev.moh23rd.glassplayer.library.formatTime
import dev.moh23rd.glassplayer.library.sortTracks
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryLogicTest {
    private fun track(
        id: Long,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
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
    )

    private val songs = listOf(
        track(1, "Zebra", artist = "Beta Band", album = "Aqua", dateAddedSec = 300),
        track(2, "apple", artist = "Alpha Act", album = "Zoology", dateAddedSec = 100),
        track(3, "Mango", artist = "gamma", album = "Sunset", dateAddedSec = 200),
    )

    // --- formatTime ---------------------------------------------------------

    @Test
    fun formatTime_belowOneMinute() {
        assertEquals("0:00", formatTime(0))
        assertEquals("0:07", formatTime(7_000))
        assertEquals("0:59", formatTime(59_999))
    }

    @Test
    fun formatTime_minutesAndSeconds() {
        assertEquals("1:00", formatTime(60_000))
        assertEquals("1:05", formatTime(65_000))
        assertEquals("59:59", formatTime(3_599_000))
    }

    @Test
    fun formatTime_hours() {
        assertEquals("1:00:00", formatTime(3_600_000))
        assertEquals("1:01:05", formatTime(3_665_000))
        assertEquals("12:00:00", formatTime(43_200_000))
    }

    @Test
    fun formatTime_negativeShowsZero() {
        assertEquals("0:00", formatTime(-1))
        assertEquals("0:00", formatTime(-90_000))
    }

    // --- filterTracks -------------------------------------------------------

    @Test
    fun filter_blankQueryKeepsEverySong() {
        assertEquals(songs, filterTracks(songs, ""))
        assertEquals(songs, filterTracks(songs, "   "))
    }

    @Test
    fun filter_matchesTitleIgnoringCase() {
        assertEquals(listOf("apple"), filterTracks(songs, "APP").map { it.title })
        assertEquals(listOf("Zebra"), filterTracks(songs, " zeb ").map { it.title })
    }

    @Test
    fun filter_matchesArtistAndAlbum() {
        assertEquals(listOf("Mango"), filterTracks(songs, "gamma").map { it.title })
        assertEquals(listOf("Zebra"), filterTracks(songs, "aqua").map { it.title })
    }

    @Test
    fun filter_noMatchGivesEmptyList() {
        assertEquals(emptyList<Track>(), filterTracks(songs, "nothing here"))
    }

    // --- sortTracks ---------------------------------------------------------

    @Test
    fun sort_titleIgnoresCase() {
        assertEquals(listOf("apple", "Mango", "Zebra"), sortTracks(songs, SortOrder.Title).map { it.title })
    }

    @Test
    fun sort_artistIgnoresCase() {
        assertEquals(listOf("Alpha Act", "Beta Band", "gamma"), sortTracks(songs, SortOrder.Artist).map { it.artist })
    }

    @Test
    fun sort_recentPutsNewestFirst() {
        assertEquals(listOf(1L, 3L, 2L), sortTracks(songs, SortOrder.Recent).map { it.id })
    }

    @Test
    fun sort_doesNotChangeTheInputList() {
        val original = songs.toList()
        sortTracks(songs, SortOrder.Recent)
        assertEquals(original, songs)
    }
}
