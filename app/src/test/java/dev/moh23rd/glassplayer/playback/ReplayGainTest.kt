package dev.moh23rd.glassplayer.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.ReplayGainTag
import dev.moh23rd.glassplayer.library.ReplayGainTags
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** ReplayGain values, tag reading, the EBU R128 meter, loudness storage and the gain processor. */
class ReplayGainTest {

    // --- Value parsing and formatting -----------------------------------------------

    @Test
    fun parseReplayGainDbReadsTagText() {
        assertEquals(-6.5, parseReplayGainDb("-6.50 dB")!!, 1e-9)
        assertEquals(3.2, parseReplayGainDb("+3.2 dB")!!, 1e-9)
        assertEquals(-6.5, parseReplayGainDb("-6,5")!!, 1e-9)
        assertEquals(0.0, parseReplayGainDb("0 dB")!!, 1e-9)
        assertEquals(-60.0, parseReplayGainDb("-60.0 dB")!!, 1e-9)
        assertNull(parseReplayGainDb("loud"))
        assertNull(parseReplayGainDb(""))
        assertNull(parseReplayGainDb(null))
        assertNull(parseReplayGainDb("99 dB"))
        assertNull(parseReplayGainDb("-75 dB"))
    }

    @Test
    fun parseReplayGainPeakReadsTagText() {
        assertEquals(0.988, parseReplayGainPeak("0.988")!!, 1e-9)
        assertEquals(1.02, parseReplayGainPeak("1,02")!!, 1e-9)
        assertNull(parseReplayGainPeak("0"))
        assertNull(parseReplayGainPeak("0.000"))
        assertNull(parseReplayGainPeak("peak"))
        assertNull(parseReplayGainPeak(null))
        assertNull(parseReplayGainPeak("9.0"))
    }

    @Test
    fun sanitizePreampSnapsToHalfDbStepsAndClamps() {
        assertEquals(0.5, sanitizePreampDb(0.3), 1e-9)
        assertEquals(0.0, sanitizePreampDb(0.2), 1e-9)
        assertEquals(-1.5, sanitizePreampDb(-1.4), 1e-9)
        assertEquals(12.0, sanitizePreampDb(30.0), 1e-9)
        assertEquals(-12.0, sanitizePreampDb(-30.0), 1e-9)
        assertEquals(0.0, sanitizePreampDb(Double.NaN), 1e-9)
    }

    @Test
    fun preampLabelShowsSignAndDecimals() {
        assertEquals("0 dB", preampLabel(0.0))
        assertEquals("+3 dB", preampLabel(3.0))
        assertEquals("+2 dB", preampLabel(2.0))
        assertEquals("-1.5 dB", preampLabel(-1.5))
        assertEquals("+12 dB", preampLabel(40.0))
    }

    @Test
    fun analysedGainTargetsMinusEighteenLufs() {
        assertEquals(6.0, analysedGainDb(-24.0)!!, 1e-9)
        assertEquals(-2.0, analysedGainDb(-16.0)!!, 1e-9)
        assertEquals(-3.0, analysedGainDb(-20.0, targetLufs = -23.0)!!, 1e-9)
        assertNull(analysedGainDb(null))
        assertNull(analysedGainDb(-75.0))
        assertNull(analysedGainDb(Double.NaN))
    }

    @Test
    fun gainDbToLinearMatchesKnownValues() {
        assertEquals(1f, gainDbToLinear(0.0), 1e-6f)
        assertEquals(0.5f, gainDbToLinear(-6.0206), 1e-4f)
        assertEquals(2f, gainDbToLinear(6.0206), 1e-4f)
        assertEquals(1f, gainDbToLinear(Double.NaN), 1e-6f)
    }

    // --- Choosing the gain for a song -----------------------------------------------

    private val tagged = LoudnessInfo(
        trackGainDb = -5.0,
        albumGainDb = -6.5,
        trackPeak = 0.9,
        albumPeak = 0.8,
    )

