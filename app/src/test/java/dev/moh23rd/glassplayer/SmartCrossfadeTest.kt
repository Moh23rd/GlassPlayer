package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.library.TagBpm
import dev.moh23rd.glassplayer.playback.CrossfadeConfig
import dev.moh23rd.glassplayer.playback.CrossfadeCurve
import dev.moh23rd.glassplayer.playback.CrossfadeRule
import dev.moh23rd.glassplayer.playback.barDurationMs
import dev.moh23rd.glassplayer.playback.crossfadeDecision
import dev.moh23rd.glassplayer.playback.parseBpmTag
import dev.moh23rd.glassplayer.playback.sanitizeBpm
import dev.moh23rd.glassplayer.playback.smartCrossfadeMs
import dev.moh23rd.glassplayer.playback.temposCompatible
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for the tempo-matched smart crossfade and the BPM tag reader. */
class SmartCrossfadeTest {

    // --- BPM text and values -------------------------------------------------

    @Test
    fun bpmTagTextIsParsedLoosely() {
        assertEquals(120.0, parseBpmTag("120"), 0.0001)
        assertEquals(128.5, parseBpmTag("128.5"), 0.0001)
        assertEquals(95.5, parseBpmTag(" 95,5 "), 0.0001)
        assertEquals(120.0, parseBpmTag("120 BPM"), 0.0001)
        assertEquals(174.0, parseBpmTag("174.00 bpm"), 0.0001)
    }

    @Test
    fun junkOrOutOfRangeBpmTextMeansUnknown() {
        assertEquals(0.0, parseBpmTag(""), 0.0)
        assertEquals(0.0, parseBpmTag("fast"), 0.0)
        assertEquals(0.0, parseBpmTag("0"), 0.0)
        assertEquals(0.0, parseBpmTag("-120"), 0.0)
        assertEquals(0.0, parseBpmTag("29"), 0.0)
        assertEquals(0.0, parseBpmTag("301"), 0.0)
        assertEquals(0.0, parseBpmTag("9999"), 0.0)
    }

    @Test
    fun sanitizeBpmKeepsOnlyTheUsableRange() {
        assertEquals(30.0, sanitizeBpm(30.0), 0.0)
        assertEquals(120.0, sanitizeBpm(120.0), 0.0)
        assertEquals(300.0, sanitizeBpm(300.0), 0.0)
        assertEquals(0.0, sanitizeBpm(0.0), 0.0)
        assertEquals(0.0, sanitizeBpm(-128.0), 0.0)
        assertEquals(0.0, sanitizeBpm(29.9), 0.0)
        assertEquals(0.0, sanitizeBpm(300.1), 0.0)
        assertEquals(0.0, sanitizeBpm(Double.NaN), 0.0)
        assertEquals(0.0, sanitizeBpm(Double.POSITIVE_INFINITY), 0.0)
    }

    // --- tempo matching ------------------------------------------------------

    @Test
    fun equalTemposAreCompatible() {
        assertTrue(temposCompatible(120.0, 120.0))
        assertTrue(temposCompatible(128.0, 128.0))
        assertTrue(temposCompatible(90.0, 90.0))
    }

    @Test
    fun smallTempoDifferencesAreCompatible() {
        assertTrue(temposCompatible(120.0, 124.0)) // 3.3% apart
        assertTrue(temposCompatible(120.0, 116.0))
        assertTrue(temposCompatible(100.0, 103.0)) // 3% apart
    }

    @Test
    fun clearlyDifferentTemposClash() {
        assertFalse(temposCompatible(120.0, 128.0)) // 6.7% apart
        assertFalse(temposCompatible(120.0, 140.0))
        assertFalse(temposCompatible(90.0, 100.0))
        assertFalse(temposCompatible(120.0, 200.0))
    }

