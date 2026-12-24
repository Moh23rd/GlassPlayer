package dev.moh23rd.glassplayer.library

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.playlist.M3uFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The Android side of the metadata editor: reads a song's tags and cover,
 * writes edited tags back to the audio file and exports the cover.
 *
 * A save is safe: the new file is built and checked in memory first, the
 * original bytes are copied to `Android/data/<app>/files/metadata_backups/
 * <track id>.bak`, the file is overwritten through MediaStore, and the file
 * is read back and checked again. When the check fails, the original bytes
 * are written back. Writing another app's audio file needs the listener's
 * permission on Android 13+; [save] then returns [SaveResult.NeedsPermission]
 * and the screen asks for it with `MediaStore.createWriteRequest`.
 */
object MetadataWriter {
    /** What a save attempt ended with. */
    sealed interface SaveResult {
        /** The tags were written, checked and read back. */
        data object Saved : SaveResult

        /** Android needs the listener's permission to change this file. */
        data object NeedsPermission : SaveResult

        /** The save did not happen or was rolled back; [message] says why. */
        data class Failed(val message: String) : SaveResult
    }

    private const val BACKUP_DIR = "metadata_backups"

    /** Reads the tags of [track] off the main thread, or null when they cannot be read. */
    suspend fun read(context: Context, track: Track): TagFields? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(Uri.parse(track.uri))
                ?.use { it.readBytes() }
                ?.let { TagEditor.read(it) }
        }.getOrNull()
    }

    /** The embedded cover picture of [track], or null when the file has none. */
    suspend fun embeddedPicture(context: Context, track: Track): ByteArray? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(track.uri))
            retriever.embeddedPicture
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Writes [title], [artist], [album] and [lyrics] to [track]'s file and
     * applies [cover]. Returns [SaveResult.Saved] after the written file was
     * read back and matched, [SaveResult.NeedsPermission] when Android wants
     * the listener to allow the change, or [SaveResult.Failed] with a reason
     * (the original file is restored when the check after writing fails).
     */
    suspend fun save(
        context: Context,
        track: Track,
        title: String,
        artist: String,
        album: String,
        lyrics: String,
        cover: CoverChange,
    ): SaveResult = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val uri = Uri.parse(track.uri)
        val resolver = app.contentResolver
        val original = runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            ?: return@withContext SaveResult.Failed("Could not read the music file")
        val edited = TagEditor.edit(original, title, artist, album, lyrics, cover)
            ?: return@withContext SaveResult.Failed("This file format is not supported")
        val originalFields = TagEditor.read(original)
        val expectCover = when (cover) {
            CoverChange.Keep -> originalFields?.hasCover ?: false
            CoverChange.Remove -> false
            is CoverChange.Replace -> true
        }
        if (!TagEditor.verify(edited, title, artist, album, lyrics, expectCover)) {
            return@withContext SaveResult.Failed("The new tags did not pass the check")
        }

        // Keep a backup copy of the original file before anything is written.
        runCatching {
            val dir = app.getExternalFilesDir(BACKUP_DIR) ?: File(app.filesDir, BACKUP_DIR)
            dir.mkdirs()
            File(dir, "${track.id}.bak").writeBytes(original)
        }

        val written = try {
            resolver.openOutputStream(uri, "wt")?.use { it.write(edited) } ?: error("no stream")
            true
        } catch (_: SecurityException) {
            return@withContext SaveResult.NeedsPermission
        } catch (_: Exception) {
            false
        }
        if (!written) return@withContext SaveResult.Failed("Could not write the music file")

        // Read the file back; restore the original bytes when it does not match.
        val check = runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
        val ok = check != null &&
            check.contentEquals(edited) &&
            TagEditor.verify(check, title, artist, album, lyrics, expectCover)
        if (!ok) {
            val restored = runCatching {
                resolver.openOutputStream(uri, "wt")?.use { it.write(original) } ?: error("no stream")
                true
            }.getOrDefault(false)
            val message = if (restored) {
                "The check failed; the original file was restored"
            } else {
                "The check failed and the original file could not be restored"
            }
            return@withContext SaveResult.Failed(message)
        }

        LibraryEvents.requestReload()
        SaveResult.Saved
    }

    /**
     * Writes the cover embedded in [track] to `Download/GlassPlayer` through
     * MediaStore. Returns the file name, or null when there is no cover or
     * the export failed.
     */
    suspend fun exportCover(context: Context, track: Track): String? = withContext(Dispatchers.IO) {
        val bytes = embeddedPicture(context, track) ?: return@withContext null
        val mime = sniffImageMime(bytes) ?: return@withContext null
        val name = coverFileName(track.title, track.artist, mime)
        runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/${M3uFiles.FOLDER}")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val uri = resolver.insert(collection, values) ?: error("insert failed")
            resolver.openOutputStream(uri)?.use { out -> out.write(bytes) } ?: error("no stream")
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            name
        }.getOrNull()
    }
}
