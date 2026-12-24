package dev.moh23rd.glassplayer.lyrics

import android.content.Context
import android.net.Uri
import dev.moh23rd.glassplayer.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads the lyrics of a track, in this order: lyrics imported or edited on
 * this phone ([ImportedLyricsStore]), then the lyrics embedded in the audio
 * file's tags, then the `.lrc` or `.ttml` text that the last scan of the
 * chosen lyrics folder matched to the song ([ExternalLyricsStore]). Only the
 * first block of the file is read for tags, plus the last block when an MP4
 * file keeps its metadata at the end. Blocking work runs on
 * [Dispatchers.IO]. Nothing leaves the phone: server lyrics and online
 * lookups stay off.
 */
object LyricsSource {
    private const val HEAD_BYTES = 1_000_000
    private const val TAIL_BYTES = 600_000

    /** The track's lyrics, or null when there are none. */
    suspend fun load(context: Context, track: Track): Lyrics? = withContext(Dispatchers.IO) {
        val raw = loadRaw(context, track)
        raw?.let { LyricsParser.parse(it) }
    }

    /**
     * The raw lyrics text of [track] as the Lyrics screen uses it, or null
     * when there are none. With [includeImported] false the tags and the
     * lyrics folder file are read without the imported or edited text.
     */
    suspend fun loadRaw(
        context: Context,
        track: Track,
        includeImported: Boolean = true,
    ): String? = withContext(Dispatchers.IO) {
        if (includeImported) {
            ImportedLyricsStore.ensureLoaded(context)
            ImportedLyricsStore.textFor(track.id)?.let { return@withContext it }
        }
        val tagged = runCatching { readLyricsText(context, Uri.parse(track.uri)) }.getOrNull()
        tagged ?: ExternalLyricsStore.lyricsFor(track.id)
    }

    private fun readLyricsText(context: Context, uri: Uri): String? {
        val resolver = context.contentResolver
        val length = runCatching {
            resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull() ?: -1L

        // Small files: read the whole thing.
        if (length in 0..(HEAD_BYTES + TAIL_BYTES).toLong()) {
            val bytes = resolver.openInputStream(uri)?.use { readUpTo(it, Int.MAX_VALUE) } ?: return null
            return TagLyrics.extract(bytes)
        }

        resolver.openInputStream(uri)?.use { input ->
            val head = readUpTo(input, HEAD_BYTES)
            TagLyrics.extract(head)?.let { return it }
            if (length <= 0L) return null
            val skip = length - TAIL_BYTES
            var skipped = 0L
            while (skipped < skip) {
                val n = input.skip(skip - skipped)
                if (n <= 0L) break
                skipped += n
            }
            if (skipped == skip) {
                val tail = readUpTo(input, TAIL_BYTES)
                TagLyrics.extractMp4(tail)?.let { return it }
            }
        }
        return null
    }

    /** Reads up to [limit] bytes, or until the stream ends. */
    private fun readUpTo(input: java.io.InputStream, limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (total < limit) {
            val want = minOf(buffer.size, limit - total)
            val n = input.read(buffer, 0, want)
            if (n < 0) break
            out.write(buffer, 0, n)
            total += n
        }
        return out.toByteArray()
    }
}
