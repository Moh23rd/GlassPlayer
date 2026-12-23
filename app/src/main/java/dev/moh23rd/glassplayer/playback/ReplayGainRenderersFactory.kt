package dev.moh23rd.glassplayer.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink

/**
 * The default ExoPlayer renderers with the ReplayGain [AudioProcessor] in the
 * audio sink.
 *
 * `DefaultAudioSink.Builder.setAudioProcessors` keeps the sink's own
 * silence-skipping and playback-speed (Sonic) processors and adds the given
 * ones after them, so skip silence and playback speed keep working while the
 * ReplayGain processor sets each song's volume.
 */
@OptIn(UnstableApi::class)
class ReplayGainRenderersFactory(
    context: Context,
    private val gainProcessor: AudioProcessor,
) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink = DefaultAudioSink.Builder(context)
        .setAudioProcessors(arrayOf(gainProcessor))
        .setEnableFloatOutput(enableFloatOutput)
        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
        .build()
}
