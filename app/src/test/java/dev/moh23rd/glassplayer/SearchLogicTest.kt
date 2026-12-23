package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.DEFAULT_SEARCH_KINDS
import dev.moh23rd.glassplayer.library.SEARCH_HISTORY_LIMIT
import dev.moh23rd.glassplayer.library.SearchKind
import dev.moh23rd.glassplayer.library.decodeSearchHistory
import dev.moh23rd.glassplayer.library.encodeSearchHistory
import dev.moh23rd.glassplayer.library.nextSearchHistory
import dev.moh23rd.glassplayer.library.searchLibrary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchLogicTest {
    private fun track(
        id: Long,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
        genre: String = "",
    ) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = album,
        durationMs = 180_000L,
        dateAddedSec = 1_000L,
        genre = genre,
    )

    private val tracks = listOf(
        track(1, "Blue Moon", artist = "The Wolves", album = "Night Sky", genre = "Rock"),
        track(2, "Moon River", artist = "Jazz Trio", album = "Blue Note", genre = "Jazz"),
        track(3, "Sunrise", artist = "The Wolves", album = "Night Sky", genre = "Pop"),
        track(4, "Quiet Storm", artist = "Adele", album = "25"),
    )

    // --- Search ---------------------------------------------------------------

    @Test
    fun search_blankQueryFindsNothing() {
        val results = searchLibrary(tracks, "   ")
        assertTrue(results.isEmpty)
        assertEquals("", results.query)
        assertEquals(emptyList<Track>(), results.songs)
        assertEquals(emptyList<String>(), results.playlists)
    }

    @Test
    fun search_songsMatchTitleArtistAndAlbum_ignoringCase_sortedByTitle() {
        val byTitle = searchLibrary(tracks, "MOON")
        assertEquals(listOf("Blue Moon", "Moon River"), byTitle.songs.map { it.title })

        val byArtist = searchLibrary(tracks, "wolves")
        assertEquals(listOf("Blue Moon", "Sunrise"), byArtist.songs.map { it.title })

        val byAlbum = searchLibrary(tracks, "night sky")
        assertEquals(listOf("Blue Moon", "Sunrise"), byAlbum.songs.map { it.title })
    }

    @Test
    fun search_albumsMatchTitleOrArtist() {
        val blue = searchLibrary(tracks, "blue")
        // "Moon River" is on the album "Blue Note", so the album name matches it too.
        assertEquals(listOf("Blue Moon", "Moon River"), blue.songs.map { it.title })
        assertEquals(listOf("Blue Note"), blue.albums.map { it.title })

        val wolves = searchLibrary(tracks, "wolves")
        assertEquals(listOf("Night Sky"), wolves.albums.map { it.title })
        assertEquals("The Wolves", wolves.albums.single().artist)
        assertEquals(listOf("The Wolves"), wolves.artists.map { it.name })
        assertTrue(wolves.genres.isEmpty())
    }

    @Test
    fun search_findsArtistsGenresAndPlaylists() {
        val jazz = searchLibrary(tracks, "jazz")
        assertEquals(listOf("Moon River"), jazz.songs.map { it.title })
        assertEquals(listOf("Jazz Trio"), jazz.artists.map { it.name })
        assertEquals(listOf("Jazz"), jazz.genres.map { it.name })

        val none = searchLibrary(tracks, "road", playlists = listOf("Road Trip", "Chill"))
        assertTrue(none.songs.isEmpty())
        assertEquals(listOf("Road Trip"), none.playlists)

        val playlistsOff = searchLibrary(tracks, "road", kinds = DEFAULT_SEARCH_KINDS - SearchKind.Playlists, playlists = listOf("Road Trip"))
        assertTrue(playlistsOff.playlists.isEmpty())
    }

    @Test
    fun search_onlySearchesEnabledKinds() {
        val songsOnly = searchLibrary(tracks, "wolves", kinds = setOf(SearchKind.Songs))
        assertEquals(listOf("Blue Moon", "Sunrise"), songsOnly.songs.map { it.title })
        assertTrue(songsOnly.albums.isEmpty())
        assertTrue(songsOnly.artists.isEmpty())
        assertTrue(songsOnly.genres.isEmpty())
        assertTrue(songsOnly.playlists.isEmpty())

        val genresOnly = searchLibrary(tracks, "rock", kinds = setOf(SearchKind.Genres))
        assertEquals(listOf("Rock"), genresOnly.genres.map { it.name })
        assertTrue(genresOnly.songs.isEmpty())
        assertTrue(genresOnly.albums.isEmpty())
        assertTrue(genresOnly.artists.isEmpty())
    }

    @Test
    fun search_noMatchIsEmpty() {
        val results = searchLibrary(tracks, "zzz nothing", playlists = listOf("Road Trip"))
        assertTrue(results.isEmpty)
        assertEquals("zzz nothing", results.query)
    }

    @Test
    fun defaultSearchKinds_coversEveryKind() {
        assertEquals(SearchKind.entries.toSet(), DEFAULT_SEARCH_KINDS)
        assertEquals(
            listOf("Songs", "Albums", "Artists", "Genres", "Playlists"),
            SearchKind.entries.map { it.label },
        )
    }

    // --- Recent searches ------------------------------------------------------

    @Test
    fun nextSearchHistory_newestFirst_trimmed_noDuplicates() {
        assertEquals(listOf("rock"), nextSearchHistory(emptyList(), "rock"))
        assertEquals(listOf("jazz", "rock"), nextSearchHistory(listOf("rock"), "  jazz "))
        assertEquals(listOf("ROCK", "jazz"), nextSearchHistory(listOf("rock", "jazz"), "ROCK"))
        assertEquals(listOf("rock", "jazz"), nextSearchHistory(listOf("rock", "jazz"), "   "))
        assertEquals(emptyList<String>(), nextSearchHistory(emptyList(), ""))
    }

    @Test
    fun nextSearchHistory_keepsAtMostTheLimit() {
        var history = emptyList<String>()
        for (i in 1..SEARCH_HISTORY_LIMIT + 3) {
            history = nextSearchHistory(history, "q$i")
        }
        assertEquals(SEARCH_HISTORY_LIMIT, history.size)
        assertEquals("q${SEARCH_HISTORY_LIMIT + 3}", history.first())
        assertEquals("q4", history.last())

        assertEquals(listOf("b", "a"), nextSearchHistory(listOf("a", "b", "c"), "b", limit = 2))
    }

    @Test
    fun searchHistory_roundTripsSpecialCharacters() {
        val history = listOf("café & jazz", "rock/pop", "100% love", "rock")
        val text = encodeSearchHistory(history)

        assertEquals(history, decodeSearchHistory(text))
        assertEquals(4, text.lines().size)
        assertEquals("", encodeSearchHistory(emptyList()))
        assertEquals(emptyList<String>(), decodeSearchHistory(null))
        assertEquals(emptyList<String>(), decodeSearchHistory("  \n "))
        assertEquals(listOf("a", "b"), decodeSearchHistory("a\n\nA\nb"))
        assertEquals(listOf("rock"), decodeSearchHistory("rock\n%zz"))
    }

    @Test
    fun searchHistory_decodeDropsBadLinesAndCapsTheList() {
        val many = (1..SEARCH_HISTORY_LIMIT + 4).joinToString("\n") { "q$it" }
        val decoded = decodeSearchHistory(many)
        assertEquals(SEARCH_HISTORY_LIMIT, decoded.size)
        assertEquals("q1", decoded.first())
        assertFalse(decoded.contains(""))
    }
}
