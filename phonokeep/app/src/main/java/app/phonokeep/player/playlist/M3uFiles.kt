package app.phonokeep.player.playlist

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import app.phonokeep.player.Brand
import app.phonokeep.player.data.Track

/**
 * Writes M3U8 copies of playlists to Download/Phonokeep through MediaStore,
 * so no storage permission is needed. A playlist can keep one linked file:
 * [write] rewrites and renames that file in place, and creates a new one when
 * there is no link yet (or the old file is gone).
 *
 * The file is plain M3U8 text from [encodeM3u]: the playlist name, then every
 * song's title, artist, length and MediaStore URI. Re-importing it matches
 * the songs by that URI first, then by title and artist.
 */
object M3uFiles {
    /** The folder inside Downloads that holds the M3U8 copies, named after the app. */
    val FOLDER: String = Brand.NAME

    private const val MIME_M3U8 = "audio/x-mpegurl"

    /** A safe file name for a playlist: "Road Trip" becomes "Road Trip.m3u8". */
    fun fileNameFor(playlistName: String): String {
        val clean = playlistName.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim('.', ' ')
            .ifEmpty { "Playlist" }
            .take(80)
        return "$clean.m3u8"
    }

    /**
     * Writes [playlist] (with its resolved [tracks]) as an M3U8 file. When
     * [existingUri] points at a file this app made, that file is rewritten in
     * place and renamed after the playlist; otherwise a new file is created in
     * Download/Phonokeep. Returns the file's URI, or null when it failed.
     */
    fun write(context: Context, playlist: Playlist, tracks: List<Track>, existingUri: String?): String? {
        val resolver = context.contentResolver
        val name = fileNameFor(playlist.name)
        val bytes = encodeM3u(playlist.name, tracks).toByteArray(Charsets.UTF_8)
        if (!existingUri.isNullOrBlank()) {
            val uri = Uri.parse(existingUri)
            val rewritten = runCatching {
                val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, name) }
                resolver.update(uri, values, null, null)
                resolver.openOutputStream(uri, "wt")?.use { out -> out.write(bytes) } ?: error("no stream")
            }.isSuccess
            if (rewritten) return existingUri
        }
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, MIME_M3U8)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val uri = resolver.insert(collection, values) ?: error("insert failed")
            resolver.openOutputStream(uri)?.use { out -> out.write(bytes) } ?: error("no stream")
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri.toString()
        }.getOrNull()
    }

    /** Deletes a linked M3U8 file, if it still exists. */
    fun delete(context: Context, uriText: String) {
        if (uriText.isBlank()) return
        runCatching { context.contentResolver.delete(Uri.parse(uriText), null, null) }
    }
}
