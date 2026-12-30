package app.phonokeep.player

import app.phonokeep.player.playback.CROSSFADE_OPTIONS_MS
import app.phonokeep.player.playback.FOCUS_FAST_WINDOW_MS
import app.phonokeep.player.playback.FOCUS_RETRY_FAST_MS
import app.phonokeep.player.playback.FOCUS_RETRY_SLOW_MS
import app.phonokeep.player.playback.CrossfadeConfig
import app.phonokeep.player.playback.CrossfadeCurve
import app.phonokeep.player.playback.CrossfadeRule
import app.phonokeep.player.playback.DEFAULT_CROSSFADE_CURVE
import app.phonokeep.player.playback.DEFAULT_CROSSFADE_MS
import app.phonokeep.player.playback.MAX_CROSSFADE_RULES
import app.phonokeep.player.playback.MAX_CROSSFADE_MS
import app.phonokeep.player.playback.MIN_CROSSFADE_MS
import app.phonokeep.player.playback.addOrUpdateCrossfadeRule
import app.phonokeep.player.playback.autoNextIndex
import app.phonokeep.player.playback.crossfadeDecision
import app.phonokeep.player.playback.crossfadeDurationLabel
import app.phonokeep.player.playback.crossfadeGain
import app.phonokeep.player.playback.crossfadeShouldEnd
import app.phonokeep.player.playback.decodeCrossfadeRules
import app.phonokeep.player.playback.encodeCrossfadeRules
import app.phonokeep.player.playback.findCrossfadeRule
import app.phonokeep.player.playback.fitCrossfadeMs
import app.phonokeep.player.playback.focusRetryDelayMs
import app.phonokeep.player.playback.removeCrossfadeRule
import app.phonokeep.player.playback.sanitizeCrossfadeMs
import app.phonokeep.player.playback.sanitizeRuleDuration
import app.phonokeep.player.playback.shouldPauseWithoutFocus
import app.phonokeep.player.player.RepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossfadeLogicTest {

    private fun rule(
        from: Long = 1,
        to: Long = 2,
        durationMs: Int = 5_000,
        curve: CrossfadeCurve? = CrossfadeCurve.Smooth,
    ) = CrossfadeRule(from, to, "Song $from", "Song $to", durationMs, curve)

    // --- lengths and labels -------------------------------------------------

    @Test
    fun crossfadeOptionsRunFromOneToTwelveSecondsAndIncludeTheDefault() {
        assertEquals(MIN_CROSSFADE_MS, CROSSFADE_OPTIONS_MS.first())
        assertEquals(MAX_CROSSFADE_MS, CROSSFADE_OPTIONS_MS.last())
        assertTrue(DEFAULT_CROSSFADE_MS in CROSSFADE_OPTIONS_MS)
        assertEquals(CROSSFADE_OPTIONS_MS.sorted(), CROSSFADE_OPTIONS_MS)
        assertTrue(CROSSFADE_OPTIONS_MS.all { it in MIN_CROSSFADE_MS..MAX_CROSSFADE_MS })
    }

    @Test
    fun crossfadeLengthIsClampedToOneThroughTwelveSeconds() {
        assertEquals(1_000, sanitizeCrossfadeMs(0))
        assertEquals(1_000, sanitizeCrossfadeMs(-500))
        assertEquals(4_000, sanitizeCrossfadeMs(4_000))
        assertEquals(MAX_CROSSFADE_MS, sanitizeCrossfadeMs(60_000))
    }

    @Test
    fun pairRuleDurationAllowsNoCrossfadeAndClampsTheRest() {
        assertEquals(0, sanitizeRuleDuration(0))
        assertEquals(0, sanitizeRuleDuration(-1))
        assertEquals(1_000, sanitizeRuleDuration(300))
        assertEquals(7_000, sanitizeRuleDuration(7_000))
        assertEquals(MAX_CROSSFADE_MS, sanitizeRuleDuration(30_000))
    }

    @Test
    fun crossfadeLengthsReadClearlyInSettings() {
        assertEquals("1 s", crossfadeDurationLabel(1_000))
        assertEquals("3 s", crossfadeDurationLabel(3_000))
        assertEquals("12 s", crossfadeDurationLabel(12_000))
        assertEquals("12 s", crossfadeDurationLabel(99_000))
        assertEquals("1 s", crossfadeDurationLabel(0))
    }

    // --- volume curves ------------------------------------------------------

    @Test
    fun everyCurveStartsWithTheOldSongAndEndsWithTheNewOne() {
        for (curve in CrossfadeCurve.entries) {
            assertEquals("$curve outgoing start", 1f, crossfadeGain(curve, 0f, incoming = false), 0.0001f)
            assertEquals("$curve incoming start", 0f, crossfadeGain(curve, 0f, incoming = true), 0.0001f)
            assertEquals("$curve outgoing end", 0f, crossfadeGain(curve, 1f, incoming = false), 0.0001f)
            assertEquals("$curve incoming end", 1f, crossfadeGain(curve, 1f, incoming = true), 0.0001f)
        }
    }

    @Test
    fun curveProgressIsClampedToTheStartAndEnd() {
        for (curve in CrossfadeCurve.entries) {
            assertEquals(1f, crossfadeGain(curve, -2f, incoming = false), 0.0001f)
            assertEquals(0f, crossfadeGain(curve, -2f, incoming = true), 0.0001f)
            assertEquals(0f, crossfadeGain(curve, 5f, incoming = false), 0.0001f)
            assertEquals(1f, crossfadeGain(curve, 5f, incoming = true), 0.0001f)
        }
    }

    @Test
    fun linearCurveMovesInAStraightLine() {
        assertEquals(0.75f, crossfadeGain(CrossfadeCurve.Linear, 0.25f, incoming = false), 0.0001f)
        assertEquals(0.25f, crossfadeGain(CrossfadeCurve.Linear, 0.25f, incoming = true), 0.0001f)
        assertEquals(0.5f, crossfadeGain(CrossfadeCurve.Linear, 0.5f, incoming = false), 0.0001f)
        assertEquals(0.5f, crossfadeGain(CrossfadeCurve.Linear, 0.5f, incoming = true), 0.0001f)
    }

    @Test
    fun equalPowerCurveKeepsTheCombinedPowerEven() {
        for (step in 0..10) {
            val p = step / 10f
            val out = crossfadeGain(CrossfadeCurve.EqualPower, p, incoming = false)
            val inp = crossfadeGain(CrossfadeCurve.EqualPower, p, incoming = true)
            assertEquals("power at $p", 1f, out * out + inp * inp, 0.0005f)
        }
        // At the midpoint both sides are about 0.707, not 0.5.
        assertEquals(0.7071f, crossfadeGain(CrossfadeCurve.EqualPower, 0.5f, incoming = true), 0.001f)
        assertEquals(0.7071f, crossfadeGain(CrossfadeCurve.EqualPower, 0.5f, incoming = false), 0.001f)
    }

    @Test
    fun smoothCurveIsAnSShapeCenteredOnTheMiddle() {
        assertEquals(0.5f, crossfadeGain(CrossfadeCurve.Smooth, 0.5f, incoming = true), 0.0001f)
        assertEquals(0.5f, crossfadeGain(CrossfadeCurve.Smooth, 0.5f, incoming = false), 0.0001f)
        // Slow start, faster middle: at 25% the new song is below 0.25.
        val early = crossfadeGain(CrossfadeCurve.Smooth, 0.25f, incoming = true)
        assertTrue("early=$early", early < 0.25f && early > 0f)
        // At 20% and 80% the two sides add up to 1 and grow steadily.
        var previous = 0f
        for (step in 1..20) {
            val p = step / 20f
            val gain = crossfadeGain(CrossfadeCurve.Smooth, p, incoming = true)
            assertTrue(gain >= previous)
            previous = gain
            assertEquals(1f, gain + crossfadeGain(CrossfadeCurve.Smooth, p, incoming = false), 0.0001f)
        }
    }

    // --- when a fade ends ---------------------------------------------------

    @Test
    fun fadeGoesOnWhileTheOldSongStillPlaysInsideItsWindow() {
        assertFalse(
            crossfadeShouldEnd(
                elapsedMs = 1_500, durationMs = 3_000, progress = 0.5f,
                oldEnded = false, oldStillPlaying = true, oldOnSameSong = true, incomingStopped = false,
            ),
        )
        assertFalse(
            crossfadeShouldEnd(0, 3_000, 0f, oldEnded = false, oldStillPlaying = true, oldOnSameSong = true, incomingStopped = false),
        )
    }

    @Test
    fun fadeEndsWhenProgressReachesTheEnd() {
        assertTrue(
            crossfadeShouldEnd(2_990, 3_000, 1f, oldEnded = false, oldStillPlaying = true, oldOnSameSong = true, incomingStopped = false),
        )
    }

    @Test
    fun fadeEndsWhenTheFadeTimeIsOverEvenIfThePositionLags() {
        // A tick that lands just after the song's end sees a position a hair below the
        // window's end: the fade must end on time, not wait for a position that never reaches 1.
        assertTrue(
            crossfadeShouldEnd(3_000, 3_000, 0.9998f, oldEnded = false, oldStillPlaying = true, oldOnSameSong = true, incomingStopped = false),
        )
        assertTrue(
            crossfadeShouldEnd(3_040, 3_000, 0.99f, oldEnded = false, oldStillPlaying = true, oldOnSameSong = true, incomingStopped = false),
        )
    }

    @Test
    fun fadeEndsWhenTheOldSongEndsPausesOrMovesToAnotherSong() {
        // The old deck reached the end of the list (STATE_ENDED).
        assertTrue(
            crossfadeShouldEnd(10, 3_000, 0f, oldEnded = true, oldStillPlaying = false, oldOnSameSong = true, incomingStopped = false),
        )
        // The old deck paused at the end of its own song.
        assertTrue(
            crossfadeShouldEnd(10, 3_000, 0.99f, oldEnded = false, oldStillPlaying = false, oldOnSameSong = true, incomingStopped = false),
        )
        // The old deck moved on to another song (its position went back to 0): the fade
        // must end, never start over with both decks playing the next song.
        assertTrue(
            crossfadeShouldEnd(10, 3_000, 0f, oldEnded = false, oldStillPlaying = true, oldOnSameSong = false, incomingStopped = false),
        )
    }

    @Test
    fun fadeEndsWhenTheIncomingSongStops() {
        assertTrue(
            crossfadeShouldEnd(100, 3_000, 0.1f, oldEnded = false, oldStillPlaying = true, oldOnSameSong = true, incomingStopped = true),
        )
    }

    // --- fitting to song lengths -------------------------------------------

    @Test
    fun crossfadeFitsNormallyWhenBothSongsAreLongEnough() {
        assertEquals(3_000, fitCrossfadeMs(3_000, 200_000L, 180_000L))
        assertEquals(12_000, fitCrossfadeMs(12_000, 200_000L, 180_000L))
    }

    @Test
    fun crossfadeShortensToHalfOfTheShorterSong() {
        // A 5 second next song can only take a 2.5 second fade-in.
        assertEquals(2_500, fitCrossfadeMs(6_000, 180_000L, 5_000L))
        // A 6 second outgoing song starts fading at its middle at the latest.
        assertEquals(3_000, fitCrossfadeMs(8_000, 6_000L, 180_000L))
        // Whichever half is smaller wins.
        assertEquals(1_200, fitCrossfadeMs(4_000, 2_400L, 3_000L))
    }

    @Test
    fun veryShortOrUnknownSongsPlayWithoutACrossfade() {
        assertEquals(0, fitCrossfadeMs(3_000, 1_900L, 200_000L))
        assertEquals(0, fitCrossfadeMs(3_000, 200_000L, 1_500L))
        assertEquals(0, fitCrossfadeMs(3_000, 500L, 500L))
        assertEquals(0, fitCrossfadeMs(3_000, 0L, 200_000L))
        assertEquals(0, fitCrossfadeMs(3_000, 200_000L, 0L))
        assertEquals(0, fitCrossfadeMs(0, 200_000L, 200_000L))
    }

    @Test
    fun aCrossfadeThatFitsExactlyTheShortestLengthIsKept() {
        assertEquals(1_000, fitCrossfadeMs(3_000, 2_000L, 200_000L))
        assertEquals(0, fitCrossfadeMs(3_000, 1_999L, 200_000L))
    }

    // --- decisions ----------------------------------------------------------

    @Test
    fun crossfadeOffMeansNoFadeUnlessAPairRuleSaysOtherwise() {
        val off = CrossfadeConfig(enabled = false, durationMs = 4_000, curve = CrossfadeCurve.Linear)
        assertEquals(0, crossfadeDecision(1, 2, 200_000L, 200_000L, off).durationMs)

        val withRule = off.copy(rules = listOf(rule(from = 1, to = 2, durationMs = 6_000, curve = CrossfadeCurve.Smooth)))
        val decision = crossfadeDecision(1, 2, 200_000L, 200_000L, withRule)
        assertEquals(6_000, decision.durationMs)
        assertEquals(CrossfadeCurve.Smooth, decision.curve)
    }

    @Test
    fun crossfadeOnUsesTheChosenLengthAndCurve() {
        val on = CrossfadeConfig(enabled = true, durationMs = 5_000, curve = CrossfadeCurve.Linear)
        val decision = crossfadeDecision(1, 2, 200_000L, 200_000L, on)
        assertEquals(5_000, decision.durationMs)
        assertEquals(CrossfadeCurve.Linear, decision.curve)
    }

    @Test
    fun defaultWhenNoCrossfadeIsTheEqualPowerCurve() {
        assertEquals(CrossfadeCurve.EqualPower, DEFAULT_CROSSFADE_CURVE)
    }

    @Test
    fun aPairRuleOverridesLengthCurveAndSongLengthFit() {
        val on = CrossfadeConfig(
            enabled = true,
            durationMs = 3_000,
            curve = CrossfadeCurve.Linear,
            rules = listOf(rule(from = 10, to = 20, durationMs = 8_000, curve = null)),
        )
        // Curve null falls back to the Settings curve; length comes from the rule.
        val same = crossfadeDecision(10, 20, 200_000L, 200_000L, on)
        assertEquals(8_000, same.durationMs)
        assertEquals(CrossfadeCurve.Linear, same.curve)

        // A rule for another pair, or the reverse order, does not apply.
        val other = crossfadeDecision(20, 10, 200_000L, 200_000L, on)
        assertEquals(3_000, other.durationMs)
        assertEquals(CrossfadeCurve.Linear, other.curve)

        // Short tracks still limit even a rule.
        assertEquals(2_000, crossfadeDecision(10, 20, 200_000L, 4_000L, on).durationMs)
    }

    @Test
    fun aNoCrossfadeRulePlaysThatPairGaplesslyEvenWhenCrossfadeIsOn() {
        val on = CrossfadeConfig(
            enabled = true,
            durationMs = 5_000,
            rules = listOf(rule(from = 1, to = 2, durationMs = 0, curve = CrossfadeCurve.Smooth)),
        )
        val decision = crossfadeDecision(1, 2, 200_000L, 200_000L, on)
        assertEquals(0, decision.durationMs)
        // Other pairs still crossfade.
        assertEquals(5_000, crossfadeDecision(2, 3, 200_000L, 200_000L, on).durationMs)
    }

    @Test
    fun aSongNeverCrossfadesIntoItself() {
        val on = CrossfadeConfig(enabled = true, rules = listOf(rule(from = 1, to = 1, durationMs = 5_000)))
        assertEquals(0, crossfadeDecision(1, 1, 200_000L, 200_000L, on).durationMs)
    }

    // --- pair rule list -----------------------------------------------------

    @Test
    fun addingARuleForTheSamePairReplacesItInPlace() {
        val rules = listOf(rule(from = 1, to = 2, durationMs = 2_000), rule(from = 2, to = 3, durationMs = 3_000))
        val updated = addOrUpdateCrossfadeRule(rules, rule(from = 1, to = 2, durationMs = 9_000, curve = CrossfadeCurve.Linear))
        assertEquals(2, updated.size)
        assertEquals(1L, updated[0].fromId)
        assertEquals(9_000, updated[0].durationMs)
        assertEquals(CrossfadeCurve.Linear, updated[0].curve)
        assertEquals(2L, updated[1].fromId)
    }

    @Test
    fun theReverseOrderIsADifferentRule() {
        val rules = addOrUpdateCrossfadeRule(emptyList(), rule(from = 1, to = 2, durationMs = 2_000))
        val both = addOrUpdateCrossfadeRule(rules, rule(from = 2, to = 1, durationMs = 4_000))
        assertEquals(2, both.size)
        assertEquals(2_000, findCrossfadeRule(both, 1, 2)?.durationMs)
        assertEquals(4_000, findCrossfadeRule(both, 2, 1)?.durationMs)
    }

    @Test
    fun aRuleMustPairTwoDifferentSongs() {
        val rules = listOf(rule(from = 1, to = 2))
        assertEquals(rules, addOrUpdateCrossfadeRule(rules, rule(from = 5, to = 5)))
    }

    @Test
    fun addingARuleCleansItsTitlesAndLength() {
        val added = addOrUpdateCrossfadeRule(
            emptyList(),
            CrossfadeRule(1, 2, "  ", " Next  ", 50_000, null),
        )
        assertEquals("Unknown title", added[0].fromTitle)
        assertEquals("Next", added[0].toTitle)
        assertEquals(MAX_CROSSFADE_MS, added[0].durationMs)
    }

    @Test
    fun theOldestRuleIsDroppedWhenTheListIsFull() {
        var rules = emptyList<CrossfadeRule>()
        for (i in 0 until MAX_CROSSFADE_RULES) {
            rules = addOrUpdateCrossfadeRule(rules, rule(from = i.toLong(), to = 1_000L + i, durationMs = 2_000))
        }
        assertEquals(MAX_CROSSFADE_RULES, rules.size)
        val overflow = addOrUpdateCrossfadeRule(rules, rule(from = 9_000, to = 9_001, durationMs = 2_000))
        assertEquals(MAX_CROSSFADE_RULES, overflow.size)
        assertNull(findCrossfadeRule(overflow, 0, 1_000))
        assertEquals(9_000L, overflow.last().fromId)
    }

    @Test
    fun removingARuleLeavesTheOthers() {
        val rules = listOf(rule(from = 1, to = 2), rule(from = 2, to = 3))
        val left = removeCrossfadeRule(rules, 1, 2)
        assertEquals(1, left.size)
        assertEquals(2L, left[0].fromId)
        assertEquals(rules, removeCrossfadeRule(rules, 9, 9))
    }

    // --- rule storage text --------------------------------------------------

    @Test
    fun rulesRoundTripThroughText() {
        val rules = listOf(
            CrossfadeRule(1, 2, "First Song", "Second Song", 5_000, CrossfadeCurve.Smooth),
            CrossfadeRule(2, 3, "No fade here", "Next", 0, null),
            CrossfadeRule(3, 1, "Line\nBreak | pipe", "Ünïcödé 🎵", 12_000, CrossfadeCurve.Linear),
        )
        val decoded = decodeCrossfadeRules(encodeCrossfadeRules(rules))
        assertEquals(rules, decoded)
    }

    @Test
    fun emptyTextMeansNoRules() {
        assertEquals(emptyList<CrossfadeRule>(), decodeCrossfadeRules(""))
        assertEquals(emptyList<CrossfadeRule>(), decodeCrossfadeRules("   \n  "))
        assertEquals("", encodeCrossfadeRules(emptyList()))
    }

    @Test
    fun badOrUnknownLinesAreSkippedAndDuplicatesKeepTheFirst() {
        val good = encodeCrossfadeRules(listOf(CrossfadeRule(4, 5, "A", "B", 3_000, null)))
        val text = listOf(
            "not a rule",
            "1|bad|line",
            "2|1|1|3000|-|QQ==|Qg==",
            "2|6|7|3000|Nope|QQ==|Qg==",
            "2|8|9|3000|-|!!!|Qg==",
            good,
            good.replace("4|5", "4|5"),
        ).joinToString("\n")
        val rules = decodeCrossfadeRules(text)
        assertEquals(1, rules.size)
        assertEquals(4L, rules[0].fromId)
        assertEquals(5L, rules[0].toId)
        assertEquals("A", rules[0].fromTitle)
        assertEquals("B", rules[0].toTitle)
        assertEquals(3_000, rules[0].durationMs)
    }

    @Test
    fun decodedLengthsAreClampedAndDuplicatesFromTheSameTextAreDropped() {
        val line = "1|10|11|99000|-|QQ==|Qg=="
        val rules = decodeCrossfadeRules("$line\n${line.replace("|10|11|", "|10|11|")}")
        assertEquals(1, rules.size)
        assertEquals(MAX_CROSSFADE_MS, rules[0].durationMs)
    }

    // --- auto next index ----------------------------------------------------

    @Test
    fun autoNextMovesForwardInsideTheQueue() {
        assertEquals(1, autoNextIndex(0, 3, RepeatMode.Off))
        assertEquals(2, autoNextIndex(1, 3, RepeatMode.All))
    }

    @Test
    fun autoNextAtTheLastSongDependsOnRepeat() {
        assertNull(autoNextIndex(2, 3, RepeatMode.Off))
        assertEquals(0, autoNextIndex(2, 3, RepeatMode.All))
        assertNull(autoNextIndex(0, 1, RepeatMode.All))
    }

    @Test
    fun autoNextWithRepeatOneNeverCrossfades() {
        assertNull(autoNextIndex(0, 3, RepeatMode.One))
        assertNull(autoNextIndex(2, 3, RepeatMode.One))
    }

    @Test
    fun autoNextOnAnEmptyOrInvalidIndexHasNoNext() {
        assertNull(autoNextIndex(0, 0, RepeatMode.All))
        assertNull(autoNextIndex(-1, 3, RepeatMode.All))
        assertNull(autoNextIndex(3, 3, RepeatMode.All))
    }

    // --- audio focus wait ---------------------------------------------------

    @Test
    fun focusRetriesStartQuickAndSlowDownWhileTheAppStaysInTheBackground() {
        assertEquals(FOCUS_RETRY_FAST_MS, focusRetryDelayMs(elapsedMs = 0L, appInForeground = false))
        assertEquals(FOCUS_RETRY_FAST_MS, focusRetryDelayMs(elapsedMs = FOCUS_FAST_WINDOW_MS - 1L, appInForeground = false))
        assertEquals(FOCUS_RETRY_SLOW_MS, focusRetryDelayMs(elapsedMs = FOCUS_FAST_WINDOW_MS, appInForeground = false))
        assertEquals(FOCUS_RETRY_SLOW_MS, focusRetryDelayMs(elapsedMs = 60_000L, appInForeground = false))
    }

    @Test
    fun focusRetriesStayQuickWhileTheAppIsInTheForeground() {
        assertEquals(FOCUS_RETRY_FAST_MS, focusRetryDelayMs(elapsedMs = 0L, appInForeground = true))
        assertEquals(FOCUS_RETRY_FAST_MS, focusRetryDelayMs(elapsedMs = 60_000L, appInForeground = true))
    }

    @Test
    fun focusWaitPausesOnlyAfterTheForegroundWindowPasses() {
        // In the background the wait goes on: a Quick Settings tile can still bring the app forward.
        assertFalse(shouldPauseWithoutFocus(foregroundMs = null))
        // In the foreground for less than the quick window: keep asking.
        assertFalse(shouldPauseWithoutFocus(foregroundMs = 0L))
        assertFalse(shouldPauseWithoutFocus(foregroundMs = FOCUS_FAST_WINDOW_MS - 1L))
        // In the foreground for the whole window and focus is still refused: pause.
        assertTrue(shouldPauseWithoutFocus(foregroundMs = FOCUS_FAST_WINDOW_MS))
        assertTrue(shouldPauseWithoutFocus(foregroundMs = 60_000L))
    }
}
