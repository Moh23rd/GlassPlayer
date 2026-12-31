package app.phonokeep.player.sleep

import android.os.Bundle
import androidx.media3.session.SessionCommand

/**
 * The custom MediaSession commands that drive the sleep timer.
 *
 * The app's UI sends them through its MediaController. PlaybackService
 * advertises them to controllers and passes them to [SleepTimerController],
 * so the timer lives in the service and the session stays the one route in.
 */
object SleepTimerCommands {
    private const val PREFIX = "app.phonokeep.player.action.SLEEP_TIMER_"

    const val ACTION_START = PREFIX + "START"
    const val ACTION_END_OF_TRACK = PREFIX + "END_OF_TRACK"
    const val ACTION_PAUSE = PREFIX + "PAUSE"
    const val ACTION_RESUME = PREFIX + "RESUME"
    const val ACTION_ADD_FIVE_MINUTES = PREFIX + "ADD_FIVE_MINUTES"
    const val ACTION_CANCEL = PREFIX + "CANCEL"
    const val ACTION_SET_FADE_OUT = PREFIX + "SET_FADE_OUT"

    const val EXTRA_MINUTES = "app.phonokeep.player.extra.SLEEP_TIMER_MINUTES"
    const val EXTRA_EXTEND_TO_END = "app.phonokeep.player.extra.SLEEP_TIMER_EXTEND_TO_END"
    const val EXTRA_ENABLED = "app.phonokeep.player.extra.SLEEP_TIMER_ENABLED"

    val start = SessionCommand(ACTION_START, Bundle.EMPTY)
    val endOfTrack = SessionCommand(ACTION_END_OF_TRACK, Bundle.EMPTY)
    val pause = SessionCommand(ACTION_PAUSE, Bundle.EMPTY)
    val resume = SessionCommand(ACTION_RESUME, Bundle.EMPTY)
    val addFiveMinutes = SessionCommand(ACTION_ADD_FIVE_MINUTES, Bundle.EMPTY)
    val cancel = SessionCommand(ACTION_CANCEL, Bundle.EMPTY)
    val setFadeOut = SessionCommand(ACTION_SET_FADE_OUT, Bundle.EMPTY)

    val all: List<SessionCommand> = listOf(
        start,
        endOfTrack,
        pause,
        resume,
        addFiveMinutes,
        cancel,
        setFadeOut,
    )

    fun isSleepCommand(command: SessionCommand): Boolean =
        all.any { it.customAction == command.customAction }
}
