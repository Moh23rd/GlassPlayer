package app.nacre.player.widget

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
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.nacre.player.playback.PlaybackService
import app.nacre.player.system.SystemCommands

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
        NowPlayingWidget.refreshFromSaved(context, appWidgetIds)
    }

    override fun onEnabled(context: Context) {
        NowPlayingWidget.refreshFromSaved(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        // A new size can mean a new layout (compact, wide or tall), so build it again.
        NowPlayingWidget.refreshFromSaved(context, intArrayOf(appWidgetId))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            NowPlayingWidget.ACTION_TOGGLE,
            NowPlayingWidget.ACTION_NEXT,
            NowPlayingWidget.ACTION_PREVIOUS,
            -> WidgetControls.send(context, intent.action!!)
            NowPlayingWidget.ACTION_PLAY_INDEX ->
                WidgetControls.send(context, intent.action!!, intent.getIntExtra(NowPlayingWidget.EXTRA_INDEX, -1))
        }
    }
}

/** Sends a widget control tap to the playback session and lets the controller go again. */
internal object WidgetControls {
    /** How long the controller stays bound after a command, so it is delivered. */
    private const val HOLD_MS = 1_500L

    fun send(context: Context, action: String, index: Int = -1) {
        val app = context.applicationContext
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener(
            {
                val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
                runCatching {
                    when (action) {
                        NowPlayingWidget.ACTION_TOGGLE -> toggle(controller)
                        NowPlayingWidget.ACTION_NEXT -> skip(controller, forward = true)
                        NowPlayingWidget.ACTION_PREVIOUS -> skip(controller, forward = false)
                        NowPlayingWidget.ACTION_PLAY_INDEX -> playAt(controller, index)
                    }
                }
                Handler(Looper.getMainLooper()).postDelayed({ runCatching { controller.release() } }, HOLD_MS)
            },
            ContextCompat.getMainExecutor(app),
        )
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

    /** Plays the song at timeline position [index], from an "Up next" row. */
    private fun playAt(controller: MediaController, index: Int) {
        if (index in 0 until controller.mediaItemCount) {
            controller.seekTo(index, 0L)
            controller.play()
        }
    }
}
