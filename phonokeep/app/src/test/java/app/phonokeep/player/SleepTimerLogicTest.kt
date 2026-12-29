package app.phonokeep.player

import app.phonokeep.player.sleep.SLEEP_ADD_MINUTES
import app.phonokeep.player.sleep.SLEEP_FADE_DURATION_MS
import app.phonokeep.player.sleep.SLEEP_MAX_MINUTES
import app.phonokeep.player.sleep.SLEEP_PRESET_MINUTES
import app.phonokeep.player.sleep.SleepTimerState
import app.phonokeep.player.sleep.extendSleepCountdown
import app.phonokeep.player.sleep.formatSleepRemaining
import app.phonokeep.player.sleep.pauseSleepCountdown
import app.phonokeep.player.sleep.resumeSleepCountdown
import app.phonokeep.player.sleep.sleepCountdownRemainingMs
import app.phonokeep.player.sleep.sleepFadeVolume
import app.phonokeep.player.sleep.sleepTimerBanner
import app.phonokeep.player.sleep.sleepTimerDurationMs
import app.phonokeep.player.sleep.startSleepCountdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerLogicTest {
    private val minute = 60_000L

    // --- starting a countdown -------------------------------------------------

    @Test
    fun presetsAndConstantsMatchTheSheet() {
        assertEquals(listOf(15, 30, 45, 60), SLEEP_PRESET_MINUTES)
        assertEquals(5, SLEEP_ADD_MINUTES)
        assertEquals(24 * 60, SLEEP_MAX_MINUTES)
        assertEquals(10_000L, SLEEP_FADE_DURATION_MS)
    }

    @Test
    fun countdownStartsAtTheChosenMinutes() {
        val state = startSleepCountdown(30, nowElapsedMs = 1_000L)
        assertEquals(
            SleepTimerState.Running(totalMs = 30 * minute, endsAtElapsedMs = 1_000L + 30 * minute),
            state,
        )
        assertEquals(30 * minute, sleepCountdownRemainingMs(state, 1_000L))
    }

    @Test
    fun durationIsClampedToTheAllowedRange() {
        assertEquals(minute, sleepTimerDurationMs(0))
        assertEquals(minute, sleepTimerDurationMs(-4))
        assertEquals(SLEEP_MAX_MINUTES * minute, sleepTimerDurationMs(SLEEP_MAX_MINUTES + 10))
    }

    @Test
    fun remainingTimeCountsDownAndStopsAtZero() {
        val state = startSleepCountdown(15, nowElapsedMs = 0L)
        assertEquals(15 * minute - 10_000L, sleepCountdownRemainingMs(state, 10_000L))
        assertEquals(0L, sleepCountdownRemainingMs(state, 15 * minute))
        assertEquals(0L, sleepCountdownRemainingMs(state, 15 * minute + 99_000L))
    }

    // --- pause and resume -----------------------------------------------------

    @Test
    fun pauseFreezesTheRemainingTime() {
        val running = startSleepCountdown(10, nowElapsedMs = 0L)
        val paused = pauseSleepCountdown(running, nowElapsedMs = 100_000L)
        assertEquals(SleepTimerState.Paused(totalMs = 10 * minute, remainingMs = 500_000L), paused)
        assertEquals(500_000L, sleepCountdownRemainingMs(paused, 10_000_000L))
    }

    @Test
    fun resumeContinuesFromThePausedRemainingTime() {
        val paused = SleepTimerState.Paused(totalMs = 10 * minute, remainingMs = 500_000L)
        val resumed = resumeSleepCountdown(paused, nowElapsedMs = 200_000L)
        assertEquals(
            SleepTimerState.Running(totalMs = 10 * minute, endsAtElapsedMs = 700_000L),
            resumed,
        )
        assertEquals(450_000L, sleepCountdownRemainingMs(resumed, 250_000L))
    }

    @Test
    fun pauseAndResumeOnlyAffectCountdowns() {
        val endOfTrack = SleepTimerState.EndOfTrack("42")
        assertEquals(endOfTrack, pauseSleepCountdown(endOfTrack, 1_000L))
        assertEquals(endOfTrack, resumeSleepCountdown(endOfTrack, 1_000L))
        assertEquals(SleepTimerState.Off, pauseSleepCountdown(SleepTimerState.Off, 1_000L))
        assertEquals(SleepTimerState.Off, resumeSleepCountdown(SleepTimerState.Off, 1_000L))

        val running = startSleepCountdown(5, 0L)
        assertEquals(running, resumeSleepCountdown(running, 1_000L))
        val paused = SleepTimerState.Paused(totalMs = 5 * minute, remainingMs = 60_000L)
        assertEquals(paused, pauseSleepCountdown(paused, 1_000L))
    }

    @Test
    fun pauseKeepsTheTimeLeftHoweverLongItLasts() {
        val paused = SleepTimerState.Paused(totalMs = 5 * minute, remainingMs = 42_000L)
        val resumedLater = resumeSleepCountdown(paused, nowElapsedMs = 999_999_999L)
        assertEquals(
            SleepTimerState.Running(totalMs = 5 * minute, endsAtElapsedMs = 999_999_999L + 42_000L),
            resumedLater,
        )
    }

    // --- add 5 minutes --------------------------------------------------------

    @Test
    fun addingFiveMinutesExtendsARunningTimer() {
        val running = startSleepCountdown(30, nowElapsedMs = 0L)
        val extended = extendSleepCountdown(running, SLEEP_ADD_MINUTES, nowElapsedMs = minute)
        assertEquals(
            SleepTimerState.Running(totalMs = 35 * minute, endsAtElapsedMs = 35 * minute),
            extended,
        )
        assertEquals(34 * minute, sleepCountdownRemainingMs(extended, minute))
    }

    @Test
    fun addingFiveMinutesExtendsAPausedTimer() {
        val paused = SleepTimerState.Paused(totalMs = 10 * minute, remainingMs = 5 * minute)
        val extended = extendSleepCountdown(paused, SLEEP_ADD_MINUTES, nowElapsedMs = 0L)
        assertEquals(SleepTimerState.Paused(totalMs = 15 * minute, remainingMs = 10 * minute), extended)
        assertTrue(extended is SleepTimerState.Paused)
    }

    @Test
    fun addingFiveMinutesToAnExpiredRunningTimerStartsFiveMore() {
        val running = startSleepCountdown(15, nowElapsedMs = 0L)
        val now = 20 * minute
        val extended = extendSleepCountdown(running, SLEEP_ADD_MINUTES, nowElapsedMs = now)
        assertEquals(now + 5 * minute, (extended as SleepTimerState.Running).endsAtElapsedMs)
        assertEquals(5 * minute, sleepCountdownRemainingMs(extended, now))
    }

    @Test
    fun timerNeverGrowsBeyondTwentyFourHours() {
        val running = startSleepCountdown(SLEEP_MAX_MINUTES, nowElapsedMs = 0L)
        assertEquals(running, extendSleepCountdown(running, SLEEP_ADD_MINUTES, nowElapsedMs = 0L))

        val maxMs = SLEEP_MAX_MINUTES * minute
        val paused = SleepTimerState.Paused(totalMs = 1438 * minute, remainingMs = 1438 * minute)
        val extendedPaused = extendSleepCountdown(paused, SLEEP_MAX_MINUTES * 2, nowElapsedMs = 0L)
        assertEquals(SleepTimerState.Paused(totalMs = maxMs, remainingMs = maxMs), extendedPaused)
    }

    @Test
    fun addingTimeIgnoresBadInputAndOtherStates() {
        val running = startSleepCountdown(15, nowElapsedMs = 0L)
        assertEquals(running, extendSleepCountdown(running, 0, 1_000L))
        assertEquals(running, extendSleepCountdown(running, -5, 1_000L))

        val endOfTrack = SleepTimerState.EndOfTrack("7")
        assertEquals(endOfTrack, extendSleepCountdown(endOfTrack, 5, 1_000L))
        val fading = SleepTimerState.Fading(endsAtElapsedMs = 10_000L)
        assertEquals(fading, extendSleepCountdown(fading, 5, 1_000L))
        assertEquals(SleepTimerState.Off, extendSleepCountdown(SleepTimerState.Off, 5, 1_000L))
    }

    @Test
    fun remainingTimeIsOnlyForCountdowns() {
        assertNull(sleepCountdownRemainingMs(SleepTimerState.Off, 0L))
        assertNull(sleepCountdownRemainingMs(SleepTimerState.EndOfTrack("1"), 0L))
        assertNull(sleepCountdownRemainingMs(SleepTimerState.Fading(endsAtElapsedMs = 10_000L), 0L))
    }

    // --- formatting -----------------------------------------------------------

    @Test
    fun remainingTimeIsFormattedWithCeilingSeconds() {
        assertEquals("00:00", formatSleepRemaining(0L))
        assertEquals("00:00", formatSleepRemaining(-500L))
        assertEquals("00:01", formatSleepRemaining(1L))
        assertEquals("01:00", formatSleepRemaining(59_001L))
        assertEquals("01:00", formatSleepRemaining(60_000L))
        assertEquals("01:31", formatSleepRemaining(90_500L))
        assertEquals("59:59", formatSleepRemaining(3_599_000L))
        assertEquals("1:00:00", formatSleepRemaining(3_599_500L))
        assertEquals("1:00:00", formatSleepRemaining(3_600_000L))
        assertEquals("24:00:00", formatSleepRemaining(24 * 60 * minute))
    }

    // --- fade-out -------------------------------------------------------------

    @Test
    fun fadeVolumeFallsFromFullToSilent() {
        assertEquals(1f, sleepFadeVolume(0L), 0.0001f)
        assertEquals(0.5f, sleepFadeVolume(SLEEP_FADE_DURATION_MS / 2), 0.0001f)
        assertEquals(0.25f, sleepFadeVolume(SLEEP_FADE_DURATION_MS * 3 / 4), 0.0001f)
        assertEquals(0f, sleepFadeVolume(SLEEP_FADE_DURATION_MS), 0.0001f)
        assertEquals(0f, sleepFadeVolume(SLEEP_FADE_DURATION_MS * 2), 0.0001f)
        assertEquals(1f, sleepFadeVolume(-100L), 0.0001f)
    }

    @Test
    fun zeroLengthFadeIsSilentAtOnce() {
        assertEquals(0f, sleepFadeVolume(0L, durationMs = 0L), 0.0001f)
        assertEquals(0f, sleepFadeVolume(5_000L, durationMs = -1L), 0.0001f)
    }

    // --- player bar -----------------------------------------------------------

    @Test
    fun bannerIsHiddenWhenNoTimerIsSet() {
        assertNull(sleepTimerBanner(SleepTimerState.Off, 1_000L))
    }

    @Test
    fun runningBannerCountsDownAndOffersPauseAndAddTime() {
        val start = startSleepCountdown(5, 10_000L)
        val banner = sleepTimerBanner(start, 10_000L)!!
        assertEquals("05:00", banner.title)
        assertEquals("Sleep timer", banner.subtitle)
        assertFalse(banner.paused)
        assertFalse(banner.fading)
        assertTrue(banner.canPause)
        assertTrue(banner.canAddTime)
        // Seconds round up, so the bar shows 03:59 while 238.1 seconds are left.
        assertEquals("03:59", sleepTimerBanner(start, 71_900L)!!.title)
        assertEquals("00:00", sleepTimerBanner(start, 400_000L)!!.title)
    }

    @Test
    fun pausedBannerNamesTheStateAndKeepsTheTimeLeft() {
        val paused = pauseSleepCountdown(startSleepCountdown(5, 0L), 61_000L)
        val banner = sleepTimerBanner(paused, 999_000L)!!
        assertEquals("03:59", banner.title)
        assertEquals("Sleep timer · Paused", banner.subtitle)
        assertTrue(banner.paused)
        assertFalse(banner.fading)
        assertTrue(banner.canPause)
        assertTrue(banner.canAddTime)
    }

    @Test
    fun endOfTrackBannerNamesTheStopAndOffersOnlyTurnOff() {
        val banner = sleepTimerBanner(SleepTimerState.EndOfTrack("t1"), 5_000L)!!
        assertEquals("End of current song", banner.title)
        assertEquals("Sleep timer", banner.subtitle)
        assertFalse(banner.paused)
        assertFalse(banner.fading)
        assertFalse(banner.canPause)
        assertFalse(banner.canAddTime)
    }

    @Test
    fun fadingBannerShowsTheTimeLeftOfTheFadeAndOffersOnlyTurnOff() {
        val fading = SleepTimerState.Fading(endsAtElapsedMs = 20_000L)
        val banner = sleepTimerBanner(fading, 10_500L)!!
        assertEquals("00:10", banner.title)
        assertEquals("Sleep timer · Fading out", banner.subtitle)
        assertTrue(banner.fading)
        assertFalse(banner.paused)
        assertFalse(banner.canPause)
        assertFalse(banner.canAddTime)
        assertEquals("00:00", sleepTimerBanner(fading, 25_000L)!!.title)
    }
}
