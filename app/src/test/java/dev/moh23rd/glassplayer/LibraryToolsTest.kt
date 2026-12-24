package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.DuplicateGroup
import dev.moh23rd.glassplayer.library.LibraryFilter
import dev.moh23rd.glassplayer.library.applyLibraryFilters
import dev.moh23rd.glassplayer.library.artCacheLimitLabel
import dev.moh23rd.glassplayer.library.duplicateGroups
import dev.moh23rd.glassplayer.library.duplicateGroupsSummary
import dev.moh23rd.glassplayer.library.duplicatesToRemove
import dev.moh23rd.glassplayer.library.formatCacheSize
import dev.moh23rd.glassplayer.library.hiddenByFilterCount
import dev.moh23rd.glassplayer.library.libraryFilterSummary
import dev.moh23rd.glassplayer.library.minDurationLabel
import dev.moh23rd.glassplayer.library.minTracksLabel
import dev.moh23rd.glassplayer.library.normaliseTitleForDuplicate
import dev.moh23rd.glassplayer.library.sanitizeArtCacheLimitMb
import dev.moh23rd.glassplayer.library.sanitizeLibraryFilter
import dev.moh23rd.glassplayer.library.suggestedKeeper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryToolsTest {
    private fun track(
        id: Long,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
        durationMs: Long = 180_000L,
        sizeBytes: Long = 1_000L,
    ) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        dateAddedSec = 1_000L,
        sizeBytes = sizeBytes,
    )

    // --- Library filters -------------------------------------------------------

    @Test
    fun filterOff_keepsEverySong() {
        val tracks = listOf(track(1, "Short", durationMs = 5_000L), track(2, "Long"))
        val filter = LibraryFilter()
        assertFalse(filter.isActive)
        assertEquals(tracks, applyLibraryFilters(tracks, filter))
        assertEquals(0, hiddenByFilterCount(tracks, filter))
    }

    @Test
    fun minDuration_hidesSongsUnderTheLimit() {
        val tracks = listOf(
            track(1, "Too short", durationMs = 29_999L),
            track(2, "Just enough", durationMs = 30_000L),
            track(3, "Long", durationMs = 200_000L),
        )
        val kept = applyLibraryFilters(tracks, LibraryFilter(minDurationSec = 30))
        assertEquals(listOf(2L, 3L), kept.map { it.id })
        assertEquals(1, hiddenByFilterCount(tracks, LibraryFilter(minDurationSec = 30)))
    }

    @Test
    fun albumFilter_countsSongsLeftAfterTheDurationStep() {
        // Album A has three songs, but one is too short, so only two are left for the album count.
        val tracks = listOf(
            track(1, "A1", album = "Aqua", durationMs = 100_000L),
            track(2, "A2", album = "Aqua", durationMs = 100_000L),
            track(3, "A3", album = "Aqua", durationMs = 10_000L),
            track(4, "B1", album = "Beta", durationMs = 100_000L),
            track(5, "B2", album = "Beta", durationMs = 100_000L),
            track(6, "B3", album = "Beta", durationMs = 100_000L),
        )
        val filter = LibraryFilter(minDurationSec = 30, minAlbumTracks = 3)
        val kept = applyLibraryFilters(tracks, filter)
        assertEquals(listOf(4L, 5L, 6L), kept.map { it.id })
        assertEquals(3, hiddenByFilterCount(tracks, filter))
    }

    @Test
    fun artistFilter_countsSongsLeftAfterTheAlbumStep() {
        // Artist Y has two albums: one with two songs (kept) and one with one song (dropped),
        // so only two of Y's songs remain and the artist filter (3) drops them too.
        val tracks = listOf(
            track(1, "X1", artist = "X", album = "XA"),
            track(2, "X2", artist = "X", album = "XA"),
            track(3, "X3", artist = "X", album = "XA"),
            track(4, "X4", artist = "X", album = "XB"),
            track(5, "Y1", artist = "Y", album = "YC"),
            track(6, "Y2", artist = "Y", album = "YC"),
            track(7, "Y3", artist = "Y", album = "YD"),
        )
        val filter = LibraryFilter(minAlbumTracks = 2, minArtistTracks = 3)
        val kept = applyLibraryFilters(tracks, filter)
        assertEquals(listOf(1L, 2L, 3L), kept.map { it.id })
    }

    @Test
    fun artistFilter_ignoresCaseAndUsesUnknownArtistLabel() {
        val tracks = listOf(
            track(1, "One", artist = "Band", album = "A"),
            track(2, "Two", artist = "band", album = "B"),
            track(3, "Three", artist = "  ", album = "C"),
            track(4, "Four", artist = "", album = "D"),
        )
        val kept = applyLibraryFilters(tracks, LibraryFilter(minArtistTracks = 2))
        assertEquals(listOf(1L, 2L, 3L, 4L), kept.map { it.id }.sorted())
    }

    @Test
    fun sanitize_snapsEachValueToAnOfferedChoice() {
        assertEquals(LibraryFilter(30, 3, 5), sanitizeLibraryFilter(LibraryFilter(45, 4, 9)))
        assertEquals(LibraryFilter(0, 0, 0), sanitizeLibraryFilter(LibraryFilter(-5, 1, -1)))
        assertEquals(LibraryFilter(300, 5, 5), sanitizeLibraryFilter(LibraryFilter(600, 100, 100)))
        assertEquals(LibraryFilter(120, 3, 2), sanitizeLibraryFilter(LibraryFilter(120, 3, 2)))
    }

    @Test
    fun labels_andSummary_readClearly() {
        assertEquals("Off", minDurationLabel(0))
        assertEquals("30 s", minDurationLabel(30))
        assertEquals("1 min", minDurationLabel(60))
        assertEquals("5 min", minDurationLabel(300))
        assertEquals("Off", minTracksLabel(0))
        assertEquals("1 song", minTracksLabel(1))
        assertEquals("3 songs", minTracksLabel(3))
        assertEquals("Off", libraryFilterSummary(LibraryFilter()))
        assertEquals(
            "Hides songs under 1 min, albums with fewer than 2 songs, artists with fewer than 3 songs",
            libraryFilterSummary(LibraryFilter(60, 2, 3)),
        )
    }

    @Test
    fun applyFilters_keepsSongOrder() {
        val tracks = listOf(
            track(10, "Ten", album = "A", durationMs = 100_000L),
            track(5, "Five", album = "A", durationMs = 100_000L),
            track(7, "Seven", album = "B", durationMs = 100_000L),
        )
        val kept = applyLibraryFilters(tracks, LibraryFilter(minAlbumTracks = 2))
        assertEquals(listOf(10L, 5L), kept.map { it.id })
    }

    // --- Duplicate songs --------------------------------------------------------

    @Test
    fun normaliseTitle_ignoresCasePunctuationAndSpaces() {
        assertEquals("dont stop the music", normaliseTitleForDuplicate("  Don't Stop!  The Music "))
        assertEquals("song", normaliseTitleForDuplicate("SONG"))
        assertEquals("", normaliseTitleForDuplicate("  !!!  "))
    }

    @Test
    fun duplicates_sameTitleAndArtist_groupEvenWithDifferentLengths() {
        val tracks = listOf(
            track(1, "Night Drive", artist = "Neon", durationMs = 200_000L, sizeBytes = 4_000L),
            track(2, "night drive!", artist = "neon", durationMs = 320_000L, sizeBytes = 6_000L),
            track(3, "Other Song", artist = "Neon", durationMs = 200_000L),
        )
        val groups = duplicateGroups(tracks)
        assertEquals(1, groups.size)
        val group = groups.single()
        assertEquals("Same title and artist", group.reason)
        assertEquals("Night Drive", group.title)
        assertEquals(listOf(2L, 1L), group.tracks.map { it.id })
        assertEquals("night drive", group.key)
    }

    @Test
    fun duplicates_sameTitleAndCloseLength_groupDifferentArtists() {
        val within = listOf(
            track(1, "Echo", artist = "A", durationMs = 180_000L),
            track(2, "Echo", artist = "B", durationMs = 182_000L),
        )
        val group = duplicateGroups(within).single()
        assertEquals("Same title and close length", group.reason)
        assertEquals(listOf(1L, 2L), group.tracks.map { it.id })

        val tooFar = listOf(
            track(1, "Echo", artist = "A", durationMs = 180_000L),
            track(2, "Echo", artist = "B", durationMs = 182_001L),
        )
        assertTrue(duplicateGroups(tooFar).isEmpty())
    }

    @Test
    fun duplicates_linkTransitively() {
        val tracks = listOf(
            track(1, "Song", artist = "A", durationMs = 200_000L, sizeBytes = 100L),
            track(2, "Song", artist = "A", durationMs = 250_000L, sizeBytes = 300L),
            track(3, "song!", artist = "B", durationMs = 251_000L, sizeBytes = 200L),
        )
        val group = duplicateGroups(tracks).single()
        assertEquals(3, group.tracks.size)
        assertEquals("Same title and close length", group.reason)
        assertEquals(2L, suggestedKeeper(group).id)
        assertEquals(listOf(2L, 3L, 1L), group.tracks.map { it.id })
    }

    @Test
    fun duplicates_ignoreBlankTitlesAndDifferentTitles() {
        val tracks = listOf(
            track(1, "  ", artist = "A", durationMs = 100_000L),
            track(2, "", artist = "A", durationMs = 100_000L),
            track(3, "One", artist = "A", durationMs = 100_000L),
            track(4, "Two", artist = "A", durationMs = 100_000L),
        )
        assertTrue(duplicateGroups(tracks).isEmpty())
    }

    @Test
    fun suggestedKeeper_prefersLargestFile_thenLowestId() {
        val group = DuplicateGroup(
            key = "x",
            title = "X",
            reason = "Same title and artist",
            tracks = listOf(
                track(7, "X", sizeBytes = 500L),
                track(3, "X", sizeBytes = 900L),
                track(5, "X", sizeBytes = 500L),
            ),
        )
        assertEquals(3L, suggestedKeeper(group).id)
        val tie = group.copy(tracks = listOf(track(7, "X", sizeBytes = 500L), track(5, "X", sizeBytes = 500L)))
        assertEquals(5L, suggestedKeeper(tie).id)
    }

    @Test
    fun duplicatesToRemove_keepsOnlyTheChosenCopy() {
        val group = duplicateGroups(
            listOf(track(1, "X", sizeBytes = 100L), track(2, "X", sizeBytes = 200L), track(3, "X", sizeBytes = 50L)),
        ).single()
        assertEquals(listOf(1L, 3L), duplicatesToRemove(group, keepId = 2L).map { it.id })
        assertEquals(listOf(2L, 3L), duplicatesToRemove(group, keepId = 1L).map { it.id })
        assertTrue(duplicatesToRemove(group, keepId = 99L).map { it.id }.containsAll(listOf(1L, 2L, 3L)))
    }

    @Test
    fun duplicateGroups_areSortedByTitle_andSummaryCounts() {
        val tracks = listOf(
            track(1, "Zulu", artist = "A"),
            track(2, "Zulu", artist = "A"),
            track(3, "Alpha", artist = "B"),
            track(4, "Alpha", artist = "B"),
            track(5, "Alpha", artist = "B"),
        )
        val groups = duplicateGroups(tracks)
        assertEquals(listOf("Alpha", "Zulu"), groups.map { it.title })
        assertEquals("2 duplicate groups · 5 songs", duplicateGroupsSummary(groups))
        assertEquals("No duplicate songs found", duplicateGroupsSummary(emptyList()))
        assertEquals("1 duplicate group · 3 songs", duplicateGroupsSummary(groups.take(1)))
    }

    // --- Album-art cache helpers -------------------------------------------------

    @Test
    fun cacheLimit_sanitizesAndFormats() {
        assertEquals(100, sanitizeArtCacheLimitMb(0))
        assertEquals(100, sanitizeArtCacheLimitMb(100))
        assertEquals(100, sanitizeArtCacheLimitMb(249))
        assertEquals(250, sanitizeArtCacheLimitMb(250))
        assertEquals(500, sanitizeArtCacheLimitMb(999))
        assertEquals(1000, sanitizeArtCacheLimitMb(5000))
        assertEquals("100 MB", artCacheLimitLabel(100))
        assertEquals("250 MB", artCacheLimitLabel(250))
        assertEquals("1 GB", artCacheLimitLabel(1000))
    }

    @Test
    fun formatCacheSize_readsInBinaryUnits() {
        assertEquals("512 B", formatCacheSize(512))
        assertEquals("1 KB", formatCacheSize(1024))
        assertEquals("14 KB", formatCacheSize(14 * 1024L))
        assertEquals("12.5 MB", formatCacheSize((12.5 * 1024 * 1024).toLong()))
        assertEquals("1.2 GB", formatCacheSize((1.2 * 1024 * 1024 * 1024).toLong()))
    }
}
