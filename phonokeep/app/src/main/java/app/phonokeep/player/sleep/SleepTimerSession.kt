package app.phonokeep.player.sleep

import android.content.Context
import android.os.SystemClock
import app.phonokeep.player.settings.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the sleep timer sheet shows: the timer state and the saved fade-out choice. */
data class SleepTimerSnapshot(
    val timer: SleepTimerState = SleepTimerState.Off,
    val fadeOut: Boolean = true,
)

/**
 * In-process holder for the sleep timer state.
 *
 * [SleepTimerController] in PlaybackService is the only writer. The UI reads
 * [state], so reopening the app or rotating the screen shows the same timer
 * that the service is running. The timer itself keeps working when the UI is
 * gone because the service owns the countdown and fade jobs. A countdown is
 * also saved in settings, so it outlives the service (see [currentSleepTimer]).
 */
object SleepTimerSession {
    private val _state = MutableStateFlow(SleepTimerSnapshot())
    val state: StateFlow<SleepTimerSnapshot> = _state.asStateFlow()

    fun publish(timer: SleepTimerState, fadeOut: Boolean) {
        _state.value = SleepTimerSnapshot(timer = timer, fadeOut = fadeOut)
    }

    fun reset() {
        _state.value = SleepTimerSnapshot()
    }
}

/**
 * The timer the Sleep timer tile reads: the live timer while PlaybackService
 * runs, else the countdown saved in settings, which lets a timer set with no
 * music playing stay on after the service stops. An expired saved countdown is
 * cleared here and reported as off.
 */
fun currentSleepTimer(
    context: Context,
    nowElapsedMs: Long = SystemClock.elapsedRealtime(),
    nowWallMs: Long = System.currentTimeMillis(),
): SleepTimerState {
    val live = SleepTimerSession.state.value.timer
    if (live != SleepTimerState.Off) return live
    val saved = AppSettings.sleepTimerCountdown(context) ?: return SleepTimerState.Off
    val timer = displayedSleepTimer(live, saved, nowElapsedMs, nowWallMs)
    if (timer == SleepTimerState.Off) AppSettings.setSleepTimerCountdown(context, null)
    return timer
}
