package app.phonokeep.player

import app.phonokeep.player.data.Track
import app.phonokeep.player.mixes.PersonalMix
import app.phonokeep.player.playback.BrowseEntry
import app.phonokeep.player.playback.BrowseIds
import app.phonokeep.player.playback.BrowseKind
import app.phonokeep.player.playback.buildBrowseSnapshot
import app.phonokeep.player.playback.browsePage
import app.phonokeep.player.playlist.Playlist
import app.phonokeep.player.playlist.SmartPlaylist
import app.phonokeep.player.playlist.SmartRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The car and voice browse tree: what MediaLibrarySession offers to Android Auto, Automotive and assistants. */
class MediaLibraryBrowseTest {

    private fun track(id: Long, title: String, artist: String, album: String, number: Int = 0) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = album,
        durationMs = 180_000L,
        dateAddedSec = 1_000L + id,
        folder = "Music/Test",
        trackNumber = number,
    )

    private val tracks = listOf(
        track(1, "Still Water", "The Slow Pines", "Quiet Rooms", 1),
        track(2, "Morning Dust", "The Slow Pines", "Quiet Rooms", 2),
        track(3, "Paper Moons", "Luna Fields", "Paper Moons", 1),
        track(4, "Blue Hour", "Luna Fields", "Paper Moons", 2),
        track(5, "Night Signal", "Neon Harbour", "Midnight Drive", 1),
    )
    private val playlists = listOf(Playlist(id = "p-1", name = "Road Trip", trackIds = listOf(3, 1, 999)))
    private val smartPlaylists = listOf(SmartPlaylist(id = "s-1", name = "Liked only", rules = SmartRules(likedOnly = true)))
    private val liked = setOf(2L, 4L)
    private val mixes = listOf(
        PersonalMix("daily", "Daily Mix", tracks.take(3)),
        PersonalMix("yours", "Your Mix", listOf(tracks[4], tracks[3])),
    )

    private fun snapshot(localize: (String) -> String = { it }) =
        buildBrowseSnapshot(tracks, playlists, smartPlaylists, liked, mixes, nowSec = 1_000L, localize = localize)

    private fun titles(entries: List<BrowseEntry>): List<String> = entries.map { it.title }

    @Test
    fun rootListsFourSectionsSoACarKeepsAllOfThem() {
        val browse = snapshot()
        val root = browse.root()
        assertEquals(BrowseIds.ROOT, root.id)
        assertEquals(Brand.NAME, root.title)
        assertEquals(BrowseKind.Root, root.kind)
        assertFalse("The root opens its sections; it does not play", root.playable)

        // Android Auto shows at most four root tabs: Artists, Albums, Playlists and the mixes.
        val sections = browse.children(BrowseIds.ROOT)!!
        assertEquals(
            listOf(BrowseIds.ARTISTS, BrowseIds.ALBUMS, BrowseIds.PLAYLISTS, BrowseIds.MIXES),
            sections.map { it.id },
        )
        assertEquals(listOf("Artists", "Albums", "Playlists", "Made For You"), titles(sections))
        sections.forEach { section ->
            assertFalse("${section.id} opens its children; it does not play", section.playable)
            assertTrue("${section.id} has children", browse.children(section.id)!!.isNotEmpty())
        }
    }

    @Test
    fun sectionTitlesAndMixTitlesUseTheAppLanguage() {
        val browse = snapshot { "DE $it" }
        assertEquals(
            listOf("DE Artists", "DE Albums", "DE Playlists", "DE Made For You"),
            titles(browse.children(BrowseIds.ROOT)!!),
        )
        val mixes = browse.children(BrowseIds.MIXES)!!
        assertEquals(listOf("DE Daily Mix", "DE Your Mix"), titles(mixes))
        // Names of artists, albums, playlists and songs stay as they are.
        assertEquals("Luna Fields", browse.children(BrowseIds.ARTISTS)!!.first().title)
        assertEquals("Road Trip", browse.children(BrowseIds.PLAYLISTS)!!.first().title)
        assertTrue(browse.children(BrowseIds.playlist("p-1"))!!.any { it.title == "Still Water" })
    }

    @Test
    fun songEntriesArePlayableAndCarryTheirSong() {
        val songs = snapshot().children(BrowseIds.playlist("p-1"))!!
        assertEquals(listOf("Paper Moons", "Still Water"), titles(songs))
        songs.forEach { entry ->
            assertEquals(BrowseKind.Track, entry.kind)
            assertTrue(entry.playable)
            assertTrue(entry.id.startsWith(BrowseIds.TRACK_PREFIX))
            val track = entry.track
            assertTrue("A song entry carries its track", track != null)
            assertEquals(track!!.uri, entry.artworkUri)
            assertEquals(track.artist, entry.artist)
            assertEquals(track.album, entry.album)
        }
        assertEquals(BrowseIds.track(1), songs.first { it.title == "Still Water" }.id)
    }

    @Test
    fun artistsHoldTheirSongsInAlbumAndTrackOrder() {
        val browse = snapshot()
        val artists = browse.children(BrowseIds.ARTISTS)!!
        assertEquals(listOf("Luna Fields", "Neon Harbour", "The Slow Pines"), titles(artists))
        artists.forEach { entry ->
            assertEquals(BrowseKind.Artist, entry.kind)
            assertTrue(entry.playable)
            assertEquals(BrowseIds.artist(entry.title), entry.id)
            assertTrue("An artist shows the cover of one of their songs", entry.artworkUri.isNotEmpty())
        }
        val luna = artists.first { it.title == "Luna Fields" }
        assertEquals(listOf("Paper Moons", "Blue Hour"), titles(browse.children(luna.id)!!))
        val slowPines = browse.children(BrowseIds.artist("The Slow Pines"))!!
        assertEquals(listOf("Still Water", "Morning Dust"), titles(slowPines))
        assertTrue(slowPines.all { it.kind == BrowseKind.Track && it.playable })
    }

    @Test
    fun albumsHoldTheirSongsInTrackOrder() {
        val browse = snapshot()
        val albums = browse.children(BrowseIds.ALBUMS)!!
        assertEquals(listOf("Midnight Drive", "Paper Moons", "Quiet Rooms"), titles(albums))
        albums.forEach { entry ->
            assertEquals(BrowseKind.Album, entry.kind)
            assertTrue(entry.playable)
            assertTrue(entry.id.startsWith(BrowseIds.ALBUM_PREFIX))
        }
        val quietRooms = albums.first { it.title == "Quiet Rooms" }
        assertEquals("The Slow Pines", quietRooms.artist)
        assertEquals("Quiet Rooms", quietRooms.album)
        assertEquals(listOf("Still Water", "Morning Dust"), titles(browse.children(quietRooms.id)!!))
        val paperMoons = albums.first { it.title == "Paper Moons" }
        assertEquals(listOf("Paper Moons", "Blue Hour"), titles(browse.children(paperMoons.id)!!))
    }

    @Test
    fun playlistsAndSmartPlaylistsHoldTheirSongs() {
        val browse = snapshot()
        val entries = browse.children(BrowseIds.PLAYLISTS)!!
        assertEquals(listOf("Road Trip", "Liked only"), titles(entries))
        assertEquals(listOf(BrowseIds.playlist("p-1"), BrowseIds.playlist("s-1")), entries.map { it.id })
        assertTrue(entries.all { it.kind == BrowseKind.Playlist && it.playable })
        // A song that left the library is skipped; the playlist order stays.
        assertEquals(listOf("Paper Moons", "Still Water"), titles(browse.children(BrowseIds.playlist("p-1"))!!))
        // The smart playlist keeps the songs that like the liked-only rule.
        assertEquals(listOf("Blue Hour", "Morning Dust"), titles(browse.children(BrowseIds.playlist("s-1"))!!))
    }

    @Test
    fun mixesHoldTheSongsOfTheCurrentRotation() {
        val browse = snapshot()
        val entries = browse.children(BrowseIds.MIXES)!!
        assertEquals(listOf(BrowseIds.mix("daily"), BrowseIds.mix("yours")), entries.map { it.id })
        assertTrue(entries.all { it.kind == BrowseKind.Mix && it.playable })
        assertEquals(listOf("Still Water", "Morning Dust", "Paper Moons"), titles(browse.children(BrowseIds.mix("daily"))!!))
        assertEquals(listOf("Night Signal", "Blue Hour"), titles(browse.children(BrowseIds.mix("yours"))!!))
    }

    @Test
    fun tracksForPlaysSongsAndWholeContainers() {
        val browse = snapshot()
        // Artist, album, playlist, smart playlist and mix expand to their songs in play order.
        assertEquals(listOf(3L, 4L), browse.tracksFor(BrowseIds.artist("Luna Fields"))!!.map { it.id })
        val quietRooms = browse.children(BrowseIds.ALBUMS)!!.first { it.title == "Quiet Rooms" }
        assertEquals(listOf(1L, 2L), browse.tracksFor(quietRooms.id)!!.map { it.id })
        assertEquals(listOf(3L, 1L), browse.tracksFor(BrowseIds.playlist("p-1"))!!.map { it.id })
        assertEquals(listOf(4L, 2L), browse.tracksFor(BrowseIds.playlist("s-1"))!!.map { it.id })
        assertEquals(listOf(1L, 2L, 3L), browse.tracksFor(BrowseIds.mix("daily"))!!.map { it.id })
        // A single song, by browse id or by the plain MediaStore id of the app's queue.
        assertEquals(listOf(4L), browse.tracksFor(BrowseIds.track(4))!!.map { it.id })
        assertEquals(listOf(4L), browse.tracksFor("4")!!.map { it.id })
        // Folders do not play as one list, and unknown ids cannot be played.
        assertNull(browse.tracksFor(BrowseIds.ROOT))
        assertNull(browse.tracksFor(BrowseIds.ARTISTS))
        assertNull(browse.tracksFor(BrowseIds.ALBUMS))
        assertNull(browse.tracksFor(BrowseIds.PLAYLISTS))
        assertNull(browse.tracksFor(BrowseIds.MIXES))
        assertNull(browse.tracksFor(BrowseIds.track(999)))
        assertNull(browse.tracksFor("phonokeep/album/unknown"))
        assertNull(browse.tracksFor("not-a-song"))
    }

    @Test
    fun itemsAndChildrenRejectUnknownIds() {
        val browse = snapshot()
        assertEquals(BrowseKind.Root, browse.item(BrowseIds.ROOT)!!.kind)
        assertEquals(BrowseKind.Artists, browse.item(BrowseIds.ARTISTS)!!.kind)
        assertEquals(BrowseKind.Albums, browse.item(BrowseIds.ALBUMS)!!.kind)
        assertEquals(BrowseKind.Playlists, browse.item(BrowseIds.PLAYLISTS)!!.kind)
        assertEquals(BrowseKind.Mixes, browse.item(BrowseIds.MIXES)!!.kind)
        assertEquals(BrowseKind.Album, browse.item(browse.children(BrowseIds.ALBUMS)!!.first().id)!!.kind)
        assertEquals("Still Water", browse.item(BrowseIds.track(1))!!.title)
        assertEquals("Road Trip", browse.item(BrowseIds.playlist("p-1"))!!.title)
        assertEquals("Liked only", browse.item(BrowseIds.playlist("s-1"))!!.title)
        assertNull(browse.item(BrowseIds.track(999)))
        assertNull("A plain song id is not a tree item", browse.item("1"))
        assertNull(browse.item("phonokeep/artist/Nobody"))
        assertNull(browse.item("phonokeep/playlist/missing"))
        assertNull(browse.item("phonokeep/mix/missing"))
        assertNull(browse.item("something else"))
        assertNull(browse.children("something else"))
        assertNull("A song has no children", browse.children(BrowseIds.track(1)))
        assertNull(browse.children(BrowseIds.artist("Nobody")))
        assertNull(browse.children("phonokeep/album/missing"))
        assertNull(browse.children("phonokeep/playlist/missing"))
        assertNull(browse.children("phonokeep/mix/missing"))
    }

    @Test
    fun trackIdOfReadsBrowseIdsAndPlainMediaStoreIds() {
        assertEquals(7L, BrowseIds.trackIdOf(BrowseIds.track(7)))
        assertEquals(7L, BrowseIds.trackIdOf("7"))
        assertNull(BrowseIds.trackIdOf(BrowseIds.ROOT))
        assertNull(BrowseIds.trackIdOf(BrowseIds.ARTISTS))
        assertNull(BrowseIds.trackIdOf("phonokeep/track/"))
        assertNull(BrowseIds.trackIdOf("phonokeep/track/abc"))
        assertNull(BrowseIds.trackIdOf("phonokeep/playlist/p-1"))
    }

    @Test
    fun searchFindsSongsFirstThenContainersAndIgnoresCase() {
        val browse = snapshot()
        // Title and album matches, in title order, then the album of that name.
        val paper = browse.search("pApEr")
        assertEquals(listOf("Blue Hour", "Paper Moons", "Paper Moons"), titles(paper))
        assertEquals(listOf(BrowseKind.Track, BrowseKind.Track, BrowseKind.Album), paper.map { it.kind })
        // An artist name finds their songs, their album (its artist matches), then the artist.
        val luna = browse.search("luna")
        assertEquals(listOf("Blue Hour", "Paper Moons", "Paper Moons", "Luna Fields"), titles(luna))
        assertEquals(listOf(BrowseKind.Track, BrowseKind.Track, BrowseKind.Album, BrowseKind.Artist), luna.map { it.kind })
        // Playlist and mix names are searched too.
        assertEquals(listOf("Road Trip"), titles(browse.search("road")))
        assertEquals(listOf(BrowseKind.Playlist), browse.search("road").map { it.kind })
        assertEquals(listOf("Daily Mix"), titles(browse.search("daily")))
        assertEquals(listOf(BrowseKind.Mix), browse.search("daily").map { it.kind })
        // Nothing, or only spaces, finds nothing.
        assertTrue(browse.search("").isEmpty())
        assertTrue(browse.search("   ").isEmpty())
        assertTrue(browse.search("zzz").isEmpty())
    }

    @Test
    fun pagesStartAtZeroAndHandleBounds() {
        val entries = (1..5).map { BrowseEntry("id$it", "Item $it", BrowseKind.Track, playable = true) }
        // Media3 pages start at 0.
        assertEquals(listOf("Item 1", "Item 2"), titles(browsePage(entries, 0, 2)))
        assertEquals(listOf("Item 3", "Item 4"), titles(browsePage(entries, 1, 2)))
        assertEquals(listOf("Item 5"), titles(browsePage(entries, 2, 2)))
        assertTrue(browsePage(entries, 3, 2).isEmpty())
        // A negative page number is treated as the first page.
        assertEquals(listOf("Item 1", "Item 2"), titles(browsePage(entries, -3, 2)))
        // A page size of 0 or less asks for everything.
        assertEquals(5, browsePage(entries, 0, 0).size)
        assertEquals(5, browsePage(entries, 0, -1).size)
        assertTrue(browsePage(emptyList(), 0, 10).isEmpty())
    }

    @Test
    fun emptyLibraryStillOffersTheSections() {
        val browse = buildBrowseSnapshot(emptyList(), emptyList(), emptyList(), emptySet(), emptyList())
        val sections = browse.children(BrowseIds.ROOT)!!
        assertEquals(4, sections.size)
        assertTrue(browse.children(BrowseIds.ARTISTS)!!.isEmpty())
        assertTrue(browse.children(BrowseIds.ALBUMS)!!.isEmpty())
        assertTrue(browse.children(BrowseIds.PLAYLISTS)!!.isEmpty())
        assertTrue(browse.children(BrowseIds.MIXES)!!.isEmpty())
        assertNull(browse.tracksFor(BrowseIds.mix("daily")))
        assertTrue(browse.search("anything").isEmpty())
    }
}
