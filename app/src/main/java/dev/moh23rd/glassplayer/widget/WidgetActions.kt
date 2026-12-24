package dev.moh23rd.glassplayer.widget

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dev.moh23rd.glassplayer.playback.PlaybackService
import dev.moh23rd.glassplayer.system.SystemCommands
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** How long an action keeps its session controller bound so the command is delivered. */
private const val COMMAND_HOLD_MS = 1_200L

/** How long an action waits for PlaybackService before it gives up. */
private const val CONNECT_TIMEOUT_MS = 3_500L

/**
 * Base for the widget buttons. Each button connects a short-lived
 * MediaController to PlaybackService's MediaSession, runs its action through
 * the same session as the notification, the lock screen and the app, and
 * lets the controller go. Playback, next, previous, shuffle and repeat all
 * reach the one playback service, so the widgets and the app stay in step.
 */
abstract class WidgetAction : ActionCallback {
    final override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        withContext(Dispatchers.Main.immediate) {
            val controller = withTimeoutOrNull(CONNECT_TIMEOUT_MS) { connectController(context) }
                ?: return@withContext
            try {
                runCatching { perform(context.applicationContext, controller) }
                delay(COMMAND_HOLD_MS)
            } finally {
                runCatching { controller.release() }
            }
        }
    }

    /** Runs the button's action through [controller]. */
    protected abstract suspend fun perform(context: Context, controller: MediaController)
}

/** Connects a MediaController to PlaybackService and returns it on the main thread. */
private suspend fun connectController(context: Context): MediaController? {
    val app = context.applicationContext
    val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
    val future = MediaController.Builder(app, token).buildAsync()
    return suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { future.cancel(true) }
        future.addListener(
            {
                val controller = runCatching { future.get() }.getOrNull()
                if (continuation.isActive) continuation.resume(controller)
            },
            ContextCompat.getMainExecutor(app),
        )
    }
}

/** Play or pause. With no queue in the service it starts the saved last queue. */
class WidgetPlayPauseAction : WidgetAction() {
    override suspend fun perform(context: Context, controller: MediaController) {
        if (controller.mediaItemCount == 0) {
            controller.sendCustomCommand(SystemCommands.tilePlayMusic, Bundle.EMPTY)
            return
        }
        val active = controller.isPlaying ||
            (controller.playWhenReady &&
                controller.playbackState != Player.STATE_ENDED &&
                controller.playbackState != Player.STATE_IDLE)
        when {
            active -> controller.pause()
            controller.playbackState == Player.STATE_ENDED -> {
                controller.seekTo(controller.currentMediaItemIndex.coerceAtLeast(0), 0L)
                controller.play()
            }
            else -> controller.play()
        }
    }
}

/** Next song, with the same rules as the notification and the lock screen. */
class WidgetNextAction : WidgetAction() {
    override suspend fun perform(context: Context, controller: MediaController) {
        controller.seekToNext()
    }
}

/** Previous song, with the saved Previous button mode. */
class WidgetPreviousAction : WidgetAction() {
    override suspend fun perform(context: Context, controller: MediaController) {
        controller.seekToPrevious()
    }
}

/** Turns shuffle on or off with the saved shuffle scope, rules and original order. */
class WidgetShuffleAction : WidgetAction() {
    override suspend fun perform(context: Context, controller: MediaController) {
        controller.sendCustomCommand(WidgetCommands.toggleShuffle, Bundle.EMPTY)
    }
}

/** Cycles repeat Off → All → One → Off and saves the choice. */
class WidgetRepeatAction : WidgetAction() {
    override suspend fun perform(context: Context, controller: MediaController) {
        controller.sendCustomCommand(WidgetCommands.cycleRepeat, Bundle.EMPTY)
    }
}
