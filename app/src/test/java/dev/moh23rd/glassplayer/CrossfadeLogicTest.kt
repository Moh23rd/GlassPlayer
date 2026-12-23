package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.playback.CROSSFADE_OPTIONS_MS
import dev.moh23rd.glassplayer.playback.CrossfadeConfig
import dev.moh23rd.glassplayer.playback.CrossfadeCurve
import dev.moh23rd.glassplayer.playback.CrossfadeRule
import dev.moh23rd.glassplayer.playback.DEFAULT_CROSSFADE_MS
import dev.moh23rd.glassplayer.playback.MAX_CROSSFADE_MS
import dev.moh23rd.glassplayer.playback.MAX_CROSSFADE_RULES
import dev.moh23rd.glassplayer.playback.MIN_CROSSFADE_MS
import dev.moh23rd.glassplayer.playback.addOrUpdateCrossfadeRule
import dev.moh23rd.glassplayer.playback.autoNextIndex
import dev.moh23rd.glassplayer.playback.crossfadeDecision
import dev.moh23rd.glassplayer.playback.crossfadeDurationLabel
import dev.moh23rd.glassplayer.playback.crossfadeGain
import dev.moh23rd.glassplayer.playback.decodeCrossfadeRules
import dev.moh23rd.glassplayer.playback.encodeCrossfadeRules
import dev.moh23rd.glassplayer.playback.findCrossfadeRule
import dev.moh23rd.glassplayer.playback.fitCrossfadeMs
import dev.moh23rd.glassplayer.playback.removeCrossfadeRule
import dev.moh23rd.glassplayer.playback.sanitizeCrossfadeMs
import dev.moh23rd.glassplayer.playback.sanitizeRuleDuration
import dev.moh23rd.glassplayer.player.RepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for the crossfade logic: curves, length fitting, pair rules and rule storage. */
class CrossfadeLogicTest {

    private val curves = CrossfadeCurve.entries

    @Test
    fun gainAtStartAndEndIsOneToZero() {
        for (curve in curves) {
            assertEquals("${curve.name} start incoming", 0f, crossfadeGain(curve, 0f, incoming = true), 0.0001f)
            assertEquals("${curve.name} start outgoing", 1f, crossfadeGain(curve, 0f, incoming = false), 0.0001f)
            assertEquals("${curve.name} end incoming", 1f, crossfadeGain(curve, 1f, incoming = true), 0.0001f)
            assertEquals("${curve.name} end outgoing", 0f, crossfadeGain(curve, 1f, incoming = false), 0.0001f)
        }
    }

    @Test
    fun linearCurveIsAStraightLine() {
        assertEquals(0.25f, crossfadeGain(CrossfadeCurve.Linear, 0.25f, incoming = true), 0.0001f)
        assertEquals(0.5f, crossfadeGain(CrossfadeCurve.Linear, 0.5f, incoming = true), 0.0001f)
        assertEquals(0.75f, crossfadeGain(CrossfadeCurve.Linear, 0.75f, incoming = false), 0.0001f)
        assertEquals(0.25f, crossfadeGain(CrossfadeCurve.Linear, 0.25f, incoming = false), 0.0001f)
    }

    @Test
    fun equalPowerCurveKeepsTotalPowerConstant() {
        for (i in 0..20) {
            val t = i / 20f
            val incoming = crossfadeGain(CrossfadeCurve.EqualPower, t, incoming = true)
            val outgoing = crossfadeGain(CrossfadeCurve.EqualPower, t, incoming = false)
            assertEquals("total power at $t", 1f, incoming * incoming + outgoing * outgoing, 0.0002f)
        }
        // Both halves are at about 0.707 (-3 dB) in the middle.
        assertEquals(0.7071f, crossfadeGain(CrossfadeCurve.EqualPower, 0.5f, incoming = true), 0.001f)
        assertEquals(0.7071f, crossfadeGain(CrossfadeCurve.EqualPower, 0.5f, incoming = false), 0.001f)
    }

