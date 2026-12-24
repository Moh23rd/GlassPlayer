package dev.moh23rd.glassplayer.ux

import android.content.Context
import android.media.AudioFormat
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import dev.moh23rd.glassplayer.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * Reads codec, bitrate, sample rate, bit depth, channel count, file name and
 * size from a local audio file with MediaExtractor. Results are cached per
 * song id and read by Now Playing for the quality chip and File info sheet.
 */
object FileInfoStore {
    private val cache = ConcurrentHashMap<Long, AudioFileInfo?>()
    private val loaded = ConcurrentHashMap.newKeySet<Long>()
    private val loading = ConcurrentHashMap.newKeySet<Long>()

    /** Bumped after each inspection so Compose recomposes the chip and sheet. */
    var version by mutableIntStateOf(0)
        private set

    /** The cached info for [track], or null while reading or when unreadable. */
    fun info(track: Track): AudioFileInfo? = cache[track.id]

    /** True after an inspection finished, even when it found nothing. */
    fun isLoaded(trackId: Long): Boolean = loaded.contains(trackId)

    /** Reads [track] once on the IO dispatcher. Safe to call on every recomposition. */
    suspend fun ensure(context: Context, track: Track) {
        if (loaded.contains(track.id)) return
        if (!loading.add(track.id)) return
        try {
            val app = context.applicationContext
            val result = withContext(Dispatchers.IO) { inspectAudioFile(app, track) }
            cache[track.id] = result
            loaded += track.id
        } catch (_: Throwable) {
            cache[track.id] = null
            loaded += track.id
        } finally {
            loading -= track.id
            version++
        }
    }
}

/** Reads the audio format of one local track. Returns null when the file is unreadable. */
fun inspectAudioFile(context: Context, track: Track): AudioFileInfo? {
    val uri = Uri.parse(track.uri)
    var fileName = ""
    var size = track.sizeBytes
    try {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && !cursor.isNull(nameIndex)) fileName = cursor.getString(nameIndex).orEmpty()
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    val queried = cursor.getLong(sizeIndex)
                    if (queried > 0L) size = queried
                }
            }
        }
    } catch (_: Throwable) {
        // Fall back to the values from MediaStore.
    }

    val extractor = MediaExtractor()
    var format: MediaFormat? = null
    try {
        extractor.setDataSource(context, uri, null)
        for (index in 0 until extractor.trackCount) {
            val candidate = extractor.getTrackFormat(index)
            val mime = candidate.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) {
                format = candidate
                break
            }
        }
    } catch (_: Throwable) {
        format = null
    } finally {
        try {
            extractor.release()
        } catch (_: Throwable) {
            // Nothing left to release.
        }
    }

    val audio = format
    if (audio == null) {
        if (fileName.isEmpty() && size <= 0L) return null
        return AudioFileInfo(fileName = fileName, sizeBytes = size)
    }

    val mime = audio.getString(MediaFormat.KEY_MIME).orEmpty()
    var bitrate = intOrZero(audio, MediaFormat.KEY_BIT_RATE)
    val sampleRate = intOrZero(audio, MediaFormat.KEY_SAMPLE_RATE)
    val channels = intOrZero(audio, MediaFormat.KEY_CHANNEL_COUNT)
    val bitDepth = if (safeContains(audio, MediaFormat.KEY_PCM_ENCODING)) {
        pcmBitDepth(intOrZero(audio, MediaFormat.KEY_PCM_ENCODING))
    } else {
        0
    }
    if (bitrate <= 0 && track.durationMs > 0L && size > 0L) {
        // Bytes per second times 8, then / 1000 for kbps: bytes * 8 / ms.
        bitrate = ((size * 8L) / track.durationMs).toInt().coerceAtLeast(0)
    }
    val kbps = if (bitrate > 0) (bitrate / 1000f).roundToInt() else 0
    return AudioFileInfo(
        mime = mime,
        bitrateKbps = kbps,
        sampleRateHz = sampleRate,
        bitDepth = bitDepth,
        channels = channels,
        fileName = fileName,
        sizeBytes = size,
    )
}

private fun safeContains(format: MediaFormat, key: String): Boolean = try {
    format.containsKey(key)
} catch (_: Throwable) {
    false
}

private fun intOrZero(format: MediaFormat, key: String): Int = try {
    if (format.containsKey(key)) format.getInteger(key) else 0
} catch (_: Throwable) {
    0
}

private fun pcmBitDepth(encoding: Int): Int = when (encoding) {
    AudioFormat.ENCODING_PCM_8BIT -> 8
    AudioFormat.ENCODING_PCM_16BIT -> 16
    AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
    AudioFormat.ENCODING_PCM_32BIT -> 32
    AudioFormat.ENCODING_PCM_FLOAT -> 32
    else -> 0
}
