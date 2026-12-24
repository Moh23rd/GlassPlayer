package dev.moh23rd.glassplayer.bookmarks

import dev.moh23rd.glassplayer.library.formatTime
import kotlin.math.abs

/**
 * The audio bookmark rules: mark a position in a song with a short name, then
 * list, jump to, rename and delete the marks. Plain Kotlin so it is unit
 * tested on the JVM; [BookmarkStore] saves the text form in the app settings.
 */

/** The longest bookmark name kept, in characters. */
const val BOOKMARK_LABEL_MAX = 40

/** Adding a bookmark this close (in ms) to an existing one on the same song updates that one. */
const val BOOKMARK_DEDUPE_MS = 1500L

/** One saved position in a song. */
data class Bookmark(
    val id: Long,
    val trackId: Long,
    val positionMs: Long,
    val label: String,
    val createdAtSec: Long,
)

/**
 * Cleans a bookmark name: pipes and line breaks become spaces (the saved
 * text uses them as separators), runs of spaces merge and the name is cut to
 * [BOOKMARK_LABEL_MAX] characters.
 */
fun sanitizeBookmarkLabel(text: String): String =
    text.replace('|', ' ').replace('\n', ' ').replace('\r', ' ')
        .trim()
        .replace(Regex("\\s+"), " ")
        .take(BOOKMARK_LABEL_MAX)
        .trim()

/** The name a bookmark without a name gets: "At 1:23". */
fun defaultBookmarkLabel(positionMs: Long): String = "At ${formatTime(positionMs)}"

/** The next free bookmark id: one more than the largest id in [bookmarks]. */
fun nextBookmarkId(bookmarks: List<Bookmark>): Long = (bookmarks.maxOfOrNull { it.id } ?: 0L) + 1L

/**
 * Adds a bookmark at [positionMs] in [trackId]. A blank [label] gets
 * [defaultBookmarkLabel]; a bookmark on the same song within
 * [BOOKMARK_DEDUPE_MS] of the same spot is updated instead of duplicated.
 */
fun addBookmark(
    bookmarks: List<Bookmark>,
    trackId: Long,
    positionMs: Long,
    label: String = "",
    createdAtSec: Long = 0L,
    id: Long = nextBookmarkId(bookmarks),
): List<Bookmark> {
    val position = positionMs.coerceAtLeast(0L)
    val clean = sanitizeBookmarkLabel(label).ifEmpty { defaultBookmarkLabel(position) }
    val near = bookmarks.firstOrNull { it.trackId == trackId && abs(it.positionMs - position) <= BOOKMARK_DEDUPE_MS }
    if (near != null) {
        return bookmarks.map { if (it.id == near.id) it.copy(positionMs = position, label = clean) else it }
    }
    return bookmarks + Bookmark(
        id = id,
        trackId = trackId,
        positionMs = position,
        label = clean,
        createdAtSec = createdAtSec,
    )
}

/** Gives the bookmark with [id] a new name. A blank name falls back to the default. */
fun renameBookmark(bookmarks: List<Bookmark>, id: Long, label: String): List<Bookmark> =
    bookmarks.map { bookmark ->
        if (bookmark.id != id) {
            bookmark
        } else {
            bookmark.copy(label = sanitizeBookmarkLabel(label).ifEmpty { defaultBookmarkLabel(bookmark.positionMs) })
        }
    }

/** Removes the bookmark with [id]. */
fun deleteBookmark(bookmarks: List<Bookmark>, id: Long): List<Bookmark> =
    bookmarks.filterNot { it.id == id }

/** Removes every bookmark of [trackId]. */
fun deleteBookmarksForTrack(bookmarks: List<Bookmark>, trackId: Long): List<Bookmark> =
    bookmarks.filterNot { it.trackId == trackId }

/** The bookmarks of [trackId], earliest in the song first. */
fun bookmarksForTrack(bookmarks: List<Bookmark>, trackId: Long): List<Bookmark> =
    bookmarks.filter { it.trackId == trackId }
        .sortedWith(compareBy<Bookmark> { it.positionMs }.thenBy { it.createdAtSec }.thenBy { it.id })

/** Every bookmark, newest first. */
fun sortedBookmarks(bookmarks: List<Bookmark>): List<Bookmark> =
    bookmarks.sortedWith(compareByDescending<Bookmark> { it.createdAtSec }.thenByDescending { it.id })

/** Writes the bookmarks as plain text, one line each, for the app settings. */
fun encodeBookmarks(bookmarks: List<Bookmark>): String {
    if (bookmarks.isEmpty()) return ""
    return bookmarks.joinToString("\n") { bookmark ->
        val label = sanitizeBookmarkLabel(bookmark.label).ifEmpty { defaultBookmarkLabel(bookmark.positionMs) }
        listOf(
            "B",
            bookmark.id.toString(),
            bookmark.trackId.toString(),
            bookmark.positionMs.coerceAtLeast(0L).toString(),
            label,
            bookmark.createdAtSec.coerceAtLeast(0L).toString(),
        ).joinToString("|")
    }
}

/** Reads the text written by [encodeBookmarks]. Bad lines are skipped and repeated ids keep the first. */
fun decodeBookmarks(text: String?): List<Bookmark> {
    if (text.isNullOrBlank()) return emptyList()
    val result = ArrayList<Bookmark>()
    text.lineSequence().forEach { line ->
        val parts = line.split('|')
        if (parts.size != 6 || parts[0] != "B") return@forEach
        val id = parts[1].toLongOrNull() ?: return@forEach
        val trackId = parts[2].toLongOrNull() ?: return@forEach
        val position = (parts[3].toLongOrNull() ?: return@forEach).coerceAtLeast(0L)
        val createdAt = (parts[5].toLongOrNull() ?: return@forEach).coerceAtLeast(0L)
        val label = sanitizeBookmarkLabel(parts[4]).ifEmpty { defaultBookmarkLabel(position) }
        result.add(Bookmark(id = id, trackId = trackId, positionMs = position, label = label, createdAtSec = createdAt))
    }
    return result.distinctBy { it.id }
}
