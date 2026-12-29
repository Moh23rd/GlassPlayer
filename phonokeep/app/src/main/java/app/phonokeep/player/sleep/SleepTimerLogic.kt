package app.phonokeep.player.sleep

/** The preset countdown lengths, in minutes, offered in the sleep timer sheet. */
val SLEEP_PRESET_MINUTES: List<Int> = listOf(15, 30, 45, 60)

/** How many minutes the "+5 min" button adds to a countdown. */
const val SLEEP_ADD_MINUTES = 5

/** The longest countdown a sleeper can set: 24 hours. */
const val SLEEP_MAX_MINUTES = 24 * 60

/** How long the optional fade-out takes when a countdown reaches zero. */
const val SLEEP_FADE_DURATION_MS = 10_000L

private const val MINUTE_MS = 60_000L
private const val MAX_MS = SLEEP_MAX_MINUTES * MINUTE_MS

/**
 * The sleep timer's state. All times are based on the monotonic
 * [android.os.SystemClock.elapsedRealtime] clock, so wall-clock changes do not
 * move a running timer.
 *
 * - [Off]: no timer is set.
 * - [Countdown]: a running or paused countdown; see [Running] and [Paused].
 * - [EndOfTrack]: playback stops when the track with [trackId] ends.
 * - [Fading]: a countdown has ended and the volume is fading out until
 *   [endsAtElapsedMs]; playback pauses when the fade finishes.
 */
sealed interface SleepTimerState {
    data object Off : SleepTimerState

    sealed interface Countdown : SleepTimerState {
        val totalMs: Long
    }

    data class Running(
        override val totalMs: Long,
        val endsAtElapsedMs: Long,
    ) : Countdown

    data class Paused(
        override val totalMs: Long,
        val remainingMs: Long,
    ) : Countdown

    data class EndOfTrack(val trackId: String) : SleepTimerState

    data class Fading(val endsAtElapsedMs: Long) : SleepTimerState
}

/** The countdown length for [minutes], clamped to 1 minute through 24 hours. */
fun sleepTimerDurationMs(minutes: Int): Long =
    minutes.coerceIn(1, SLEEP_MAX_MINUTES) * MINUTE_MS

/** Starts a fresh countdown of [minutes] at [nowElapsedMs]. */
fun startSleepCountdown(minutes: Int, nowElapsedMs: Long): SleepTimerState.Running {
    val durationMs = sleepTimerDurationMs(minutes)
    return SleepTimerState.Running(totalMs = durationMs, endsAtElapsedMs = nowElapsedMs + durationMs)
}

/**
 * Milliseconds left on a countdown at [nowElapsedMs], never below zero.
 * Returns null for states that are not a countdown.
 */
fun sleepCountdownRemainingMs(state: SleepTimerState, nowElapsedMs: Long): Long? = when (state) {
    is SleepTimerState.Running -> (state.endsAtElapsedMs - nowElapsedMs).coerceAtLeast(0L)
    is SleepTimerState.Paused -> state.remainingMs.coerceAtLeast(0L)
    else -> null
}

/** Freezes the time left on a running countdown. Playback is not touched. */
fun pauseSleepCountdown(state: SleepTimerState, nowElapsedMs: Long): SleepTimerState = when (state) {
    is SleepTimerState.Running -> SleepTimerState.Paused(
        totalMs = state.totalMs,
        remainingMs = (state.endsAtElapsedMs - nowElapsedMs).coerceAtLeast(0L),
    )
    else -> state
}

/** Continues a paused countdown from the time it had left. */
fun resumeSleepCountdown(state: SleepTimerState, nowElapsedMs: Long): SleepTimerState = when (state) {
    is SleepTimerState.Paused -> SleepTimerState.Running(
        totalMs = state.totalMs,
        endsAtElapsedMs = nowElapsedMs + state.remainingMs.coerceAtLeast(0L),
    )
    else -> state
}

