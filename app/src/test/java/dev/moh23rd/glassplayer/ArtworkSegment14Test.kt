package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.artwork.AppIcon
import dev.moh23rd.glassplayer.artwork.ArtPalette
import dev.moh23rd.glassplayer.artwork.ArtPaletteEntry
import dev.moh23rd.glassplayer.artwork.ArtworkFolderIndex
import dev.moh23rd.glassplayer.artwork.ArtworkSettings
import dev.moh23rd.glassplayer.artwork.ArtworkSource
import dev.moh23rd.glassplayer.artwork.DEFAULT_ART_PALETTE
import dev.moh23rd.glassplayer.artwork.MAX_CACHED_ART_PALETTES
import dev.moh23rd.glassplayer.artwork.NowPlayingBackground
import dev.moh23rd.glassplayer.artwork.NowPlayingSettings
import dev.moh23rd.glassplayer.artwork.PaletteAccuracy
import dev.moh23rd.glassplayer.artwork.THEME_PRESETS
import dev.moh23rd.glassplayer.artwork.albumFolderKey
import dev.moh23rd.glassplayer.artwork.appIconAlias
import dev.moh23rd.glassplayer.artwork.artGradient
import dev.moh23rd.glassplayer.artwork.artistFileKey
import dev.moh23rd.glassplayer.artwork.artistImageKeysFor
import dev.moh23rd.glassplayer.artwork.artworkCacheKey
import dev.moh23rd.glassplayer.artwork.artworkCandidates
import dev.moh23rd.glassplayer.artwork.artworkFolderLabel
import dev.moh23rd.glassplayer.artwork.blendArgb
import dev.moh23rd.glassplayer.artwork.coverPriority
import dev.moh23rd.glassplayer.artwork.decodeArtPalette
import dev.moh23rd.glassplayer.artwork.decodeArtPaletteCache
import dev.moh23rd.glassplayer.artwork.decodeArtworkSettings
import dev.moh23rd.glassplayer.artwork.decodeNowPlayingSettings
import dev.moh23rd.glassplayer.artwork.encodeArtPalette
import dev.moh23rd.glassplayer.artwork.encodeArtPaletteCache
import dev.moh23rd.glassplayer.artwork.encodeArtworkSettings
import dev.moh23rd.glassplayer.artwork.encodeNowPlayingSettings
import dev.moh23rd.glassplayer.artwork.extractPalette
import dev.moh23rd.glassplayer.artwork.findArtPalette
import dev.moh23rd.glassplayer.artwork.folderCoverKeysFor
import dev.moh23rd.glassplayer.artwork.isCoverFileName
import dev.moh23rd.glassplayer.artwork.isImageFileName
import dev.moh23rd.glassplayer.artwork.normaliseArtworkKey
import dev.moh23rd.glassplayer.artwork.pickBestCoverFile
import dev.moh23rd.glassplayer.artwork.pruneCacheFiles
import dev.moh23rd.glassplayer.artwork.withArtPalette
import dev.moh23rd.glassplayer.data.Track
import dev.supergooey.materialglass.ui.theme.ThemeMode
import dev.supergooey.materialglass.ui.theme.decodeThemeMode
import dev.supergooey.materialglass.ui.theme.resolveThemeDark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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

    // --- Palette extraction ---------------------------------------------------------

    @Test
    fun palettePicksTheMostCommonColourAsDominant() {
        val red = 0xFFC82828.toInt()
        val blue = 0xFF2850DC.toInt()
        val pixels = IntArray(100) { index -> if (index < 80) red else blue }
        val palette = extractPalette(pixels)
        assertEquals(red, palette.dominant)
        assertEquals(0xFF shl 24, palette.vibrant and 0xFF000000.toInt())
        assertEquals(0xFF shl 24, palette.muted and 0xFF000000.toInt())
        assertEquals(0xFF shl 24, palette.light and 0xFF000000.toInt())
        assertEquals(0xFF shl 24, palette.dark and 0xFF000000.toInt())
        // Deterministic: the same pixels always give the same palette.
        assertEquals(palette, extractPalette(pixels))
        assertEquals(palette, extractPalette(pixels, PaletteAccuracy.High))
    }

    @Test
    fun paletteFallsBackToDefaultWithNoUsablePixels() {
        assertEquals(DEFAULT_ART_PALETTE, extractPalette(IntArray(0)))
        assertEquals(DEFAULT_ART_PALETTE, extractPalette(IntArray(16) { 0x00123456 }))
    }

    @Test
    fun paletteFindsLightAndDarkColours() {
        val pixels = IntArray(12) { index ->
            when {
                index < 6 -> 0xFFF0F0F0.toInt()
                index < 10 -> 0xFF102030.toInt()
                else -> 0xFFB03030.toInt()
            }
        }
        val palette = extractPalette(pixels)
        assertEquals(0xFFF0F0F0.toInt(), palette.light)
        assertEquals(0xFF102030.toInt(), palette.dark)
    }

    @Test
    fun paletteEncodingRoundTrips() {
        val palette = ArtPalette(0xFF112233.toInt(), 0xFF445566.toInt(), 0xFF778899.toInt(), 0xFFAABBCC.toInt(), 0xFF010203.toInt())
        assertEquals(palette, decodeArtPalette(encodeArtPalette(palette)))
        assertNull(decodeArtPalette("nonsense"))
        assertNull(decodeArtPalette("ff,ee,dd"))
        assertNull(decodeArtPalette(null))
    }

    @Test
    fun paletteCacheKeepsNewestEntriesAndChecksTheFileTime() {
        val first = ArtPalette(1, 2, 3, 4, 5)
        val second = ArtPalette(6, 7, 8, 9, 10)
        val third = ArtPalette(11, 12, 13, 14, 15)
        var entries = withArtPalette(emptyList(), "song-a", 100L, first)
        entries = withArtPalette(entries, "song-b", 200L, second)
        entries = withArtPalette(entries, "song-a", 300L, third)
        assertEquals(listOf("song-a", "song-b"), entries.map { it.key })
        assertEquals(third, findArtPalette(entries, "song-a", 300L))
        assertNull(findArtPalette(entries, "song-a", 100L))
        entries = withArtPalette(entries, "song-c", 400L, first, maxEntries = 2)
        assertEquals(listOf("song-c", "song-a"), entries.map { it.key })
        assertEquals(MAX_CACHED_ART_PALETTES, withArtPalette(List(MAX_CACHED_ART_PALETTES + 5) { ArtPaletteEntry("k$it", 1L, first) }, "new", 2L, second).size)
    }

    @Test
    fun paletteCacheTextRoundTripsAndSkipsBadLines() {
        val entries = listOf(
            ArtPaletteEntry("content://song/1", 10L, DEFAULT_ART_PALETTE),
            ArtPaletteEntry("content://song/2", 20L, ArtPalette(1, 2, 3, 4, 5)),
        )
        val text = encodeArtPaletteCache(entries)
        assertEquals(entries, decodeArtPaletteCache(text))
        val mixed = "content://song/1|10|${encodeArtPalette(DEFAULT_ART_PALETTE)}\nbroken line\n|1|bad"
        assertEquals(1, decodeArtPaletteCache(mixed).size)
        assertTrue(decodeArtPaletteCache("").isEmpty())
        assertTrue(decodeArtPaletteCache(null).isEmpty())
    }

    @Test
    fun gradientHasThreeOpaqueColoursAndBlendWorks() {
        val gradient = artGradient(DEFAULT_ART_PALETTE, dark = true)
        assertEquals(3, gradient.size)
        gradient.forEach { colour -> assertEquals(0xFF shl 24, colour and 0xFF000000.toInt()) }
        val darkGradient = artGradient(DEFAULT_ART_PALETTE, dark = true)
        val lightGradient = artGradient(DEFAULT_ART_PALETTE, dark = false)
        assertNotEquals(darkGradient, lightGradient)
        assertEquals(0xFF808080.toInt(), blendArgb(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.5f))
        assertEquals(0xFF112233.toInt(), blendArgb(0xFF112233.toInt(), 0xFFFFFFFF.toInt(), 0f))
        assertEquals(0xFFFFFFFF.toInt(), blendArgb(0xFF112233.toInt(), 0xFFFFFFFF.toInt(), 2f))
        assertTrue(PaletteAccuracy.High.maxSamples > PaletteAccuracy.Standard.maxSamples)
        assertTrue(PaletteAccuracy.High.bits > PaletteAccuracy.Standard.bits)
    }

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

    @Test
    fun artworkAndNowPlayingSettingsRoundTrip() {
        val artwork = ArtworkSettings(
            embedded = false,
            folderCovers = true,
            artistImages = false,
            lowRamDecoding = true,
            artworkFolderUri = "content://tree/art",
        )
        val restored = decodeArtworkSettings(encodeArtworkSettings(artwork)).copy(artworkFolderUri = artwork.artworkFolderUri)
        assertEquals(artwork, restored)
        assertEquals(ArtworkSettings(), decodeArtworkSettings(null))
        assertEquals(ArtworkSettings(), decodeArtworkSettings("bad|data"))

        val nowPlaying = NowPlayingSettings(
            background = NowPlayingBackground.CoverColours,
            globalTheme = true,
            blurEnabled = false,
            blurOnOpen = false,
            blurBehindNavigation = true,
        )
        assertEquals(nowPlaying, decodeNowPlayingSettings(encodeNowPlayingSettings(nowPlaying)))
        assertEquals(NowPlayingSettings(), decodeNowPlayingSettings(null))
        assertEquals(NowPlayingSettings(), decodeNowPlayingSettings("Bogus|maybe"))
    }

    // --- Themes and icons -------------------------------------------------------------

    @Test
    fun themeModeResolvesDarkCorrectly() {
        assertFalse(resolveThemeDark(ThemeMode.Light, systemDark = true))
        assertTrue(resolveThemeDark(ThemeMode.Dark, systemDark = false))
        assertTrue(resolveThemeDark(ThemeMode.System, systemDark = true))
        assertFalse(resolveThemeDark(ThemeMode.System, systemDark = false))
        assertEquals(ThemeMode.Dark, decodeThemeMode("Dark"))
        assertNull(decodeThemeMode("Unknown"))
        assertNull(decodeThemeMode(null))
    }

    @Test
    fun presetsAndIconsAreDistinct() {
        assertEquals(6, THEME_PRESETS.size)
        assertEquals(6, THEME_PRESETS.map { it.id }.distinct().size)
        assertEquals(0xFF3F6FD8, THEME_PRESETS.first().seedArgb)
        assertEquals(6, AppIcon.entries.size)
        assertEquals(5, AppIcon.entries.count { it != AppIcon.Default })
        assertEquals(6, AppIcon.entries.map { it.aliasSuffix }.distinct().size)
        val aliases = AppIcon.entries.map { appIconAlias(it) }
        assertEquals(6, aliases.distinct().size)
        assertTrue(aliases.all { it.startsWith("dev.moh23rd.glassplayer.") })
        assertNotNull(AppIcon.entries.firstOrNull { appIconAlias(it) == "dev.moh23rd.glassplayer.IconMoon" })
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
