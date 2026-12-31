package app.phonokeep.player.lyrics

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import app.phonokeep.player.data.Track
import app.phonokeep.player.data.readAtMost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads the `.lrc` and `.ttml` files in a folder tree the listener chose with
 * the system folder picker (SAF), and matches them to library songs by name.
 * Android only lets apps read non-media files such as `.lrc` and `.ttml`
 * through that picker, so `READ_MEDIA_AUDIO` is not enough.
 *
 * The scan walks subfolders (up to [MAX_DEPTH] levels), reads at most
 * [MAX_FILES] lyrics files of up to [MAX_FILE_BYTES] bytes each, and puts the
 * result into [ExternalLyricsStore]. Nothing leaves the phone.
 */
object LyricsFolderScanner {
    private const val MAX_FILE_BYTES = 512 * 1024
    private const val MAX_FILES = 2000
    private const val MAX_DEPTH = 8

    /**
     * Scans [folderUri] for [tracks] and updates [ExternalLyricsStore].
     * Returns how many songs got lyrics; 0 when the folder cannot be read.
     */
    suspend fun scan(context: Context, folderUri: String, tracks: List<Track>): Int =
        withContext(Dispatchers.IO) {
            if (folderUri.isBlank() || tracks.isEmpty()) return@withContext 0
            ExternalLyricsStore.beginScan()
            try {
                val files = readLyricsFiles(context, Uri.parse(folderUri))
                val result = matchLyricsFiles(files, tracks)
                ExternalLyricsStore.publish(result.matches, result.files, result.matchedFiles)
                result.matchedSongs
            } catch (_: Exception) {
                ExternalLyricsStore.fail()
                0
            }
        }

    private fun readLyricsFiles(context: Context, treeUri: Uri): List<LyricsFile> {
        val resolver = context.contentResolver
        val rootId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return emptyList()
        val files = mutableListOf<LyricsFile>()
        val visited = HashSet<String>()

        fun walk(documentId: String, depth: Int) {
            if (depth > MAX_DEPTH || files.size >= MAX_FILES || !visited.add(documentId)) return
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
            val children = mutableListOf<Triple<String, String, String>>()
            runCatching {
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    while (cursor.moveToNext() && children.size < MAX_FILES) {
                        val id = cursor.getString(0) ?: continue
                        val name = cursor.getString(1) ?: continue
                        val mime = cursor.getString(2).orEmpty()
                        children += Triple(id, name, mime)
                    }
                }
            }
            for ((id, name, mime) in children) {
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    walk(id, depth + 1)
                } else if (isLyricsFile(name) && files.size < MAX_FILES) {
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                    val text = runCatching {
                        resolver.openInputStream(docUri)?.use { input ->
                            val bytes = input.readAtMost(MAX_FILE_BYTES)
                            String(bytes, Charsets.UTF_8).trimStart('\uFEFF')
                        }
                    }.getOrNull()
                    if (!text.isNullOrBlank()) {
                        files += LyricsFile(name = name, path = docUri.toString(), text = text)
                    }
                }
            }
        }

        walk(rootId, 0)
        return files
    }

    /** True for `.lrc` and `.ttml` files. */
    private fun isLyricsFile(name: String): Boolean =
        name.endsWith(".lrc", ignoreCase = true) || name.endsWith(".ttml", ignoreCase = true)
}