    @Test
    fun smoothCurveIsFlatAtBothEnds() {
        assertEquals(0.5f, crossfadeGain(CrossfadeCurve.Smooth, 0.5f, incoming = true), 0.0001f)
        assertEquals(0.5f, crossfadeGain(CrossfadeCurve.Smooth, 0.5f, incoming = false), 0.0001f)
        // Smoothstep: 0.25 -> 0.15625 and 0.75 -> 0.84375, which is flatter than linear.
        assertEquals(0.15625f, crossfadeGain(CrossfadeCurve.Smooth, 0.25f, incoming = true), 0.0001f)
        assertEquals(0.84375f, crossfadeGain(CrossfadeCurve.Smooth, 0.75f, incoming = true), 0.0001f)
        assertEquals(0.84375f, crossfadeGain(CrossfadeCurve.Smooth, 0.25f, incoming = false), 0.0001f)
        assertEquals(0.15625f, crossfadeGain(CrossfadeCurve.Smooth, 0.75f, incoming = false), 0.0001f)
    }

    @Test
    fun smoothCurveRisesSlowerThanLinearInTheFirstHalf() {
        assertTrue(crossfadeGain(CrossfadeCurve.Smooth, 0.2f, incoming = true) < 0.2f)
        assertTrue(crossfadeGain(CrossfadeCurve.Smooth, 0.8f, incoming = true) > 0.8f)
    }

    @Test
    fun gainsClampOutsideZeroToOne() {
        for (curve in curves) {
            assertEquals(0f, crossfadeGain(curve, -2f, incoming = true), 0.0001f)
            assertEquals(1f, crossfadeGain(curve, -2f, incoming = false), 0.0001f)
            assertEquals(1f, crossfadeGain(curve, 3f, incoming = true), 0.0001f)
            assertEquals(0f, crossfadeGain(curve, 3f, incoming = false), 0.0001f)
        }
    }

    @Test
    fun gainsStayInRangeAcrossTheWholeCurve() {
        for (curve in curves) {
            for (incoming in listOf(true, false)) {
                var previous = crossfadeGain(curve, 0f, incoming)
                for (i in 1..50) {
                    val t = i / 50f
                    val gain = crossfadeGain(curve, t, incoming)
                    assertTrue("${curve.name} gain at $t", gain in 0f..1f)
                    if (incoming) {
                        assertTrue("${curve.name} incoming rises at $t", gain >= previous - 0.00001f)
                    } else {
                        assertTrue("${curve.name} outgoing falls at $t", gain <= previous + 0.00001f)
                    }
                    previous = gain
                }
            }
        }
    }

    @Test
    fun curveLabelsMatch() {
        assertEquals("Linear", CrossfadeCurve.Linear.label)
        assertEquals("Equal power", CrossfadeCurve.EqualPower.label)
        assertEquals("Smooth", CrossfadeCurve.Smooth.label)
        assertEquals(3, CrossfadeCurve.entries.size)
    }

    @Test
    fun defaultCrossfadeLengthIsThreeSeconds() {
        assertEquals(3_000, DEFAULT_CROSSFADE_MS)
        assertEquals(1_000, MIN_CROSSFADE_MS)
        assertEquals(12_000, MAX_CROSSFADE_MS)
        assertEquals(listOf(1_000, 2_000, 3_000, 4_000, 5_000, 6_000, 8_000, 10_000, 12_000), CROSSFADE_OPTIONS_MS)
        assertTrue(CROSSFADE_OPTIONS_MS.first() == MIN_CROSSFADE_MS && CROSSFADE_OPTIONS_MS.last() == MAX_CROSSFADE_MS)
    }

