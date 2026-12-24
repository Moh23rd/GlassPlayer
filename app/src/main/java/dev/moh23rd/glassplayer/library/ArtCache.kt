package dev.moh23rd.glassplayer.library

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import dev.moh23rd.glassplayer.settings.AppSettings
import okio.Path.Companion.toPath
import java.io.File

/**
 * The album-art cache: sets the disk cache limit of Coil's shared image
 * loader (the loader behind every `AlbumArt`), reports how much space the
 * cache uses, and clears it. The cache lives in `cacheDir/art_cache`.
 *
 * The limit is saved in Settings (`AppSettings.artCacheLimitMb`); changing
 * it here rebuilds the image loader with the new limit, so Coil trims old
 * covers as needed. The used size and limit are Compose state, so the
 * Settings card stays in step.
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

    /** Sets up Coil's shared image loader with the saved disk cache limit. Call once at start. */
    fun configure(context: Context) {
        val app = context.applicationContext
        val limit = sanitizeArtCacheLimitMb(AppSettings.artCacheLimitMb(app))
        limitMb = limit
        install(app, limit)
    }

    /** Saves a new cache limit, clears the cache and rebuilds the image loader with the new limit. */
    fun setLimit(context: Context, mb: Int) {
        val app = context.applicationContext
        val limit = sanitizeArtCacheLimitMb(mb)
        AppSettings.setArtCacheLimitMb(app, limit)
        if (limit == limitMb) return
        limitMb = limit
        runCatching { SingletonImageLoader.get(app).memoryCache?.clear() }
        runCatching { SingletonImageLoader.get(app).diskCache?.clear() }
        install(app, limit)
    }

    private fun install(app: Context, limit: Int) {
        val dir = File(app.cacheDir, DIR_NAME)
        SingletonImageLoader.reset()
        SingletonImageLoader.setSafe { ctx ->
            ImageLoader.Builder(ctx)
                .diskCache {
                    DiskCache.Builder()
                        .directory(dir.absolutePath.toPath())
                        .maxSizeBytes(limit.toLong() * 1024L * 1024L)
                        .build()
                }
                .build()
        }
        refreshUsed(app)
    }

    /** Clears the album-art memory cache and disk cache. */
    fun clear(context: Context) {
        val app = context.applicationContext
        runCatching { SingletonImageLoader.get(app).memoryCache?.clear() }
        runCatching { SingletonImageLoader.get(app).diskCache?.clear() }
        val dir = File(app.cacheDir, DIR_NAME)
        runCatching { dir.listFiles()?.forEach { it.deleteRecursively() } }
        refreshUsed(app)
    }

    /** Reads the used size of the cache folder into [usedBytes]. */
    fun refreshUsed(context: Context) {
        usedBytes = directorySize(File(context.applicationContext.cacheDir, DIR_NAME))
    }
}
