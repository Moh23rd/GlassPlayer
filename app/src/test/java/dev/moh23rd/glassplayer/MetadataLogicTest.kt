package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.library.MetadataField
import dev.moh23rd.glassplayer.library.collapseSpaces
import dev.moh23rd.glassplayer.library.coverExtensionFor
import dev.moh23rd.glassplayer.library.coverFileName
import dev.moh23rd.glassplayer.library.isAllCaps
import dev.moh23rd.glassplayer.library.metadataSuggestions
import dev.moh23rd.glassplayer.library.sniffImageMime
import dev.moh23rd.glassplayer.library.titleCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataLogicTest {
    // --- Cleanup suggestions -------------------------------------------------------

    @Test
    fun cleanTags_giveNoSuggestions() {
        assertTrue(metadataSuggestions("Night Drive", "Neon", "Midnight").isEmpty())
        assertTrue(metadataSuggestions("", "Ok", "").isEmpty())
    }

    @Test
    fun extraSpaces_areSuggested() {
        val suggestions = metadataSuggestions("  Night   Drive ", "Neon", "Midnight")
        assertEquals(1, suggestions.size)
        val s = suggestions.single()
        assertEquals(MetadataField.Title, s.field)
        assertEquals("Title", s.label)
        assertEquals("Night Drive", s.suggested)
        assertEquals("Extra spaces", s.reason)
    }

    @Test
    fun allCaps_isSuggestedAsTitleCase() {
        val suggestions = metadataSuggestions("NIGHT DRIVE", "neon", "THE MIDNIGHT ALBUM")
        assertEquals(listOf(MetadataField.Title, MetadataField.Album), suggestions.map { it.field })
        assertEquals("Night Drive", suggestions[0].suggested)
        assertEquals("All capitals", suggestions[0].reason)
        assertEquals("The Midnight Album", suggestions[1].suggested)
    }

    @Test
    fun mixedMixOfProblems_isFixedTogether() {
        val suggestions = metadataSuggestions("  NIGHT   DRIVE ", "OK", "Album")
        assertEquals(2, suggestions.size)
        assertEquals("Night Drive", suggestions[0].suggested)
        assertEquals("Extra spaces and all capitals", suggestions[0].reason)
        assertEquals("Ok", suggestions[1].suggested)
        assertEquals("All capitals", suggestions[1].reason)
    }

    @Test
    fun helpers_collapseSpacesAndDetectCaps() {
        assertEquals("a b c", collapseSpaces("  a \t b\n c  "))
        assertTrue(isAllCaps("HELLO WORLD"))
        assertTrue(isAllCaps("DJ 2"))
        assertFalse(isAllCaps("Hello"))
        assertFalse(isAllCaps("123"))
        assertFalse(isAllCaps(""))
        assertEquals("Hello World", titleCase("  HELLO   WORLD "))
        assertEquals("A B", titleCase("a b"))
    }

    // --- Cover images ---------------------------------------------------------------

    @Test
    fun sniffImageMime_recognisesSupportedImages() {
        assertEquals("image/jpeg", sniffImageMime(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())))
        assertEquals("image/png", sniffImageMime(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 0x0D)))
        val webp = "RIFF".toByteArray() + byteArrayOf(0, 0, 0, 0) + "WEBP".toByteArray()
        assertEquals("image/webp", sniffImageMime(webp))
        assertEquals("image/gif", sniffImageMime("GIF89a".toByteArray()))
        assertEquals("image/bmp", sniffImageMime(byteArrayOf('B'.code.toByte(), 'M'.code.toByte(), 1, 2)))
    }

    @Test
    fun sniffImageMime_rejectsOtherData() {
        assertNull(sniffImageMime(ByteArray(0)))
        assertNull(sniffImageMime("not an image".toByteArray()))
        assertNull(sniffImageMime(byteArrayOf(0xFF.toByte(), 0xD8.toByte())))
        assertNull(sniffImageMime("RIFF".toByteArray() + ByteArray(4) + "WAVE".toByteArray()))
    }

    @Test
    fun coverFileNames_areSafeAndReadable() {
        assertEquals("Neon - Night Drive.jpg", coverFileName("Night Drive", "Neon", "image/jpeg"))
        assertEquals("Neon - Night Drive.png", coverFileName("Night Drive", "Neon", "image/PNG"))
        assertEquals("Night Drive.webp", coverFileName("Night Drive", "Unknown artist", "image/webp"))
        assertEquals("Cover.jpg", coverFileName("Unknown title", "", "image/jpeg"))
        assertEquals("A_B - C_D.jpg", coverFileName("C/D", "A:B", "image/jpeg"))
        assertEquals("jpg", coverExtensionFor("image/jpeg"))
        assertEquals("png", coverExtensionFor("image/png"))
        assertEquals("webp", coverExtensionFor("image/webp"))
        assertEquals("jpg", coverExtensionFor("application/octet-stream"))
    }
}
