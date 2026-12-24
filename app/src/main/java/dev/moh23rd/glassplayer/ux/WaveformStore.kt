package dev.moh23rd.glassplayer.ux

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.info.ExperimentalStore
import dev.moh23rd.glassplayer.info.waveformBarCount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Decodes the local file with MediaCodec to 16-bit PCM and folds it into
 * [WAVEFORM_BAR_COUNT] loudness bars for the Waveform seek bar. The decoded
 * samples are never kept in memory: only the finished 48 bars are cached.
 */
private const val MAX_SECONDS = 240

object WaveformStore {
    private val cache = ConcurrentHashMap<Long, FloatArray>()
    private val loading = ConcurrentHashMap.newKeySet<Long>()

    /** Bumped after each decode so Compose recomposes the seek bar. */
    var version by mutableIntStateOf(0)
        private set

    /** The bar count for the saved Experimental setting: 48 standard or 96 high detail. */
    private fun barCount(): Int = waveformBarCount(ExperimentalStore.settings)

    /** The real bars when decoded, otherwise a stable fallback pattern for the song. */
    fun barsFor(track: Track): FloatArray {
        val count = barCount()
        return cache[track.id]?.takeIf { it.size == count } ?: fallbackWaveform(track.id, count)
    }

    /** True when the bars are decoded from the file rather than the fallback. */
    fun hasRealBars(track: Track): Boolean = cache[track.id]?.size == barCount()

    /** Clears the decoded bars when the Experimental bar count changes. */
    fun onBarCountChanged() {
        cache.clear()
        version++
    }

    /** Starts decoding [track] once. Safe to call on every recomposition. */
    suspend fun ensure(context: Context, track: Track) {
        val count = barCount()
        if (cache[track.id]?.size == count) return
        if (!loading.add(track.id)) return
        try {
            val app = context.applicationContext
            val bars = withContext(Dispatchers.IO) { decodeWaveform(app, track, count) }
            if (bars != null) cache[track.id] = bars
        } catch (_: Throwable) {
            // Keep using the fallback pattern.
        } finally {
            loading -= track.id
            version++
        }
    }
}

private fun decodeWaveform(context: Context, track: Track, barCount: Int): FloatArray? {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(context, Uri.parse(track.uri), null)
        var trackIndex = -1
        var mime = ""
        var format: MediaFormat? = null
        for (index in 0 until extractor.trackCount) {
            val candidate = extractor.getTrackFormat(index)
            val candidateMime = candidate.getString(MediaFormat.KEY_MIME).orEmpty()
            if (candidateMime.startsWith("audio/")) {
                trackIndex = index
                mime = candidateMime
                format = candidate
                break
            }
        }
        val audio = format
        if (trackIndex < 0 || audio == null) return null
        extractor.selectTrack(trackIndex)
        val sampleRate = intOr(audio, MediaFormat.KEY_SAMPLE_RATE, 44_100).coerceAtLeast(8_000)
        val channels = intOr(audio, MediaFormat.KEY_CHANNEL_COUNT, 2).coerceAtLeast(1)
        val durationUs = longOr(audio, MediaFormat.KEY_DURATION, track.durationMs * 1000L)
        val durationFrames = if (durationUs > 0L) (durationUs * sampleRate) / 1_000_000L else 0L
        val maxFrames = sampleRate.toLong() * MAX_SECONDS
        val plannedFrames = if (durationFrames > 0L) durationFrames.coerceAtMost(maxFrames) else maxFrames
        if (plannedFrames <= 0L) return null
        val builder = WaveformBuilder(barCount, plannedFrames)

        codec = MediaCodec.createDecoderByType(mime)
        codec.configure(audio, null, null, 0)
        codec.start()
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        var guard = 0
        while (!outputDone && !builder.done && guard < 200_000) {
            guard++
            if (!inputDone) {
                val inputIndex = codec.dequeueInputBuffer(10_000L)
                if (inputIndex >= 0) {
                    val inputBuffer = codec.getInputBuffer(inputIndex)
                    val sampleSize = if (inputBuffer != null) extractor.readSampleData(inputBuffer, 0) else -1
                    if (sampleSize < 0) {
                        codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(inputIndex, 0, sampleSize, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val outputIndex = codec.dequeueOutputBuffer(info, 10_000L)
            if (outputIndex >= 0) {
                if (info.size > 0) {
                    val outputBuffer = codec.getOutputBuffer(outputIndex)
                    if (outputBuffer != null) {
                        outputBuffer.position(info.offset)
                        outputBuffer.limit(info.offset + info.size)
                        val bytes = ByteArray(info.size)
                        outputBuffer.get(bytes)
                        feedPcm16(builder, bytes, channels)
                    }
                }
                val endOfStream = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                codec.releaseOutputBuffer(outputIndex, false)
                if (endOfStream) outputDone = true
            } else if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                outputDone = true
            }
        }
        if (builder.frames <= 0L) return null
        return builder.build()
    } catch (_: Throwable) {
        return null
    } finally {
        try {
            codec?.stop()
        } catch (_: Throwable) {
            // Codec was never started or already stopped.
        }
        try {
            codec?.release()
        } catch (_: Throwable) {
            // Nothing left to release.
        }
        try {
            extractor.release()
        } catch (_: Throwable) {
            // Nothing left to release.
        }
    }
}

private fun feedPcm16(builder: WaveformBuilder, pcm: ByteArray, channels: Int) {
    val channelCount = channels.coerceAtLeast(1)
    val frameBytes = channelCount * 2
    var offset = 0
    while (offset + frameBytes <= pcm.size && !builder.done) {
        var sum = 0f
        for (channel in 0 until channelCount) {
            val at = offset + channel * 2
            val low = pcm[at].toInt() and 0xFF
            val high = pcm[at + 1].toInt()
            sum += ((high shl 8) or low).toShort() / 32768f
        }
        builder.addFrame(sum / channelCount)
        offset += frameBytes
    }
}

private fun intOr(format: MediaFormat, key: String, fallback: Int): Int = try {
    if (format.containsKey(key)) format.getInteger(key) else fallback
} catch (_: Throwable) {
    fallback
}

private fun longOr(format: MediaFormat, key: String, fallback: Long): Long = try {
    if (format.containsKey(key)) format.getLong(key) else fallback
} catch (_: Throwable) {
    fallback
}