    @Test
    fun halfAndDoubleTimeCountAsTheSameTempo() {
        // A 120 BPM song blends with 60 BPM (half time) and 240 BPM (double time).
        assertTrue(temposCompatible(120.0, 60.0))
        assertTrue(temposCompatible(120.0, 240.0))
        assertTrue(temposCompatible(60.0, 120.0))
        assertTrue(temposCompatible(90.0, 180.0))
        assertTrue(temposCompatible(174.0, 87.0))
        // Folding only goes one octave: 90 against 270 is not a match.
        assertFalse(temposCompatible(90.0, 270.0))
    }

    @Test
    fun missingOrInvalidTemposNeverMatch() {
        assertFalse(temposCompatible(0.0, 0.0))
        assertFalse(temposCompatible(120.0, 0.0))
        assertFalse(temposCompatible(0.0, 120.0))
        assertFalse(temposCompatible(120.0, 20.0)) // outside the accepted range
        assertFalse(temposCompatible(120.0, Double.NaN))
    }

    // --- bar length and planning --------------------------------------------

    @Test
    fun oneBarIsFourBeatsAtTheTempo() {
        assertEquals(2_000.0, barDurationMs(120.0), 0.0001)
        assertEquals(4_000.0, barDurationMs(60.0), 0.0001)
        assertEquals(1_500.0, barDurationMs(160.0), 0.0001)
        assertEquals(0.0, barDurationMs(0.0), 0.0)
    }

    @Test
    fun smartFadeUsesWholeBarsUpToTheChosenLength() {
        // 120 BPM: one bar is 2 s, so a 6 s choice gives 3 bars and a 5 s choice gives 2 bars.
        assertEquals(6_000, smartCrossfadeMs(6_000, 120.0, 120.0, 200_000L, 200_000L))
        assertEquals(4_000, smartCrossfadeMs(5_000, 120.0, 120.0, 200_000L, 200_000L))
        // 128 BPM: one bar is 1875 ms, so 5 s fits 2 bars (3750 ms).
        assertEquals(3_750, smartCrossfadeMs(5_000, 128.0, 128.0, 200_000L, 200_000L))
        // 160 BPM: one bar is 1.5 s, so a 1 s choice cannot hold one.
        assertNull(smartCrossfadeMs(1_000, 160.0, 160.0, 200_000L, 200_000L))
        // 60 BPM: one bar is 4 s, so 10 s fits 2 bars (8 s).
        assertEquals(8_000, smartCrossfadeMs(10_000, 60.0, 60.0, 200_000L, 200_000L))
    }

    @Test
    fun smartFadeRoundsToTheNearestMillisecond() {
        // 90 BPM: one bar is 2666.67 ms; the fade rounds to 2667 ms.
        assertEquals(2_667, smartCrossfadeMs(3_000, 90.0, 90.0, 200_000L, 200_000L))
        // Two bars at 90 BPM: 5333 ms.
        assertEquals(5_333, smartCrossfadeMs(6_000, 90.0, 90.0, 200_000L, 200_000L))
    }

    @Test
    fun smartFadeIsCappedByTwelveSeconds() {
        // 30 BPM: one bar is 8 s; a 12 s cap still holds only one bar.
        assertEquals(8_000, smartCrossfadeMs(12_000, 30.0, 30.0, 600_000L, 600_000L))
        // Even a longer choice is capped at 12 s, which holds 1 bar at 30 BPM.
        assertEquals(8_000, smartCrossfadeMs(60_000, 30.0, 30.0, 600_000L, 600_000L))
        // 200 BPM: one bar is 1.2 s; 12 s holds 10 bars.
        assertEquals(12_000, smartCrossfadeMs(12_000, 200.0, 200.0, 600_000L, 600_000L))
    }

    @Test
    fun smartFadeLeavesRoomForBothSongs() {
        // A 6 s next song halves the cap to 3 s: one bar at 120 BPM (2 s).
        assertEquals(2_000, smartCrossfadeMs(8_000, 120.0, 120.0, 200_000L, 6_000L))
        // A 6 s outgoing song halves the cap to 3 s: one bar at 120 BPM (2 s).
        assertEquals(2_000, smartCrossfadeMs(8_000, 120.0, 120.0, 6_000L, 200_000L))
        // Songs too short for one whole bar fall back (null).
        assertNull(smartCrossfadeMs(3_000, 120.0, 120.0, 200_000L, 3_000L))
        assertNull(smartCrossfadeMs(3_000, 120.0, 120.0, 0L, 200_000L))
    }

