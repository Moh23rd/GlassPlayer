package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.bookmarks.Bookmark
import dev.moh23rd.glassplayer.bookmarks.BOOKMARK_LABEL_MAX
import dev.moh23rd.glassplayer.bookmarks.addBookmark
import dev.moh23rd.glassplayer.bookmarks.bookmarksForTrack
import dev.moh23rd.glassplayer.bookmarks.decodeBookmarks
import dev.moh23rd.glassplayer.bookmarks.defaultBookmarkLabel
import dev.moh23rd.glassplayer.bookmarks.deleteBookmark
import dev.moh23rd.glassplayer.bookmarks.deleteBookmarksForTrack
import dev.moh23rd.glassplayer.bookmarks.encodeBookmarks
import dev.moh23rd.glassplayer.bookmarks.nextBookmarkId
import dev.moh23rd.glassplayer.bookmarks.renameBookmark
import dev.moh23rd.glassplayer.bookmarks.sanitizeBookmarkLabel
import dev.moh23rd.glassplayer.bookmarks.sortedBookmarks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookmarkLogicTest {
    @Test
    fun sanitizeLabel_stripsSeparatorsAndExtraSpaces() {
        assertEquals("Chorus fast part", sanitizeBookmarkLabel("  Chorus | fast\npart  "))
        assertEquals("", sanitizeBookmarkLabel("   "))
        assertEquals("hello world", sanitizeBookmarkLabel("hello\r\nworld"))
        assertEquals(40, BOOKMARK_LABEL_MAX)
        assertEquals("a".repeat(BOOKMARK_LABEL_MAX), sanitizeBookmarkLabel("a".repeat(80)))
    }

    @Test
    fun defaultLabel_usesTheTime() {
        assertEquals("At 1:23", defaultBookmarkLabel(83_000))
        assertEquals("At 0:00", defaultBookmarkLabel(-10))
        assertEquals("At 1:02:03", defaultBookmarkLabel(3_723_000))
    }

    @Test
    fun nextId_isOneMoreThanTheLargest() {
        assertEquals(1L, nextBookmarkId(emptyList()))
        assertEquals(8L, nextBookmarkId(listOf(Bookmark(1, 1, 0, "a", 0), Bookmark(7, 1, 0, "b", 0))))
    }

    @Test
    fun addBookmark_usesDefaultLabelAndClampsPosition() {
        val list = addBookmark(emptyList(), trackId = 5, positionMs = 83_000, createdAtSec = 100)
        assertEquals(1, list.size)
        val b = list[0]
        assertEquals(1L, b.id)
        assertEquals(5L, b.trackId)
        assertEquals(83_000L, b.positionMs)
        assertEquals("At 1:23", b.label)
        assertEquals(100L, b.createdAtSec)

        val clamped = addBookmark(emptyList(), trackId = 5, positionMs = -50, createdAtSec = 100)
        assertEquals(0L, clamped[0].positionMs)
        assertEquals("At 0:00", clamped[0].label)
    }

    @Test
    fun addBookmark_sanitizesCustomLabel() {
        val list = addBookmark(emptyList(), trackId = 5, positionMs = 10_000, label = "  Solo | here  ", createdAtSec = 100)
        assertEquals("Solo here", list[0].label)
    }

    @Test
    fun addBookmark_updatesNearbyBookmarkOnSameTrack() {
        val first = addBookmark(emptyList(), trackId = 5, positionMs = 83_000, label = "Verse", createdAtSec = 100)
        val updated = addBookmark(first, trackId = 5, positionMs = 84_200, label = "Hook", createdAtSec = 200)
        assertEquals(1, updated.size)
        assertEquals(1L, updated[0].id)
        assertEquals(84_200L, updated[0].positionMs)
        assertEquals("Hook", updated[0].label)
        assertEquals(100L, updated[0].createdAtSec)

        // Exactly at the dedupe edge (1500 ms) still updates; 1 ms more adds a new one.
        val edge = addBookmark(first, trackId = 5, positionMs = 84_500, label = "Edge")
        assertEquals(1, edge.size)
        val apart = addBookmark(first, trackId = 5, positionMs = 84_600, label = "Far")
        assertEquals(2, apart.size)
        assertEquals("Far", apart[1].label)
        assertEquals(2L, apart[1].id)

        // Another song at the same spot is a separate bookmark.
        val otherTrack = addBookmark(first, trackId = 6, positionMs = 83_000)
        assertEquals(2, otherTrack.size)
    }

    @Test
    fun renameBookmark_changesOnlyThatBookmark() {
        val list = addBookmark(addBookmark(emptyList(), 5, 30_000, createdAtSec = 1), 5, 90_000, createdAtSec = 2)
        val renamed = renameBookmark(list, id = 2, label = "  Big  chorus ")
        assertEquals("Big chorus", renamed[1].label)
        assertEquals("At 0:30", renamed[0].label)

        val blank = renameBookmark(list, id = 1, label = "   ")
        assertEquals("At 0:30", blank[0].label)

        assertEquals(list, renameBookmark(list, id = 99, label = "Nope"))
    }

    @Test
    fun deleteBookmark_removesOnlyThatBookmark() {
        val list = addBookmark(addBookmark(emptyList(), 5, 30_000, createdAtSec = 1), 6, 40_000, createdAtSec = 2)
        val left = deleteBookmark(list, id = 1)
        assertEquals(listOf(2L), left.map { it.id })
        assertEquals(list, deleteBookmark(list, id = 42))
    }

    @Test
    fun deleteBookmarksForTrack_removesEveryBookmarkOfTheSong() {
        var list = addBookmark(emptyList(), 5, 30_000)
        list = addBookmark(list, 6, 40_000)
        list = addBookmark(list, 5, 90_000)
        val left = deleteBookmarksForTrack(list, 5)
        assertEquals(listOf(6L), left.map { it.trackId })
    }

    @Test
    fun bookmarksForTrack_sortsByPositionInTheSong() {
        var list = addBookmark(emptyList(), 5, 120_000, createdAtSec = 3)
        list = addBookmark(list, 5, 30_000, createdAtSec = 2)
        list = addBookmark(list, 5, 60_000, createdAtSec = 1)
        list = addBookmark(list, 6, 10_000, createdAtSec = 4)
        val song = bookmarksForTrack(list, 5)
        assertEquals(listOf(30_000L, 60_000L, 120_000L), song.map { it.positionMs })
        assertEquals(2L, song[0].id)
        assertTrue(bookmarksForTrack(list, 99).isEmpty())
    }

    @Test
    fun sortedBookmarks_newestFirst() {
        var list = addBookmark(emptyList(), 5, 30_000, createdAtSec = 100)
        list = addBookmark(list, 5, 60_000, createdAtSec = 300)
        list = addBookmark(list, 6, 10_000, createdAtSec = 300)
        list = addBookmark(list, 6, 20_000, createdAtSec = 200)
        assertEquals(listOf(3L, 2L, 4L, 1L), sortedBookmarks(list).map { it.id })
    }

    @Test
    fun encodeDecode_roundTrip() {
        var list = addBookmark(emptyList(), 5, 83_000, label = "Chorus | fast", createdAtSec = 100)
        list = addBookmark(list, 6, 3_723_000, createdAtSec = 200)
        val decoded = decodeBookmarks(encodeBookmarks(list))
        assertEquals(list, decoded)
        assertEquals("", encodeBookmarks(emptyList()))
        assertTrue(decodeBookmarks("").isEmpty())
        assertTrue(decodeBookmarks(null).isEmpty())
    }

    @Test
    fun decode_skipsBadLinesAndDuplicateIds() {
        val text = buildString {
            append("hello\n")
            append("B|1|2|3\n")
            append("C|1|2|3|four|5\n")
            append("B|a|5|1000|Bad id|1\n")
            append("B|2|5|notanumber|Bad time|1\n")
            append("B|3|6|-500||100\n")
            append("B|3|7|5000|Copy|200\n")
            append("B|4|8|60000|Good|300\n")
        }
        val list = decodeBookmarks(text)
        assertEquals(listOf(3L, 4L), list.map { it.id })
        assertEquals(0L, list[0].positionMs)
        assertEquals("At 0:00", list[0].label)
        assertEquals(6L, list[0].trackId)
        assertEquals("Good", list[1].label)
        assertEquals(60_000L, list[1].positionMs)
        assertEquals(300L, list[1].createdAtSec)
    }
}
