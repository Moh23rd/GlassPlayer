package app.phonokeep.player.library

import android.content.Context
import java.io.File

/**
 * Keeps the tempo and ReplayGain tag reads in the app's files directory, one
 * entry per song, so a library load does not open every audio file again.
 * A saved entry is used only while the file's size and change time match, so
 * a changed file is read again. The encoding lives in [encodeTagReads] and
 * [decodeTagReads] and is unit tested on the JVM.
 */
object TagReadStore {
    /** The cache file in the app's files directory. */
    private const val FILE_NAME = "phonokeep_tag_reads.txt"

    private var entries: Map<Long, CachedTagReads>? = null

    /** True when the last write failed, so the next change writes the file again. */
    private var writeFailed = false

    /** The saved entries, read from disk once. Blocking; call off the main thread. */
    @Synchronized
    fun ensureLoaded(context: Context): Map<Long, CachedTagReads> {
        entries?.let { return it }
        val text = runCatching {
            val file = file(context.applicationContext)
            if (file.isFile) file.readText() else null
        }.getOrNull()
        val loaded = decodeTagReads(text)
        entries = loaded
        return loaded
    }

    /**
     * Replaces the saved entries with [current] and writes them to disk when
     * they changed or the last write failed. Blocking; call off the main thread.
     */
    @Synchronized
    fun replace(context: Context, current: Map<Long, CachedTagReads>) {
        val app = context.applicationContext
        val previous = entries ?: ensureLoaded(app)
        entries = current
        if (previous == current && !writeFailed) return
        writeFailed = !write(app, current)
    }

    /** Drops the saved entry of the song with [id], for example after its tags were edited. */
    @Synchronized
    fun forget(context: Context, id: Long) {
        val app = context.applicationContext
        val previous = entries ?: ensureLoaded(app)
        if (id !in previous) return
        val updated = previous - id
        entries = updated
        writeFailed = !write(app, updated)
    }

    /** Writes [map] to a temporary file and moves it over the cache file. Returns true when it was saved. */
    private fun write(app: Context, map: Map<Long, CachedTagReads>): Boolean = runCatching {
        val target = file(app)
        val temp = File(app.filesDir, "$FILE_NAME.tmp")
        temp.writeText(encodeTagReads(map))
        if (temp.renameTo(target)) return@runCatching true
        target.delete()
        if (temp.renameTo(target)) return@runCatching true
        temp.delete()
        false
    }.getOrDefault(false)

    private fun file(app: Context): File = File(app.filesDir, FILE_NAME)
}
