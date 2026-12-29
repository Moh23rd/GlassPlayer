package app.phonokeep.player

import app.phonokeep.player.data.Track
import app.phonokeep.player.playlist.buildPlaylistImport
import app.phonokeep.player.playlist.encodeM3u
import app.phonokeep.player.playlist.importPlaylistName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The pure playlist import flow ([buildPlaylistImport]) and source checks for
 * the Song info and tag editor sheets.
 */
class TrackToolsTest {

    // --- Playlist import flow ---------------------------------------------------------

    @Test
    fun m3uImportTakesItsNameFromThePlaylistLineAndMatchesByUri() {
        val text = "#EXTM3U\n#PLAYLIST:Road Trip\n#EXTINF:180,The Wolves - Blue Moon\n" +
            "content://media/external/audio/media/1\n"
        val result = buildPlaylistImport(text, "whatever.m3u", library)

        assertNull(result.error)
        assertEquals("Road Trip", result.name)
        assertEquals(1, result.queries)
        assertEquals(listOf(1L), result.matched.map { it.id })
        assertEquals(1, result.summary.matched)
        assertEquals(0, result.summary.ambiguous)
        assertEquals(0, result.summary.missing)
        assertTrue(result.hasMatches)
    }

    @Test
    fun m3uImportUsesTheFileNameWhenThereIsNoPlaylistLine() {
        val text = "#EXTM3U\n#EXTINF:200,Jazz Trio - Moon River\n/storage/Music/Jazz/03 Moon River.mp3\n"
        val result = buildPlaylistImport(text, "C:\\Music\\Night Mix.m3u8", library)

        assertNull(result.error)
        assertEquals("Night Mix", result.name)
        assertEquals(listOf(3L), result.matched.map { it.id })
    }

    @Test
    fun encodedM3uRoundTripsThroughTheImportFlow() {
        val text = encodeM3u("Road Trip", listOf(library[0], library[2]))
        val result = buildPlaylistImport(text, "ignored.m3u", library)

        assertNull(result.error)
        assertEquals("Road Trip", result.name)
        assertEquals(2, result.queries)
        assertEquals(listOf(1L, 3L), result.matched.map { it.id })
        assertEquals(2, result.summary.matched)
    }

    @Test
    fun exportifyCsvImportCountsMatchedAndMissingSongs() {
        val text = "Track Name,Artist Name(s),Duration (ms)\n" +
            "Blue Moon,The Wolves,180000\n" +
            "Quiet Storm,Adele,200000\n" +
            "Missing Song,Nobody,1000\n"
        val result = buildPlaylistImport(text, "Road Trip.csv", library)

        assertNull(result.error)
        assertEquals("Road Trip", result.name)
        assertEquals(3, result.queries)
        assertEquals(listOf(1L, 5L), result.matched.map { it.id })
        assertEquals(2, result.summary.matched)
        assertEquals(0, result.summary.ambiguous)
        assertEquals(1, result.summary.missing)
    }

    @Test
    fun csvWithoutTheExportifyHeaderPassesTheErrorOn() {
        val result = buildPlaylistImport("Title,Artist\nA,B\n", "bad.csv", library)

        assertNotNull(result.error)
        assertEquals("bad", result.name)
        assertEquals(0, result.queries)
        assertTrue(result.matched.isEmpty())
        assertFalse(result.hasMatches)
    }

    @Test
    fun plainArtistTitleListMatchesByTitleAndArtist() {
        val text = "The Wolves - Blue Moon\nJazz Trio - Moon River\n"
        val result = buildPlaylistImport(text, "list.txt", library)

        assertNull(result.error)
        assertEquals("list", result.name)
        assertEquals(2, result.queries)
        assertEquals(listOf(1L, 3L), result.matched.map { it.id })
        assertEquals(2, result.summary.matched)
    }

    @Test
    fun aTitleThatFitsTwoSongsIsAmbiguousAndNotAdded() {
        val result = buildPlaylistImport("Blue Moon\n", "songs.txt", library)

        assertNull(result.error)
        assertEquals("songs", result.name)
        assertEquals(1, result.queries)
        assertTrue(result.matched.isEmpty())
        assertEquals(0, result.summary.matched)
        assertEquals(1, result.summary.ambiguous)
        assertFalse(result.hasMatches)
    }

    @Test
    fun anEmptyFileReportsAnErrorAndTheDefaultName() {
        val result = buildPlaylistImport("", "", library)

        assertEquals("Imported playlist", result.name)
        assertNotNull(result.error)
        assertEquals(0, result.queries)
        assertTrue(result.matched.isEmpty())
        assertEquals("The file has no songs in it.", result.error)
    }

    @Test
    fun importNamesAreCleanedAndKeepTheFileNameStem() {
        assertEquals("My Mix", importPlaylistName("#EXTM3U\n", "  My   Mix .m3u"))
        assertEquals("Imported playlist", importPlaylistName("", ""))
        assertEquals("Road Trip", importPlaylistName("\uFEFF#EXTM3U\n#PLAYLIST:Road Trip\n", "x.txt"))
    }