    @Test
    fun sanitizeClampsAndRoundsToWholeSeconds() {
        assertEquals(1_000, sanitizeCrossfadeMs(0))
        assertEquals(1_000, sanitizeCrossfadeMs(-5_000))
        assertEquals(1_000, sanitizeCrossfadeMs(1_400))
        assertEquals(2_000, sanitizeCrossfadeMs(1_500))
        assertEquals(3_000, sanitizeCrossfadeMs(3_000))
        assertEquals(12_000, sanitizeCrossfadeMs(12_000))
        assertEquals(12_000, sanitizeCrossfadeMs(99_000))
    }

    @Test
    fun ruleDurationAllowsZeroForNoCrossfade() {
        assertEquals(0, sanitizeRuleDuration(0))
        assertEquals(0, sanitizeRuleDuration(-1))
        assertEquals(1_000, sanitizeRuleDuration(500))
        assertEquals(2_000, sanitizeRuleDuration(1_500))
        assertEquals(12_000, sanitizeRuleDuration(60_000))
    }

    @Test
    fun durationLabelsAreReadable() {
        assertEquals("1 second", crossfadeDurationLabel(1_000))
        assertEquals("3 seconds", crossfadeDurationLabel(3_000))
        assertEquals("12 seconds", crossfadeDurationLabel(12_000))
    }

    @Test
    fun fitLeavesRoomForBothSongs() {
        assertEquals(3_000, fitCrossfadeMs(3_000, 180_000, 200_000))
        assertEquals(3_000, fitCrossfadeMs(3_000, 6_000, 200_000))
        assertEquals(2_000, fitCrossfadeMs(3_000, 4_000, 200_000))
        assertEquals(2_000, fitCrossfadeMs(3_000, 200_000, 4_000))
        assertEquals(1_000, fitCrossfadeMs(1_000, 2_000, 2_000))
    }

    @Test
    fun fitReturnsZeroWhenTheFadeCannotFit() {
        assertEquals(0, fitCrossfadeMs(3_000, 1_999, 200_000))
        assertEquals(0, fitCrossfadeMs(3_000, 200_000, 1_999))
        assertEquals(0, fitCrossfadeMs(3_000, 1_000, 200_000))
        assertEquals(0, fitCrossfadeMs(3_000, 0, 200_000))
        assertEquals(0, fitCrossfadeMs(3_000, 200_000, -1))
    }

    @Test
    fun fitReturnsZeroForUnknownDurationsOrNoRequest() {
        assertEquals(0, fitCrossfadeMs(3_000, 200_000, 0))
        assertEquals(0, fitCrossfadeMs(0, 200_000, 200_000))
        assertEquals(0, fitCrossfadeMs(-1_000, 200_000, 200_000))
    }

    @Test
    fun fitNeverExceedsTheMaximum() {
        assertEquals(MAX_CROSSFADE_MS, fitCrossfadeMs(60_000, 600_000, 600_000))
    }

    private fun rule(
        fromId: Long,
        toId: Long,
        durationMs: Long = 0L,
        curve: CrossfadeCurve? = null,
        fromTitle: String = "Song $fromId",
        toTitle: String = "Song $toId",
    ) = CrossfadeRule(fromId, toId, fromTitle, toTitle, durationMs, curve)

    @Test
    fun decisionUsesSettingsWhenCrossfadeIsOn() {
        val config = CrossfadeConfig(enabled = true, durationMs = 4_000, curve = CrossfadeCurve.Smooth)
        val decision = crossfadeDecision(1, 2, 200_000, 180_000, config)
        assertEquals(4_000L, decision.durationMs)
        assertEquals(CrossfadeCurve.Smooth, decision.curve)
    }

    @Test
    fun decisionIsZeroWhenCrossfadeIsOffAndSongModeAllowsHardCuts() {
        val config = CrossfadeConfig(enabled = false, durationMs = 4_000, curve = CrossfadeCurve.EqualPower)
        assertEquals(0L, crossfadeDecision(1, 2, 200_000, 180_000, config).durationMs)
    }

