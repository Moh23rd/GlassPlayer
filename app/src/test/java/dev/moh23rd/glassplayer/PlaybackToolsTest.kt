package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.playback.ABRepeatState
import dev.moh23rd.glassplayer.playback.DEFAULT_PLAYBACK_SPEED
import dev.moh23rd.glassplayer.playback.MAX_PLAYBACK_SPEED
import dev.moh23rd.glassplayer.playback.MAX_QUEUE_HISTORY
import dev.moh23rd.glassplayer.playback.MIN_AB_REPEAT_GAP_MS
import dev.moh23rd.glassplayer.playback.MIN_PLAYBACK_SPEED
import dev.moh23rd.glassplayer.playback.PLAYBACK_SPEED_PRESETS
import dev.moh23rd.glassplayer.playback.PLAYBACK_SPEED_STEP
import dev.moh23rd.glassplayer.playback.PREVIOUS_RESTART_THRESHOLD_MS
import dev.moh23rd.glassplayer.playback.PlaybackToolsConfig
import dev.moh23rd.glassplayer.playback.PreviousAction
import dev.moh23rd.glassplayer.playback.PreviousButtonMode
import dev.moh23rd.glassplayer.playback.abRepeatLoopTarget
import dev.moh23rd.glassplayer.playback.abRepeatSetEnd
import dev.moh23rd.glassplayer.playback.abRepeatSetStart
import dev.moh23rd.glassplayer.playback.addToHistory
import dev.moh23rd.glassplayer.playback.parsePlaybackSpeed
import dev.moh23rd.glassplayer.playback.playbackSpeedLabel
import dev.moh23rd.glassplayer.playback.previousAction
import dev.moh23rd.glassplayer.playback.previousButtonLabel
import dev.moh23rd.glassplayer.playback.removeFromHistory
import dev.moh23rd.glassplayer.playback.sanitizePlaybackSpeed
import dev.moh23rd.glassplayer.playback.shouldPlayAfterSkip
import dev.moh23rd.glassplayer.player.RepeatMode
import dev.moh23rd.glassplayer.player.nextIndex
import dev.moh23rd.glassplayer.player.previousIndex
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for the Segment 4 playback tools: Previous button, auto-play on skip, speed, A-B repeat and queue history. */
class PlaybackToolsTest {

