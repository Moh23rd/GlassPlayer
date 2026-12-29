package app.phonokeep.player.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.phonokeep.player.playback.PlaybackService
import app.phonokeep.player.system.SystemCommands
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * The home screen widget provider. The system asks it for the initial views
 * when the widget is placed ([onUpdate]) or resized ([onAppWidgetOptionsChanged]);
 * playback changes arrive directly from the playback service through
 * [NowPlayingWidget.updateAll] in this same process. A short-lived
 * MediaController carries the control taps to the media session, the same way
 * the Quick Settings tiles do, so a control tap and the in-app buttons go
 * through one route and never disagree.
 */
class NowPlayingWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshOffMain(context, appWidgetIds)
    }

    override fun onEnabled(context: Context) {
        refreshOffMain(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        // A new size can mean a new layout (compact, wide, pillar or tall), so build it again.
        refreshOffMain(context, intArrayOf(appWidgetId))
    }

    /**
     * Rebuilds the widgets on a worker thread: these callbacks run on the main thread, and
     * reading and decoding the cover for the new size is blocking work. goAsync keeps the
     * process alive until the new views are pushed.
     */
    private fun refreshOffMain(context: Context, ids: IntArray? = null) {
        val pending = runCatching { goAsync() }.getOrNull()
        val app = context.applicationContext
        thread(name = "phonokeep-widget-refresh") {
            try {
                NowPlayingWidget.refreshFromSaved(app, ids)
            } finally {
                runCatching { pending?.finish() }
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            NowPlayingWidget.ACTION_TOGGLE,
            NowPlayingWidget.ACTION_NEXT,
            NowPlayingWidget.ACTION_PREVIOUS,
            -> WidgetControls.send(context, intent.action!!)
        }
    }
}

/** Sends a widget control tap to the playback session and lets the controller go again. */
internal object WidgetControls {
    /** How long the controller stays bound after a command, so it is delivered. */
    private const val HOLD_MS = 1_500L

    /**
     * How long the controller stays bound at most after a command that starts
     * playback from an empty player. The bound controller keeps PlaybackService
     * alive while it reads the library and checks the saved queue before loading
     * it, the same way the Quick Settings tiles hold theirs.
     */
    private const val START_HOLD_MS = 30_000L

    /** Longest wait for the session's queue and play state to reach a fresh controller. */
    private const val STATE_WAIT_MS = 800L

    fun send(context: Context, action: String) {
        val app = context.applicationContext
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener(
            {
                val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
                val main = Handler(Looper.getMainLooper())
                var sent = false
                lateinit var listener: Player.Listener
                // The controller connects a moment before the session's queue and play state
                // reach it, so a command sent right away would see an empty queue. Wait for
                // the first state update, with a short timeout so a command is never lost.
                val run: () -> Unit = {
                    if (!sent) {
                        sent = true
                        main.removeCallbacksAndMessages(null)
                        runCatching { controller.removeListener(listener) }
                        val startsPlayback = controller.mediaItemCount == 0
                        runCatching {
                            when (action) {
                                NowPlayingWidget.ACTION_TOGGLE -> toggle(controller)
                                NowPlayingWidget.ACTION_NEXT -> skip(controller, forward = true)
                                NowPlayingWidget.ACTION_PREVIOUS -> skip(controller, forward = false)
                            }
                        }
                        if (startsPlayback) {
                            holdUntilRestored(controller, main)
                        } else {
                            main.postDelayed({ runCatching { controller.release() } }, HOLD_MS)
                        }
                    }
                }
                listener = object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) {
                        run()
                    }
                }
                if (controller.mediaItemCount > 0) {
                    run()
                } else {
                    controller.addListener(listener)
                    main.postDelayed({ run() }, STATE_WAIT_MS)
                }
            },
            ContextCompat.getMainExecutor(app),
        )
    }

    /**
     * Keeps [controller] bound until the restore has loaded the queue or tried
     * to start (then [HOLD_MS] more), or for [START_HOLD_MS] at most when the
     * saved queue turned out empty.
     */
    private fun holdUntilRestored(controller: MediaController, main: Handler) {
        val released = AtomicBoolean(false)
        lateinit var listener: Player.Listener
        val release = Runnable {
            if (released.compareAndSet(false, true)) {
                runCatching { controller.removeListener(listener) }
                runCatching { controller.release() }
            }
        }
        val releaseSoon: () -> Unit = { main.postDelayed(release, HOLD_MS) }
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
        main.postDelayed(release, START_HOLD_MS)
    }

    private fun toggle(controller: MediaController) {
        if (controller.mediaItemCount == 0) {
            // Nothing loaded yet: let the service bring back the last queue (or shuffle the library).
            controller.sendCustomCommand(SystemCommands.tilePlayMusic, Bundle.EMPTY)
            return
        }
        when {
            controller.playbackState == Player.STATE_ENDED -> {
                controller.seekTo(controller.currentMediaItemIndex.coerceAtLeast(0), 0L)
                controller.play()
            }
            controller.isPlaying || controller.playWhenReady -> controller.pause()
            else -> controller.play()
        }
    }

    private fun skip(controller: MediaController, forward: Boolean) {
        if (controller.mediaItemCount == 0) {
            controller.sendCustomCommand(SystemCommands.tilePlayMusic, Bundle.EMPTY)
            return
        }
        if (forward) controller.seekToNext() else controller.seekToPrevious()
    }
}