    @Test
    fun modeOffLeavesTheGainAlone() {
        val settings = ReplayGainSettings(mode = ReplayGainMode.Off, preampDb = 6.0)
        assertEquals(0.0, replayGainFor(tagged, settings), 1e-9)
        assertEquals(1f, replayGainVolume(tagged, settings), 1e-6f)
    }

    @Test
    fun trackModeUsesTheTrackGainAndAlbumModeUsesTheAlbumGain() {
        assertEquals(-5.0, replayGainFor(tagged, ReplayGainSettings(mode = ReplayGainMode.Track)), 1e-9)
        assertEquals(-6.5, replayGainFor(tagged, ReplayGainSettings(mode = ReplayGainMode.Album)), 1e-9)
    }

    @Test
    fun albumModeFallsBackToTrackGainThenToLocalAnalysis() {
        val trackOnly = LoudnessInfo(trackGainDb = -5.0, trackPeak = 0.9)
        assertEquals(-5.0, replayGainFor(trackOnly, ReplayGainSettings(mode = ReplayGainMode.Album)), 1e-9)

        val analysedOnly = LoudnessInfo(analysedLufs = -24.0, analysedPeak = 0.5)
        assertEquals(6.0, replayGainFor(analysedOnly, ReplayGainSettings(mode = ReplayGainMode.Track)), 1e-9)
        assertEquals(6.0, replayGainFor(analysedOnly, ReplayGainSettings(mode = ReplayGainMode.Album)), 1e-9)
    }

    @Test
    fun trackModePrefersTheTagOverTheLocalAnalysis() {
        val both = LoudnessInfo(trackGainDb = -5.0, trackPeak = 0.9, analysedLufs = -24.0, analysedPeak = 0.5)
        assertEquals(-5.0, replayGainFor(both, ReplayGainSettings(mode = ReplayGainMode.Track)), 1e-9)
    }

    @Test
    fun songWithoutTagsOrAnalysisKeepsUnityVolume() {
        val settings = ReplayGainSettings(mode = ReplayGainMode.Track, preampDb = 6.0)
        assertEquals(0.0, replayGainFor(LoudnessInfo(), settings), 1e-9)
        assertEquals(1f, replayGainVolume(LoudnessInfo(), settings), 1e-6f)
    }

    @Test
    fun preampIsAddedAndSnapped() {
        val track = LoudnessInfo(trackGainDb = -5.0, trackPeak = 0.99)
        assertEquals(-2.0, replayGainFor(track, ReplayGainSettings(ReplayGainMode.Track, preampDb = 3.0)), 1e-9)
        assertEquals(-4.5, replayGainFor(track, ReplayGainSettings(ReplayGainMode.Track, preampDb = 0.3)), 1e-9)
        assertEquals(-17.0, replayGainFor(track, ReplayGainSettings(ReplayGainMode.Track, preampDb = -20.0)), 1e-9)
    }

    @Test
    fun clippingGuardLowersAGainThatWouldPassFullScale() {
        val loud = LoudnessInfo(trackGainDb = 6.0, trackPeak = 0.8)
        val allowed = -20.0 * log10(0.8)
        val guarded = replayGainFor(loud, ReplayGainSettings(ReplayGainMode.Track, preventClipping = true))
        assertEquals(allowed, guarded, 1e-9)
        val unguarded = replayGainFor(loud, ReplayGainSettings(ReplayGainMode.Track, preventClipping = false))
        assertEquals(6.0, unguarded, 1e-9)
    }

    @Test
    fun clippingGuardNeverRaisesAQuietGain() {
        val quiet = LoudnessInfo(trackGainDb = -6.0, trackPeak = 0.8)
        assertEquals(-6.0, replayGainFor(quiet, ReplayGainSettings(ReplayGainMode.Track, preventClipping = true)), 1e-9)
    }

