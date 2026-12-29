package app.phonokeep.player.system

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import app.phonokeep.player.R
import app.phonokeep.player.library.MediaStoreSource
import app.phonokeep.player.playback.PlaybackService
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.sleep.SleepTimerCommands
import app.phonokeep.player.sleep.SleepTimerSession
import app.phonokeep.player.sleep.SleepTimerState
import app.phonokeep.player.sleep.sleepCountdownRemainingMs
import java.util.concurrent.atomic.AtomicBoolean

/** How long a tile keeps its controller bound after sending a command, so it is delivered. */
private const val COMMAND_HOLD_MS = 1_500L

/**
 * How long a tile keeps its controller bound at most after sending a command that
 * starts playback. The bound controller keeps PlaybackService alive while it reads
 * the library and checks the saved queue before loading it, which can take a few
 * seconds when the library is big or the app process was gone.
 */
private const val START_HOLD_MS = 30_000L

/** Delay before a tile refreshes its state after a click (the command reaches the service in between). */
private const val CLICK_REFRESH_MS = 600L

private fun sessionToken(context: Context): SessionToken =
    SessionToken(
        context.applicationContext,
        ComponentName(context.applicationContext, PlaybackService::class.java),
    )

/** Connects a MediaController to the playback session and hands it to [onReady] on the main thread. */
private fun connectController(
    context: Context,
    onReady: (MediaController) -> Unit,
): ListenableFuture<MediaController> {
    val future = MediaController.Builder(context.applicationContext, sessionToken(context)).buildAsync()
    future.addListener(
        {
            val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
            onReady(controller)
        },
        ContextCompat.getMainExecutor(context),
    )
    return future
}

/**
 * Sends a custom session command from a tile, then lets the short-lived controller go.
 * With [startsPlayback] the controller stays bound until the queue is loaded or
 * playback starts (else for [START_HOLD_MS] at most), so the playback service
 * stays alive while it checks the queue against the library before it starts it.
 */
private fun sendCommand(
    context: Context,
    command: SessionCommand,
    extras: Bundle = Bundle.EMPTY,
    startsPlayback: Boolean = false,
) {
    connectController(context) { controller ->
        runCatching { controller.sendCustomCommand(command, extras) }
        val handler = Handler(Looper.getMainLooper())
        val released = AtomicBoolean(false)
        lateinit var listener: Player.Listener
        val release = Runnable {
            if (released.compareAndSet(false, true)) {
                runCatching { controller.removeListener(listener) }
                runCatching { controller.release() }
            }
        }
        // The restore has loaded the queue or tried to play: the bound controller is no longer needed.
        val releaseSoon: () -> Unit = {
            if (startsPlayback) handler.postDelayed(release, COMMAND_HOLD_MS)
        }
        listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady) releaseSoon()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState != Player.STATE_IDLE) releaseSoon()
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                if (controller.mediaItemCount > 0) releaseSoon()
            }
        }
        controller.addListener(listener)
        handler.postDelayed(release, if (startsPlayback) START_HOLD_MS else COMMAND_HOLD_MS)
    }
}

/** Applies a [TileState] and icon to the tile. */
private fun TileService.applyTileState(state: TileState, iconRes: Int) {
    val tile = qsTile ?: return
    tile.label = state.label
    tile.subtitle = state.subtitle
    tile.state = when {
        !state.available -> Tile.STATE_UNAVAILABLE
        state.active -> Tile.STATE_ACTIVE
        else -> Tile.STATE_INACTIVE
    }
    tile.icon = Icon.createWithResource(this, iconRes)
    tile.updateTile()
}

/**
 * "Play music" Quick Settings tile. It is active while music plays and toggles
 * playback on a tap. When nothing is queued it plays the saved last queue.
 */
class PlayMusicTileService : TileService() {
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var generation = 0

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = updateTile()

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = updateTile()

        override fun onPlaybackStateChanged(playbackState: Int) = updateTile()

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = updateTile()
    }

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
        if (controller == null && future == null) {
            val requestGeneration = ++generation
            future = connectController(this) ready@{ connected ->
                if (requestGeneration != generation || controller != null) {
                    runCatching { connected.release() }
                    return@ready
                }
                controller = connected
                connected.addListener(listener)
                updateTile()
            }
        }
    }

    override fun onStopListening() {
        super.onStopListening()
        generation++
        future?.cancel(true)
        future = null
        controller?.removeListener(listener)
        runCatching { controller?.release() }
        controller = null
    }

    override fun onClick() {
        super.onClick()
        val connected = controller
        when {
            connected == null -> sendCommand(this, SystemCommands.tilePlayMusic, startsPlayback = true)
            connected.mediaItemCount == 0 -> sendCommand(this, SystemCommands.tilePlayMusic, startsPlayback = true)
            connected.playbackState == Player.STATE_ENDED -> {
                connected.seekTo(connected.currentMediaItemIndex.coerceAtLeast(0), 0L)
                connected.play()
            }
            connected.isPlaying || connected.playWhenReady -> connected.pause()
            else -> connected.play()
        }
        updateTile()
    }

    private fun updateTile() {
        val connected = controller
        applyTileState(
            playMusicTileState(
                isPlaying = connected?.isPlaying == true,
                playWhenReady = connected?.playWhenReady == true,
                hasQueue = (connected?.mediaItemCount ?: 0) > 0,
                hasLastQueue = AppSettings.lastQueue(this) != null,
                ended = connected?.playbackState == Player.STATE_ENDED,
            ),
            R.drawable.ic_tile_play,
        )
    }
}

/** "Shuffle all" Quick Settings tile: shuffles the phone's library with the saved shuffle rules. */
class ShuffleAllTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (!MediaStoreSource.hasPermission(this)) return
        sendCommand(this, SystemCommands.tileShuffleAll, startsPlayback = true)
    }

    private fun updateTile() {
        applyTileState(shuffleAllTileState(MediaStoreSource.hasPermission(this)), R.drawable.ic_tile_shuffle)
    }
}

/**
 * "Last queue" Quick Settings tile: plays the saved last queue again (the
 * queue, song, position, shuffle, repeat and circular queue from the last
 * session).
 */
class LastQueueTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val snapshot = AppSettings.lastQueue(this) ?: return
        if (snapshot.items.isEmpty()) return
        sendCommand(this, SystemCommands.tileLastQueue, startsPlayback = true)
    }

    private fun updateTile() {
        applyTileState(lastQueueTileState(AppSettings.lastQueue(this)?.current?.title), R.drawable.ic_tile_queue)
    }
}

/**
 * "Sleep timer" Quick Settings tile: a tap starts a 30 minute sleep timer, or
 * turns the running timer off. It is active while a timer is on.
 */
class SleepTimerTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val timer = SleepTimerSession.state.value.timer
        if (timer == SleepTimerState.Off) {
            sendCommand(
                this,
                SleepTimerCommands.start,
                Bundle().apply { putInt(SleepTimerCommands.EXTRA_MINUTES, SLEEP_TIMER_TILE_MINUTES) },
            )
        } else {
            sendCommand(this, SleepTimerCommands.cancel)
        }
        Handler(Looper.getMainLooper()).postDelayed({ updateTile() }, CLICK_REFRESH_MS)
    }

    private fun updateTile() {
        val timer = SleepTimerSession.state.value.timer
        val on = timer != SleepTimerState.Off
        val remaining = if (on) sleepCountdownRemainingMs(timer, SystemClock.elapsedRealtime()) else null
        applyTileState(sleepTimerTileState(on, remaining), R.drawable.ic_tile_sleep)
    }
}