    @Test
    fun aByteOrderMarkDoesNotStopTheImport() {
        val result = buildPlaylistImport("\uFEFFThe Wolves - Blue Moon\n", "bom.txt", library)

        assertNull(result.error)
        assertEquals(listOf(1L), result.matched.map { it.id })
    }

    // --- Wiring in the UI source -------------------------------------------------------

    @Test
    fun songInfoAndTagEditorSheetsUseTheExistingEngines() {
        val sheet = sourceFile("ui/TrackInfoSheets.kt").readText()
        assertTrue(sheet.contains("fun SongInfoSheet(controller: CodaController, track: Track)"))
        assertTrue(sheet.contains("fun TagEditorSheet(controller: CodaController, track: Track)"))
        assertTrue(sheet.contains("FileInfoStore.ensure(context, track)"))
        assertTrue(sheet.contains("fileInfoRows(track, info)"))
        assertTrue(sheet.contains("FileInfoStore.version"))
        assertTrue(sheet.contains("MetadataWriter.read(context, track)"))
        assertTrue(sheet.contains("MetadataWriter.save(context, track, title.trim(), artist.trim(), album.trim(), lyrics, CoverChange.Keep)"))
        assertTrue(sheet.contains("MediaStore.createWriteRequest(context.contentResolver, listOf(Uri.parse(track.uri)))"))
        assertTrue(sheet.contains("ActivityResultContracts.StartIntentSenderForResult()"))
        assertTrue(sheet.contains("controller.requestLibrary()"))
        assertFalse(sheet.contains("androidx.compose.material"))
    }

    @Test
    fun trackInfoSheetsUseTheExpectedEnglishStrings() {
        val sheet = sourceFile("ui/TrackInfoSheets.kt").readText()
        listOf(
            "Song info",
            "Edit tags",
            "Reading the tags…",
            "The tags of this file cannot be edited.",
            "Title",
            "Artist",
            "Album",
            "Lyrics",
            "Save",
            "Saving…",
            "Tags saved.",
            "The tags could not be saved.",
            "The tags were not changed.",
        ).forEach { text -> assertTrue("TrackInfoSheets should use \"$text\"", sheet.contains("\"$text\"")) }
    }

    @Test
    fun trackToolsAndPlaylistImportAreWiredIntoTheApp() {
        val app = sourceFile("ui/CodaApp.kt").readText()
        listOf(
            "data class SongInfo(val track: Track) : CodaSheetState",
            "data class TagEditor(val track: Track) : CodaSheetState",
            "SheetAction(CodaIcons.Pencil, \"Edit tags\") { controller.sheet = CodaSheetState.TagEditor(track) }",
            "SheetAction(CodaIcons.Stats, \"Song info\") { controller.sheet = CodaSheetState.SongInfo(track) }",
            "is CodaSheetState.SongInfo -> SongInfoSheet(controller, state.track)",
            "is CodaSheetState.TagEditor -> TagEditorSheet(controller, state.track)",
        ).forEach { line -> assertTrue("CodaApp.kt should contain $line", app.contains(line)) }
        val trackMenu = app.substringAfter("is CodaSheetState.TrackMenu ->").substringBefore("is CodaSheetState.NowPlayingMore ->")
        assertTrue("the track menu should offer Edit tags", trackMenu.contains("\"Edit tags\""))
        assertTrue("the track menu should offer Song info", trackMenu.contains("\"Song info\""))
        val nowPlayingMenu = app.substringAfter("is CodaSheetState.NowPlayingMore ->").substringBefore("is CodaSheetState.AddToPlaylist ->")
        assertTrue("the now playing menu should offer Edit tags", nowPlayingMenu.contains("\"Edit tags\""))
        assertTrue("the now playing menu should offer Song info", nowPlayingMenu.contains("\"Song info\""))
        val detail = sourceFile("ui/DetailScreens.kt").readText()
        listOf(
            "ActivityResultContracts.OpenDocument()",
            "buildPlaylistImport(picked.first, picked.second, controller.tracks)",
            "PlaylistStore.create(pickContext, result.name, result.matched.map { it.id })",
            "controller.open(CodaDetail.Playlist(created.id))",
            "CodaText(\"Import playlist\"",
        ).forEach { line -> assertTrue("DetailScreens.kt should contain $line", detail.contains(line)) }
    }

    // --- Helpers ------------------------------------------------------------------------

    private fun sourceFile(relative: String): File {
        val direct = File("src/main/java/app/phonokeep/player/$relative")
        return if (direct.isFile) direct else File("app/src/main/java/app/phonokeep/player/$relative")
    }

    private fun track(
        id: Long,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
        durationMs: Long = 180_000L,
    ) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        dateAddedSec = 1_000L,
    )

    private val library = listOf(
        track(1, "Blue Moon", artist = "The Wolves"),
        track(2, "Sunrise", artist = "The Wolves"),
        track(3, "Moon River", artist = "Jazz Trio"),
        track(4, "Blue Moon", artist = "Adele"),
        track(5, "Quiet Storm", artist = "Adele"),
    )
}
