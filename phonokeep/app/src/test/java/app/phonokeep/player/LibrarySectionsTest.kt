package app.phonokeep.player

import app.phonokeep.player.data.Track
import app.phonokeep.player.library.ArtistParsing
import app.phonokeep.player.library.FOLDERS_TITLE
import app.phonokeep.player.library.ROOT_FOLDER_NAME
import app.phonokeep.player.library.UNKNOWN_ALBUM
import app.phonokeep.player.library.UNKNOWN_ARTIST
import app.phonokeep.player.library.UNKNOWN_GENRE
import app.phonokeep.player.library.albumCountLabel
import app.phonokeep.player.library.albumTitle
import app.phonokeep.player.library.artistGroupFor
import app.phonokeep.player.library.artistName
import app.phonokeep.player.library.buildFolderTree
import app.phonokeep.player.library.decodeFolderList
import app.phonokeep.player.library.encodeFolderList
import app.phonokeep.player.library.findFolder
import app.phonokeep.player.library.folderCountLabel
import app.phonokeep.player.library.folderName
import app.phonokeep.player.library.folderPageTitle
import app.phonokeep.player.library.folderPathOf
import app.phonokeep.player.library.folderSummary
import app.phonokeep.player.library.formatTotalDuration
import app.phonokeep.player.library.genreName
import app.phonokeep.player.library.groupAlbums
import app.phonokeep.player.library.groupArtists
import app.phonokeep.player.library.groupGenres
import app.phonokeep.player.library.isFolderExcluded
import app.phonokeep.player.library.parentFolder
import app.phonokeep.player.library.songCountLabel
import app.phonokeep.player.library.sortByAlbumThenTrack
import app.phonokeep.player.library.sortByTrackNumber
import app.phonokeep.player.library.subtreeTracks
import app.phonokeep.player.library.trackArtistLinks
import app.phonokeep.player.library.visibleTracks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LibrarySectionsTest {
    private fun track(
        id: Long,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
        genre: String = "",
        folder: String = "",
        trackNumber: Int = 0,
        durationMs: Long = 180_000L,
    ) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        dateAddedSec = 1_000L,
        genre = genre,
        folder = folder,
        trackNumber = trackNumber,
    )

    // --- Labels for missing tags ---------------------------------------------

    @Test
    fun blankTags_showUnknownLabels() {
        val t = track(1, "Song", artist = "  ", album = "")
        assertEquals(UNKNOWN_ALBUM, albumTitle(t))
        assertEquals(UNKNOWN_ARTIST, artistName(t))
        assertEquals(UNKNOWN_GENRE, genreName(t))
        assertEquals("Night Sky", albumTitle(track(2, "Song", album = " Night Sky ")))
        assertEquals("Rock", genreName(track(3, "Song", genre = "Rock")))
    }

    // --- Albums ---------------------------------------------------------------

    @Test
    fun groupAlbums_groupsIgnoringCase_inTrackOrder_andSortsByTitle() {
        val tracks = listOf(
            track(1, "Beta", artist = "Zed", album = "Aqua", trackNumber = 2),
            track(2, "Alpha", artist = "Zed", album = "aqua", trackNumber = 1),
            track(3, "Gamma", artist = "Amy", album = "Zoo"),
            track(4, "Delta", artist = "Amy", album = "Zoo", trackNumber = 4),
        )
        val albums = groupAlbums(tracks)

        assertEquals(listOf("Aqua", "Zoo"), albums.map { it.title })
        assertEquals("aqua", albums[0].key)
        assertEquals("Zed", albums[0].artist)
        assertEquals(listOf("Alpha", "Beta"), albums[0].tracks.map { it.title })
        assertEquals(2L, albums[0].cover.id)
        assertEquals(listOf("Delta", "Gamma"), albums[1].tracks.map { it.title })
    }

    @Test
    fun groupAlbums_usesTheMostCommonArtist_thenAlphabetical() {
        val shared = listOf(
            track(1, "One", artist = "Bob", album = "Shared"),
            track(2, "Two", artist = "Alice", album = "Shared"),
            track(3, "Three", artist = "Bob", album = "Shared"),
        )
        assertEquals("Bob", groupAlbums(shared).single().artist)

        val tie = listOf(
            track(4, "Four", artist = "dave", album = "Duo"),
            track(5, "Five", artist = "Cara", album = "Duo"),
        )
        assertEquals("Cara", groupAlbums(tie).single().artist)
    }

    // --- Artists --------------------------------------------------------------

    @Test
    fun groupArtists_groupsIgnoringCase_countsAlbums_andOrdersByAlbumThenTrack() {
        val tracks = listOf(
            track(1, "Song A", artist = "The Band", album = "First", trackNumber = 2),
            track(2, "Song B", artist = "the band", album = "First", trackNumber = 1),
            track(3, "Song C", artist = "THE BAND", album = "Second", trackNumber = 1),
            track(4, "Solo", artist = "Adele", album = "25"),
        )
        val artists = groupArtists(tracks)

        assertEquals(listOf("Adele", "The Band"), artists.map { it.name })
        assertEquals(1, artists[0].albumCount)
        assertEquals(2, artists[1].albumCount)
        assertEquals(listOf("Song B", "Song A", "Song C"), artists[1].tracks.map { it.title })
        assertEquals(3, artists[1].tracks.size)
    }

    // --- Genres ---------------------------------------------------------------

    @Test
    fun groupGenres_groupsIgnoringCase_inTitleOrder_withUnknownGenreGroup() {
        val tracks = listOf(
            track(1, "Zebra", genre = "Rock"),
            track(2, "Ballad", genre = "rock"),
            track(3, "Electro", genre = ""),
            track(4, "Aria", genre = "Classical"),
        )
        val genres = groupGenres(tracks)

        assertEquals(listOf("Classical", "Rock", UNKNOWN_GENRE), genres.map { it.name })
        assertEquals(listOf("Ballad", "Zebra"), genres[1].tracks.map { it.title })
        assertEquals(listOf("Electro"), genres[2].tracks.map { it.title })
    }

    // --- Track number ordering ------------------------------------------------

    @Test
    fun sortByTrackNumber_putsNumberedFirst_thenUnnumberedByTitle() {
        val tracks = listOf(
            track(1, "Zulu"),
            track(2, "Second", trackNumber = 2),
            track(3, "Alpha"),
            track(4, "First", trackNumber = 1),
        )
        assertEquals(listOf(4L, 2L, 3L, 1L), sortByTrackNumber(tracks).map { it.id })
    }

    @Test
    fun sortByAlbumThenTrack_ordersAlbumsFirst_thenTrackNumbers() {
        val tracks = listOf(
            track(1, "B2", album = "Beta", trackNumber = 2),
            track(2, "A-none", album = "Alpha"),
            track(3, "B1", album = "Beta", trackNumber = 1),
            track(4, "A1", album = "Alpha", trackNumber = 1),
        )
        assertEquals(listOf(4L, 2L, 3L, 1L), sortByAlbumThenTrack(tracks).map { it.id })
    }

    // --- Folder paths ---------------------------------------------------------

    @Test
    fun folderPathOf_normalisesSlashesAndDots() {
        assertEquals("", folderPathOf(null))
        assertEquals("", folderPathOf(""))
        assertEquals("", folderPathOf(" / "))
        assertEquals("Music/Album", folderPathOf("Music/Album/"))
        assertEquals("Music/Album", folderPathOf("/Music//Album/./"))
        assertEquals("Music", folderPathOf("./Music"))
    }

    @Test
    fun folderName_andParentFolder() {
        assertEquals(ROOT_FOLDER_NAME, folderName(""))
        assertEquals("Music", folderName("Music"))
        assertEquals("Album", folderName("Music/Album/"))
        assertNull(parentFolder(""))
        assertEquals("", parentFolder("Music"))
        assertEquals("Music", parentFolder("Music/Album"))
        assertEquals("Music/Album", parentFolder("Music/Album/Live"))
    }

    @Test
    fun folderPageTitle_usesFolderName_andFoldersAtRoot() {
        assertEquals(FOLDERS_TITLE, folderPageTitle(""))
        assertEquals(FOLDERS_TITLE, folderPageTitle(" / "))
        assertEquals("Music", folderPageTitle("Music"))
        assertEquals("Album", folderPageTitle("Music/Album/"))
    }

    @Test
    fun isFolderExcluded_matchesFolderAndItsSubfoldersOnly() {
        val excluded = setOf("Music/Hidden/", "")
        assertTrue(isFolderExcluded("Music/Hidden", excluded))
        assertTrue(isFolderExcluded("Music/Hidden/Live", excluded))
        assertFalse(isFolderExcluded("Music/Hidden2", excluded))
        assertFalse(isFolderExcluded("Music", excluded))
        assertFalse(isFolderExcluded("", excluded))
        assertFalse(isFolderExcluded("Podcasts", excluded))
    }

    // --- Folder tree ----------------------------------------------------------

    private val folderTracks = listOf(
        track(1, "Root One", folder = "", trackNumber = 2, durationMs = 60_000L),
        track(2, "Root Two", folder = "", trackNumber = 1, durationMs = 60_000L),
        track(3, "Root Unnumbered", folder = "", durationMs = 60_000L),
        track(4, "B Song", folder = "Music/Beta/", trackNumber = 2, durationMs = 60_000L),
        track(5, "B Song 2", folder = "Music/Beta", trackNumber = 1, durationMs = 60_000L),
        track(6, "Alpha Song", folder = "Music/Alpha", durationMs = 60_000L),
        track(7, "Top Song", folder = "Audiobooks", durationMs = 60_000L),
    )

    @Test
    fun buildFolderTree_buildsSortedTree_withCountsAndFallbackCover() {
        val root = buildFolderTree(folderTracks)

        assertEquals("", root.path)
        assertEquals(ROOT_FOLDER_NAME, root.name)
        assertEquals(listOf("Audiobooks", "Music"), root.folders.map { it.name })
        assertEquals(listOf("Root Two", "Root One", "Root Unnumbered"), root.tracks.map { it.title })

        val music = root.folders[1]
        assertEquals("Music", music.path)
        assertEquals(listOf("Alpha", "Beta"), music.folders.map { it.name })
        assertEquals(emptyList<Track>(), music.tracks)
        // A folder without its own songs takes the cover of its first subfolder with a song.
        assertEquals(6L, music.cover?.id)
        assertEquals(7, root.songCount)
        assertEquals(3, music.songCount)
        assertEquals(420_000L, root.durationMs)
        assertEquals(180_000L, music.durationMs)

        val beta = music.folders[1]
        assertEquals("Music/Beta", beta.path)
        assertEquals(listOf(5L, 4L), beta.tracks.map { it.id })
        assertEquals(5L, beta.cover?.id)
        assertEquals(6L, music.folders[0].cover?.id)
    }

    @Test
    fun buildFolderTree_leavesOutHiddenFoldersAndTheirSubfolders() {
        val root = buildFolderTree(folderTracks, setOf("Music/Beta"))
        assertEquals(listOf("Audiobooks", "Music"), root.folders.map { it.name })
        val music = root.folders[1]
        assertEquals(listOf("Alpha"), music.folders.map { it.name })
        assertEquals(emptyList<Long>(), music.tracks.map { it.id })
        assertEquals(listOf(6L), subtreeTracks(music).map { it.id })
        assertEquals(1, music.songCount)
        assertEquals(5, root.songCount)
        assertNull(findFolder(root, "Music/Beta"))

        val withoutMusic = buildFolderTree(folderTracks, setOf("Music"))
        assertEquals(listOf("Audiobooks"), withoutMusic.folders.map { it.name })
        assertEquals(4, withoutMusic.songCount)
    }

    @Test
    fun findFolder_findsRootNestedAndMissing() {
        val root = buildFolderTree(folderTracks)
        assertEquals("", findFolder(root, "")?.path)
        assertEquals(ROOT_FOLDER_NAME, findFolder(root, "/")?.name)
        assertEquals("Music/Beta", findFolder(root, "Music/Beta/")?.path)
        assertNull(findFolder(root, "Music/Gamma"))
        assertNull(findFolder(root, "Music/Alpha/TooDeep"))
    }

    @Test
    fun folderSummary_showsTheSongCountAndTotalLength() {
        val root = buildFolderTree(folderTracks)
        assertEquals("7 songs · 7 min", folderSummary(root))
        assertEquals("3 songs · 3 min", folderSummary(findFolder(root, "Music")!!))
        val solo = buildFolderTree(listOf(track(9, "Solo", folder = "Solo", durationMs = 30_000L)))
        assertEquals("1 song · <1 min", folderSummary(findFolder(solo, "Solo")!!))
    }

    @Test
    fun folderViewIsWiredIntoTheApp() {
        val app = sourceFile("ui/CodaApp.kt").readText()
        listOf(
            "data class Folder(val path: String) : CodaDetail",
            "is CodaDetail.Folder -> { kind = \"folder\"; arg = detail.path }",
            "\"folder\" -> CodaDetail.Folder(arg)",
            "is CodaDetail.Folder -> FolderScreen(controller, detail.path)",
        ).forEach { line -> assertTrue("CodaApp.kt should contain $line", app.contains(line)) }
        val library = sourceFile("ui/LibraryScreen.kt").readText()
        listOf(
            "QuickLink(CodaIcons.Folder, \"Folders\", \"Folders\", Modifier.weight(1f)) { controller.open(CodaDetail.Folder(\"\")) }",
            "SectionHeader(title = \"Folders\", onClick = { controller.open(CodaDetail.Folder(\"\")) })",
            "onClick = { controller.open(CodaDetail.Folder(folder.path)) },",
        ).forEach { line -> assertTrue("LibraryScreen.kt should contain $line", library.contains(line)) }
        val detail = sourceFile("ui/DetailScreens.kt").readText()
        listOf(
            "fun FolderScreen(controller: CodaController, path: String)",
            "buildFolderTree(tracks)",
            "findFolder(root, path)",
            "subtreeTracks(node)",
            "EmptyState(CodaIcons.Folder, \"Folder not found\", \"It may have been moved or removed from your library.\")",
        ).forEach { line -> assertTrue("DetailScreens.kt should contain $line", detail.contains(line)) }
    }

    private fun sourceFile(relative: String): File {
        val direct = File("src/main/java/app/phonokeep/player/$relative")
        return if (direct.isFile) direct else File("app/src/main/java/app/phonokeep/player/$relative")
    }

    @Test
    fun subtreeTracks_playsOwnSongsThenSubfoldersInNameOrder() {
        val root = buildFolderTree(folderTracks)
        assertEquals(listOf(2L, 1L, 3L, 7L, 6L, 5L, 4L), subtreeTracks(root).map { it.id })

        val music = findFolder(root, "Music")!!
        assertEquals(listOf(6L, 5L, 4L), subtreeTracks(music).map { it.id })
    }

    // --- Saved folder lists ---------------------------------------------------

    @Test
    fun folderList_roundTripsSpecialCharacters() {
        val folders = setOf("Music/Rock & Roll", "Björk/最愛", "Audiobooks", "Music/Rock & Roll/")
        val text = encodeFolderList(folders)

        assertEquals(setOf("Music/Rock & Roll", "Björk/最愛", "Audiobooks"), decodeFolderList(text))
        assertEquals(3, text.lines().size)
        assertTrue(text.lines().none { it.contains(" & ") })

        assertEquals("", encodeFolderList(emptySet()))
        assertEquals(emptySet<String>(), decodeFolderList(encodeFolderList(emptySet())))
        assertEquals(emptySet<String>(), decodeFolderList(null))
        assertEquals(emptySet<String>(), decodeFolderList("   "))
        assertEquals(setOf("Music/Rock"), decodeFolderList("Music/Rock/\n\nMusic/Rock\n"))
    }

    // --- Count labels and total length ---------------------------------------

    @Test
    fun countLabels_areSingularForOne() {
        assertEquals("0 songs", songCountLabel(0))
        assertEquals("1 song", songCountLabel(1))
        assertEquals("2 songs", songCountLabel(2))
        assertEquals("0 albums", albumCountLabel(0))
        assertEquals("1 album", albumCountLabel(1))
        assertEquals("3 albums", albumCountLabel(3))
        assertEquals("0 folders", folderCountLabel(0))
        assertEquals("1 folder", folderCountLabel(1))
        assertEquals("4 folders", folderCountLabel(4))
    }

    @Test
    fun formatTotalDuration_minutesAndHours() {
        assertEquals("<1 min", formatTotalDuration(0))
        assertEquals("<1 min", formatTotalDuration(59_999))
        assertEquals("<1 min", formatTotalDuration(-5_000))
        assertEquals("1 min", formatTotalDuration(60_000))
        assertEquals("42 min", formatTotalDuration(42 * 60_000L))
        assertEquals("59 min", formatTotalDuration(59 * 60_000L))
        assertEquals("1 h 00 min", formatTotalDuration(60 * 60_000L))
        assertEquals("1 h 05 min", formatTotalDuration(65 * 60_000L))
        assertEquals("2 h 05 min", formatTotalDuration(125 * 60_000L))
    }

    // --- Hidden folders on the song list --------------------------------------

    @Test
    fun visibleTracks_dropsHiddenFoldersAndTheirSubfolders() {
        assertEquals(folderTracks, visibleTracks(folderTracks, emptySet()))
        assertEquals(listOf(1L, 2L, 3L, 6L, 7L), visibleTracks(folderTracks, setOf("Music/Beta")).map { it.id })
        assertEquals(listOf(1L, 2L, 3L), visibleTracks(folderTracks, setOf("Music", "Audiobooks")).map { it.id })
    }

    // --- Artist links on Now Playing ------------------------------------------

    @Test
    fun trackArtistLinks_listsTagArtistsAndFeaturedArtistsOnce() {
        val song = track(1, "Paper Skies (feat. Atlas June)", artist = "Clara Vale & The Slow Pines")
        assertEquals(listOf("Clara Vale", "The Slow Pines", "Atlas June"), trackArtistLinks(song))

        val repeated = track(2, "Paper Skies (feat. clara vale)", artist = "Clara Vale & The Slow Pines")
        assertEquals(listOf("Clara Vale", "The Slow Pines"), trackArtistLinks(repeated))

        assertEquals(listOf(UNKNOWN_ARTIST), trackArtistLinks(track(3, "Song", artist = " ")))
        assertEquals(listOf("Adele"), trackArtistLinks(track(4, "Hello", artist = "Adele")))
    }

    @Test
    fun artistGroupFor_findsMultiArtistSongByEachArtist() {
        val tracks = listOf(
            track(1, "Paper Skies (feat. Atlas June)", artist = "Clara Vale & The Slow Pines", album = "Quiet Rooms"),
            track(2, "Blue Hour", artist = "Atlas June", album = "Paper Moons"),
            track(3, "Golden", artist = "Clara Vale", album = "Golden Hour"),
        )
        val slowPines = artistGroupFor(tracks, "the slow pines")
        assertEquals("The Slow Pines", slowPines?.name)
        assertEquals(listOf(1L), slowPines?.tracks?.map { it.id })
        assertEquals(1, slowPines?.albumCount)

        val clara = artistGroupFor(tracks, "Clara Vale")
        assertEquals(listOf(3L, 1L), clara?.tracks?.map { it.id })
        assertEquals(2, clara?.albumCount)

        // With artist splitting on, the Artists list already has the group.
        assertEquals(
            groupArtists(tracks, ArtistParsing(splitSeparators = true)).firstOrNull { it.name == "The Slow Pines" },
            artistGroupFor(tracks, "The Slow Pines", ArtistParsing(splitSeparators = true)),
        )
        assertNull(artistGroupFor(tracks, "Nobody"))
        assertNull(artistGroupFor(tracks, "  "))
    }
}
