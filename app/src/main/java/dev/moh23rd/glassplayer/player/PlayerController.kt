package dev.moh23rd.glassplayer.player

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dev.moh23rd.glassplayer.data.Track
import kotlin.random.Random

/**
 * Foreground playback for the app: one ExoPlayer plus the [QueueState] that
 * mirrors its playlist. Playback runs while the app is visible; the activity
 * calls [pause] when the app is paused and [release] when it is destroyed.
 * There is no background service in v1.
 */
class PlayerController(context: Context) {
    private val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext).build().apply {
        setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA)
                .build(),
            true,
        )
    }

    var queue by mutableStateOf(QueueState())
        private set
    var repeatMode by mutableStateOf(RepeatMode.Off)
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
        player.addListener(listener)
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
        player.setMediaItems(state.items.map(::mediaItem), state.currentIndex, 0L)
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

    /** Pauses if playing. Called when the app goes to the background. */
    fun pause() {
        if (player.isPlaying || player.playWhenReady) player.pause()
    }

    fun next() {
        val target = nextIndex(queue, repeatMode, auto = false) ?: return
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
        val target = previousIndex(queue, repeatMode)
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
        player.addMediaItem(insertAt, mediaItem(track))
    }

    /** Appends [track] to the end of the queue. Starts it if nothing is queued. */
    fun addToQueue(track: Track) {
        if (queue.isEmpty) {
            start(QueueState(items = listOf(track), currentIndex = 0))
            return
        }
        queue = addToQueue(queue, track)
        player.addMediaItem(mediaItem(track))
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
        player.setMediaItems(updated.items.map(::mediaItem), updated.currentIndex, position)
        player.prepare()
        player.playWhenReady = wasPlaying
        refreshProgress()
    }

    fun setRepeat(mode: RepeatMode) {
        repeatMode = mode
    }

    fun cycleRepeat() {
        repeatMode = repeatMode.next()
    }

    /** Called when ExoPlayer reaches the end of the playlist. */
    private fun onTrackEnded() {
        val target = nextIndex(queue, repeatMode, auto = true) ?: return
        queue = moveTo(queue, target)
        player.seekTo(target, 0L)
        player.play()
        refreshProgress()
    }

    fun release() {
        player.removeListener(listener)
        player.release()
    }

    private fun mediaItem(track: Track) = MediaItem.Builder()
        .setMediaId(track.id.toString())
        .setUri(track.uri)
        .build()

    private companion object {
        /** Pressing previous after this long restarts the current track, like most players. */
        const val RESTART_THRESHOLD_MS = 3_000L
    }
}