    @Test
    fun albumModeClipGuardUsesTheAlbumPeak() {
        val album = LoudnessInfo(albumGainDb = 6.0, albumPeak = 0.9, trackPeak = 0.5)
        val gain = replayGainFor(album, ReplayGainSettings(ReplayGainMode.Album, preventClipping = true))
        assertEquals(-20.0 * log10(0.9), gain, 1e-9)

        val fallback = LoudnessInfo(trackGainDb = 6.0, trackPeak = 0.8)
        val fallbackGain = replayGainFor(fallback, ReplayGainSettings(ReplayGainMode.Album, preventClipping = true))
        assertEquals(-20.0 * log10(0.8), fallbackGain, 1e-9)
    }

    @Test
    fun clippingGuardUsesTheAnalysedPeakForAnalysedSongs() {
        val analysed = LoudnessInfo(analysedLufs = -30.0, analysedPeak = 0.5)
        val gain = replayGainFor(analysed, ReplayGainSettings(ReplayGainMode.Track, preventClipping = true))
        assertEquals(-20.0 * log10(0.5), gain, 1e-9)
    }

    @Test
    fun gainIsClampedToTheAllowedRange() {
        val veryLoud = LoudnessInfo(trackGainDb = 40.0)
        assertEquals(
            MAX_REPLAYGAIN_GAIN_DB,
            replayGainFor(veryLoud, ReplayGainSettings(ReplayGainMode.Track, preampDb = 12.0, preventClipping = false)),
            1e-9,
        )
        val veryQuiet = LoudnessInfo(trackGainDb = -59.0)
        assertEquals(
            MIN_REPLAYGAIN_GAIN_DB,
            replayGainFor(veryQuiet, ReplayGainSettings(ReplayGainMode.Track, preampDb = -12.0, preventClipping = false)),
            1e-9,
        )
    }

    @Test
    fun volumeIsTheLinearGain() {
        val settings = ReplayGainSettings(ReplayGainMode.Track, preampDb = 0.0, preventClipping = false)
        assertEquals(0.5f, replayGainVolume(LoudnessInfo(trackGainDb = -6.0206), settings), 1e-4f)
        assertEquals(2f, replayGainVolume(LoudnessInfo(trackGainDb = 6.0206), settings), 1e-4f)
    }

    // --- ReplayGain tags -------------------------------------------------------------

    @Test
    fun fieldOfMatchesNamesWithoutCase() {
        assertEquals(ReplayGainTag.Field.TRACK_GAIN, ReplayGainTag.fieldOf("REPLAYGAIN_TRACK_GAIN"))
        assertEquals(ReplayGainTag.Field.ALBUM_GAIN, ReplayGainTag.fieldOf("replaygain_album_gain"))
        assertEquals(ReplayGainTag.Field.TRACK_PEAK, ReplayGainTag.fieldOf(" ReplayGain_Track_Peak "))
        assertEquals(ReplayGainTag.Field.ALBUM_PEAK, ReplayGainTag.fieldOf("REPLAYGAIN_ALBUM_PEAK"))
        assertNull(ReplayGainTag.fieldOf("REPLAYGAIN_REFERENCE_LOUDNESS"))
        assertNull(ReplayGainTag.fieldOf("TITLE"))
    }

    @Test
    fun fromPairsSkipsBadValuesAndKeepsTheFirstGoodOne() {
        val tags = ReplayGainTag.fromPairs(
            mapOf(
                "replaygain_track_gain" to "junk",
                "REPLAYGAIN_ALBUM_GAIN" to "-6.5 dB",
                "REPLAYGAIN_TRACK_PEAK" to "0.95",
                "COMMENT" to "ignored",
            ),
        )
        assertNull(tags.trackGainDb)
        assertEquals(-6.5, tags.albumGainDb!!, 1e-9)
        assertEquals(0.95, tags.trackPeak!!, 1e-9)
        assertNull(tags.albumPeak)
        assertFalse(tags.isEmpty)
        assertTrue(ReplayGainTags().isEmpty)
    }

