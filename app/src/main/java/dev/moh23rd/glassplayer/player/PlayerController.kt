package dev.moh23rd.glassplayer.player

import android.content.Context
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.sleep.SleepTimerCommands
import kotlin.random.Random

/**
 * The UI's link to playback: a media3 [Player] (a MediaController in the app)
 * plus the [QueueState] that mirrors its playlist.
 *
 * The ExoPlayer and the MediaSession live in PlaybackService, so music keeps
 * playing when the app goes to the background. The controller attaches to the
 * session in [init] and rebuilds the queue from what is already playing, so
 * reopening the app shows the right track. Every call (play, pause, next,
 * seek) goes through the session, so the notification and the lock screen
 * always match these controls.
 */
class PlayerController(private val player: MediaController, context: Context) {
    private val appContext = context.applicationContext
    var queue by mutableStateOf(QueueState())
        private set

    /** The repeat choice shown on the repeat button. */
    var repeatMode by mutableStateOf(RepeatMode.Off)
        private set

    /** Whether the queue wraps from the last song back to the first with repeat off. */
    var circularQueue by mutableStateOf(false)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set

    val currentTrack: Track? get() = queue.current

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
            refreshProgress()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val index = player.currentMediaItemIndex
            if (index in queue.items.indices && index != queue.currentIndex) {
                queue = moveTo(queue, index)
                refreshProgress()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) onTrackEnded()
        }
    }

    init {
        circularQueue = AppSettings.circularQueue(appContext)
        repeatMode = AppSettings.repeatMode(appContext)
        player.addListener(listener)
        syncFromPlayer()
        applyRepeatMode()
    }

    /** Rebuilds the queue, repeat mode and playing state from a session that is already active. */
    private fun syncFromPlayer() {
        val items = (0 until player.mediaItemCount).mapNotNull { index ->
            TrackMediaItem.toTrack(player.getMediaItemAt(index))
        }
        if (items.isEmpty()) return
        val index = player.currentMediaItemIndex.coerceIn(0, items.lastIndex)
        queue = QueueState(items = items, currentIndex = index)
        isPlaying = player.isPlaying
        refreshProgress()
    }

    /** Reads the player's position and duration into Compose state. Poll from the UI while visible. */
    fun refreshProgress() {
        positionMs = player.currentPosition.coerceAtLeast(0L)
        val playerDuration = player.duration
        durationMs = if (playerDuration != C.TIME_UNSET && playerDuration > 0L) {
            playerDuration
        } else {
            currentTrack?.durationMs ?: 0L
        }
    }

    /** Plays [tracks] in their current order from the first one. */
    fun playAll(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        start(startQueue(tracks, 0))
    }

    /** Plays every track in random order, starting with a random one. */
    fun shuffleAll(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        start(startShuffledQueue(tracks, Random.Default))
    }

    /** Plays [track] and makes [library] the queue after it. */
    fun playTrack(track: Track, library: List<Track> = emptyList()) {
        val source = library.ifEmpty { listOf(track) }
        val index = source.indexOfFirst { it.id == track.id }
        start(
            if (index >= 0) startQueue(source, index) else QueueState(items = listOf(track), currentIndex = 0),
        )
    }

    /** Jumps to the queue entry at [index] and plays it. */
    fun playAt(index: Int) {
        if (index !in queue.items.indices) return
        queue = moveTo(queue, index)
        player.seekTo(index, 0L)
        player.play()
        refreshProgress()
    }

    private fun start(state: QueueState) {
        if (state.isEmpty) return
        queue = state
        player.setMediaItems(state.items.map(TrackMediaItem::from), state.currentIndex, 0L)
        player.prepare()
        player.play()
        refreshProgress()
    }

    fun togglePlayPause() {
        if (queue.isEmpty) return
        when {
            player.playbackState == Player.STATE_ENDED -> {
                player.seekTo(queue.currentIndex.coerceAtLeast(0), 0L)
                player.play()
            }
            player.isPlaying -> player.pause()
            else -> player.play()
        }
    }

    /** Pauses if playing. */
    fun pause() {
        if (player.isPlaying || player.playWhenReady) player.pause()
    }

    fun next() {
        val target = nextIndex(queue, repeatMode, auto = false, circular = circularQueue) ?: return
        if (target == queue.currentIndex) {
            player.seekTo(0L)
        } else {
            queue = moveTo(queue, target)
            player.seekTo(target, 0L)
        }
        player.play()
        refreshProgress()
    }

    /** Goes back a track, or restarts the current one when it has played past [RESTART_THRESHOLD_MS]. */
    fun previous() {
        if (queue.isEmpty) return
        if (player.currentPosition > RESTART_THRESHOLD_MS) {
            player.seekTo(0L)
            refreshProgress()
            return
        }
        val target = previousIndex(queue, repeatMode, circular = circularQueue)
        if (target == null) {
            player.seekTo(0L)
        } else {
            queue = moveTo(queue, target)
            player.seekTo(target, 0L)
        }
        player.play()
        refreshProgress()
    }

    fun seekToFraction(fraction: Float) {
        val duration = durationMs.takeIf { it > 0L } ?: return
        seekTo((fraction.coerceIn(0f, 1f) * duration).toLong())
    }

    fun seekTo(ms: Long) {
        val target = ms.coerceIn(0L, durationMs.coerceAtLeast(0L))
        player.seekTo(target)
        positionMs = target
    }

    /** Inserts [track] right after the current track. Starts it if nothing is queued. */
    fun playNext(track: Track) {
        if (queue.isEmpty) {
            start(QueueState(items = listOf(track), currentIndex = 0))
            return
        }
        val insertAt = (queue.currentIndex + 1).coerceIn(0, queue.items.size)
        queue = playNext(queue, track)
        player.addMediaItem(insertAt, TrackMediaItem.from(track))
    }

    /** Appends [track] to the end of the queue. Starts it if nothing is queued. */
    fun addToQueue(track: Track) {
        if (queue.isEmpty) {
            start(QueueState(items = listOf(track), currentIndex = 0))
            return
        }
        queue = addToQueue(queue, track)
        player.addMediaItem(TrackMediaItem.from(track))
    }

    /** Removes the queue entry at [index], stopping playback if nothing is left. */
    fun removeAt(index: Int) {
        if (index !in queue.items.indices) return
        val updated = removeFromQueue(queue, index)
        if (updated.isEmpty) {
            clear()
            return
        }
        queue = updated
        player.removeMediaItem(index)
        refreshProgress()
    }

    /** Empties the queue and stops playback. */
    fun clear() {
        queue = QueueState()
        isPlaying = false
        positionMs = 0L
        durationMs = 0L
        player.clearMediaItems()
        player.stop()
    }

    /** Turns shuffle on or off, keeping the current track playing from where it is. */
    fun setShuffle(enabled: Boolean) {
        if (enabled == queue.shuffled) return
        val updated = withShuffle(queue, enabled, Random.Default)
        if (updated.isEmpty) {
            queue = updated
            return
        }
        val keepPosition = updated.currentIndex == queue.currentIndex
        val position = if (keepPosition) player.currentPosition.coerceAtLeast(0L) else 0L
        val wasPlaying = player.playWhenReady
        queue = updated
        player.setMediaItems(updated.items.map(TrackMediaItem::from), updated.currentIndex, position)
        player.prepare()
        player.playWhenReady = wasPlaying
        refreshProgress()
    }

    fun setRepeat(mode: RepeatMode) {
        repeatMode = mode
        AppSettings.setRepeatMode(appContext, mode)
        applyRepeatMode()
    }

    fun cycleRepeat() {
        setRepeat(repeatMode.next())
    }

    /**
     * Turns the circular queue on or off and saves the choice. When it is on,
     * the player wraps from the last song to the first even with repeat off.
     */
    fun updateCircularQueue(enabled: Boolean) {
        if (enabled == circularQueue) return
        circularQueue = enabled
        AppSettings.setCircularQueue(appContext, enabled)
        applyRepeatMode()
    }

    /**
     * The player repeats on its own, so repeat and circular queue keep working
     * when the app is closed and only the service is playing. With circular
     * queue on, Repeat Off is raised to Repeat All in the player; the repeat
     * button still shows the listener's own choice.
     */
    private fun applyRepeatMode() {
        val effective = effectiveRepeatMode(repeatMode, circularQueue).toPlayerRepeatMode()
        if (player.repeatMode != effective) player.repeatMode = effective
    }

    // --- Sleep timer -----------------------------------------------------------
    // The timer runs in PlaybackService. These methods send custom session
    // commands; SleepTimerSession carries the state back to the UI.

    /** Starts a countdown of [minutes] minutes. */
    fun startSleepTimer(minutes: Int) {
        sendSleepCommand(
            SleepTimerCommands.start,
            Bundle().apply { putInt(SleepTimerCommands.EXTRA_MINUTES, minutes) },
        )
    }

    /** Stops playback when the current track ends. */
    fun stopAtEndOfTrack() {
        sendSleepCommand(SleepTimerCommands.endOfTrack)
    }

    /** Pauses the countdown. Playback is not touched. */
    fun pauseSleepTimer() {
        sendSleepCommand(SleepTimerCommands.pause)
    }

    /** Resumes a paused countdown from the time it had left. */
    fun resumeSleepTimer() {
        sendSleepCommand(SleepTimerCommands.resume)
    }

    /** Adds five minutes to a running or paused countdown. */
    fun addFiveMinutesToSleepTimer() {
        sendSleepCommand(SleepTimerCommands.addFiveMinutes)
    }

    /** Turns the sleep timer off. During a fade it stops the fade and restores the volume. */
    fun cancelSleepTimer() {
        sendSleepCommand(SleepTimerCommands.cancel)
    }

    /** Turns the optional fade-out on or off. The choice is saved. */
    fun setSleepFadeOut(enabled: Boolean) {
        sendSleepCommand(
            SleepTimerCommands.setFadeOut,
            Bundle().apply { putBoolean(SleepTimerCommands.EXTRA_ENABLED, enabled) },
        )
    }

    private fun sendSleepCommand(command: SessionCommand, extras: Bundle = Bundle.EMPTY) {
        player.sendCustomCommand(command, extras)
    }

    /** Called when ExoPlayer reaches the end of the playlist. */
    private fun onTrackEnded() {
        val target = nextIndex(queue, repeatMode, auto = true, circular = circularQueue) ?: return
        queue = moveTo(queue, target)
        player.seekTo(target, 0L)
        player.play()
        refreshProgress()
    }

    /** Disconnects from the session. Playback in the service is not affected. */
    fun release() {
        player.removeListener(listener)
        player.release()
    }

    private companion object {
        /** Pressing previous after this long restarts the current track, like most players. */
        const val RESTART_THRESHOLD_MS = 3_000L
    }
}

/** Maps the app's repeat choice to media3's player constant. */
internal fun RepeatMode.toPlayerRepeatMode(): Int = when (this) {
    RepeatMode.Off -> Player.REPEAT_MODE_OFF
    RepeatMode.All -> Player.REPEAT_MODE_ALL
    RepeatMode.One -> Player.REPEAT_MODE_ONE
}
