package app.nacre.player.widget

import android.os.Bundle
import androidx.media3.session.SessionCommand

/**
 * The custom MediaSession commands for the home-screen widgets.
 *
 * Shuffle and repeat follow the app's own rules: shuffle reorders the queue
 * with the saved scope, rules and original order, and repeat cycles Off →
 * All → One → Off and is saved. PlaybackService advertises these commands and
 * passes them to [WidgetPlaybackController]. The app also sends
 * [setShuffleState] so the widget's shuffle button stays in step with the
 * player's queue.
 */
object WidgetCommands {
    private const val PREFIX = "app.nacre.player.action.WIDGET_"

    const val ACTION_TOGGLE_SHUFFLE = PREFIX + "TOGGLE_SHUFFLE"
    const val ACTION_CYCLE_REPEAT = PREFIX + "CYCLE_REPEAT"
    const val ACTION_SET_SHUFFLE_STATE = PREFIX + "SET_SHUFFLE_STATE"
    const val ACTION_SET_REPEAT_STATE = PREFIX + "SET_REPEAT_STATE"

    const val EXTRA_SHUFFLED = "app.nacre.player.extra.WIDGET_SHUFFLED"
    const val EXTRA_ORIGINAL_ORDER = "app.nacre.player.extra.WIDGET_ORIGINAL_ORDER"
    const val EXTRA_REPEAT_MODE = "app.nacre.player.extra.WIDGET_REPEAT_MODE"

    val toggleShuffle = SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)
    val cycleRepeat = SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY)
    val setShuffleState = SessionCommand(ACTION_SET_SHUFFLE_STATE, Bundle.EMPTY)
    val setRepeatState = SessionCommand(ACTION_SET_REPEAT_STATE, Bundle.EMPTY)

    val all: List<SessionCommand> = listOf(toggleShuffle, cycleRepeat, setShuffleState, setRepeatState)

    fun isWidgetCommand(command: SessionCommand): Boolean =
        all.any { it.customAction == command.customAction }
}
