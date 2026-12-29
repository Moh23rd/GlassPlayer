package app.phonokeep.player

import app.phonokeep.player.data.Track
import app.phonokeep.player.lyrics.ExternalLyricsStore
import app.phonokeep.player.lyrics.LyricsFile
import app.phonokeep.player.lyrics.lyricsFileKeys
import app.phonokeep.player.lyrics.lyricsFileStem
import app.phonokeep.player.lyrics.lyricsFolderLabel
import app.phonokeep.player.lyrics.lyricsKeysFor
import app.phonokeep.player.lyrics.matchLyricsFiles
import app.phonokeep.player.lyrics.normaliseLyricsKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsFilesTest {
    private fun track(id: Long, title: String, artist: String = "Artist") = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = "Album",
        durationMs = 180_000L,
        dateAddedSec = 1_000L,
    )

    @Test
    fun lyricsFileStem_dropsFolderAndLrcExtension() {
        assertEquals("Night Drive", lyricsFileStem("Night Drive.lrc"))
        assertEquals("Night Drive", lyricsFileStem("Music/Lyrics/Night Drive.LRC"))
        assertEquals("Night Drive", lyricsFileStem("Music\\Lyrics\\Night Drive.lrc"))
        assertEquals("Night Drive.old", lyricsFileStem("Night Drive.old.lrc"))
        assertEquals("NoExt", lyricsFileStem("NoExt"))
    }

    @Test
    fun normaliseLyricsKey_ignoresCaseSpacesAndPunctuation() {
        assertEquals("dont stop the music", normaliseLyricsKey("  Don't Stop!  The Music "))
        assertEquals("ac dc", normaliseLyricsKey("AC/DC"))
        assertEquals("", normaliseLyricsKey(" -- "))
    }

    @Test
    fun lyricsKeysFor_titleAndArtistForms() {
        assertEquals(
            listOf("night drive", "neon night drive", "night drive neon"),
            lyricsKeysFor("Night Drive", "Neon"),
        )
        assertEquals(listOf("night drive"), lyricsKeysFor("Night Drive", "Unknown artist"))
        assertEquals(listOf("night drive"), lyricsKeysFor("Night Drive", "  "))
        assertTrue(lyricsKeysFor("", "Neon").isEmpty())
    }

    @Test
    fun lyricsFileKeys_stripLeadingTrackNumbers() {
        assertEquals(listOf("01 night drive", "night drive"), lyricsFileKeys("01 - Night Drive.lrc"))
        assertEquals(listOf("7 night drive", "night drive"), lyricsFileKeys("7. Night Drive.lrc"))
        assertEquals(listOf("02 night drive", "night drive"), lyricsFileKeys("02.Night Drive.lrc"))
        assertEquals(listOf("neon night drive"), lyricsFileKeys("Neon - Night Drive.lrc"))
        // A plain space after a 1-3 digit track number is stripped too ("01 Title.lrc").
        assertEquals(listOf("01 night drive", "night drive"), lyricsFileKeys("01 Night Drive.lrc"))
        assertEquals(listOf("7 night drive", "night drive"), lyricsFileKeys("7 Night Drive.lrc"))
        assertEquals(listOf("1999 night drive"), lyricsFileKeys("1999 Night Drive.lrc"))
    }

    @Test
    fun matchLyricsFiles_matchesByTitleArtistTitleAndTitleArtist() {
        val tracks = listOf(
            track(1, "Night Drive", "Neon"),
            track(2, "Echo", "Neon"),
            track(3, "Rain", "Neon"),
            track(4, "No File", "Neon"),
        )
        val tracksWithNumberedFile = tracks + track(5, "Midnight", "Neon")
        val files = listOf(
            LyricsFile("01 - Night Drive.lrc", "uri1", "[00:01.00]night"),
            LyricsFile("02 Midnight.lrc", "uri5", "[00:01.00]midnight"),
            LyricsFile("Neon - Echo.lrc", "uri2", "[00:01.00]echo"),
            LyricsFile("Rain - Neon.LRC", "uri3", "[00:01.00]rain"),
            LyricsFile("Other Song.lrc", "uri4", "[00:01.00]other"),
        )
        val result = matchLyricsFiles(files, tracksWithNumberedFile)
        assertEquals("[00:01.00]night", result.matches[1L])
        assertEquals("[00:01.00]echo", result.matches[2L])
        assertEquals("[00:01.00]rain", result.matches[3L])
        assertNull(result.matches[4L])
        assertEquals("[00:01.00]midnight", result.matches[5L])
        assertEquals(4, result.matchedSongs)
        assertEquals(4, result.matchedFiles)
        assertEquals(5, result.files)
    }

    @Test
    fun matchLyricsFiles_ignoresCasePunctuationAndUnknownArtist() {
        val tracks = listOf(
            track(1, "Don't Stop!", "Unknown artist"),
            track(2, "Song", "Neon"),
        )
        val files = listOf(
            LyricsFile("dont stop.lrc", "a", "plain"),
            LyricsFile("NEON - SONG.lrc", "b", "synced"),
        )
        val result = matchLyricsFiles(files, tracks)
        assertEquals("plain", result.matches[1L])
        assertEquals("synced", result.matches[2L])
        assertEquals(2, result.matchedFiles)
    }

    @Test
    fun matchLyricsFiles_prefersFirstFileAndCountsFilesOnce() {
        val tracks = listOf(track(1, "Shared", "Neon"), track(2, "Shared", "Other"))
        val files = listOf(
            LyricsFile("Shared.lrc", "a", "first"),
            LyricsFile("Neon - Shared.lrc", "b", "second"),
        )
        val result = matchLyricsFiles(files, tracks)
        assertEquals("first", result.matches[1L])
        assertEquals("first", result.matches[2L])
        assertEquals(1, result.matchedFiles)
    }

    @Test
    fun matchLyricsFiles_emptyInputsGiveEmptyResult() {
        val result = matchLyricsFiles(emptyList(), listOf(track(1, "Song")))
        assertTrue(result.matches.isEmpty())
        assertEquals(0, result.files)
        assertEquals(0, result.matchedFiles)
    }

    @Test
    fun lyricsFolderLabel_showsTheFolderPath() {
        assertEquals(
            "Music/Lyrics",
            lyricsFolderLabel("content://com.android.externalstorage.documents/tree/primary%3AMusic%2FLyrics"),
        )
        assertEquals(
            "Lyrics",
            lyricsFolderLabel("content://com.android.externalstorage.documents/tree/primary%3ALyrics/document/primary%3ALyrics"),
        )
        assertEquals("Chosen folder", lyricsFolderLabel("content://com.android.externalstorage.documents/tree/primary%3A"))
        assertEquals("", lyricsFolderLabel(""))
    }

    @Test
    fun externalLyricsStore_publishesAndClears() {
        ExternalLyricsStore.clear()
        assertFalse(ExternalLyricsStore.scanned)
        assertNull(ExternalLyricsStore.lyricsFor(1L))

        ExternalLyricsStore.beginScan()
        assertTrue(ExternalLyricsStore.scanning)
        ExternalLyricsStore.publish(mapOf(1L to "[00:01.00]line"), files = 3, matched = 2)
        assertFalse(ExternalLyricsStore.scanning)
        assertTrue(ExternalLyricsStore.scanned)
        assertEquals("[00:01.00]line", ExternalLyricsStore.lyricsFor(1L))
        assertEquals(3, ExternalLyricsStore.totalFiles)
        assertEquals(2, ExternalLyricsStore.matchedFiles)

        ExternalLyricsStore.beginScan()
        ExternalLyricsStore.fail()
        // A failed scan drops stale matches and is not reported as scanned.
        assertFalse(ExternalLyricsStore.scanning)
        assertFalse(ExternalLyricsStore.scanned)
        assertTrue(ExternalLyricsStore.lyrics.isEmpty())
        assertEquals(0, ExternalLyricsStore.totalFiles)
        assertEquals(0, ExternalLyricsStore.matchedFiles)

        ExternalLyricsStore.clear()
        assertFalse(ExternalLyricsStore.scanned)
        assertTrue(ExternalLyricsStore.lyrics.isEmpty())
        assertEquals(0, ExternalLyricsStore.totalFiles)
        assertEquals(0, ExternalLyricsStore.matchedFiles)
    }
}
