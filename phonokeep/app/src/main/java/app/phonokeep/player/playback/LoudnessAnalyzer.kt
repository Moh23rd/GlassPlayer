package app.phonokeep.player.playback

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Decodes an audio file and measures its integrated loudness with
 * [EbuR128Meter] (EBU R128 / ITU-R BS.1770) plus its highest sample peak.
 *
 * Everything runs on the phone with the platform media codecs: no FFmpeg, no
 * network. The decoder is asked for 16-bit PCM; float PCM is handled too when
 * a decoder ignores that request. Call [analyze] off the main thread; it
 * blocks until the whole file is measured. Files that cannot be decoded, are
 * shorter than 400 ms or are silent return null.
 */
object LoudnessAnalyzer {
    /** The measured loudness in LUFS and the highest sample peak (0..1 for normal audio). */
    data class Result(val lufs: Double, val peak: Double)

    private const val TIMEOUT_US = 10_000L
    private const val MAX_LOOPS = 4_000_000

    /**
     * Blocking. [onProgress] is called with 0..1 as decoding advances.
     * Returns null when the file cannot be decoded or gives no loudness.
     */
    fun analyze(
        context: Context,
        uri: Uri,
        onProgress: (Float) -> Unit = {},
        isCancelled: () -> Boolean = { false },
    ): Result? {
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null
        return try {
            val ex = MediaExtractor()
            extractor = ex
            ex.setDataSource(context, uri, null)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            val inputFormat = format ?: return null
            if (trackIndex < 0) return null
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return null
            ex.selectTrack(trackIndex)
            val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                0L
            }
            runCatching { inputFormat.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT) }
            val dec = MediaCodec.createDecoderByType(mime)
            codec = dec
            dec.configure(inputFormat, null, null, 0)
            dec.start()

            var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var channelMask = runCatching { inputFormat.getInteger(MediaFormat.KEY_CHANNEL_MASK) }.getOrDefault(0)
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            var meter: EbuR128Meter? = null
            var inputDone = false
            var outputDone = false
            val info = MediaCodec.BufferInfo()
            var loops = 0

            while (!outputDone && loops < MAX_LOOPS) {
                if (isCancelled()) return null
                loops++
                if (!inputDone) {
                    val inIndex = dec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIndex >= 0) {
                        val buffer = dec.getInputBuffer(inIndex)
                        val size = if (buffer != null) ex.readSampleData(buffer, 0) else -1
                        if (size < 0) {
                            dec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val timeUs = ex.sampleTime
                            dec.queueInputBuffer(inIndex, 0, size, timeUs, 0)
                            ex.advance()
                            if (durationUs > 0L) {
                                onProgress((timeUs.toFloat() / durationUs).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                when (val outIndex = dec.dequeueOutputBuffer(info, TIMEOUT_US)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFormat = dec.outputFormat
                        sampleRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        channelMask = runCatching {
                            outFormat.getInteger(MediaFormat.KEY_CHANNEL_MASK)
                        }.getOrDefault(channelMask)
                        pcmEncoding = runCatching {
                            if (outFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                outFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            } else {
                                AudioFormat.ENCODING_PCM_16BIT
                            }
                        }.getOrDefault(AudioFormat.ENCODING_PCM_16BIT)
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER, MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED -> Unit
                    else -> if (outIndex >= 0) {
                        val out = dec.getOutputBuffer(outIndex)
                        if (info.size > 0 && out != null && channels > 0 && sampleRate > 0) {
                            val safeChannels = channels.coerceIn(1, 8)
                            val m = meter ?: EbuR128Meter(
                                sampleRate = sampleRate,
                                channels = safeChannels,
                                channelWeights = bs1770ChannelWeights(channelMask, safeChannels),
                            ).also { meter = it }
                            feed(m, out, info, pcmEncoding, channels)
                        }
                        dec.releaseOutputBuffer(outIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
            val lufs = meter?.integratedLufs() ?: return null
            Result(lufs = lufs, peak = meter.peak)
        } catch (e: Exception) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor?.release() }
        }
    }

    /** Feeds one decoded output buffer to [meter] as float samples. */
    private fun feed(
        meter: EbuR128Meter,
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
        encoding: Int,
        channels: Int,
    ) {
        val copy = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        copy.position(info.offset)
        copy.limit(info.offset + info.size)
        if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
            val count = info.size / 4
            if (count <= 0) return
            val samples = FloatArray(count)
            copy.asFloatBuffer().get(samples)
            meter.addSamples(samples, count / channels)
        } else {
            val count = info.size / 2
            if (count <= 0) return
            val samples = FloatArray(count)
            val shorts = copy.asShortBuffer()
            for (i in 0 until count) samples[i] = shorts.get(i) / 32768f
            meter.addSamples(samples, count / channels)
        }
    }
}