    @Test
    fun smartFadeNeedsCompatibleTempos() {
        assertNull(smartCrossfadeMs(6_000, 120.0, 140.0, 200_000L, 200_000L))
        assertNull(smartCrossfadeMs(6_000, 120.0, 0.0, 200_000L, 200_000L))
        assertNull(smartCrossfadeMs(6_000, 0.0, 0.0, 200_000L, 200_000L))
        assertNull(smartCrossfadeMs(0, 120.0, 120.0, 200_000L, 200_000L))
    }

    // --- decisions -----------------------------------------------------------

    private fun config(
        enabled: Boolean = true,
        durationMs: Int = 5_000,
        curve: CrossfadeCurve = CrossfadeCurve.Linear,
        rules: List<CrossfadeRule> = emptyList(),
        smartEnabled: Boolean = true,
    ) = CrossfadeConfig(
        enabled = enabled,
        durationMs = durationMs,
        curve = curve,
        rules = rules,
        smartEnabled = smartEnabled,
    )

    @Test
    fun smartOffKeepsTheNormalFadeEvenWithMatchingTempos() {
        val decision = crossfadeDecision(
            1, 2, 200_000L, 200_000L,
            config(smartEnabled = false),
            fromBpm = 120.0,
            toBpm = 120.0,
        )
        assertEquals(5_000, decision.durationMs)
        assertEquals(CrossfadeCurve.Linear, decision.curve)
    }

    @Test
    fun smartOnUsesWholeBarsAndTheSmoothCurve() {
        // 120 BPM into 124 BPM (within tolerance), 5 s choice: 2 bars = 4 s, Smooth.
        val decision = crossfadeDecision(
            1, 2, 200_000L, 200_000L,
            config(durationMs = 5_000, curve = CrossfadeCurve.Linear),
            fromBpm = 120.0,
            toBpm = 124.0,
        )
        assertEquals(4_000, decision.durationMs)
        assertEquals(CrossfadeCurve.Smooth, decision.curve)
    }

    @Test
    fun smartOnUsesHalfTimeAndDoubleTimeTempos() {
        val half = crossfadeDecision(1, 2, 200_000L, 200_000L, config(durationMs = 10_000), fromBpm = 60.0, toBpm = 120.0)
        assertEquals(8_000, half.durationMs)
        assertEquals(CrossfadeCurve.Smooth, half.curve)
        val double = crossfadeDecision(1, 2, 200_000L, 200_000L, config(durationMs = 6_000), fromBpm = 120.0, toBpm = 240.0)
        assertEquals(6_000, double.durationMs)
        assertEquals(CrossfadeCurve.Smooth, double.curve)
    }

    @Test
    fun clashingTemposFallBackToTheNormalFade() {
        val decision = crossfadeDecision(
            1, 2, 200_000L, 200_000L,
            config(durationMs = 5_000, curve = CrossfadeCurve.EqualPower),
            fromBpm = 120.0,
            toBpm = 140.0,
        )
        assertEquals(5_000, decision.durationMs)
        assertEquals(CrossfadeCurve.EqualPower, decision.curve)
    }

    @Test
    fun missingTemposFallBackToTheNormalFade() {
        val decision = crossfadeDecision(
            1, 2, 200_000L, 200_000L,
            config(durationMs = 5_000, curve = CrossfadeCurve.Linear),
            fromBpm = 0.0,
            toBpm = 120.0,
        )
        assertEquals(5_000, decision.durationMs)
        assertEquals(CrossfadeCurve.Linear, decision.curve)
    }