    @Test
    fun decisionIsZeroWhenGaplessBlendingIsOff() {
        val config = CrossfadeConfig(
            enabled = true,
            durationMs = 4_000,
            curve = CrossfadeCurve.EqualPower,
            songModeAllowsHardCuts = false,
        )
        assertEquals(0L, crossfadeDecision(1, 2, 200_000, 180_000, config).durationMs)
    }

    @Test
    fun decisionFitsTheRequestedLengthToBothSongs() {
        val config = CrossfadeConfig(enabled = true, durationMs = 8_000, curve = CrossfadeCurve.Linear)
        assertEquals(5_000L, crossfadeDecision(1, 2, 12_000, 200_000, config).durationMs)
        assertEquals(5_000L, crossfadeDecision(1, 2, 200_000, 12_000, config).durationMs)
        // A 2.5 second song on either side cannot hold even a one second fade.
        assertEquals(0L, crossfadeDecision(1, 2, 2_500, 200_000, config).durationMs)
        assertEquals(0L, crossfadeDecision(1, 2, 200_000, 2_500, config).durationMs)
    }

    @Test
    fun decisionIsZeroForUnknownLengthsOrSameSong() {
        val config = CrossfadeConfig(enabled = true, durationMs = 4_000, curve = CrossfadeCurve.EqualPower)
        assertEquals(0L, crossfadeDecision(1, 2, 0, 200_000, config).durationMs)
        assertEquals(0L, crossfadeDecision(1, 2, 200_000, 0, config).durationMs)
        assertEquals(0L, crossfadeDecision(1, 2, -1, 200_000, config).durationMs)
        assertEquals(0L, crossfadeDecision(7, 7, 200_000, 200_000, config).durationMs)
    }

    @Test
    fun ruleWithNoCrossfadeTurnsTheFadeOffForThatPair() {
        val config = CrossfadeConfig(
            enabled = true,
            durationMs = 4_000,
            curve = CrossfadeCurve.EqualPower,
            rules = listOf(rule(1, 2, durationMs = 0)),
        )
        val decision = crossfadeDecision(1, 2, 200_000, 200_000, config)
        assertEquals(0L, decision.durationMs)
        assertEquals(CrossfadeCurve.EqualPower, decision.curve)
    }

    @Test
    fun ruleAppliesEvenWhenTheMainSwitchIsOff() {
        val config = CrossfadeConfig(
            enabled = false,
            durationMs = 4_000,
            curve = CrossfadeCurve.EqualPower,
            rules = listOf(rule(1, 2, durationMs = 6_000, curve = CrossfadeCurve.Smooth)),
        )
        val decision = crossfadeDecision(1, 2, 200_000, 200_000, config)
        assertEquals(6_000L, decision.durationMs)
        assertEquals(CrossfadeCurve.Smooth, decision.curve)
    }

    @Test
    fun ruleWithNullCurveUsesTheSettingsCurve() {
        val config = CrossfadeConfig(
            enabled = true,
            durationMs = 4_000,
            curve = CrossfadeCurve.Linear,
            rules = listOf(rule(1, 2, durationMs = 5_000, curve = null)),
        )
        val decision = crossfadeDecision(1, 2, 200_000, 200_000, config)
        assertEquals(5_000L, decision.durationMs)
        assertEquals(CrossfadeCurve.Linear, decision.curve)
    }

    @Test
    fun ruleStaysWithinItsFittedLength() {
        val config = CrossfadeConfig(
            enabled = true,
            durationMs = 4_000,
            curve = CrossfadeCurve.Linear,
            rules = listOf(rule(1, 2, durationMs = 10_000, curve = null)),
        )
        // The incoming song is only 7 seconds long, so the rule is cut to 3.5 s.
        val decision = crossfadeDecision(1, 2, 200_000, 7_000, config)
        assertEquals(3_500L, decision.durationMs)
        assertEquals(CrossfadeCurve.Linear, decision.curve)
    }

