package app.phonokeep.player

import app.phonokeep.player.artwork.ArtworkFolderIndex
import app.phonokeep.player.artwork.ArtworkSettings
import app.phonokeep.player.artwork.ArtworkSource
import app.phonokeep.player.artwork.albumFolderKey
import app.phonokeep.player.artwork.artistFileKey
import app.phonokeep.player.artwork.artistImageKeysFor
import app.phonokeep.player.artwork.artworkCacheKey
import app.phonokeep.player.artwork.artworkCandidates
import app.phonokeep.player.artwork.artworkFolderLabel
import app.phonokeep.player.artwork.coverPriority
import app.phonokeep.player.artwork.folderCoverKeysFor
import app.phonokeep.player.artwork.isCoverFileName
import app.phonokeep.player.artwork.isImageFileName
import app.phonokeep.player.artwork.normaliseArtworkKey
import app.phonokeep.player.artwork.pickBestCoverFile
import app.phonokeep.player.artwork.pruneCacheFiles
import app.phonokeep.player.data.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ArtworkSegment14Test {
    private fun track(
        id: Long = 1,
        uri: String = "content://media/external/audio/media/1",
        artist: String = "The Beatles",
        album: String = "Abbey Road",
        folder: String = "Music/Abbey Road",
        modified: Long = 1000L,
    ) = Track(
        id = id,
        uri = uri,
        title = "Come Together",
        artist = artist,
        album = album,
        durationMs = 259000L,
        dateAddedSec = 10L,
        fileModifiedSec = modified,
        folder = folder,
    )
    // --- Artwork sources --------------------------------------------------------------

    @Test
    fun coverFileNamesAndPriority() {
        assertTrue(isCoverFileName("cover.jpg"))
        assertTrue(isCoverFileName("COVER.PNG"))
        assertTrue(isCoverFileName("folder.jpeg"))
        assertTrue(isCoverFileName("front.webp"))
        assertFalse(isCoverFileName("song.mp3"))
        assertFalse(isCoverFileName("cover.txt"))
        assertTrue(isImageFileName("Artist.png"))
        assertFalse(isImageFileName("Artist.gif"))
        assertEquals("cover.webp", pickBestCoverFile(listOf("artwork.jpg", "folder.png", "cover.webp")))
        assertEquals("folder.jpg", pickBestCoverFile(listOf("folder.jpg", "front.jpg")))
        assertNull(pickBestCoverFile(listOf("notes.txt", "song.mp3")))
        assertTrue(coverPriority("cover.jpg") < coverPriority("folder.jpg"))
        assertTrue(coverPriority("cover.jpg") < coverPriority("artwork.jpg"))
    }

    @Test
    fun folderAndArtistKeys() {
        assertEquals("abbey road", albumFolderKey("Music/Abbey Road/"))
        assertEquals("abbey road", albumFolderKey("Music\\Abbey Road"))
        assertEquals("", albumFolderKey(""))
        assertEquals("dont stop", normaliseArtworkKey("Don't Stop!"))
        assertEquals(listOf("abbey road"), folderCoverKeysFor(track(album = "Abbey Road")))
        assertEquals(listOf("abbey road"), folderCoverKeysFor(track(folder = "Music Folder/Abbey Road")))
        assertEquals(listOf("the beatles"), artistImageKeysFor(track()))
        assertTrue(artistImageKeysFor(track(artist = "Unknown artist")).isEmpty())
        assertTrue(artistImageKeysFor(track(artist = "  ")).isEmpty())
        assertEquals("the beatles", artistFileKey("The Beatles.jpg"))
        assertEquals("Music/Artwork", artworkFolderLabel("content://com.android.externalstorage.documents/tree/primary%3AMusic%2FArtwork"))
        assertEquals("", artworkFolderLabel(""))
    }

    @Test
    fun artworkCandidatesFollowSourcesInOrder() {
        val index = ArtworkFolderIndex(
            folderCovers = mapOf("abbey road" to "content://cover"),
            artistImages = mapOf("the beatles" to "content://artist"),
        )
        val all = artworkCandidates(track(), ArtworkSettings(), index)
        assertEquals(
            listOf(ArtworkSource.Embedded, ArtworkSource.FolderCover, ArtworkSource.ArtistImage),
            all.map { it.source },
        )
        assertEquals("content://cover", all[1].location)
        assertEquals("content://artist", all[2].location)

        val embeddedOnly = artworkCandidates(
            track(),
            ArtworkSettings(embedded = true, folderCovers = false, artistImages = false),
            index,
        )
        assertEquals(listOf(ArtworkSource.Embedded), embeddedOnly.map { it.source })

        val localOnly = artworkCandidates(
            track(),
            ArtworkSettings(embedded = false, folderCovers = true, artistImages = true),
            index,
        )
        assertEquals(listOf(ArtworkSource.FolderCover, ArtworkSource.ArtistImage), localOnly.map { it.source })

        val noMatch = artworkCandidates(track(folder = "Other", album = "Other", artist = "Nobody"), ArtworkSettings(), index)
        assertEquals(listOf(ArtworkSource.Embedded), noMatch.map { it.source })
        assertTrue(artworkCandidates(track(uri = ""), ArtworkSettings(), ArtworkFolderIndex()).isEmpty())
    }

    @Test
    fun artworkCacheKeyFollowsFileAndSettings() {
        val base = artworkCacheKey(track(), ArtworkSettings())
        assertEquals(base, artworkCacheKey(track(), ArtworkSettings()))
        assertNotEquals(base, artworkCacheKey(track(modified = 2000L), ArtworkSettings()))
        assertNotEquals(base, artworkCacheKey(track(), ArtworkSettings(folderCovers = false)))
        assertNotEquals(base, artworkCacheKey(track(), ArtworkSettings(artworkFolderUri = "content://tree/1")))
        assertEquals(40, base.length)
    }
    // --- Cache trimming -----------------------------------------------------------------

    @Test
    fun pruneCacheFilesRemovesOldestUntilUnderLimit() {
        val dir = Files.createTempDirectory("art-cache-test").toFile()
        try {
            val a = File(dir, "a.bin").apply { writeBytes(ByteArray(60) { 1 }); setLastModified(1_000L) }
            val b = File(dir, "b.bin").apply { writeBytes(ByteArray(60) { 2 }); setLastModified(2_000L) }
            val c = File(dir, "c.bin").apply { writeBytes(ByteArray(60) { 3 }); setLastModified(3_000L) }
            val deleted = pruneCacheFiles(dir, limitBytes = 130L, keep = "c.bin")
            assertEquals(1, deleted)
            assertFalse(a.exists())
            assertTrue(b.exists())
            assertTrue(c.exists())
            assertEquals(0, pruneCacheFiles(dir, limitBytes = 1_000L))
            assertEquals(2, pruneCacheFiles(dir, limitBytes = 0L))
            assertEquals(0, pruneCacheFiles(File(dir, "missing"), 100L))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun pruneCacheFilesKeepsTheEntryJustWritten() {
        val dir = Files.createTempDirectory("art-cache-keep").toFile()
        try {
            val keep = File(dir, "keep.bin").apply { writeBytes(ByteArray(80) { 1 }); setLastModified(1_000L) }
            val old = File(dir, "old.bin").apply { writeBytes(ByteArray(80) { 2 }); setLastModified(2_000L) }
            val deleted = pruneCacheFiles(dir, limitBytes = 100L, keep = keep.name)
            assertEquals(1, deleted)
            assertTrue(keep.exists())
            assertFalse(old.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
