package dev.moh23rd.glassplayer.artwork

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Scans the SAF artwork folder chosen in Settings → Library → Artwork. Folder
 * cover files (cover.jpg, folder.jpg...) are matched to songs by the name of
 * the folder they sit in; image files named after an artist (The Beatles.jpg)
 * become local artist images. Everything stays on the phone.
 *
 * The result is Compose state: when a scan finishes, the screens reload their
 * covers from the new index.
 */
object ArtworkFolderScanner {
    private const val MAX_IMAGES = 1500
    private const val MAX_DEPTH = 6

    /** The folder covers and artist images found by the last scan. */
    var index by mutableStateOf(ArtworkFolderIndex())
        private set

    /** True while a scan runs. */
    var scanning by mutableStateOf(false)
        private set

    /** True after at least one scan finished. */
    var scanned by mutableStateOf(false)
        private set

    /** The number of image files the last scan looked at. */
    var totalImages by mutableIntStateOf(0)
        private set

    /** True when the last scan could not read the folder. */
    var failed by mutableStateOf(false)
        private set

    /**
     * Reads [folderUri] and fills [index]. Blocking; call it off the main
     * thread. A blank URI clears the index.
     */
    suspend fun scan(context: Context, folderUri: String): ArtworkFolderIndex = withContext(Dispatchers.IO) {
        scanning = true
        failed = false
        try {
            if (folderUri.isBlank()) {
                index = ArtworkFolderIndex()
                totalImages = 0
                scanned = true
                return@withContext index
            }
            val app = context.applicationContext
            val treeUri = Uri.parse(folderUri)
            val resolver = app.contentResolver
            val rootId = DocumentsContract.getTreeDocumentId(treeUri)
            val covers = HashMap<String, Pair<Int, String>>()
            val artists = HashMap<String, String>()
            var images = 0

            fun walk(parentId: String, parentName: String, depth: Int) {
                if (depth > MAX_DEPTH || images >= MAX_IMAGES) return
                val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                )
                runCatching {
                    resolver.query(children, projection, null, null, null)?.use { cursor ->
                        while (cursor.moveToNext() && images < MAX_IMAGES) {
                            val id = cursor.getString(0) ?: continue
                            val name = cursor.getString(1) ?: continue
                            val mime = cursor.getString(2).orEmpty()
                            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                walk(id, name, depth + 1)
                                continue
                            }
                            if (!isImageFileName(name)) continue
                            images++
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id).toString()
                            val folderKey = normaliseArtworkKey(parentName)
                            if (isCoverFileName(name) && folderKey.isNotEmpty()) {
                                val priority = coverPriority(name)
                                val existing = covers[folderKey]
                                if (existing == null || priority < existing.first) {
                                    covers[folderKey] = priority to docUri
                                }
                            }
                            if (!isCoverFileName(name)) {
                                val artistKey = artistFileKey(name)
                                if (artistKey.isNotEmpty()) artists.putIfAbsent(artistKey, docUri)
                            }
                        }
                    }
                }
            }

            walk(rootId, "", 0)
            index = ArtworkFolderIndex(
                folderCovers = covers.mapValues { it.value.second },
                artistImages = artists,
            )
            totalImages = images
            scanned = true
            failed = false
        } catch (_: Exception) {
            index = ArtworkFolderIndex()
            totalImages = 0
            scanned = true
            failed = true
        } finally {
            scanning = false
        }
        index
    }
}
