package app.phonokeep.player

import app.phonokeep.player.data.Track
import app.phonokeep.player.playlist.DEFAULT_PLAYLIST_NAME
import app.phonokeep.player.playlist.PLAYLIST_COLORS
import app.phonokeep.player.playlist.Playlist
import app.phonokeep.player.playlist.addTracksToPlaylist
import app.phonokeep.player.playlist.decodePlaylists
import app.phonokeep.player.playlist.deletePlaylist
import app.phonokeep.player.playlist.encodePlaylists
import app.phonokeep.player.playlist.moveTrackInPlaylist
import app.phonokeep.player.playlist.moveTrackNextToNeighbor
import app.phonokeep.player.playlist.newPlaylist
import app.phonokeep.player.playlist.playlistCoverTracks
import app.phonokeep.player.playlist.playlistSubtitle
import app.phonokeep.player.playlist.playlistTracks
import app.phonokeep.player.playlist.removeTrackAt
import app.phonokeep.player.playlist.removeTracksFromPlaylist
import app.phonokeep.player.playlist.renamePlaylist
import app.phonokeep.player.playlist.sanitizePlaylistName
import app.phonokeep.player.playlist.uniquePlaylistName
import app.phonokeep.player.playlist.updatePlaylist
import app.phonokeep.player.playback.EQ_PRESET_CUSTOM
import app.phonokeep.player.playback.EqualizerSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistLogicTest {
    private fun track(id: Long, title: String, durationMs: Long = 180_000L) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = "Artist",
        album = "Album",
        durationMs = durationMs,
        dateAddedSec = 1_000L,
    )

    private val library = listOf(
        track(1, "One", 60_000L),
        track(2, "Two", 120_000L),
        track(3, "Three", 180_000L),
        track(4, "Four", 240_000L),
        track(5, "Five", 300_000L),
    )

    // --- Names ------------------------------------------------------------------

    @Test
    fun sanitizePlaylistName_trimsAndFallsBackToDefault() {
        assertEquals("Road Trip", sanitizePlaylistName("  Road   Trip  "))
        assertEquals(DEFAULT_PLAYLIST_NAME, sanitizePlaylistName("   "))
        assertEquals("New playlist", sanitizePlaylistName(""))
    }

    @Test
    fun uniquePlaylistName_addsANumberWhenTaken_ignoringCase() {
        assertEquals("Road Trip", uniquePlaylistName("Road Trip", listOf("Chill")))
        assertEquals("Road Trip 2", uniquePlaylistName("Road Trip", listOf("road trip")))
        assertEquals("Road Trip 3", uniquePlaylistName("Road Trip", listOf("Road Trip", "Road Trip 2")))
        assertEquals(DEFAULT_PLAYLIST_NAME, uniquePlaylistName("  ", emptyList()))
    }

    // --- Create, rename, delete -------------------------------------------------

    @Test
    fun newPlaylist_startsEmpty_andDropsRepeatedIds() {
        val created = newPlaylist("p1", "  Road Trip ", nowMs = 500L, trackIds = listOf(3L, 1L, 3L))
        assertEquals("p1", created.id)
        assertEquals("Road Trip", created.name)
        assertEquals(listOf(3L, 1L), created.trackIds)
        assertEquals(500L, created.createdAt)
        assertEquals(500L, created.updatedAt)
        assertNull(created.coverColor)
        assertNull(created.eq)
        assertEquals("", created.m3uUri)
        assertTrue(newPlaylist("p2", "Empty").trackIds.isEmpty())
    }

    @Test
    fun renamePlaylist_changesTheName_andStampsUpdatedAt() {
        val list = listOf(newPlaylist("p1", "Old", nowMs = 10L), newPlaylist("p2", "Other"))
        val renamed = renamePlaylist(list, "p1", "  New  Name ", nowMs = 99L)
        assertEquals("New Name", renamed[0].name)
        assertEquals(99L, renamed[0].updatedAt)
        assertEquals("Other", renamed[1].name)
        assertEquals("old", renamePlaylist(list, "p1", " old ").single { it.id == "p1" }.name)
        assertEquals(10L, renamePlaylist(list, "p1", "Old").single { it.id == "p1" }.updatedAt)
        assertSame(list, renamePlaylist(list, "missing", "Name"))
    }

    @Test
    fun deletePlaylist_removesOnlyThatPlaylist() {
        val list = listOf(newPlaylist("p1", "One"), newPlaylist("p2", "Two"))
        assertEquals(listOf("p2"), deletePlaylist(list, "p1").map { it.id })
        assertEquals(list, deletePlaylist(list, "missing"))
    }

    // --- Adding and removing songs -----------------------------------------------

    @Test
    fun addTracksToPlaylist_appendsInOrder_skipsKnownAndRepeats() {
        val list = listOf(newPlaylist("p1", "Mix", nowMs = 5L, trackIds = listOf(2L)))
        val added = addTracksToPlaylist(list, "p1", listOf(3L, 1L, 3L, 2L, 4L), nowMs = 50L)
        val playlist = added.single()
        assertEquals(listOf(2L, 3L, 1L, 4L), playlist.trackIds)
        assertEquals(50L, playlist.updatedAt)

        val same = addTracksToPlaylist(added, "p1", listOf(1L, 4L), nowMs = 80L)
        assertSame(added, same)
        assertSame(list, addTracksToPlaylist(list, "missing", listOf(1L)))
        assertSame(list, addTracksToPlaylist(list, "p1", emptyList()))
    }

    @Test
    fun removeTrackAt_removesOneEntry_andIgnoresBadIndexes() {
        val list = listOf(newPlaylist("p1", "Mix", nowMs = 5L, trackIds = listOf(4L, 2L, 9L)))
        val removed = removeTrackAt(list, "p1", 1, nowMs = 60L)
        assertEquals(listOf(4L, 9L), removed.single().trackIds)
        assertEquals(60L, removed.single().updatedAt)
        assertEquals(listOf(2L, 9L), removeTrackAt(list, "p1", 0).single().trackIds)
        assertSame(list, removeTrackAt(list, "p1", 3))
        assertSame(list, removeTrackAt(list, "p1", -1))
        assertSame(list, removeTrackAt(list, "missing", 0))
    }

    @Test
    fun removeTracksFromPlaylist_dropsEveryListedId() {
        val list = listOf(newPlaylist("p1", "Mix", nowMs = 5L, trackIds = listOf(4L, 2L, 9L, 2L)))
        val removed = removeTracksFromPlaylist(list, "p1", setOf(2L, 9L), nowMs = 70L)
        assertEquals(listOf(4L), removed.single().trackIds)
        assertEquals(70L, removed.single().updatedAt)
        assertSame(list, removeTracksFromPlaylist(list, "p1", setOf(100L)))
        assertSame(list, removeTracksFromPlaylist(list, "p1", emptySet()))
        assertSame(list, removeTracksFromPlaylist(list, "missing", setOf(4L)))
    }

    // --- Reordering ---------------------------------------------------------------

    @Test
    fun moveTrackInPlaylist_movesUpDownToFrontAndEnd() {
        val list = listOf(newPlaylist("p1", "Mix", nowMs = 5L, trackIds = listOf(1L, 2L, 3L, 4L)))
        assertEquals(listOf(1L, 3L, 2L, 4L), moveTrackInPlaylist(list, "p1", from = 1, to = 2, nowMs = 9L).single().trackIds)
        assertEquals(listOf(2L, 1L, 3L, 4L), moveTrackInPlaylist(list, "p1", from = 1, to = 0).single().trackIds)
        assertEquals(listOf(2L, 3L, 4L, 1L), moveTrackInPlaylist(list, "p1", from = 0, to = 3).single().trackIds)
        assertEquals(listOf(4L, 1L, 2L, 3L), moveTrackInPlaylist(list, "p1", from = 3, to = 0).single().trackIds)
        assertEquals(9L, moveTrackInPlaylist(list, "p1", 1, 2, nowMs = 9L).single().updatedAt)
    }

    @Test
    fun moveTrackNextToNeighbor_movesDownPastAnAdjacentSong() {
        val list = listOf(newPlaylist("p1", "Mix", nowMs = 5L, trackIds = listOf(1L, 2L, 3L)))
        // moveTrackInPlaylist removes the song first, then adds at `to`.
        // The neighbour's original index is the target: 1 lands after song 2.
        val moved = moveTrackNextToNeighbor(list, "p1", trackId = 1L, neighborId = 2L, nowMs = 9L)
        assertEquals(listOf(2L, 1L, 3L), moved.single().trackIds)
        assertEquals(9L, moved.single().updatedAt)
    }

    @Test
    fun moveTrackNextToNeighbor_movesDownPastAMissingSongAndTheNextVisibleSong() {
        // Song 99 is missing from the library, so the visible order is 1, 2, 3.
        val list = listOf(newPlaylist("p1", "Mix", trackIds = listOf(1L, 99L, 2L, 3L)))
        // Moving 1 down one visible step lands it after 2 (and after the missing slot's old area).
        val moved = moveTrackNextToNeighbor(list, "p1", trackId = 1L, neighborId = 2L)
        assertEquals(listOf(99L, 2L, 1L, 3L), moved.single().trackIds)
        // Visible order is now 2, 1, 3.
        val library = listOf(1L, 2L, 3L).map { id ->
            Track(id, "content://$id", "Song $id", "Artist", "Album", 180_000L, 1L)
        }
        assertEquals(listOf(2L, 1L, 3L), playlistTracks(moved.single(), library).map { it.id })

        // Moving 1 up past song 2 uses song 2's raw index as the target, so
        // 1 is before 2 again while the missing slot stays at the front.
        val back = moveTrackNextToNeighbor(moved, "p1", trackId = 1L, neighborId = 2L)
        assertEquals(listOf(99L, 1L, 2L, 3L), back.single().trackIds)
        assertEquals(listOf(1L, 2L, 3L), playlistTracks(back.single(), library).map { it.id })
    }

    @Test
    fun moveTrackNextToNeighbor_movesUpPastAnAdjacentSongAndIgnoresMissingNeighbour() {
        val list = listOf(newPlaylist("p1", "Mix", trackIds = listOf(1L, 2L, 3L)))
        assertEquals(listOf(2L, 1L, 3L), moveTrackNextToNeighbor(list, "p1", 2L, 1L).single().trackIds)
        assertSame(list, moveTrackNextToNeighbor(list, "p1", 1L, 99L))
        assertSame(list, moveTrackNextToNeighbor(list, "p1", 1L, 1L))
        assertSame(list, moveTrackNextToNeighbor(list, "missing", 1L, 2L))
    }

    @Test
    fun moveTrackInPlaylist_ignoresOutOfRangeAndSameIndex() {
        val list = listOf(newPlaylist("p1", "Mix", trackIds = listOf(1L, 2L, 3L)))
        assertSame(list, moveTrackInPlaylist(list, "p1", 0, 0))
        assertSame(list, moveTrackInPlaylist(list, "p1", -1, 1))
        assertSame(list, moveTrackInPlaylist(list, "p1", 0, 3))
        assertSame(list, moveTrackInPlaylist(list, "p1", 3, 0))
        assertSame(list, moveTrackInPlaylist(list, "missing", 0, 1))
        assertTrue(moveTrackInPlaylist(emptyList(), "p1", 0, 1).isEmpty())
    }

    // --- Updating a playlist --------------------------------------------------------

    @Test
    fun updatePlaylist_replacesColourEqAndUri_andStampsUpdatedAt() {
        val list = listOf(newPlaylist("p1", "Mix", nowMs = 10L), newPlaylist("p2", "Other"))
        val eq = EqualizerSettings(enabled = true, preset = EQ_PRESET_CUSTOM, bandLevelsMb = listOf(100, 0, -100))
        val updated = list[0].copy(
            coverColor = PLAYLIST_COLORS[3],
            eq = eq,
            m3uUri = "content://media/external/downloads/77",
        )
        val result = updatePlaylist(list, updated, nowMs = 123L)
        val saved = result.single { it.id == "p1" }
        assertEquals(PLAYLIST_COLORS[3], saved.coverColor)
        assertEquals(eq, saved.eq)
        assertEquals("content://media/external/downloads/77", saved.m3uUri)
        assertEquals(123L, saved.updatedAt)
        assertEquals(10L, saved.createdAt)
        assertEquals("Other", result.single { it.id == "p2" }.name)
        assertSame(list, updatePlaylist(list, newPlaylist("missing", "X")))
    }

    @Test
    fun playlistColors_areEightDistinctColours() {
        assertEquals(8, PLAYLIST_COLORS.size)
        assertEquals(8, PLAYLIST_COLORS.distinct().size)
        assertTrue(PLAYLIST_COLORS.all { (it ushr 24) == 0xFF })
    }

    // --- Songs of a playlist ------------------------------------------------------

    @Test
    fun playlistTracks_followsPlaylistOrder_andSkipsMissingSongs() {
        val playlist = newPlaylist("p1", "Mix", trackIds = listOf(4L, 99L, 1L, 2L))
        assertEquals(listOf("Four", "One", "Two"), playlistTracks(playlist, library).map { it.title })
        assertEquals(emptyList<Track>(), playlistTracks(playlist, emptyList()))
        assertEquals(emptyList<Track>(), playlistTracks(newPlaylist("p2", "Empty"), library))
        assertEquals(emptyList<Track>(), playlistTracks(newPlaylist("p3", "Gone", trackIds = listOf(99L)), library))
    }

    @Test
    fun playlistCoverTracks_takesAtMostFourSongs() {
        val all = newPlaylist("p1", "All", trackIds = library.map { it.id })
        assertEquals(listOf(1L, 2L, 3L, 4L), playlistCoverTracks(all, library).map { it.id })
        assertEquals(listOf(1L, 2L), playlistCoverTracks(all, library, max = 2).map { it.id })
        val three = newPlaylist("p2", "Three", trackIds = listOf(5L, 2L, 99L, 3L))
        assertEquals(listOf(5L, 2L, 3L), playlistCoverTracks(three, library).map { it.id })
        assertEquals(emptyList<Track>(), playlistCoverTracks(newPlaylist("p3", "None"), library))
    }

    @Test
    fun playlistSubtitle_showsCountAndTotalLength() {
        assertEquals("0 songs · <1 min", playlistSubtitle(emptyList()))
        assertEquals("1 song · 1 min", playlistSubtitle(listOf(track(1, "One", 60_000L))))
        assertEquals("3 songs · 10 min", playlistSubtitle(listOf(track(1, "A", 120_000L), track(2, "B", 180_000L), track(3, "C", 300_000L))))
        assertEquals("2 songs · 1 h 05 min", playlistSubtitle(listOf(track(1, "A", 1_800_000L), track(2, "B", 2_100_000L))))
    }

    // --- Saved playlists -----------------------------------------------------------

    @Test
    fun encodeAndDecodePlaylists_roundTripEveryField() {
        val eq = EqualizerSettings(enabled = true, preset = 2, bandLevelsMb = listOf(-150, 0, 300))
        val list = listOf(
            Playlist(
                id = "p-1",
                name = "Rock & Roll – Björk 最愛",
                trackIds = listOf(9L, 3L, 4L),
                coverColor = PLAYLIST_COLORS[5],
                eq = eq,
                m3uUri = "content://media/external/downloads/123?x=1",
                createdAt = 1_700_000_000_000L,
                updatedAt = 1_700_000_100_000L,
            ),
            Playlist(
                id = "p-2",
                name = "Plain",
                trackIds = emptyList(),
                coverColor = null,
                eq = EqualizerSettings(enabled = false, preset = EQ_PRESET_CUSTOM, bandLevelsMb = emptyList()),
                m3uUri = "",
                createdAt = 5L,
                updatedAt = 6L,
            ),
            Playlist(id = "p-3", name = "No options", trackIds = listOf(2L)),
        )
        val text = encodePlaylists(list)
        val decoded = decodePlaylists(text)
        assertEquals(list, decoded)
    }

    @Test
    fun encodePlaylists_isEmptyForNoPlaylists_andDecodeHandlesMissingText() {
        assertEquals("", encodePlaylists(emptyList()))
        assertEquals(emptyList<Playlist>(), decodePlaylists(null))
        assertEquals(emptyList<Playlist>(), decodePlaylists(""))
        assertEquals(emptyList<Playlist>(), decodePlaylists("   \n \n"))
        assertEquals(emptyList<Playlist>(), decodePlaylists("garbage\nid=x\nname=y"))
    }

    @Test
    fun decodePlaylists_skipsBadLines_dedupesTracks_andIgnoresUnknownKeys() {
        val text = """
            P
            id=p1
            name=Road%20Trip
            color=not-a-colour
            future=value
            eq=1;0;100,zzz,-200
            track=7
            track=bad
            track=7
            track=
            track=8
            P
            id=p2
            P
            id=p3
            name=Second
            track=-5
        """.trimIndent()
        val decoded = decodePlaylists(text)
        assertEquals(listOf("p1", "p3"), decoded.map { it.id })
        val first = decoded[0]
        assertEquals("Road Trip", first.name)
        assertNull(first.coverColor)
        assertEquals(listOf(7L, 8L), first.trackIds)
        assertEquals(EqualizerSettings(enabled = true, preset = 0, bandLevelsMb = listOf(100, -200)), first.eq)
        assertEquals(listOf(-5L), decoded[1].trackIds)
        assertNull(decoded[1].eq)
        assertNotEquals(first, decoded[1])
    }
}