    @Test
    fun smartOnStillNeedsTheMainCrossfadeSwitch() {
        val decision = crossfadeDecision(
            1, 2, 200_000L, 200_000L,
            config(enabled = false),
            fromBpm = 120.0,
            toBpm = 120.0,
        )
        assertEquals(0, decision.durationMs)
    }

    @Test
    fun smartOnStillFitsShortSongsBeforeRoundingToBars() {
        // A 5 s incoming song halves the cap to 2500 ms: one bar at 120 BPM (2 s).
        val decision = crossfadeDecision(
            1, 2, 200_000L, 5_000L,
            config(durationMs = 6_000),
            fromBpm = 120.0,
            toBpm = 120.0,
        )
        assertEquals(2_000, decision.durationMs)
        assertEquals(CrossfadeCurve.Smooth, decision.curve)
    }

    @Test
    fun pairRulesWinOverTheSmartCrossfade() {
        val rules = listOf(
            CrossfadeRule(1, 2, "A", "B", durationMs = 8_000, curve = CrossfadeCurve.Linear),
            CrossfadeRule(2, 3, "B", "C", durationMs = 0, curve = null),
        )
        // A rule with its own length and curve is not reshaped.
        val custom = crossfadeDecision(1, 2, 200_000L, 200_000L, config(rules = rules), fromBpm = 120.0, toBpm = 120.0)
        assertEquals(8_000, custom.durationMs)
        assertEquals(CrossfadeCurve.Linear, custom.curve)
        // "No crossfade" stays gapless even with matching tempos.
        val none = crossfadeDecision(2, 3, 200_000L, 200_000L, config(rules = rules), fromBpm = 120.0, toBpm = 120.0)
        assertEquals(0, none.durationMs)
    }

    @Test
    fun smartCrossfadeNeverCrossfadesASongIntoItself() {
        val decision = crossfadeDecision(1, 1, 200_000L, 200_000L, config(), fromBpm = 120.0, toBpm = 120.0)
        assertEquals(0, decision.durationMs)
    }

    // --- TagBpm: reading tempo tags from raw bytes ---------------------------

    @Test
    fun readsId3v23TbpmFrame() {
        val tag = id3Tag(
            version = 3,
            frames = id3TextFrame("TBPM", "128", version = 3),
        )
        assertEquals(128.0, TagBpm.extract(tag), 0.0001)
    }

    @Test
    fun readsId3v24TbpmFrameAfterAnotherFrame() {
        val frames = id3TextFrame("TIT2", "Some Song", version = 4) +
            id3TextFrame("TBPM", "120.5", version = 4)
        val tag = id3Tag(version = 4, frames = frames)
        assertEquals(120.5, TagBpm.extract(tag), 0.0001)
    }

    @Test
    fun id3FilesWithoutAUsableTbpmGiveZero() {
        val noTbpm = id3Tag(version = 3, frames = id3TextFrame("TIT2", "Song", version = 3))
        assertEquals(0.0, TagBpm.extract(noTbpm), 0.0)
        val zero = id3Tag(version = 3, frames = id3TextFrame("TBPM", "0", version = 3))
        assertEquals(0.0, TagBpm.extract(zero), 0.0)
        val junk = id3Tag(version = 3, frames = id3TextFrame("TBPM", "fast", version = 3))
        assertEquals(0.0, TagBpm.extract(junk), 0.0)
    }

    @Test
    fun readsFlacVorbisCommentBpm() {
        val comment = "BPM=120".toByteArray(Charsets.UTF_8)
        val body = le32(0) + le32(1) + le32(comment.size) + comment
        val block = byteArrayOf(0x84.toByte()) + byteArrayOf(
            ((body.size shr 16) and 0xFF).toByte(),
            ((body.size shr 8) and 0xFF).toByte(),
            (body.size and 0xFF).toByte(),
        ) + body
        val file = "fLaC".toByteArray(Charsets.ISO_8859_1) + block
        assertEquals(120.0, TagBpm.extract(file), 0.0001)
    }