    @Test
    fun ruleThatFitsNoFadeFallsBackToNoCrossfade() {
        val config = CrossfadeConfig(
            enabled = true,
            durationMs = 4_000,
            curve = CrossfadeCurve.Linear,
            rules = listOf(rule(1, 2, durationMs = 6_000, curve = CrossfadeCurve.Smooth)),
        )
        // The rule fits no fade on 2.5 second songs and must not fall back to
        // the default settings.
        assertEquals(0L, crossfadeDecision(1, 2, 2_500, 2_500, config).durationMs)
    }

    @Test
    fun ruleOnlyMatchesItsOrderedPair() {
        val config = CrossfadeConfig(
            enabled = true,
            durationMs = 4_000,
            curve = CrossfadeCurve.EqualPower,
            rules = listOf(rule(1, 2, durationMs = 0)),
        )
        // The reverse order has no rule, so the default fade applies.
        val reverse = crossfadeDecision(2, 1, 200_000, 200_000, config)
        assertEquals(4_000L, reverse.durationMs)
        // Other songs are unaffected too.
        assertEquals(4_000L, crossfadeDecision(1, 3, 200_000, 200_000, config).durationMs)
        assertEquals(4_000L, crossfadeDecision(3, 2, 200_000, 200_000, config).durationMs)
    }

    @Test
    fun findRuleNeedsAnExactMatch() {
        val rules = listOf(rule(1, 2), rule(3, 4))
        assertEquals(rules[0], findCrossfadeRule(rules, 1, 2))
        assertEquals(rules[1], findCrossfadeRule(rules, 3, 4))
        assertNull(findCrossfadeRule(rules, 2, 1))
        assertNull(findCrossfadeRule(rules, 1, 3))
        assertNull(findCrossfadeRule(emptyList(), 1, 2))
    }

    @Test
    fun addingARuleReplacesTheSamePair() {
        var rules = addOrUpdateCrossfadeRule(emptyList(), rule(1, 2, durationMs = 3_000, curve = CrossfadeCurve.EqualPower))
        rules = addOrUpdateCrossfadeRule(rules, rule(2, 3, durationMs = 0))
        rules = addOrUpdateCrossfadeRule(rules, rule(1, 2, durationMs = 8_000, curve = null, fromTitle = "New A", toTitle = "New B"))
        assertEquals(2, rules.size)
        assertEquals(listOf(2L to 3L, 1L to 2L), rules.map { it.fromId to it.toId })
        val updated = rules[1]
        assertEquals(8_000L, updated.durationMs)
        assertNull(updated.curve)
        assertEquals("New A", updated.fromTitle)
        assertEquals("New B", updated.toTitle)
    }

    @Test
    fun addingARuleKeepsTheListCapped() {
        var rules = emptyList<CrossfadeRule>()
        for (i in 0 until MAX_CROSSFADE_RULES) {
            rules = addOrUpdateCrossfadeRule(rules, rule(i.toLong(), i + 1L, durationMs = 3_000))
        }
        assertEquals(MAX_CROSSFADE_RULES, rules.size)
        val overflow = addOrUpdateCrossfadeRule(rules, rule(1_000, 1_001, durationMs = 3_000))
        assertEquals(MAX_CROSSFADE_RULES, overflow.size)
        assertEquals(rules, overflow)
        // Updating an existing pair still works at the cap.
        val replaced = addOrUpdateCrossfadeRule(rules, rule(0, 1, durationMs = 0))
        assertEquals(MAX_CROSSFADE_RULES, replaced.size)
        assertEquals(0L, findCrossfadeRule(replaced, 0, 1)?.durationMs)
    }

    @Test
    fun addingARuleNeverStoresAPairWithTheSameSong() {
        val rules = addOrUpdateCrossfadeRule(emptyList(), rule(5, 5, durationMs = 3_000))
        assertTrue(rules.isEmpty())
    }

