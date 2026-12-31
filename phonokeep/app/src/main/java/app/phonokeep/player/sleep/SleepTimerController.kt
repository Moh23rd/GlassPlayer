package app.phonokeep.player.sleep

import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import app.phonokeep.player.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Runs the sleep timer inside PlaybackService.
 *
 * - Countdown: a coroutine sleeps until the end time on the monotonic
 *   elapsed-realtime clock. Pausing cancels it and keeps the time left;
 *   resuming and adding five minutes reschedule it.
 * - Fade-out: when a countdown ends while music is playing and fade-out is on,
 *   the volume drops from 1 to 0 over ten seconds, then playback pauses and the
 *   volume goes back to full for the next time play is pressed. Cancelling
 *   during the fade restores the volume and leaves the music playing.
 * - End of track: the player's pause-at-end hold ([setPauseAtEnd], which
 *   switches on `pauseAtEndOfMediaItems` in the service's player) stops at the
 *   end of the current track. When it pauses there, the queue is parked at
 *   the start of the next track (or the start of this one with repeat-one),
 *   so pressing play continues normally. While the hold is armed the service's
 *   crossfade player starts no crossfade.
 * - Extend to the end of the song: a countdown started with this choice on
 *   does not pause (and does not fade) when its time runs out while music
 *   plays. It switches to the end-of-track hold above instead, so the rest of
 *   the current song plays and playback stops when the song ends.
 *
 * Every change is published to [SleepTimerSession] for the UI. The countdown
 * and fade jobs live in the service, so they keep running when the app's
 * screens are closed and the screen is off (the player holds a wake lock while
 * music plays).
 */
