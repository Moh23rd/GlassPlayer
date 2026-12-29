package app.phonokeep.player.playback

import android.annotation.SuppressLint
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * Scales PCM samples by the ReplayGain volume of the song that is playing.
 *
 * ExoPlayer's own volume is limited to 0..1, so it can only make a song
 * quieter. ReplayGain must also make quiet songs louder. This audio
 * processor sits in each deck's audio sink chain (see
 * [ReplayGainRenderersFactory]) and multiplies every sample by [gain], which
 * can be below or above 1. Samples that would pass full scale are clipped to
 * [-1, 1]; the clipping guard in [replayGainFor] keeps that from happening
 * when the song's peak is known.
 *
 * [gain] is volatile: the player changes it on the main thread between audio
 * buffers and the audio thread reads it for every buffer, so a new song's
 * gain applies at once. The processor stays active at all times (a plain copy
 * when the gain is 1) so a change never needs an audio sink restart.
 *
 * 16-bit PCM and float PCM are handled; other encodings pass through.
 */
@OptIn(UnstableApi::class)
class ReplayGainAudioProcessor : BaseAudioProcessor() {
    /** The linear volume for the current song. 1.0 leaves the samples unchanged. */
    @Volatile
    var gain: Float = 1f

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat = when (inputAudioFormat.encoding) {
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
        else -> throw UnhandledAudioFormatException(inputAudioFormat)
    }

    // The processor stays active on purpose (a copy when gain is 1), so a gain
    // change never needs an audio sink restart. BaseAudioProcessor defaults to false.
    @SuppressLint("MissingSuperCall")
    override fun isActive(): Boolean = true

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size < 2) {
            inputBuffer.position(inputBuffer.limit())
            return
        }
        val g = gain
        val output = replaceOutputBuffer(size)
        if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
            val count = size / 4
            for (i in 0 until count) {
                val value = inputBuffer.getFloat() * g
                output.putFloat(value.coerceIn(-1f, 1f))
            }
        } else if (g == 1f) {
            // ReplayGain is off or the song needs no change: copy the samples unchanged.
            val count = size / 2
            for (i in 0 until count) {
                output.putShort(inputBuffer.getShort())
            }
        } else {
            val count = size / 2
            for (i in 0 until count) {
                val value = (inputBuffer.getShort().toInt() / 32768f) * g
                output.putShort((value.coerceIn(-1f, 1f) * 32767f).roundToInt().toShort())
            }
        }
        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }
}