    private fun be32(value: Int): ByteArray = byteArrayOf(
        (value ushr 24).toByte(),
        (value ushr 16).toByte(),
        (value ushr 8).toByte(),
        value.toByte(),
    )

    private fun syncSafe(value: Int): ByteArray = byteArrayOf(
        ((value ushr 21) and 0x7F).toByte(),
        ((value ushr 14) and 0x7F).toByte(),
        ((value ushr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte(),
    )

    private fun le32(value: Int): ByteArray = byteArrayOf(
        value.toByte(),
        (value ushr 8).toByte(),
        (value ushr 16).toByte(),
        (value ushr 24).toByte(),
    )

    private fun id3Frame(id: String, body: ByteArray, version: Int = 3): ByteArray {
        val size = if (version == 4) syncSafe(body.size) else be32(body.size)
        return id.toByteArray(Charsets.ISO_8859_1) + size + byteArrayOf(0, 0) + body
    }

    private fun txxx(description: String, value: String, encoding: Int = 0): ByteArray {
        val charset = when (encoding) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        val body = byteArrayOf(encoding.toByte()) + (description + "\u0000" + value).toByteArray(charset)
        return id3Frame("TXXX", body)
    }

    private fun id3Tag(vararg frames: ByteArray, version: Int = 3): ByteArray {
        val body = frames.fold(ByteArray(0)) { acc, frame -> acc + frame }
        return "ID3".toByteArray(Charsets.ISO_8859_1) +
            byteArrayOf(version.toByte(), 0, 0) +
            syncSafe(body.size) + body
    }

    @Test
    fun extractReadsId3v23TxxxFrames() {
        val bytes = id3Tag(
            id3Frame("TIT2", byteArrayOf(0, 'S'.code.toByte(), 'o'.code.toByte(), 'n'.code.toByte(), 'g'.code.toByte())),
            txxx("REPLAYGAIN_TRACK_GAIN", "-6.50 dB"),
            txxx("REPLAYGAIN_TRACK_PEAK", "0.95"),
            txxx("REPLAYGAIN_ALBUM_GAIN", "-7.25 dB", encoding = 0),
            txxx("REPLAYGAIN_ALBUM_PEAK", "0.988"),
        )
        val tags = ReplayGainTag.extract(bytes)
        assertEquals(-6.5, tags.trackGainDb!!, 1e-9)
        assertEquals(0.95, tags.trackPeak!!, 1e-9)
        assertEquals(-7.25, tags.albumGainDb!!, 1e-9)
        assertEquals(0.988, tags.albumPeak!!, 1e-9)
    }

    @Test
    fun extractReadsId3v24Utf8AndUtf16TxxxFrames() {
        val utf8 = id3Tag(
            txxx("replaygain_track_gain", "+2.10 dB", encoding = 3),
            txxx("Replaygain_Album_Peak", "1.020", encoding = 3),
            txxx("REPLAYGAIN_ALBUM_GAIN", "-3.5 dB", encoding = 1),
            version = 4,
        )
        val tags = ReplayGainTag.extract(utf8)
        assertEquals(2.1, tags.trackGainDb!!, 1e-9)
        assertEquals(1.02, tags.albumPeak!!, 1e-9)
        assertEquals(-3.5, tags.albumGainDb!!, 1e-9)
        assertNull(tags.trackPeak)
    }

    @Test
    fun extractIgnoresFilesWithoutReplayGain() {
        val plain = "fLaC".toByteArray(Charsets.ISO_8859_1) + ByteArray(64) { 0x11 }
        assertTrue(ReplayGainTag.extract(plain).isEmpty)
        assertTrue(ReplayGainTag.extract(ByteArray(0)).isEmpty)
        assertTrue(ReplayGainTag.extract(byteArrayOf(1, 2, 3)).isEmpty)
    }

    private fun vorbisBlock(comments: List<String>): ByteArray {
        val vendor = "reference libFLAC".toByteArray(Charsets.UTF_8)
        var block = le32(vendor.size) + vendor + le32(comments.size)
        for (comment in comments) {
            val bytes = comment.toByteArray(Charsets.UTF_8)
            block += le32(bytes.size) + bytes
        }
        return block
    }

    private fun flacWithComments(comments: List<String>): ByteArray {
        val block = vorbisBlock(comments)
        val header = byteArrayOf(
            (0x80 or 4).toByte(),
            ((block.size ushr 16) and 0xFF).toByte(),
            ((block.size ushr 8) and 0xFF).toByte(),
            (block.size and 0xFF).toByte(),
        )
        return "fLaC".toByteArray(Charsets.ISO_8859_1) + header + block
    }

    @Test
    fun extractReadsVorbisCommentsFromAFlacFile() {
        val flac = flacWithComments(
            listOf(
                "TITLE=Song",
                "replaygain_track_gain=-8.12 dB",
                "REPLAYGAIN_TRACK_PEAK=0.876",
                "REPLAYGAIN_ALBUM_GAIN=-9.40 dB",
                "REPLAYGAIN_ALBUM_PEAK=0.912",
            ),
        )
        val tags = ReplayGainTag.extract(flac)
        assertEquals(-8.12, tags.trackGainDb!!, 1e-9)
        assertEquals(0.876, tags.trackPeak!!, 1e-9)
        assertEquals(-9.4, tags.albumGainDb!!, 1e-9)
        assertEquals(0.912, tags.albumPeak!!, 1e-9)

        val raw = ReplayGainTag.extractVorbisComment(vorbisBlock(listOf("REPLAYGAIN_TRACK_GAIN=+1.5 dB")))
        assertEquals(1.5, raw.trackGainDb!!, 1e-9)
        assertNull(raw.albumGainDb)
    }

    @Test
    fun extractReadsVorbisCommentsThatFitInABufferWithPadding() {
        val flac = flacWithComments(listOf("REPLAYGAIN_TRACK_GAIN=-4.00 dB"))
        val padded = flac + ByteArray(128) { 0x22 }
        assertEquals(-4.0, ReplayGainTag.extract(padded).trackGainDb!!, 1e-9)
    }

    private fun atom(type: String, payload: ByteArray): ByteArray =
        be32(8 + payload.size) + type.toByteArray(Charsets.ISO_8859_1) + payload

    private fun freeform(name: String, value: String): ByteArray {
        val mean = atom("mean", ByteArray(4) + "com.apple.iTunes".toByteArray(Charsets.UTF_8))
        val nameAtom = atom("name", ByteArray(4) + name.toByteArray(Charsets.UTF_8))
        val data = atom("data", ByteArray(8) + value.toByteArray(Charsets.UTF_8))
        return atom("----", mean + nameAtom + data)
    }

    @Test
    fun extractReadsMp4FreeformAtoms() {
        val children = freeform("REPLAYGAIN_TRACK_GAIN", "-7.25 dB") +
            freeform("replaygain_album_gain", "-6.50 dB") +
            freeform("REPLAYGAIN_TRACK_PEAK", "0.977") +
            freeform("REPLAYGAIN_ALBUM_PEAK", "0.988") +
            freeform("SOMETHING_ELSE", "not loudness")
        val file = atom("ftyp", "M4A ".toByteArray(Charsets.ISO_8859_1) + ByteArray(8)) +
            atom("moov", atom("udta", children)) +
            atom("mdat", ByteArray(32) { 0x33 })

        val tags = ReplayGainTag.extract(file)
        assertEquals(-7.25, tags.trackGainDb!!, 1e-9)
        assertEquals(-6.5, tags.albumGainDb!!, 1e-9)
        assertEquals(0.977, tags.trackPeak!!, 1e-9)
        assertEquals(0.988, tags.albumPeak!!, 1e-9)

        val onlyMp4 = ReplayGainTag.extractMp4(atom("moov", atom("udta", freeform("REPLAYGAIN_TRACK_GAIN", "-2.5 dB"))))
        assertEquals(-2.5, onlyMp4.trackGainDb!!, 1e-9)
    }

    @Test
    fun extractSkipsATruncatedMp4AtomAndKeepsTheGoodOnes() {
        val good = freeform("REPLAYGAIN_TRACK_PEAK", "0.800")
        val full = freeform("REPLAYGAIN_TRACK_GAIN", "-9.00 dB")
        val truncated = full.copyOf(full.size - 4)
        val file = atom("moov", atom("udta", good + truncated))
        val tags = ReplayGainTag.extractMp4(file)
        assertEquals(0.8, tags.trackPeak!!, 1e-9)
        assertNull(tags.trackGainDb)
    }

    // --- EBU R128 meter ---------------------------------------------------------------

    private fun sine(
        sampleRate: Int,
        frequency: Double,
        peak: Double,
        channels: Int,
        seconds: Double,
    ): FloatArray {
        val frames = (sampleRate * seconds).toInt()
        val out = FloatArray(frames * channels)
        var index = 0
        for (frame in 0 until frames) {
            val value = (peak * sin(2.0 * PI * frequency * frame / sampleRate)).toFloat()
            for (channel in 0 until channels) out[index++] = value
        }
        return out
    }

    private fun measure(samples: FloatArray, sampleRate: Int, channels: Int): EbuR128Meter {
        val meter = EbuR128Meter(sampleRate, channels)
        meter.addSamples(samples, samples.size / channels)
        return meter
    }

    @Test
    fun stereoOneKilohertzToneMeasuresAboutMinusTwentyOneLufs() {
        val samples = sine(48_000, 1_000.0, 0.1, channels = 2, seconds = 3.0)
        val meter = measure(samples, 48_000, 2)
        val lufs = meter.integratedLufs()
        assertNotNull(lufs)
        assertEquals(-20.04, lufs!!, 0.35)
        assertEquals(0.1, meter.peak, 1e-4)
        assertEquals(144_000L, meter.frames)
    }

    @Test
    fun monoIsAboutThreeLuQuieterThanStereo() {
        val mono = measure(sine(48_000, 1_000.0, 0.1, 1, 3.0), 48_000, 1).integratedLufs()!!
        val stereo = measure(sine(48_000, 1_000.0, 0.1, 2, 3.0), 48_000, 2).integratedLufs()!!
        assertEquals(-23.05, mono, 0.35)
        assertEquals(3.01, stereo - mono, 0.05)
    }

    @Test
    fun sixDbLouderToneMeasuresSixLuLouder() {
        val quiet = measure(sine(48_000, 1_000.0, 0.1, 2, 3.0), 48_000, 2).integratedLufs()!!
        val loud = measure(sine(48_000, 1_000.0, 0.2, 2, 3.0), 48_000, 2).integratedLufs()!!
        assertEquals(6.02, loud - quiet, 0.05)
    }

    @Test
    fun otherSampleRatesAndLowTonesAreMeasuredToo() {
        val at441 = measure(sine(44_100, 1_000.0, 0.1, 2, 3.0), 44_100, 2).integratedLufs()!!
        assertEquals(-20.04, at441, 0.4)
        val low = measure(sine(48_000, 100.0, 0.1, 2, 3.0), 48_000, 2).integratedLufs()!!
        assertEquals(-21.87, low, 0.45)
    }

    @Test
    fun silenceAndShortAudioHaveNoLoudness() {
        val silent = measure(FloatArray(48_000 * 2) { 0f }, 48_000, 2)
        assertNull(silent.integratedLufs())
        val short = measure(sine(48_000, 1_000.0, 0.1, 2, 0.2), 48_000, 2)
        assertNull(short.integratedLufs())
        val empty = EbuR128Meter(48_000, 2)
        assertNull(empty.integratedLufs())
        empty.addSamples(FloatArray(8), 0)
        assertEquals(0L, empty.frames)
    }

    @Test
    fun gatingLeavesOutSilenceBeforeTheTone() {
        val toneOnly = measure(sine(48_000, 1_000.0, 0.1, 2, 2.0), 48_000, 2).integratedLufs()!!
        val tone = sine(48_000, 1_000.0, 0.1, 2, 2.0)
        val padded = FloatArray(96_000 * 2 + tone.size)
        System.arraycopy(tone, 0, padded, 96_000 * 2, tone.size)
        val gated = measure(padded, 48_000, 2).integratedLufs()!!
        assertEquals(toneOnly, gated, 0.5)
    }

    @Test
    fun chunkedInputGivesTheSameResultAsOneCall() {
        val samples = sine(48_000, 1_000.0, 0.1, 2, 2.5)
        val whole = measure(samples, 48_000, 2)
        val chunked = EbuR128Meter(48_000, 2)
        var offset = 0
        val framesPerChunk = 1_000
        while (offset < samples.size) {
            val frames = minOf(framesPerChunk, (samples.size - offset) / 2)
            val chunk = FloatArray(frames * 2)
            System.arraycopy(samples, offset, chunk, 0, frames * 2)
            chunked.addSamples(chunk, frames)
            offset += frames * 2
        }
        assertEquals(whole.frames, chunked.frames)
        assertEquals(whole.peak, chunked.peak, 1e-9)
        assertEquals(whole.integratedLufs()!!, chunked.integratedLufs()!!, 1e-9)
    }

    // --- Loudness storage -------------------------------------------------------------

    private fun track(id: Long = 1L, size: Long = 1_000L, modified: Long = 2_000L) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = "Song $id",
        artist = "Artist",
        album = "Album",
        durationMs = 180_000L,
        dateAddedSec = 1_700_000_000L,
        sizeBytes = size,
        fileModifiedSec = modified,
    )

    @Test
    fun analysisTextRoundTrips() {
        val results = mapOf(
            2L to AnalysedLoudness(lufs = -20.0, peak = 0.5),
            1L to AnalysedLoudness(lufs = -14.5, peak = 0.98, sizeBytes = 4_000L, modifiedSec = 1_700_000_123L),
        )
        val text = encodeAnalysedLoudness(results)
        assertEquals("1,4000,1700000123,-14.5,0.98\n2,0,0,-20.0,0.5", text)
        assertEquals(results, decodeAnalysedLoudness(text))
        assertTrue(decodeAnalysedLoudness(null).isEmpty())
        assertTrue(decodeAnalysedLoudness("").isEmpty())
    }

    @Test
    fun badAnalysisLinesAreSkipped() {
        val text = "bad line\n3,100,200,-19.5,0.7\n4,abc,200,-19.0,0.6\n5,100,200,nan,0.5\n6,100,200,-18.0,0.4\n"
        val decoded = decodeAnalysedLoudness(text)
        assertEquals(setOf(3L, 6L), decoded.keys)
        assertEquals(-19.5, decoded.getValue(3L).lufs, 1e-9)
        assertEquals(0.4, decoded.getValue(6L).peak, 1e-9)
    }

    @Test
    fun analysisIsStaleWhenTheFileSizeOrTimeChanges() {
        val song = track(size = 4_000L, modified = 1_700_000_123L)
        val current = AnalysedLoudness(-18.0, 0.9, sizeBytes = 4_000L, modifiedSec = 1_700_000_123L)
        assertTrue(isAnalysisCurrent(song, current))
        assertFalse(needsLoudnessAnalysis(song, current))
        assertFalse(isAnalysisCurrent(song.copy(sizeBytes = 4_001L), current))
        assertFalse(isAnalysisCurrent(song.copy(fileModifiedSec = 1_700_000_200L), current))
        assertTrue(needsLoudnessAnalysis(track(), null))
        assertTrue(needsLoudnessAnalysis(song, current.copy(sizeBytes = 4_001L)))
    }

    @Test
    fun unknownFileDetailsAreIgnoredWhenCheckingStaleness() {
        val unknownTrack = track(size = 0L, modified = 0L)
        val known = AnalysedLoudness(-18.0, 0.9, sizeBytes = 4_000L, modifiedSec = 1_700_000_123L)
        assertTrue(isAnalysisCurrent(unknownTrack, known))
        val knownTrack = track(size = 4_000L, modified = 1_700_000_123L)
        val unknownResult = AnalysedLoudness(-18.0, 0.9)
        assertTrue(isAnalysisCurrent(knownTrack, unknownResult))
    }

    // --- Progress state ---------------------------------------------------------------

    @Test
    fun analysisProgressCombinesFinishedSongsAndTheCurrentOne() {
        assertEquals(0f, LoudnessAnalysis.State(total = 0).progress, 1e-6f)
        assertEquals(0.625f, LoudnessAnalysis.State(total = 4, done = 2, currentFraction = 0.5f).progress, 1e-6f)
        assertEquals(1f, LoudnessAnalysis.State(total = 2, done = 5, currentFraction = 0f).progress, 1e-6f)
        assertEquals(0f, LoudnessAnalysis.State(total = 0, done = 0, currentFraction = 0.9f).progress, 1e-6f)
    }

    // --- Gain audio processor ---------------------------------------------------------

    @Test
    fun processorScalesAndClipsSixteenBitSamples() {
        val processor = ReplayGainAudioProcessor()
        val format = processor.configure(AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        assertEquals(C.ENCODING_PCM_16BIT, format.encoding)
        processor.flush()
        assertTrue(processor.isActive)
        processor.gain = 2f
        val input = ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder())
        input.putShort(8192) // 0.25 -> 0.5
        input.putShort(-16384) // -0.5 -> -1.0
        input.putShort(24576) // 0.75 -> 1.5, clipped to 1.0
        input.putShort(0)
        input.flip()
        processor.queueInput(input)
        val out = processor.output
        assertEquals(8, out.remaining())
        assertEquals(16_384, out.short.toInt())
        assertEquals(-32_767, out.short.toInt())
        assertEquals(32_767, out.short.toInt())
        assertEquals(0, out.short.toInt())
        assertFalse(out.hasRemaining())
    }

    @Test
    fun processorCopiesSamplesWhenTheGainIsOne() {
        val processor = ReplayGainAudioProcessor()
        processor.configure(AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        processor.gain = 1f
        val input = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        input.putShort(8192)
        input.putShort(-8192)
        input.flip()
        processor.queueInput(input)
        val out = processor.output
        assertEquals(8192, out.short.toInt())
        assertEquals(-8192, out.short.toInt())
    }

    @Test
    fun processorScalesFloatSamplesAndClipsThem() {
        val processor = ReplayGainAudioProcessor()
        val format = processor.configure(AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT))
        assertEquals(C.ENCODING_PCM_FLOAT, format.encoding)
        processor.flush()
        processor.gain = 0.5f
        val input = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder())
        input.putFloat(0.8f)
        input.putFloat(-0.8f)
        input.putFloat(0.2f)
        input.putFloat(1.8f)
        input.flip()
        processor.queueInput(input)
        val out = processor.output
        assertEquals(0.4f, out.float, 1e-6f)
        assertEquals(-0.4f, out.float, 1e-6f)
        assertEquals(0.1f, out.float, 1e-6f)
        assertEquals(0.9f, out.float, 1e-6f)
        assertTrue(abs(out.remaining()) == 0)
    }
}