    private fun track(id: Long) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = "Song $id",
        artist = "Artist $id",
        album = "Album",
        durationMs = 180_000L,
        dateAddedSec = id,
    )

    // --- Previous button -------------------------------------------------------

    @Test
    fun defaultToolsConfigRestartsTracksAndAutoPlaysSkips() {
        val config = PlaybackToolsConfig()
        assertEquals(PreviousButtonMode.RestartTrack, config.previousButtonMode)
        assertTrue(config.autoPlayOnSkip)
        assertEquals(3_000L, PREVIOUS_RESTART_THRESHOLD_MS)
    }

    @Test
    fun restartTrackModeRestartsAfterTheFirstFewSeconds() {
        assertEquals(
            PreviousAction.PreviousTrack,
            previousAction(PreviousButtonMode.RestartTrack, 0L),
        )
        assertEquals(
            PreviousAction.PreviousTrack,
            previousAction(PreviousButtonMode.RestartTrack, 1_000L),
        )
        // Exactly at the threshold still goes back; past it restarts.
        assertEquals(
            PreviousAction.PreviousTrack,
            previousAction(PreviousButtonMode.RestartTrack, PREVIOUS_RESTART_THRESHOLD_MS),
        )
        assertEquals(
            PreviousAction.RestartTrack,
            previousAction(PreviousButtonMode.RestartTrack, PREVIOUS_RESTART_THRESHOLD_MS + 1),
        )
        assertEquals(
            PreviousAction.RestartTrack,
            previousAction(PreviousButtonMode.RestartTrack, 60_000L),
        )
    }

    @Test
    fun previousTrackModeAlwaysGoesBack() {
        assertEquals(
            PreviousAction.PreviousTrack,
            previousAction(PreviousButtonMode.PreviousTrack, 0L),
        )
        assertEquals(
            PreviousAction.PreviousTrack,
            previousAction(PreviousButtonMode.PreviousTrack, 30_000L),
        )
        assertEquals(
            PreviousAction.PreviousTrack,
            previousAction(PreviousButtonMode.PreviousTrack, 299_000L),
        )
    }

    @Test
    fun previousActionUsesACustomThreshold() {
        assertEquals(
            PreviousAction.PreviousTrack,
            previousAction(PreviousButtonMode.RestartTrack, 1_500L, thresholdMs = 2_000L),
        )
        assertEquals(
            PreviousAction.RestartTrack,
            previousAction(PreviousButtonMode.RestartTrack, 2_500L, thresholdMs = 2_000L),
        )
    }

    @Test
    fun previousButtonChoicesReadClearlyInSettings() {
        assertEquals("Restart track", previousButtonLabel(PreviousButtonMode.RestartTrack))
        assertEquals("Previous track", previousButtonLabel(PreviousButtonMode.PreviousTrack))
    }

    // --- Auto-play on skip -------------------------------------------------------

    @Test
    fun autoPlayOnSkipStartsPlaybackWhilePaused() {
        assertTrue(shouldPlayAfterSkip(autoPlayOnSkip = true, playWhenReady = false))
        assertTrue(shouldPlayAfterSkip(autoPlayOnSkip = true, playWhenReady = true))
    }

    @Test
    fun autoPlayOffLeavesAPausedPlayerPausedButKeepsPlaying() {
        assertFalse(shouldPlayAfterSkip(autoPlayOnSkip = false, playWhenReady = false))
        assertTrue(shouldPlayAfterSkip(autoPlayOnSkip = false, playWhenReady = true))
    }

    // --- Previous/next rules at the player level ---------------------------------

    @Test
    fun nextIndexWorksOnAPlaylistCount() {
        // Three songs: 0 -> 1 -> 2, then the end unless repeat or circular wraps.
        assertEquals(1, nextIndex(0, 3, RepeatMode.Off, auto = false))
        assertEquals(2, nextIndex(1, 3, RepeatMode.Off, auto = false))
        assertNull(nextIndex(2, 3, RepeatMode.Off, auto = false))
        assertEquals(0, nextIndex(2, 3, RepeatMode.Off, auto = false, circular = true))
        assertEquals(0, nextIndex(2, 3, RepeatMode.All, auto = false))
        // A manual next moves on even with repeat one; an auto next repeats.
        assertEquals(1, nextIndex(0, 3, RepeatMode.One, auto = false))
        assertEquals(0, nextIndex(0, 3, RepeatMode.One, auto = true))
        assertNull(nextIndex(0, 0, RepeatMode.All, auto = false))
        assertNull(nextIndex(3, 3, RepeatMode.All, auto = false))
    }

    @Test
    fun previousIndexWorksOnAPlaylistCount() {
        assertEquals(1, previousIndex(2, 3, RepeatMode.Off))
        assertEquals(0, previousIndex(1, 3, RepeatMode.Off))
        assertNull(previousIndex(0, 3, RepeatMode.Off))
        assertEquals(2, previousIndex(0, 3, RepeatMode.Off, circular = true))
        assertEquals(2, previousIndex(0, 3, RepeatMode.All))
        assertEquals(2, previousIndex(0, 3, RepeatMode.One))
        assertNull(previousIndex(0, 0, RepeatMode.All))
    }

    // --- Playback speed ----------------------------------------------------------

    @Test
    fun speedRangeAndPresetsFitTheSteps() {
        assertEquals(0.25f, MIN_PLAYBACK_SPEED, 0f)
        assertEquals(3.0f, MAX_PLAYBACK_SPEED, 0f)
        assertEquals(0.05f, PLAYBACK_SPEED_STEP, 0f)
        assertEquals(1.0f, DEFAULT_PLAYBACK_SPEED, 0f)
        // 0.25 to 3.00 in 0.05 steps is 55 steps (56 speeds).
        assertEquals(55, ((MAX_PLAYBACK_SPEED - MIN_PLAYBACK_SPEED) / PLAYBACK_SPEED_STEP).roundToInt())
        assertEquals(PLAYBACK_SPEED_PRESETS.sorted(), PLAYBACK_SPEED_PRESETS)
        assertEquals(PLAYBACK_SPEED_PRESETS.size, PLAYBACK_SPEED_PRESETS.distinct().size)
        assertTrue(DEFAULT_PLAYBACK_SPEED in PLAYBACK_SPEED_PRESETS)
        PLAYBACK_SPEED_PRESETS.forEach { preset ->
            // Every preset sits on a 0.05 step and survives the sanitizer.
            val steps = (preset - MIN_PLAYBACK_SPEED) / PLAYBACK_SPEED_STEP
            assertEquals(steps.roundToInt().toFloat(), steps, 0.001f)
            assertEquals(preset, sanitizePlaybackSpeed(preset), 0f)
        }
    }

    @Test
    fun sanitizeSpeedClampsAndSnapsToTheNearestStep() {
        assertEquals(0.25f, sanitizePlaybackSpeed(0.1f), 0f)
        assertEquals(0.25f, sanitizePlaybackSpeed(0f), 0f)
        assertEquals(0.25f, sanitizePlaybackSpeed(-2f), 0f)
        assertEquals(0.25f, sanitizePlaybackSpeed(Float.NEGATIVE_INFINITY), 0f)
        assertEquals(3.0f, sanitizePlaybackSpeed(3.5f), 0f)
        assertEquals(3.0f, sanitizePlaybackSpeed(99f), 0f)
        assertEquals(3.0f, sanitizePlaybackSpeed(Float.POSITIVE_INFINITY), 0f)
        assertEquals(1.0f, sanitizePlaybackSpeed(Float.NaN), 0f)
        assertEquals(1.0f, sanitizePlaybackSpeed(1.02f), 0f)
        assertEquals(1.05f, sanitizePlaybackSpeed(1.03f), 0f)
        assertEquals(1.1f, sanitizePlaybackSpeed(1.12f), 0f)
        assertEquals(1.25f, sanitizePlaybackSpeed(1.24f), 0f)
        assertEquals(2.0f, sanitizePlaybackSpeed(2.0f), 0f)
        assertEquals(3.0f, sanitizePlaybackSpeed(2.999f), 0f)
        assertEquals(0.25f, sanitizePlaybackSpeed(0.251f), 0f)
    }

    @Test
    fun everyStepSurvivesSanitizeAndItsLabel() {
        for (k in 0..55) {
            val speed = ((25 + 5 * k) / 100f)
            val clean = sanitizePlaybackSpeed(speed)
            assertEquals(speed, clean, 0f)
            val label = playbackSpeedLabel(speed)
            assertEquals(speed, parsePlaybackSpeed(label)!!, 0f)
            assertEquals(speed, parsePlaybackSpeed(label.removeSuffix("x"))!!, 0f)
        }
    }

    @Test
    fun typedSpeedTextIsParsedLoosely() {
        assertEquals(1.25f, parsePlaybackSpeed("1.25")!!, 0f)
        assertEquals(1.25f, parsePlaybackSpeed("1,25")!!, 0f)
        assertEquals(2.0f, parsePlaybackSpeed(" 2x ")!!, 0f)
        assertEquals(0.5f, parsePlaybackSpeed("0.5")!!, 0f)
        assertEquals(0.25f, parsePlaybackSpeed("0.25")!!, 0f)
        assertEquals(3.0f, parsePlaybackSpeed("3")!!, 0f)
        assertEquals(3.0f, parsePlaybackSpeed("3.0X")!!, 0f)
        // A value between two steps snaps to the nearest 0.05.
        assertEquals(1.25f, parsePlaybackSpeed("1.23")!!, 0f)
        assertEquals(1.25f, parsePlaybackSpeed("1.27")!!, 0f)
        assertEquals(1.0f, parsePlaybackSpeed("1.00")!!, 0f)
    }

    @Test
    fun junkOrOutOfRangeSpeedTextIsRejected() {
        assertNull(parsePlaybackSpeed(""))
        assertNull(parsePlaybackSpeed("   "))
        assertNull(parsePlaybackSpeed("fast"))
        assertNull(parsePlaybackSpeed("x"))
        assertNull(parsePlaybackSpeed("1.2.3"))
        assertNull(parsePlaybackSpeed("0.1"))
        assertNull(parsePlaybackSpeed("0.24"))
        assertNull(parsePlaybackSpeed("3.05"))
        assertNull(parsePlaybackSpeed("10"))
        assertNull(parsePlaybackSpeed("-1"))
        assertNull(parsePlaybackSpeed("NaN"))
    }

    @Test
    fun speedLabelsDropTrailingZeros() {
        assertEquals("1x", playbackSpeedLabel(1.0f))
        assertEquals("3x", playbackSpeedLabel(3.0f))
        assertEquals("0.25x", playbackSpeedLabel(0.25f))
        assertEquals("0.5x", playbackSpeedLabel(0.5f))
        assertEquals("0.75x", playbackSpeedLabel(0.75f))
        assertEquals("1.05x", playbackSpeedLabel(1.05f))
        assertEquals("1.25x", playbackSpeedLabel(1.25f))
        assertEquals("2.5x", playbackSpeedLabel(2.5f))
        // Labels come from the sanitized speed.
        assertEquals("1x", playbackSpeedLabel(Float.NaN))
        assertEquals("3x", playbackSpeedLabel(9f))
    }

    // --- A-B repeat --------------------------------------------------------------

    @Test
    fun emptyABStateIsOff() {
        val off = ABRepeatState()
        assertNull(off.startMs)
        assertNull(off.endMs)
        assertFalse(off.hasStart)
        assertFalse(off.isLooping)
        assertEquals(ABRepeatState(startMs = null, endMs = null), off)
        assertEquals(500L, MIN_AB_REPEAT_GAP_MS)
    }

    @Test
    fun settingAStartsTheRangeAndDropsAnEarlierB() {
        val a = abRepeatSetStart(10_000L)
        assertEquals(10_000L, a.startMs)
        assertNull(a.endMs)
        assertTrue(a.hasStart)
        assertFalse(a.isLooping)

        val active = abRepeatSetEnd(a, 20_000L)
        assertTrue(active.isLooping)

        // A new A replaces the whole range.
        val moved = abRepeatSetStart(12_000L)
        assertEquals(ABRepeatState(startMs = 12_000L, endMs = null), moved)
        // A position before the start of the song is clamped to zero.
        assertEquals(ABRepeatState(startMs = 0L, endMs = null), abRepeatSetStart(-500L))
    }

    @Test
    fun settingBWithoutANeedsAAndHalfASecondAfterA() {
        val off = ABRepeatState()
        assertEquals(off, abRepeatSetEnd(off, 5_000L))

        val a = abRepeatSetStart(1_000L)
        // Less than half a second after A is ignored.
        assertEquals(a, abRepeatSetEnd(a, 1_000L))
        assertEquals(a, abRepeatSetEnd(a, 1_200L))
        assertEquals(a, abRepeatSetEnd(a, 1_499L))
        // A position before A is ignored.
        assertEquals(a, abRepeatSetEnd(a, 400L))
        // Exactly half a second after A is accepted.
        val atGap = abRepeatSetEnd(a, 1_500L)
        assertEquals(ABRepeatState(startMs = 1_000L, endMs = 1_500L), atGap)
        assertTrue(atGap.isLooping)
        assertFalse(atGap.hasStart)
        // A later B is accepted.
        assertEquals(ABRepeatState(startMs = 1_000L, endMs = 3_500L), abRepeatSetEnd(a, 3_500L))
    }

    @Test
    fun settingBClampsToTheSongEnd() {
        val a = abRepeatSetStart(1_000L)
        // 9 s is past the 5 s song: B lands on the end of the song.
        val clamped = abRepeatSetEnd(a, 9_000L, durationMs = 5_000L)
        assertEquals(ABRepeatState(startMs = 1_000L, endMs = 5_000L), clamped)
        // A song of unknown length is not clamped.
        assertEquals(ABRepeatState(startMs = 1_000L, endMs = 9_000L), abRepeatSetEnd(a, 9_000L, durationMs = 0L))
        // Once clamped, B is still not close enough to A.
        val nearEnd = abRepeatSetStart(4_800L)
        assertEquals(nearEnd, abRepeatSetEnd(nearEnd, 9_000L, durationMs = 5_000L))
    }

    @Test
    fun loopTargetJumpsBackToAAtOrPastB() {
        val off = ABRepeatState()
        assertNull(abRepeatLoopTarget(off, 0L))
        assertNull(abRepeatLoopTarget(off, 50_000L))

        val onlyA = abRepeatSetStart(2_000L)
        assertNull(abRepeatLoopTarget(onlyA, 0L))
        assertNull(abRepeatLoopTarget(onlyA, 99_000L))

        val loop = ABRepeatState(startMs = 2_000L, endMs = 5_000L)
        assertNull(abRepeatLoopTarget(loop, 0L))
        assertNull(abRepeatLoopTarget(loop, 1_999L))
        assertNull(abRepeatLoopTarget(loop, 4_999L))
        assertEquals(2_000L, abRepeatLoopTarget(loop, 5_000L))
        assertEquals(2_000L, abRepeatLoopTarget(loop, 5_040L))
        assertEquals(2_000L, abRepeatLoopTarget(loop, 60_000L))
    }

    // --- Queue history -------------------------------------------------------------

    @Test
    fun historyKeepsPlayedSongsOldestFirst() {
        val a = track(1)
        val b = track(2)
        val c = track(3)
        var history = emptyList<Track>()
        history = addToHistory(history, a)
        assertEquals(listOf(a), history)
        history = addToHistory(history, b)
        assertEquals(listOf(a, b), history)
        history = addToHistory(history, c)
        assertEquals(listOf(a, b, c), history)
    }

    @Test
    fun playingTheSameSongAgainRightAwayAddsNoSecondCopy() {
        val a = track(1)
        val b = track(2)
        var history = addToHistory(addToHistory(emptyList(), a), b)
        history = addToHistory(history, b)
        assertEquals(listOf(a, b), history)
        // But playing it again after another song is a new entry.
        history = addToHistory(history, a)
        assertEquals(listOf(a, b, a), history)
    }

    @Test
    fun historyIsCappedToTheNewestEntries() {
        val a = track(1)
        val b = track(2)
        val c = track(3)
        val d = track(4)
        var history = emptyList<Track>()
        for (t in listOf(a, b, c, d)) history = addToHistory(history, t, limit = 3)
        assertEquals(listOf(b, c, d), history)
        // A limit of one keeps only the newest song; zero or less keeps nothing.
        assertEquals(listOf(d), addToHistory(listOf(a, b, c), d, limit = 1))
        assertEquals(emptyList<Track>(), addToHistory(listOf(a, b), c, limit = 0))
        assertEquals(emptyList<Track>(), addToHistory(listOf(a, b), c, limit = -5))
    }

    @Test
    fun historyNeverGrowsPastTheDefaultCap() {
        var history = emptyList<Track>()
        for (id in 1L..(MAX_QUEUE_HISTORY + 20L)) {
            history = addToHistory(history, track(id))
        }
        assertEquals(MAX_QUEUE_HISTORY, history.size)
        assertEquals(1L + 20L, history.first().id)
        assertEquals(MAX_QUEUE_HISTORY + 20L, history.last().id)
    }

    @Test
    fun removingASongDropsItFromTheHistory() {
        val a = track(1)
        val b = track(2)
        val c = track(3)
        val history = listOf(a, b, a, c)
        assertEquals(listOf(b, c), removeFromHistory(history, a.id))
        assertEquals(listOf(a, a, c), removeFromHistory(history, b.id))
        assertEquals(history, removeFromHistory(history, 99L))
        assertEquals(emptyList<Track>(), removeFromHistory(emptyList(), 1L))
    }
}
