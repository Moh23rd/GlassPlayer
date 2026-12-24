package dev.moh23rd.glassplayer.bookmarks

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.moh23rd.glassplayer.settings.AppSettings
import kotlin.math.abs

/**
 * The audio bookmarks, saved in the app settings as text (see
 * [encodeBookmarks]). [bookmarks] is Compose state, so the Now Playing sheet,
 * the stats screen and Settings agree as soon as one is added, renamed or
 * deleted.
 */
object BookmarkStore {
    /** Every saved bookmark. */
    var bookmarks: List<Bookmark> by mutableStateOf(emptyList())
        private set

    /** Reads the saved bookmarks. Call once when the app starts. */
    fun load(context: Context) {
        bookmarks = decodeBookmarks(AppSettings.bookmarksText(context))
    }

    /** The bookmarks of [trackId], earliest in the song first. */
    fun forTrack(trackId: Long): List<Bookmark> = bookmarksForTrack(bookmarks, trackId)

    /** Saves a bookmark at [positionMs] in [trackId] with an optional [label] and returns it. */
    fun add(context: Context, trackId: Long, positionMs: Long, label: String = ""): Bookmark {
        val id = nextBookmarkId(bookmarks)
        val nowSec = System.currentTimeMillis() / 1000L
        val updated = addBookmark(bookmarks, trackId, positionMs, label, createdAtSec = nowSec, id = id)
        save(context, updated)
        val position = positionMs.coerceAtLeast(0L)
        return updated.firstOrNull { it.trackId == trackId && abs(it.positionMs - position) <= BOOKMARK_DEDUPE_MS }
            ?: updated.last()
    }

    /** Gives the bookmark with [id] a new name. */
    fun rename(context: Context, id: Long, label: String) {
        save(context, renameBookmark(bookmarks, id, label))
    }

    /** Removes the bookmark with [id]. */
    fun delete(context: Context, id: Long) {
        save(context, deleteBookmark(bookmarks, id))
    }

    /** Removes every bookmark. */
    fun clear(context: Context) {
        if (bookmarks.isEmpty()) return
        save(context, emptyList())
    }

    /** Replaces every bookmark (after a backup restore) and saves the list. */
    fun replaceAll(context: Context, updated: List<Bookmark>) {
        bookmarks = updated
        AppSettings.setBookmarksText(context, encodeBookmarks(updated))
    }

    private fun save(context: Context, updated: List<Bookmark>) {
        if (updated == bookmarks) return
        bookmarks = updated
        AppSettings.setBookmarksText(context, encodeBookmarks(updated))
    }
}