    @Test
    fun flacBpmFieldIsFoundAfterOtherCommentsAndInAnyCase() {
        val fields = listOf("TITLE=Song", "artist=Someone", "bpm=95.5")
        var body = le32(4) + "test".toByteArray(Charsets.UTF_8) + le32(fields.size)
        for (field in fields) {
            val bytes = field.toByteArray(Charsets.UTF_8)
            body += le32(bytes.size) + bytes
        }
        val block = byteArrayOf(0x84.toByte()) + byteArrayOf(
            ((body.size shr 16) and 0xFF).toByte(),
            ((body.size shr 8) and 0xFF).toByte(),
            (body.size and 0xFF).toByte(),
        ) + body
        val file = "fLaC".toByteArray(Charsets.ISO_8859_1) + block
        assertEquals(95.5, TagBpm.extract(file), 0.0001)
        assertEquals(95.5, TagBpm.extractVorbisComment(body), 0.0001)
    }

    @Test
    fun readsMp4TmpoAtom() {
        val tmpo = mp4TmpoAtom(128)
        val moov = be32(8 + tmpo.size) + "moov".toByteArray(Charsets.ISO_8859_1) + tmpo
        assertEquals(128.0, TagBpm.extract(moov), 0.0001)
        assertEquals(128.0, TagBpm.extractMp4(tmpo), 0.0001)
    }

    @Test
    fun mp4FilesWithoutAUsableTmpoGiveZero() {
        assertEquals(0.0, TagBpm.extractMp4(mp4TmpoAtom(0)), 0.0)
        assertEquals(0.0, TagBpm.extractMp4(mp4TmpoAtom(999)), 0.0)
        val ftyp = be32(16) + "ftyp".toByteArray(Charsets.ISO_8859_1) + be32(0) + "isom".toByteArray(Charsets.ISO_8859_1)
        assertEquals(0.0, TagBpm.extract(ftyp), 0.0)
    }

    @Test
    fun filesWithoutTagsGiveZero() {
        assertEquals(0.0, TagBpm.extract(ByteArray(0)), 0.0)
        assertEquals(0.0, TagBpm.extract("not audio at all".toByteArray()), 0.0)
        assertEquals(0.0, TagBpm.extract(ByteArray(64)), 0.0)
        assertEquals(0.0, TagBpm.extractMp4(ByteArray(64)), 0.0)
        assertEquals(0.0, TagBpm.extractVorbisComment(ByteArray(0)), 0.0)
    }

    // --- Helpers ----------------------------------------------------------------

    private fun syncSafe(value: Int) = byteArrayOf(
        ((value shr 21) and 0x7F).toByte(),
        ((value shr 14) and 0x7F).toByte(),
        ((value shr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte(),
    )

    private fun be32(value: Int) = byteArrayOf(
        ((value shr 24) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(),
        (value and 0xFF).toByte(),
    )

    private fun le32(value: Int) = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(),
        ((value shr 24) and 0xFF).toByte(),
    )

    private fun id3TextFrame(id: String, text: String, version: Int): ByteArray {
        val data = byteArrayOf(0x03) + text.toByteArray(Charsets.UTF_8)
        val size = if (version == 4) syncSafe(data.size) else be32(data.size)
        return id.toByteArray(Charsets.ISO_8859_1) + size + byteArrayOf(0, 0) + data
    }

    private fun id3Tag(version: Int, frames: ByteArray): ByteArray =
        "ID3".toByteArray(Charsets.ISO_8859_1) + byteArrayOf(version.toByte(), 0, 0) +
            syncSafe(frames.size) + frames

    private fun mp4TmpoAtom(value: Int): ByteArray {
        val data = be32(1) + be32(0) + byteArrayOf(((value shr 8) and 0xFF).toByte(), (value and 0xFF).toByte())
        val dataAtom = be32(8 + data.size) + "data".toByteArray(Charsets.ISO_8859_1) + data
        return be32(8 + dataAtom.size) + "tmpo".toByteArray(Charsets.ISO_8859_1) + dataAtom
    }
}
