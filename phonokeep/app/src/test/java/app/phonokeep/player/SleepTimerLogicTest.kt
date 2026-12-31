package app.phonokeep.player

import app.phonokeep.player.sleep.SLEEP_ADD_MINUTES
import app.phonokeep.player.sleep.SLEEP_DEFAULT_MINUTES
import app.phonokeep.player.sleep.SLEEP_FADE_DURATION_MS
import app.phonokeep.player.sleep.SLEEP_MAX_MINUTES
import app.phonokeep.player.sleep.SLEEP_PRESET_MINUTES
import app.phonokeep.player.sleep.SavedSleepCountdown
import app.phonokeep.player.sleep.SleepTimerState
import app.phonokeep.player.sleep.decodeSavedSleepCountdown
import app.phonokeep.player.sleep.displayedSleepTimer
import app.phonokeep.player.sleep.encodeSavedSleepCountdown
import app.phonokeep.player.sleep.extendSleepCountdown
import app.phonokeep.player.sleep.formatSleepRemaining
import app.phonokeep.player.sleep.pauseSleepCountdown
import app.phonokeep.player.sleep.restoreSleepCountdown
import app.phonokeep.player.sleep.resumeSleepCountdown
import app.phonokeep.player.sleep.sleepCountdownRemainingMs
import app.phonokeep.player.sleep.sleepDurationLabel
import app.phonokeep.player.sleep.sleepFadeVolume
import app.phonokeep.player.sleep.sleepTimerBanner
import app.phonokeep.player.sleep.sleepTimerAfterCountdown
import app.phonokeep.player.sleep.sleepTimerDurationMs
import app.phonokeep.player.sleep.startSleepCountdown
import app.phonokeep.player.sleep.toSavedSleepCountdown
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
        assertEquals(listOf(5, 15, 30, 60), SLEEP_PRESET_MINUTES)
        assertEquals(30, SLEEP_DEFAULT_MINUTES)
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
    fun chosenDurationReadsInMinutesAndInHours() {
        assertEquals("1 min", sleepDurationLabel(1))
        assertEquals("45 min", sleepDurationLabel(45))
        assertEquals("1 h 00 min", sleepDurationLabel(60))
        assertEquals("1 h 05 min", sleepDurationLabel(65))
        assertEquals("24 h 00 min", sleepDurationLabel(SLEEP_MAX_MINUTES))
        // Values outside the allowed range show the nearest allowed length.
        assertEquals("1 min", sleepDurationLabel(0))
        assertEquals("24 h 00 min", sleepDurationLabel(SLEEP_MAX_MINUTES + 100))
    }

    @Test
    fun countdownThatRunsOutDuringASongWaitsForTheSongEndOnlyWhenAskedAndPlaying() {
        assertEquals(
            SleepTimerState.EndOfTrack("t1"),
            sleepTimerAfterCountdown(extendToEndOfSong = true, playing = true, currentTrackId = "t1"),
        )
        // Without the choice the countdown is simply over (the controller pauses or fades).
        assertEquals(
            SleepTimerState.Off,
            sleepTimerAfterCountdown(extendToEndOfSong = false, playing = true, currentTrackId = "t1"),
        )
        // Paused playback has no song to wait for.
        assertEquals(
            SleepTimerState.Off,
            sleepTimerAfterCountdown(extendToEndOfSong = true, playing = false, currentTrackId = "t1"),
        )
        // No song id: nothing to hold at the end.
        assertEquals(
            SleepTimerState.Off,
            sleepTimerAfterCountdown(extendToEndOfSong = true, playing = true, currentTrackId = null),
        )
        assertEquals(
            SleepTimerState.Off,
            sleepTimerAfterCountdown(extendToEndOfSong = true, playing = true, currentTrackId = "  "),
        )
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

    // --- saved countdown --------------------------------------------------------

    @Test
    fun savedRunningCountdownKeepsItsEndOnTheWallClock() {
        val running = SleepTimerState.Running(totalMs = 30 * minute, endsAtElapsedMs = 1_000_000L)
        val saved = toSavedSleepCountdown(running, nowElapsedMs = 400_000L, nowWallMs = 50_000_000_000L)
        assertEquals(
            SavedSleepCountdown(totalMs = 30 * minute, endWallMs = 50_000_000_000L + 600_000L, remainingMs = null),
            saved,
        )
        // An expired running countdown is not saved.
        assertNull(toSavedSleepCountdown(running, nowElapsedMs = 1_000_000L, nowWallMs = 50_000_000_000L))
        assertNull(toSavedSleepCountdown(running, nowElapsedMs = 1_500_000L, nowWallMs = 50_000_000_000L))
    }

    @Test
    fun savedRunningCountdownRestoresWithTheTimeLeft() {
        val saved = SavedSleepCountdown(totalMs = 30 * minute, endWallMs = 50_000_000_000L + 600_000L)
        val restored = restoreSleepCountdown(saved, nowElapsedMs = 7_000L, nowWallMs = 50_000_000_000L + 200_000L)
        assertEquals(SleepTimerState.Running(totalMs = 30 * minute, endsAtElapsedMs = 7_000L + 400_000L), restored)
        assertEquals(400_000L, sleepCountdownRemainingMs(restored!!, 7_000L))
        // At the saved end time and after it, nothing is left.
        assertNull(restoreSleepCountdown(saved, nowElapsedMs = 8_000L, nowWallMs = 50_000_000_000L + 600_000L))
        assertNull(restoreSleepCountdown(saved, nowElapsedMs = 9_000L, nowWallMs = 50_000_000_000L + 700_000L))
    }

    @Test
    fun savedPausedCountdownRestoresFrozen() {
        val paused = SleepTimerState.Paused(totalMs = 15 * minute, remainingMs = 300_000L)
        val saved = toSavedSleepCountdown(paused, nowElapsedMs = 10_000L, nowWallMs = 50_000_000_000L)
        assertEquals(SavedSleepCountdown(totalMs = 15 * minute, remainingMs = 300_000L), saved)
        // A paused countdown does not count down while it is saved.
        assertEquals(paused, restoreSleepCountdown(saved!!, nowElapsedMs = 999_999L, nowWallMs = 999_999_999_999L))
        assertNull(toSavedSleepCountdown(SleepTimerState.Paused(15 * minute, remainingMs = 0L), 0L, 0L))
        assertNull(restoreSleepCountdown(SavedSleepCountdown(totalMs = 15 * minute, remainingMs = 0L), 0L, 0L))
    }

    @Test
    fun displayedTimerUsesTheLiveTimerElseTheSavedCountdown() {
        val live = SleepTimerState.Running(totalMs = 30 * minute, endsAtElapsedMs = 500_000L)
        val saved = SavedSleepCountdown(totalMs = 30 * minute, endWallMs = 900_000L)
        // The live timer wins while the service runs.
        assertEquals(live, displayedSleepTimer(live, saved, nowElapsedMs = 0L, nowWallMs = 0L))
        // With no live timer (the service stopped), the saved countdown shows with its time left.
        val restored = displayedSleepTimer(SleepTimerState.Off, saved, nowElapsedMs = 50_000L, nowWallMs = 300_000L)
        assertEquals(SleepTimerState.Running(totalMs = 30 * minute, endsAtElapsedMs = 50_000L + 600_000L), restored)
        // An ended saved countdown shows as off, and so does no saved countdown.
        assertEquals(SleepTimerState.Off, displayedSleepTimer(SleepTimerState.Off, saved, nowElapsedMs = 0L, nowWallMs = 900_000L))
        assertEquals(SleepTimerState.Off, displayedSleepTimer(SleepTimerState.Off, null, nowElapsedMs = 0L, nowWallMs = 0L))
        // A non-countdown live timer (for example end of track) is shown as it is.
        val endOfTrack = SleepTimerState.EndOfTrack("t1")
        assertEquals(endOfTrack, displayedSleepTimer(endOfTrack, saved, nowElapsedMs = 0L, nowWallMs = 0L))
    }

    @Test
    fun savedCountdownRoundTripsThroughTextAndRejectsBrokenText() {
        val running = SavedSleepCountdown(totalMs = 30 * minute, endWallMs = 1_700_000_000_000L)
        val paused = SavedSleepCountdown(totalMs = 15 * minute, remainingMs = 125_000L)
        assertEquals(running, decodeSavedSleepCountdown(encodeSavedSleepCountdown(running)))
        assertEquals(paused, decodeSavedSleepCountdown(encodeSavedSleepCountdown(paused)))
        assertEquals("r:1800000:1700000000000", encodeSavedSleepCountdown(running))
        assertEquals("p:900000:125000", encodeSavedSleepCountdown(paused))
        listOf(null, "", "x", "r:1", "r:1:2:3", "q:1:2", "r:0:5", "r:5:-1", "r:x:5", "r:5:x", "p:5:-1").forEach {
            assertNull("expected null for $it", decodeSavedSleepCountdown(it))
        }
    }

    @Test
    fun savedCountdownKeepsTheExtendChoiceAcrossTextAndRestore() {
        val running = SleepTimerState.Running(totalMs = 30 * minute, endsAtElapsedMs = 1_000_000L)
        val saved = toSavedSleepCountdown(
            running,
            nowElapsedMs = 400_000L,
            nowWallMs = 50_000_000_000L,
            extendToEndOfSong = true,
        )!!
        assertTrue(saved.extendToEndOfSong)
        assertEquals("r:1800000:50000600000:1", encodeSavedSleepCountdown(saved))
        val decoded = decodeSavedSleepCountdown(encodeSavedSleepCountdown(saved))
        assertEquals(saved, decoded)
        assertTrue(decoded!!.extendToEndOfSong)
        // The time left does not change with the choice.
        assertEquals(
            SleepTimerState.Running(totalMs = 30 * minute, endsAtElapsedMs = 7_000L + 400_000L),
            restoreSleepCountdown(decoded, nowElapsedMs = 7_000L, nowWallMs = 50_000_000_000L + 200_000L),
        )

        val paused = SleepTimerState.Paused(totalMs = 15 * minute, remainingMs = 300_000L)
        val savedPaused = toSavedSleepCountdown(
            paused,
            nowElapsedMs = 10_000L,
            nowWallMs = 50_000_000_000L,
            extendToEndOfSong = true,
        )!!
        assertTrue(savedPaused.extendToEndOfSong)
        assertEquals("p:900000:300000:1", encodeSavedSleepCountdown(savedPaused))
        assertEquals(savedPaused, decodeSavedSleepCountdown(encodeSavedSleepCountdown(savedPaused)))

        // Without the choice the saved text stays as it was and reads back with the choice off.
        val plain = toSavedSleepCountdown(running, nowElapsedMs = 400_000L, nowWallMs = 50_000_000_000L)!!
        assertFalse(plain.extendToEndOfSong)
        assertEquals("r:1800000:50000600000", encodeSavedSleepCountdown(plain))
        assertFalse(decodeSavedSleepCountdown(encodeSavedSleepCountdown(plain))!!.extendToEndOfSong)
        // "0" as the optional field also reads as off; any other extra field is broken text.
        assertFalse(decodeSavedSleepCountdown("r:5:10:0")!!.extendToEndOfSong)
        assertNull(decodeSavedSleepCountdown("r:5:10:2"))
        assertNull(decodeSavedSleepCountdown("r:5:10:1:9"))
    }

    @Test
    fun countdownSurvivesTheServiceStoppingAndContinuesInTheNextService() {
        // Service 1 starts a 30 minute countdown.
        val started = startSleepCountdown(30, nowElapsedMs = 1_000L)
        // Ten minutes later the service stops; the timer is saved.
        val saved = toSavedSleepCountdown(started, nowElapsedMs = 601_000L, nowWallMs = 700_000L)!!
        // Two minutes later the panel is opened with no service running: 18 minutes are left.
        val shown = displayedSleepTimer(SleepTimerState.Off, saved, nowElapsedMs = 700_000L, nowWallMs = 820_000L)
        assertEquals(18 * minute, sleepCountdownRemainingMs(shown, 700_000L))
        // A new service restores the same countdown: it still ends 30 minutes after the start.
        val restored = restoreSleepCountdown(saved, nowElapsedMs = 721_000L, nowWallMs = 820_000L)!!
        assertEquals(18 * minute, sleepCountdownRemainingMs(restored, 721_000L))
        assertEquals(1_801_000L, (restored as SleepTimerState.Running).endsAtElapsedMs)
        // At the end of the 30 minutes the timer is over.
        assertNull(restoreSleepCountdown(saved, nowElapsedMs = 999_000L, nowWallMs = 1_900_000L))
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
