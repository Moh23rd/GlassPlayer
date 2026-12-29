package app.phonokeep.player.playback

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The player that PlaybackService gives to the MediaSession. It wraps the
 * ExoPlayer and ramps the volume when playback starts or pauses, so the audio
 * fades instead of cutting off.
 *
 * The fade length comes from [fadeDurationMs] on every play or pause, so a
 * change in Settings applies without a service restart. A length of 0 turns
 * the fade off.
 *
 * A pause is reported to the session when its fade starts, not when ExoPlayer
 * really stops at the end of the ramp. The pause button therefore answers at
 * once, and a second tap during the fade brings the volume back up.
 *
 * Pauses that come from inside the service (the sleep timer, for example) go
 * straight to the ExoPlayer. When one happens during a fade, the fade stops
 * and the volume goes back to its resting level.
 */
@OptIn(UnstableApi::class)
class PlayPauseFadePlayer(
    private val engine: Player,
    private val scope: CoroutineScope,
    private val fadeDurationMs: () -> Int,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) : ForwardingPlayer(engine) {

    private val listeners = LinkedHashSet<Player.Listener>()
    private var fadeJob: Job? = null
    private var fadingToPause = false
    private var restedVolume = engine.volume.coerceIn(0f, 1f)

    init {
        engine.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                // A pause that did not come from requestPause: the sleep timer,
                // the end of the queue or a lost audio focus. Drop our ramp and
                // put the volume back to rest.
                if (!playWhenReady && fadeJob?.isActive == true) {
                    fadeJob?.cancel()
                    fadeJob = null
                    fadingToPause = false
                    engine.volume = restedVolume
                }
            }
        })
    }

    /** The volume that fades return to, and that playback rests at. */
    fun restedVolume(): Float = restedVolume

    override fun addListener(listener: Player.Listener) {
        listeners.add(listener)
        super.addListener(listener)
    }

    override fun removeListener(listener: Player.Listener) {
        listeners.remove(listener)
        super.removeListener(listener)
    }

    override fun getPlayWhenReady(): Boolean = !fadingToPause && engine.playWhenReady

    /**
     * Keeps Next and Previous available whenever a queue is loaded, like the
     * app's own transport buttons. ExoPlayer drops them on the last (or first)
     * song with repeat off, which hides the Next button on the notification and
     * the lock screen. A skip at the end then wraps when repeat or the circular
     * queue is on, and otherwise stays on the song.
     */
    override fun getAvailableCommands(): Player.Commands {
        val commands = super.getAvailableCommands()
        if (engine.mediaItemCount == 0) return commands
        return commands.buildUpon()
            .add(Player.COMMAND_SEEK_TO_NEXT)
            .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .build()
    }

    override fun isPlaying(): Boolean = !fadingToPause && engine.isPlaying

    override fun getVolume(): Float = if (fadeJob?.isActive == true) restedVolume else engine.volume

    override fun setVolume(volume: Float) {
        restedVolume = volume.coerceIn(0f, 1f)
        if (fadeJob?.isActive != true) engine.volume = restedVolume
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        if (playWhenReady) requestPlay() else requestPause()
    }

    override fun play() = requestPlay()

    override fun pause() = requestPause()

    override fun stop() {
        fadeJob?.cancel()
        fadeJob = null
        engine.volume = restedVolume
        engine.stop()
        fadingToPause = false
    }

    override fun release() {
        fadeJob?.cancel()
        fadeJob = null
        fadingToPause = false
        super.release()
    }

    private fun requestPlay() {
        val durationMs = fadeLengthMs()
        if (fadingToPause) {
            // The pause fade has not stopped the engine yet. Take the volume
            // back up from wherever the fade left it.
            val fromVolume = engine.volume.coerceIn(0f, restedVolume)
            fadeJob?.cancel()
            fadeJob = null
            fadingToPause = false
            notifyPlaying()
            engine.play()
            if (durationMs == 0L) {
                engine.volume = restedVolume
            } else {
                engine.volume = fromVolume
                fadeIn(fromVolume, durationMs)
            }
            return
        }
        if (engine.playWhenReady) {
            // Already playing or buffering: leave a fade in progress alone.
            if (fadeJob?.isActive != true) engine.volume = restedVolume
            engine.play()
            return
        }
        fadeJob?.cancel()
        fadeJob = null
        if (durationMs == 0L) {
            engine.volume = restedVolume
            engine.play()
            return
        }
        engine.volume = 0f
        engine.play()
        fadeIn(0f, durationMs)
    }

    private fun requestPause() {
        if (fadingToPause) return
        val durationMs = fadeLengthMs()
        if (!engine.playWhenReady || durationMs == 0L || !engine.isPlaying) {
            // Paused already, no fade chosen, or still buffering with no sound
            // to fade: stop at once and rest at full volume.
            fadeJob?.cancel()
            fadeJob = null
            engine.volume = restedVolume
            engine.pause()
            return
        }
        fadeJob?.cancel()
        fadeJob = null
        val fromVolume = engine.volume.coerceIn(0f, restedVolume)
        fadingToPause = true
        notifyPaused()
        fadeJob = scope.launch {
            val startMs = clock()
            while (true) {
                val elapsedMs = clock() - startMs
                engine.volume = playPauseFadeVolume(fromVolume, 0f, elapsedMs, durationMs)
                if (elapsedMs >= durationMs) break
                delay(FADE_STEP_MS)
            }
            engine.volume = 0f
            // Clear the job before the engine reports the pause, so our own
            // listener does not treat it as an outside pause.
            fadeJob = null
            engine.pause()
            engine.volume = restedVolume
            fadingToPause = false
        }
    }

    private fun fadeIn(fromVolume: Float, durationMs: Long) {
        fadeJob = scope.launch {
            val startMs = clock()
            while (true) {
                val elapsedMs = clock() - startMs
                engine.volume = playPauseFadeVolume(fromVolume, restedVolume, elapsedMs, durationMs)
                if (elapsedMs >= durationMs) break
                delay(FADE_STEP_MS)
            }
            engine.volume = restedVolume
        }
    }

    private fun fadeLengthMs(): Long =
        fadeDurationMs().coerceIn(0, MAX_PLAY_PAUSE_FADE_MS).toLong()

    private fun notifyPaused() {
        for (listener in listeners.toList()) {
            listener.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            listener.onIsPlayingChanged(false)
        }
    }

    private fun notifyPlaying() {
        for (listener in listeners.toList()) {
            listener.onPlayWhenReadyChanged(true, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            listener.onIsPlayingChanged(engine.isPlaying)
        }
    }

    private companion object {
        const val FADE_STEP_MS = 20L
    }
}