    @Test
    fun removingARuleDropsOnlyThatPair() {
        val rules = listOf(rule(1, 2), rule(2, 1), rule(3, 4))
        val left = removeCrossfadeRule(rules, 1, 2)
        assertEquals(listOf(2L to 1L, 3L to 4L), left.map { it.fromId to it.toId })
        assertEquals(rules, removeCrossfadeRule(rules, 9, 9))
    }

    @Test
    fun encodedRulesRoundTrip() {
        val rules = listOf(
            rule(11, 22, durationMs = 0, curve = null, fromTitle = "First", toTitle = "Second"),
            rule(33, 44, durationMs = 7_000, curve = CrossfadeCurve.EqualPower, fromTitle = "A|B", toTitle = "C\nD"),
            rule(55, 66, durationMs = 12_000, curve = CrossfadeCurve.Smooth, fromTitle = "Tïtle ☃", toTitle = "Next"),
        )
        assertEquals(rules, decodeCrossfadeRules(encodeCrossfadeRules(rules)))
    }

    @Test
    fun emptyRulesEncodeToAnEmptyString() {
        assertEquals("", encodeCrossfadeRules(emptyList()))
        assertTrue(decodeCrossfadeRules("").isEmpty())
        assertTrue(decodeCrossfadeRules("   \n  ").isEmpty())
    }

    @Test
    fun decodingSkipsBadLinesAndKeepsTheFirstDuplicate() {
        val good = encodeCrossfadeRules(listOf(rule(1, 2, durationMs = 4_000, curve = CrossfadeCurve.Linear)))
        val duplicate = encodeCrossfadeRules(listOf(rule(1, 2, durationMs = 0, curve = null)))
        val stored = listOf(
            "garbage",
            "1|1|2|abc|Linear|",
            "1|1|2|4000|Unknown|",
            "2|1|2|4000|Linear|notbase64!!",
            "1|1|1|4000|Linear|",
            good,
            duplicate,
            "",
            "1|1|2|4000",
        ).joinToString("\n")
        val decoded = decodeCrossfadeRules(stored)
        assertEquals(1, decoded.size)
        assertEquals(4_000L, decoded[0].durationMs)
    }

    @Test
    fun decodingSanitizesStoredValues() {
        val stored = "1|10|20|99999|Smooth|U29uZyBB|U29uZyBC\n1|30|40|-5|Linear|U29uZyBD|U29uZyBE"
        val decoded = decodeCrossfadeRules(stored)
        assertEquals(2, decoded.size)
        assertEquals(12_000L, decoded[0].durationMs)
        assertEquals(CrossfadeCurve.Smooth, decoded[0].curve)
        assertEquals("Song A", decoded[0].fromTitle)
        assertEquals("Song B", decoded[0].toTitle)
        assertEquals(0L, decoded[1].durationMs)
        assertNull(decoded[1].curve)
    }

    @Test
    fun autoNextIndexFollowsRepeatModes() {
        // Repeat off: 0 -> 1 -> 2 and stop.
        assertEquals(1, autoNextIndex(0, 3, RepeatMode.Off))
        assertEquals(2, autoNextIndex(1, 3, RepeatMode.Off))
        assertNull(autoNextIndex(2, 3, RepeatMode.Off))
        // Repeat all: wraps back to the first song.
        assertEquals(1, autoNextIndex(0, 3, RepeatMode.All))
        assertEquals(0, autoNextIndex(2, 3, RepeatMode.All))
        // Repeat one: loop the same song, so there is no fade target.
        assertNull(autoNextIndex(0, 3, RepeatMode.One))
        assertNull(autoNextIndex(2, 3, RepeatMode.One))
        // A single song queue never fades into itself.
        assertNull(autoNextIndex(0, 1, RepeatMode.Off))
        assertNull(autoNextIndex(0, 1, RepeatMode.All))
        // Out-of-range indexes have no target.
        assertNull(autoNextIndex(-1, 3, RepeatMode.All))
        assertNull(autoNextIndex(3, 3, RepeatMode.All))
        assertNull(autoNextIndex(0, 0, RepeatMode.All))
    }
}
