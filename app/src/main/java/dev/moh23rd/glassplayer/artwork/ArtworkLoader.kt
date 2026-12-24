package dev.moh23rd.glassplayer.artwork

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.ArtCache
import dev.moh23rd.glassplayer.library.LibraryCache
import dev.moh23rd.glassplayer.settings.AppSettings
import kotlin.math.max

/**
 * Loads cover art for a song, offline, from its sources in order: the picture
 * embedded in the audio file, a folder cover file, then a local artist image
 * from the chosen artwork folder. Resolved bytes are kept in the disk cache
 * ([ArtCache], with its size cap) and decoded covers in a small memory cache.
 *
 * Decoding is size-bounded: callers ask for a maximum pixel size, and never
 * decode a full-size cover for a thumbnail. With Low-RAM artwork on, covers
 * decode at half the requested size.
 */
object ArtworkLoader {
    private const val MAX_EMBEDDED_BYTES = 8 * 1024 * 1024

    /** Decoded covers, capped at 24 MB of bitmap memory. */
    private val memory = object : LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = max(1, value.byteCount / 1024)
    }

    /** Drops every decoded cover from memory. */
    fun clearMemory() {
        runCatching { memory.evictAll() }
    }

    /**
     * The decoded cover for [track], with its longest side at most [maxSizePx]
     * pixels, or null when no source has a usable image. Blocking; call off
     * the main thread.
     */
    fun loadBitmap(context: Context, track: Track, maxSizePx: Int): Bitmap? {
        val app = context.applicationContext
        val settings = AppSettings.artworkSettingsState
        val requested = maxSizePx.coerceAtLeast(32)
        val effectiveMax = if (settings.lowRamDecoding) max(48, requested / 2) else requested
        val memoryKey = artworkCacheKey(track, settings) + "@" + effectiveMax
        memory.get(memoryKey)?.let { if (!it.isRecycled) return it }
        val bytes = loadBytes(app, track, settings) ?: return null
        val bitmap = decodeDownsampled(bytes, effectiveMax) ?: return null
        memory.put(memoryKey, bitmap)
        return bitmap
    }

    /**
     * The decoded cover for a content URI: used by the media session artwork
     * loader. When the URI is a library song, folder covers and artist images
     * work there too.
     */
    fun loadBitmapForUri(context: Context, uri: String, maxSizePx: Int): Bitmap? {
        val app = context.applicationContext
        val track = LibraryCache.tracks.firstOrNull { it.uri == uri }
        if (track != null) loadBitmap(app, track, maxSizePx)?.let { return it }
        val bytes = readEmbedded(app, uri) ?: return null
        return decodeDownsampled(bytes, maxSizePx.coerceAtLeast(32))
    }

    /**
     * Extracts the colour palette from [track]'s cover art, or returns null
     * when the song has no usable artwork. Blocking; call off the main thread.
     */
    fun loadPalette(context: Context, track: Track, accuracy: PaletteAccuracy): ArtPalette? {
        val app = context.applicationContext
        val bytes = loadBytes(app, track, AppSettings.artworkSettingsState) ?: return null
        val bitmap = decodeDownsampled(bytes, 64) ?: return null
        return try {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            extractPalette(pixels, accuracy)
        } finally {
            bitmap.recycle()
        }
    }

    /** Resolves the cover bytes for [track] from the first source that has an image. */
    private fun loadBytes(app: Context, track: Track, settings: ArtworkSettings): ByteArray? {
        val key = artworkCacheKey(track, settings)
        ArtCache.read(app, key)?.let { if (it.isNotEmpty()) return it }
        for (ref in artworkCandidates(track, settings, ArtworkFolderScanner.index)) {
            val bytes = readSource(app, track, ref) ?: continue
            if (bytes.isEmpty()) continue
            ArtCache.write(app, key, bytes)
            return bytes
        }
        return null
    }

    private fun readSource(app: Context, track: Track, ref: ArtworkRef): ByteArray? = when (ref.source) {
        ArtworkSource.Embedded -> readEmbedded(app, track.uri)
        ArtworkSource.FolderCover, ArtworkSource.ArtistImage -> readDocument(app, ref.location)
    }

    /** Reads the cover picture embedded in the audio file at [uri]. */
    private fun readEmbedded(app: Context, uri: String): ByteArray? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(app, Uri.parse(uri))
            retriever.embeddedPicture
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Reads image bytes from a SAF document URI. */
    private fun readDocument(app: Context, uri: String): ByteArray? = runCatching {
        app.contentResolver.openInputStream(Uri.parse(uri))?.use { input ->
            input.readNBytes(MAX_EMBEDDED_BYTES)
        }
    }.getOrNull()

    private fun decodeDownsampled(bytes: ByteArray, maxSize: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) return null
        var sample = 1
        while (max(width, height) / (sample * 2) >= maxSize) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val longest = max(decoded.width, decoded.height)
        if (longest <= maxSize) return decoded
        val scale = maxSize.toFloat() / longest
        val scaled = runCatching {
            Bitmap.createScaledBitmap(
                decoded,
                max(1, (decoded.width * scale).toInt()),
                max(1, (decoded.height * scale).toInt()),
                true,
            )
        }.getOrNull() ?: return decoded
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }
}