class SleepTimerController(
    context: Context,
    private val player: Player,
    private val scope: CoroutineScope,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val baseVolume: () -> Float = { player.volume },
    private val setPauseAtEnd: (Boolean) -> Unit = {},
) {
    private val context = context.applicationContext

    private var state: SleepTimerState = SleepTimerState.Off
    private var fadeOut: Boolean = AppSettings.sleepFadeOut(this.context)
    // True while the running or paused countdown waits for the current song to end.
    private var countdownExtendsToEnd: Boolean = false
    private var countdownJob: Job? = null
    private var fadeJob: Job? = null
    private var fadeStartVolume: Float = 1f

    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (playWhenReady) return
            when (state) {
                is SleepTimerState.EndOfTrack -> {
                    if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                        onHeldAtEndOfItem()
                    }
                }
                is SleepTimerState.Fading -> cancelFade(restoreVolume = true)
                else -> Unit
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val naturalEnd = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
            when (val current = state) {
                is SleepTimerState.EndOfTrack -> {
                    if (naturalEnd) {
                        // The end hold should have stopped us first. If the
                        // track still rolled over, pause on the new item.
                        player.pause()
                        player.seekTo(0L)
                        clearEndOfTrackState()
                    } else if (mediaItem?.mediaId != current.trackId) {
                        // The listener picked another song or cleared the queue.
                        cancelTimer()
                    }
                }
                is SleepTimerState.Fading -> {
                    // A manual skip during the fade means the listener is still
                    // awake. Natural track changes leave the fade running.
                    if (!naturalEnd) cancelFade(restoreVolume = true)
                }
                else -> Unit
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState != Player.STATE_ENDED) return
            when (state) {
                is SleepTimerState.EndOfTrack -> cancelTimer()
                is SleepTimerState.Fading -> cancelFade(restoreVolume = true)
                else -> Unit
            }
        }
    }

    init {
        player.addListener(listener)
        restoreSavedCountdown()
        publish()
    }

    /**
     * Brings back a countdown saved before the service stopped (the Sleep timer
     * tile can start one with no music playing) and restarts its expiry job.
     */
    private fun restoreSavedCountdown() {
        val saved = AppSettings.sleepTimerCountdown(context) ?: return
        val restored = restoreSleepCountdown(saved, clock(), System.currentTimeMillis())
        state = restored ?: SleepTimerState.Off
        countdownExtendsToEnd = restored != null && saved.extendToEndOfSong
        if (restored is SleepTimerState.Running) scheduleCountdownExpiry()
    }

    /** Runs a command sent from the UI through the MediaSession. */
    fun handleCommand(action: String, args: Bundle) {
        when (action) {
            SleepTimerCommands.ACTION_START -> startCountdown(
                minutes = args.getInt(SleepTimerCommands.EXTRA_MINUTES, 0),
                // The tile sends no choice: it uses the one saved in the sheet.
                extendToEndOfSong = args.getBoolean(
                    SleepTimerCommands.EXTRA_EXTEND_TO_END,
                    AppSettings.sleepExtendToEnd(context),
                ),
            )
            SleepTimerCommands.ACTION_END_OF_TRACK -> startEndOfTrack()
            SleepTimerCommands.ACTION_PAUSE -> pauseCountdown()
            SleepTimerCommands.ACTION_RESUME -> resumeCountdown()
            SleepTimerCommands.ACTION_ADD_FIVE_MINUTES -> addFiveMinutes()
            SleepTimerCommands.ACTION_CANCEL -> cancelTimer()
            SleepTimerCommands.ACTION_SET_FADE_OUT ->
                setFadeOut(args.getBoolean(SleepTimerCommands.EXTRA_ENABLED, fadeOut))
        }
    }

    /** Reloads the saved fade-out choice (after a backup restore). */
    fun reloadFromSettings() {
        fadeOut = AppSettings.sleepFadeOut(context)
        publish()
    }

    /** Stops all timer work when the service is destroyed. */
    fun release() {
        player.removeListener(listener)
        cancelCountdownJob()
        val wasFading = state is SleepTimerState.Fading
        fadeJob?.cancel()
        fadeJob = null
        if (wasFading) player.volume = fadeStartVolume
        if (state is SleepTimerState.EndOfTrack) setPauseAtEnd(false)
        // Keep a running or paused countdown in settings so it outlives the service.
        saveCountdown()
        state = SleepTimerState.Off
        countdownExtendsToEnd = false
        SleepTimerSession.reset()
    }

    // --- Countdown -------------------------------------------------------------

    private fun startCountdown(minutes: Int, extendToEndOfSong: Boolean) {
        if (minutes <= 0) return
        cancelCountdownJob()
        stopFadeAndRestoreVolume()
        setPauseAtEnd(false)
        countdownExtendsToEnd = extendToEndOfSong
        state = startSleepCountdown(minutes, clock())
        publish()
        scheduleCountdownExpiry()
    }

    private fun pauseCountdown() {
        val next = pauseSleepCountdown(state, clock())
        if (next == state) return
        cancelCountdownJob()
        state = next
        publish()
    }

    private fun resumeCountdown() {
        val next = resumeSleepCountdown(state, clock())
        if (next == state) return
        state = next
        publish()
        scheduleCountdownExpiry()
    }

    private fun addFiveMinutes() {
        if (state !is SleepTimerState.Countdown) return
        val next = extendSleepCountdown(state, SLEEP_ADD_MINUTES, clock())
        if (next == state) return
        state = next
        publish()
        if (next is SleepTimerState.Running) scheduleCountdownExpiry()
    }

    private fun scheduleCountdownExpiry() {
        cancelCountdownJob()
        val running = state as? SleepTimerState.Running ?: return
        countdownJob = scope.launch {
            while (true) {
                val leftMs = running.endsAtElapsedMs - clock()
                if (leftMs <= 0L) break
                delay(leftMs)
            }
            countdownJob = null
            onCountdownExpired()
        }
    }

    private fun onCountdownExpired() {
        val running = state as? SleepTimerState.Running ?: return
        if (clock() < running.endsAtElapsedMs) {
            scheduleCountdownExpiry()
            return
        }
        val playing = player.playWhenReady &&
            player.playbackState != Player.STATE_ENDED &&
            player.playbackState != Player.STATE_IDLE
        val after = sleepTimerAfterCountdown(
            extendToEndOfSong = countdownExtendsToEnd,
            playing = playing,
            currentTrackId = player.currentMediaItem?.mediaId,
        )
        if (after is SleepTimerState.EndOfTrack) {
            // The timer ran out in a song and the listener asked to play it to
            // the end: hold at the end of this song instead of pausing (or fading) now.
            state = after
            setPauseAtEnd(true)
            publish()
            return
        }
        if (fadeOut && playing) {
            beginFadeOut()
        } else {
            if (playing) player.pause()
            state = SleepTimerState.Off
            publish()
        }
    }

    private fun cancelCountdownJob() {
        countdownJob?.cancel()
        countdownJob = null
    }

    // --- Fade-out --------------------------------------------------------------

    private fun beginFadeOut() {
        cancelCountdownJob()
        fadeJob?.cancel()
        fadeStartVolume = baseVolume().takeIf { it > 0f } ?: 1f
        val durationMs = SLEEP_FADE_DURATION_MS
        state = SleepTimerState.Fading(clock() + durationMs)
        publish()
        fadeJob = scope.launch {
            val startMs = clock()
            while (true) {
                val elapsedMs = clock() - startMs
                if (elapsedMs >= durationMs) break
                player.volume = fadeStartVolume * sleepFadeVolume(elapsedMs, durationMs)
                delay(FADE_STEP_MS)
            }
            fadeJob = null
            state = SleepTimerState.Off
            publish()
            // Pause at (near) zero volume, then put the volume back for next time.
            player.pause()
            player.volume = fadeStartVolume
        }
    }

    private fun cancelFade(restoreVolume: Boolean) {
        if (state !is SleepTimerState.Fading) return
        fadeJob?.cancel()
        fadeJob = null
        if (restoreVolume) player.volume = fadeStartVolume
        state = SleepTimerState.Off
        publish()
    }

    private fun stopFadeAndRestoreVolume() {
        val wasFading = state is SleepTimerState.Fading
        fadeJob?.cancel()
        fadeJob = null
        if (wasFading) player.volume = fadeStartVolume
    }

    // --- End of current track --------------------------------------------------

    private fun startEndOfTrack() {
        val trackId = player.currentMediaItem?.mediaId?.takeIf { it.isNotBlank() } ?: return
        cancelCountdownJob()
        stopFadeAndRestoreVolume()
        countdownExtendsToEnd = false
        state = SleepTimerState.EndOfTrack(trackId)
        setPauseAtEnd(true)
        publish()
    }

    /** ExoPlayer reached the end of the armed track and paused at its last frame. */
    private fun onHeldAtEndOfItem() {
        clearEndOfTrackState()
        // Park on the start of what would play next, so pressing play moves on.
        // Use a plain seek, not the Next button path: auto-play on skip is on by
        // default and would start playback again instead of staying paused.
        if (player.repeatMode != Player.REPEAT_MODE_ONE) {
            val next = player.nextMediaItemIndex
            if (next != C.INDEX_UNSET && next != player.currentMediaItemIndex) {
                player.seekTo(next, 0L)
            } else {
                player.seekTo(0L)
            }
        } else {
            player.seekTo(0L)
        }
    }

    private fun clearEndOfTrackState() {
        state = SleepTimerState.Off
        countdownExtendsToEnd = false
        setPauseAtEnd(false)
        publish()
    }

    // --- Shared ----------------------------------------------------------------

    private fun cancelTimer() {
        cancelCountdownJob()
        val wasFading = state is SleepTimerState.Fading
        fadeJob?.cancel()
        fadeJob = null
        if (wasFading) player.volume = fadeStartVolume
        state = SleepTimerState.Off
        countdownExtendsToEnd = false
        setPauseAtEnd(false)
        publish()
    }

    private fun setFadeOut(enabled: Boolean) {
        if (fadeOut == enabled) return
        fadeOut = enabled
        AppSettings.setSleepFadeOut(context, enabled)
        publish()
    }

    private fun publish() {
        saveCountdown()
        SleepTimerSession.publish(state, fadeOut)
    }

    /**
     * Keeps the saved copy in step with the countdown so it survives the service
     * stopping. Other states (off, fade, end of track) clear the saved copy.
     */
    private fun saveCountdown() {
        val countdown = state as? SleepTimerState.Countdown
        AppSettings.setSleepTimerCountdown(
            context,
            countdown?.let {
            toSavedSleepCountdown(it, clock(), System.currentTimeMillis(), countdownExtendsToEnd)
        },
        )
    }

    private companion object {
        /** How often the volume steps down during the fade-out. */
        const val FADE_STEP_MS = 50L
    }
}
