package app.phonokeep.player.library

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import app.phonokeep.player.data.Track
import app.phonokeep.player.diagnostics.DiagnosticSource
import app.phonokeep.player.diagnostics.DiagnosticsLog
import app.phonokeep.player.playlist.M3uFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * The Android side of the metadata editor: reads a song's tags and cover,
 * writes edited tags back to the audio file and exports the cover.
 *
 * A save is safe and streams the audio data: the new file is built in a
 * temporary file and its tags are checked, the original file is copied in
 * chunks to `Android/data/<app>/files/metadata_backups/<track id>.bak`, the
 * file is overwritten through MediaStore in chunks, and the written file is
 * compared with the temporary file and its tags are read back. When the check
 * fails, the backup is copied back. Writing another app's audio file needs the
 * listener's permission on Android 13+; [save] then returns
 * [SaveResult.NeedsPermission] and the screen asks for it with
 * `MediaStore.createWriteRequest`.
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
    private const val COPY_BUFFER = 64 * 1024

    /** Reads the tags of [track] off the main thread, or null when they cannot be read. */
    suspend fun read(context: Context, track: Track): TagFields? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(Uri.parse(track.uri))
                ?.use { TagEditor.readStream(it) }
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
     * (the backup is restored when writing or the check after writing fails).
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

        val originalFields = try {
            val stream = resolver.openInputStream(uri)
                ?: return@withContext failed(app, track, "Could not read the music file")
            stream.use { TagEditor.readStream(it) }
        } catch (e: Exception) {
            return@withContext failed(app, track, "Could not read the music file", e)
        }
        if (originalFields == null) {
            return@withContext failed(app, track, "This file format is not supported")
        }
        val expectCover = when (cover) {
            CoverChange.Keep -> originalFields.hasCover
            CoverChange.Remove -> false
            is CoverChange.Replace -> true
        }

        // Build the edited file in a temporary file. The tag or metadata
        // container is in memory; the audio payload is streamed in chunks.
        val tempFile = File(app.cacheDir, "metadata_edit_${track.id}.tmp")
        var editError: Throwable? = null
        val editResult: Boolean? = try {
            tempFile.delete()
            val input = resolver.openInputStream(uri) ?: error("no input stream")
            input.use { src ->
                tempFile.outputStream().buffered().use { dst ->
                    TagEditor.editStream(src, dst, title, artist, album, lyrics, cover)
                }
            }
        } catch (e: Exception) {
            editError = e
            null
        }
        if (editResult == null) {
            tempFile.delete()
            return@withContext failed(app, track, "Could not read the music file", editError)
        }
        if (!editResult) {
            tempFile.delete()
            return@withContext failed(app, track, "This file format is not supported")
        }
        val editedFields = runCatching {
            tempFile.inputStream().buffered().use { TagEditor.readStream(it) }
        }.getOrNull()
        if (!TagEditor.verifyFields(editedFields, title, artist, album, lyrics, expectCover)) {
            tempFile.delete()
            return@withContext failed(app, track, "The new tags did not pass the check")
        }

        // Keep a backup copy of the original file before anything is written.
        // If the backup cannot be saved, stop before touching the original.
        val backupFile = File(
            app.getExternalFilesDir(BACKUP_DIR) ?: File(app.filesDir, BACKUP_DIR),
            "${track.id}.bak",
        )
        val backup = runCatching {
            backupFile.parentFile?.mkdirs()
            val input = resolver.openInputStream(uri) ?: error("no input stream")
            input.use { src ->
                backupFile.outputStream().buffered().use { dst ->
                    if (!copyStream(src, dst)) error("copy failed")
                }
            }
            true
        }
        if (!backup.getOrDefault(false)) {
            tempFile.delete()
            return@withContext failed(app, track, "Could not save a backup copy of the original file", backup.exceptionOrNull())
        }

        var streamOpened = false
        var writeError: Throwable? = null
        val written = try {
            val out = resolver.openOutputStream(uri, "wt") ?: error("no stream")
            streamOpened = true
            out.use { dst ->
                tempFile.inputStream().buffered().use { src ->
                    if (!copyStream(src, dst)) error("copy failed")
                }
            }
            true
        } catch (e: SecurityException) {
            writeError = e
            // Permission was lost after the output opened and may have cut the
            // file short, so copy the backup back instead of just returning.
            if (streamOpened) {
                val restored = restoreFromBackup(resolver, uri, backupFile)
                tempFile.delete()
                val message = if (restored) {
                    "Permission was lost while writing; the original file was restored"
                } else {
                    "Permission was lost while writing and the original file could not be restored"
                }
                return@withContext failed(app, track, message, e)
            }
            tempFile.delete()
            return@withContext SaveResult.NeedsPermission
        } catch (e: Exception) {
            writeError = e
            false
        }
        if (!written) {
            val restored = restoreFromBackup(resolver, uri, backupFile)
            tempFile.delete()
            val message = if (restored) {
                "Could not write the music file; the original file was restored"
            } else {
                "Could not write the music file"
            }
            return@withContext failed(app, track, message, writeError)
        }

        // Read the file back and compare it with the temporary file, then
        // check the tags. Restore the backup when either check fails.
        val check = runCatching {
            val same = resolver.openInputStream(uri)?.use { actual ->
                tempFile.inputStream().buffered().use { expected -> streamsEqual(actual, expected) }
            } ?: false
            if (!same) return@runCatching false
            val fields = resolver.openInputStream(uri)?.use { TagEditor.readStream(it) }
            TagEditor.verifyFields(fields, title, artist, album, lyrics, expectCover)
        }
        if (!check.getOrDefault(false)) {
            val restored = restoreFromBackup(resolver, uri, backupFile)
            tempFile.delete()
            val message = if (restored) {
                "The check failed; the original file was restored"
            } else {
                "The check failed and the original file could not be restored"
            }
            return@withContext failed(app, track, message, check.exceptionOrNull())
        }

        tempFile.delete()
        // The backup copy is only needed for a rollback; drop it once the save is verified.
        runCatching { backupFile.delete() }
        // The edited file must be read again for its tempo and ReplayGain tags.
        TagReadStore.forget(app, track.id)
        LibraryEvents.requestReload()
        SaveResult.Saved
    }

    /**
     * Records a failed tag save of [track] in the local diagnostics log;
     * [detail] says what went wrong. Also used when the save throws.
     */
    fun recordSaveFailure(context: Context, track: Track, detail: String? = null, error: Throwable? = null) {
        val song = "song: ${track.title}, ${track.artist}"
        val text = if (detail.isNullOrBlank()) "Tag save failed ($song)" else "Tag save failed: $detail ($song)"
        DiagnosticsLog.record(context, DiagnosticSource.TAGS, text, error)
    }

    /** Records a failed save in the local diagnostics log and builds the result the tag editor shows. */
    private fun failed(app: Context, track: Track, message: String, error: Throwable? = null): SaveResult.Failed {
        recordSaveFailure(app, track, message, error)
        return SaveResult.Failed(message)
    }

    private fun restoreFromBackup(resolver: ContentResolver, uri: Uri, backupFile: File): Boolean =
        runCatching {
            val out = resolver.openOutputStream(uri, "wt") ?: error("no stream")
            out.use { dst ->
                backupFile.inputStream().buffered().use { src ->
                    if (!copyStream(src, dst)) error("copy failed")
                }
            }
            true
        }.getOrDefault(false)

    private fun copyStream(input: InputStream, output: OutputStream): Boolean {
        val buffer = ByteArray(COPY_BUFFER)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return true
            if (n > 0) output.write(buffer, 0, n)
        }
    }

    private fun streamsEqual(a: InputStream, b: InputStream): Boolean {
        val bufferA = ByteArray(COPY_BUFFER)
        val bufferB = ByteArray(COPY_BUFFER)
        while (true) {
            val countA = readChunk(a, bufferA)
            val countB = readChunk(b, bufferB)
            if (countA != countB) return false
            if (countA == 0) return true
            for (i in 0 until countA) {
                if (bufferA[i] != bufferB[i]) return false
            }
        }
    }

    private fun readChunk(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val n = input.read(buffer, total, buffer.size - total)
            if (n < 0) break
            total += n
        }
        return total
    }

    /**
     * Writes the cover embedded in [track] to `Download/Phonokeep` through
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