/**
 * Adds [minutes] to a running or paused countdown. The remaining time and the
 * total time stop at 24 hours. Other states and non-positive minutes are
 * returned unchanged.
 */
fun extendSleepCountdown(state: SleepTimerState, minutes: Int, nowElapsedMs: Long): SleepTimerState {
    if (minutes <= 0) return state
    val extraMs = minutes.coerceAtMost(SLEEP_MAX_MINUTES) * MINUTE_MS
    return when (state) {
        is SleepTimerState.Running -> {
            val remainingMs = (state.endsAtElapsedMs - nowElapsedMs).coerceAtLeast(0L)
            val nextRemainingMs = (remainingMs + extraMs).coerceAtMost(MAX_MS)
            state.copy(
                totalMs = (state.totalMs + extraMs).coerceAtMost(MAX_MS),
                endsAtElapsedMs = nowElapsedMs + nextRemainingMs,
            )
        }
        is SleepTimerState.Paused -> state.copy(
            totalMs = (state.totalMs + extraMs).coerceAtMost(MAX_MS),
            remainingMs = (state.remainingMs + extraMs).coerceAtMost(MAX_MS),
        )
        else -> state
    }
}

/**
 * Formats milliseconds left as "MM:SS", or "H:MM:SS" from one hour up.
 * Seconds are rounded up, so a timer that has just started shows its full
 * length and a timer shows "00:00" only when no time is left.
 */
fun formatSleepRemaining(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) + 999L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "$hours:${minutes.twoDigits()}:${seconds.twoDigits()}"
    } else {
        "${minutes.twoDigits()}:${seconds.twoDigits()}"
    }
}

/**
 * The playback volume for a fade that has run for [elapsedMs] of [durationMs].
 * The fade goes from 1 (full volume) down to 0 in a straight line.
 */
fun sleepFadeVolume(elapsedMs: Long, durationMs: Long = SLEEP_FADE_DURATION_MS): Float {
    if (durationMs <= 0L) return 0f
    val progress = (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    return 1f - progress
}

/**
 * What the player's sleep timer bar shows for [state] at [nowElapsedMs]. Null when no
 * timer is set. [title] is the time left, or the end-of-song note when the timer stops
 * with the current song; [subtitle] names the timer and its state.
 */
data class SleepTimerBanner(
    val title: String,
    val subtitle: String,
    val paused: Boolean,
    val fading: Boolean,
    val canPause: Boolean,
    val canAddTime: Boolean,
)

/** The bar text for [state] at [nowElapsedMs]; null when the timer is off. */
fun sleepTimerBanner(state: SleepTimerState, nowElapsedMs: Long): SleepTimerBanner? = when (state) {
    SleepTimerState.Off -> null
    is SleepTimerState.Running -> SleepTimerBanner(
        title = formatSleepRemaining((state.endsAtElapsedMs - nowElapsedMs).coerceAtLeast(0L)),
        subtitle = "Sleep timer",
        paused = false,
        fading = false,
        canPause = true,
        canAddTime = true,
    )
    is SleepTimerState.Paused -> SleepTimerBanner(
        title = formatSleepRemaining(state.remainingMs),
        subtitle = "Sleep timer · Paused",
        paused = true,
        fading = false,
        canPause = true,
        canAddTime = true,
    )
    is SleepTimerState.EndOfTrack -> SleepTimerBanner(
        title = "End of current song",
        subtitle = "Sleep timer",
        paused = false,
        fading = false,
        canPause = false,
        canAddTime = false,
    )
    is SleepTimerState.Fading -> SleepTimerBanner(
        title = formatSleepRemaining((state.endsAtElapsedMs - nowElapsedMs).coerceAtLeast(0L)),
        subtitle = "Sleep timer · Fading out",
        paused = false,
        fading = true,
        canPause = false,
        canAddTime = false,
    )
}

private fun Long.twoDigits(): String = toString().padStart(2, '0')
