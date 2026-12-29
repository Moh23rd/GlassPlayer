@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package app.phonokeep.player.playback

import android.content.Context
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import app.phonokeep.player.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Runs the playback tools inside PlaybackService: skip silence, the playback
 * speed and A-B repeat.
 *
 * - Skip silence: sets [CrossfadePlayer.setSkipSilenceEnabled] on both audio
 *   decks, so ExoPlayer jumps over silent parts while a song plays.
 * - Playback speed: the default speed is saved in the settings; a speed
 *   chosen with "This song only" is kept for that song for the life of the
 *   service. Whenever the current song changes, the matching speed is applied.
 * - A-B repeat: A and B are positions in the current song. While both are set
 *   the player jumps back to A when it reaches B, and crossfades are
 *   suspended so a loop near the end of a song still repeats. The marks clear
 *   when the song changes.
 *
 * The state is published to [PlaybackToolsSession] for the UI. A-B repeat and
 * the speed loop live in the service, so they keep working with the app
 * closed and the screen off.
 */
class PlaybackToolsController(
    context: Context,
    private val player: CrossfadePlayer,
    private val scope: CoroutineScope,
) {
    private val context = context.applicationContext

    private var skipSilence: Boolean = AppSettings.skipSilenceEnabled(this.context)
    private var defaultSpeed: Float = AppSettings.playbackSpeed(this.context)
    private val songSpeeds = mutableMapOf<Long, Float>()
    private var currentSpeed: Float = defaultSpeed
    private var currentSongOnly: Boolean = false
    private var currentTrackId: Long? = null
    private var abRepeat: ABRepeatState = ABRepeatState()

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (abRepeat != ABRepeatState()) {
                abRepeat = ABRepeatState()
                player.crossfadesSuspended = false
            }
            applySpeedForCurrentTrack()
            publish()
        }
    }

    private val ticker: Job = scope.launch {
        while (isActive) {
            delay(TICK_MS)
            checkABRepeat()
        }
    }

    init {
        player.addListener(listener)
        player.setSkipSilenceEnabled(skipSilence)
        applySpeedForCurrentTrack()
        publish()
    }

    /** Runs a command sent from the UI through the MediaSession. */
    fun handleCommand(action: String, args: Bundle) {
        when (action) {
            PlaybackToolsCommands.ACTION_SET_SKIP_SILENCE ->
                setSkipSilence(args.getBoolean(PlaybackToolsCommands.EXTRA_ENABLED, skipSilence))
            PlaybackToolsCommands.ACTION_SET_SPEED ->
                setSpeed(
                    speed = args.getFloat(PlaybackToolsCommands.EXTRA_SPEED, defaultSpeed),
                    thisSongOnly = args.getBoolean(PlaybackToolsCommands.EXTRA_THIS_SONG_ONLY, false),
                )
            PlaybackToolsCommands.ACTION_AB_SET_A -> setABStart()
            PlaybackToolsCommands.ACTION_AB_SET_B -> setABEnd()
            PlaybackToolsCommands.ACTION_AB_CLEAR -> clearABRepeat()
        }
    }

    /** Reloads skip silence and the saved playback speed (after a backup restore). */
    fun reloadFromSettings() {
        skipSilence = AppSettings.skipSilenceEnabled(context)
        player.setSkipSilenceEnabled(skipSilence)
        defaultSpeed = sanitizePlaybackSpeed(AppSettings.playbackSpeed(context))
        songSpeeds.clear()
        applySpeedForCurrentTrack()
        publish()
    }

    /** Stops the ticker and clears the shared state when the service is destroyed. */
    fun release() {
        ticker.cancel()
        player.removeListener(listener)
        player.crossfadesSuspended = false
        PlaybackToolsSession.reset()
    }

    // --- Skip silence ----------------------------------------------------------

    private fun setSkipSilence(enabled: Boolean) {
        skipSilence = enabled
        AppSettings.setSkipSilenceEnabled(context, enabled)
        player.setSkipSilenceEnabled(enabled)
        publish()
    }

    // --- Playback speed --------------------------------------------------------

    private fun setSpeed(speed: Float, thisSongOnly: Boolean) {
        val clean = sanitizePlaybackSpeed(speed)
        val trackId = player.currentMediaItem?.mediaId?.toLongOrNull()
        if (thisSongOnly && trackId != null) {
            if (clean == defaultSpeed) songSpeeds.remove(trackId) else songSpeeds[trackId] = clean
        } else {
            defaultSpeed = clean
            AppSettings.setPlaybackSpeed(context, clean)
            // A new default applies to the current song too.
            if (trackId != null) songSpeeds.remove(trackId)
        }
        applySpeedForCurrentTrack()
        publish()
    }

    /** Applies the speed that belongs to the current song: its own, or the default. */
    private fun applySpeedForCurrentTrack() {
        val trackId = player.currentMediaItem?.mediaId?.toLongOrNull()
        val own = trackId?.let { songSpeeds[it] }
        val speed = own ?: defaultSpeed
        currentTrackId = trackId
        currentSpeed = speed
        currentSongOnly = own != null
        if (player.playbackParameters.speed != speed) player.setPlaybackSpeed(speed)
    }

    // --- A-B repeat ------------------------------------------------------------

    private fun setABStart() {
        val position = player.currentPosition.coerceAtLeast(0L)
        abRepeat = abRepeatSetStart(position)
        player.crossfadesSuspended = false
        publish()
    }

    private fun setABEnd() {
        val duration = player.duration.takeIf { it > 0L } ?: 0L
        val next = abRepeatSetEnd(abRepeat, player.currentPosition.coerceAtLeast(0L), duration)
        if (next == abRepeat) return
        abRepeat = next
        player.crossfadesSuspended = next.isLooping
        if (next.isLooping) {
            // Seeking past B while setting it snaps back to A at once.
            abRepeatLoopTarget(next, player.currentPosition.coerceAtLeast(0L))?.let { player.seekTo(it) }
        }
        publish()
    }

    private fun clearABRepeat() {
        abRepeat = ABRepeatState()
        player.crossfadesSuspended = false
        publish()
    }

    private fun checkABRepeat() {
        val state = abRepeat
        if (!state.isLooping) return
        if (!player.isPlaying) return
        val target = abRepeatLoopTarget(state, player.currentPosition.coerceAtLeast(0L)) ?: return
        player.seekTo(target)
    }

    // --- Shared ----------------------------------------------------------------

    private fun publish() {
        PlaybackToolsSession.publish(
            PlaybackToolsSnapshot(
                abRepeat = abRepeat,
                defaultSpeed = defaultSpeed,
                currentSpeed = currentSpeed,
                speedIsSongOnly = currentSongOnly,
                trackId = currentTrackId,
                skipSilence = skipSilence,
            ),
        )
    }

    private companion object {
        /** How often the A-B loop checks the playback position. */
        const val TICK_MS = 40L
    }
}
