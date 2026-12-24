package dev.moh23rd.glassplayer.library

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import dev.moh23rd.glassplayer.artwork.ArtworkLoader
import dev.moh23rd.glassplayer.artwork.pruneCacheFiles
import dev.moh23rd.glassplayer.settings.AppSettings
import java.io.File

/**
 * The album-art cache: keeps resolved cover bytes in `cacheDir/art_cache`,
 * reports how much space the cache uses, and clears it. The memory copy of
 * decoded covers lives in `ArtworkLoader`; clearing the cache clears that too.
 *
 * The limit is saved in Settings (`AppSettings.artCacheLimitMb`); changing
 * it here trims the oldest cached covers to the new limit at once. The used
 * size and limit are Compose state, so the Settings card stays in step.
 */
object ArtCache {
    /** The folder inside the app's cache directory that holds cached album art. */
    const val DIR_NAME = "art_cache"

    /** The space the album-art cache uses now, in bytes. */
    var usedBytes by mutableLongStateOf(0L)
        private set

    /** The current cache limit, in MB. */
    var limitMb by mutableIntStateOf(DEFAULT_ART_CACHE_LIMIT_MB)
        private set

    /** The total size of the files in [dir], in bytes. */
    fun directorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { file -> if (file.isFile) total += file.length() }
        return total
    }

    /** Sets up the album-art cache with the saved disk limit. Call once at start. */
    fun configure(context: Context) {
        val app = context.applicationContext
        val limit = sanitizeArtCacheLimitMb(AppSettings.artCacheLimitMb(app))
        limitMb = limit
        val dir = dir(app)
        runCatching { dir.mkdirs() }
        pruneCacheFiles(dir, limit.toLong() * 1024L * 1024L)
        refreshUsed(app)
    }

    /** Saves a new cache limit, clears the cache and trims it to the new limit. */
    fun setLimit(context: Context, mb: Int) {
        val app = context.applicationContext
        val limit = sanitizeArtCacheLimitMb(mb)
        AppSettings.setArtCacheLimitMb(app, limit)
        if (limit == limitMb) return
        limitMb = limit
        clearMemory()
        pruneCacheFiles(dir(app), limit.toLong() * 1024L * 1024L)
        refreshUsed(app)
    }

    /** Reads cached cover bytes for [key], or null when the cache has no entry. */
    fun read(context: Context, key: String): ByteArray? {
        val file = File(dir(context.applicationContext), key)
        if (!file.isFile) return null
        return runCatching {
            // Mark the entry as used, so trimming removes the least recently used cover first.
            file.setLastModified(System.currentTimeMillis())
            file.readBytes()
        }.getOrNull()
    }

    /**
     * Saves cover bytes for [key], then trims the oldest entries so the folder
     * stays within [limitMb]. Returns false when the cache could not be written
     * (for example when the cover alone is larger than the limit).
     */
    fun write(context: Context, key: String, bytes: ByteArray): Boolean {
        val app = context.applicationContext
        val limitBytes = limitMb.toLong() * 1024L * 1024L
        if (limitBytes <= 0L || bytes.size > limitBytes) return false
        val folder = dir(app)
        runCatching { folder.mkdirs() }
        val target = File(folder, key)
        val written = runCatching {
            val temp = File(folder, "$key.tmp")
            temp.writeBytes(bytes)
            if (!temp.renameTo(target)) {
                target.delete()
                if (!temp.renameTo(target)) {
                    temp.delete()
                    return false
                }
            }
            true
        }.getOrDefault(false)
        if (!written) return false
        pruneCacheFiles(folder, limitBytes, keep = target.name)
        refreshUsed(app)
        return true
    }

    /** Clears the album-art disk cache and the decoded covers in memory. */
    fun clear(context: Context) {
        val app = context.applicationContext
        clearMemory()
        val dir = dir(app)
        runCatching { dir.listFiles()?.forEach { it.deleteRecursively() } }
        refreshUsed(app)
    }

    /** Reads the used size of the cache folder into [usedBytes]. */
    fun refreshUsed(context: Context) {
        usedBytes = directorySize(dir(context.applicationContext))
    }

    private fun clearMemory() {
        runCatching { ArtworkLoader.clearMemory() }
    }

    private fun dir(app: Context): File = File(app.cacheDir, DIR_NAME)
}
