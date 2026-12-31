package app.phonokeep.player

import app.phonokeep.player.lyrics.LyricsParser
import app.phonokeep.player.lyrics.TagLyrics
import app.phonokeep.player.lyrics.decodeLyricsSongDelays
import app.phonokeep.player.lyrics.encodeLyricsSongDelays
import app.phonokeep.player.lyrics.lyricsDelayLabel
import app.phonokeep.player.lyrics.lyricsSeekMs
import app.phonokeep.player.lyrics.lyricsTextFraction
import app.phonokeep.player.lyrics.lyricsTextPercent
import app.phonokeep.player.lyrics.lyricsTextScaleAt
import app.phonokeep.player.lyrics.lyricsTimeMs
import app.phonokeep.player.lyrics.sanitizeLyricsDelayMs
import app.phonokeep.player.lyrics.sanitizeLyricsTextScale
import app.phonokeep.player.lyrics.stepLyricsDelayMs
import app.phonokeep.player.lyrics.totalLyricsDelayMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class LyricsLogicTest {
    // --- LyricsParser -----------------------------------------------------------

    @Test
    fun syncedLyricsAreParsedAndSorted() {
        val raw = "[ti:Song]\n[ar:Artist]\n[00:12.30]Second\n[00:01.50]First\n[00:20.00]Third"
        val lyrics = LyricsParser.parse(raw)
        assertNotNull(lyrics)
        assertTrue(lyrics!!.synced)
        assertEquals(listOf("First", "Second", "Third"), lyrics.lines.map { it.text })
        assertEquals(listOf(1_500L, 12_300L, 20_000L), lyrics.lines.map { it.timeMs })
    }

    @Test
    fun oneLineCanHaveSeveralTimeTags() {
        val lyrics = LyricsParser.parse("[00:10.00][01:00.00]Chorus\n[00:20.00]Verse")!!
        assertEquals(listOf("Chorus", "Verse", "Chorus"), lyrics.lines.map { it.text })
        assertEquals(listOf(10_000L, 20_000L, 60_000L), lyrics.lines.map { it.timeMs })
    }

    @Test
    fun fractionDigitsMeanCentisecondsOrMilliseconds() {
        val lyrics = LyricsParser.parse("[00:01]a\n[00:02.5]b\n[00:03.25]c\n[00:04.125]d")!!
        assertEquals(listOf(1_000L, 2_500L, 3_250L, 4_125L), lyrics.lines.map { it.timeMs })
    }

    @Test
    fun offsetShiftsTimesEarlier() {
        val lyrics = LyricsParser.parse("[offset:500]\n[00:02.00]Line\n[00:00.20]Early")!!
        assertEquals(listOf(0L, 1_500L), lyrics.lines.map { it.timeMs })
    }

    @Test
    fun plainLyricsAreKeptWithoutHeaderTags() {
        val lyrics = LyricsParser.parse("[ar:Someone]\n[ti:Title]\n\nFirst line\n\nSecond line\n")!!
        assertFalse(lyrics.synced)
        assertEquals(listOf("First line", "Second line"), lyrics.lines.map { it.text })
        assertTrue(lyrics.lines.all { it.timeMs == null })
    }

    @Test
    fun headerTagsOnlyIsNotLyrics() {
        assertNull(LyricsParser.parse("[ar:Someone]\n[ti:Title]"))
        assertNull(LyricsParser.parse("   \n\n  "))
    }

    @Test
    fun activeLineIsTheLastLineAtOrBeforeThePosition() {
        val lyrics = LyricsParser.parse("[00:10.00]One\n[00:20.00]Two\n[00:30.00]Three")!!
        assertNull(LyricsParser.activeLineIndex(lyrics.lines, 9_999L))
        assertEquals(0, LyricsParser.activeLineIndex(lyrics.lines, 10_000L))
        assertEquals(1, LyricsParser.activeLineIndex(lyrics.lines, 25_000L))
        assertEquals(2, LyricsParser.activeLineIndex(lyrics.lines, 99_000L))
    }

    // --- TagLyrics --------------------------------------------------------------

    @Test
    fun readsId3UsltLyrics() {
        val text = "[00:01.00]Hello\n[00:02.00]World"
        val data = byteArrayOf(0x03) + "eng".toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0) +
            text.toByteArray(Charsets.UTF_8)
        val frame = "USLT".toByteArray(Charsets.ISO_8859_1) + be32(data.size) + byteArrayOf(0, 0) + data
        val tag = "ID3".toByteArray(Charsets.ISO_8859_1) + byteArrayOf(3, 0, 0) + syncSafe(frame.size) + frame
        assertEquals(text, TagLyrics.extract(tag))
    }

    @Test
    fun readsId3TxxxLyrics() {
        val data = byteArrayOf(0x03) + "LYRICS".toByteArray(Charsets.UTF_8) + byteArrayOf(0) +
            "Plain words".toByteArray(Charsets.UTF_8)
        val frame = "TXXX".toByteArray(Charsets.ISO_8859_1) + be32(data.size) + byteArrayOf(0, 0) + data
        val tag = "ID3".toByteArray(Charsets.ISO_8859_1) + byteArrayOf(3, 0, 0) + syncSafe(frame.size) + frame
        assertEquals("Plain words", TagLyrics.extract(tag))
    }

    @Test
    fun readsFlacVorbisCommentLyrics() {
        val comment = "LYRICS=Line A\nLine B".toByteArray(Charsets.UTF_8)
        val body = le32(0) + le32(1) + le32(comment.size) + comment
        val block = byteArrayOf(0x84.toByte()) + byteArrayOf(
            ((body.size shr 16) and 0xFF).toByte(),
            ((body.size shr 8) and 0xFF).toByte(),
            (body.size and 0xFF).toByte(),
        ) + body
        val file = "fLaC".toByteArray(Charsets.ISO_8859_1) + block
        assertEquals("Line A\nLine B", TagLyrics.extract(file))
    }

    @Test
    fun readsMp4LyricsAtom() {
        val text = "Mp4 lyric".toByteArray(Charsets.UTF_8)
        val dataAtom = be32(16 + text.size) + "data".toByteArray(Charsets.ISO_8859_1) +
            be32(1) + be32(0) + text
        val lyr = be32(8 + dataAtom.size) + byteArrayOf(0xA9.toByte()) +
            "lyr".toByteArray(Charsets.ISO_8859_1) + dataAtom
        val file = be32(8 + lyr.size) + "moov".toByteArray(Charsets.ISO_8859_1) + lyr
        assertEquals("Mp4 lyric", TagLyrics.extract(file))
        assertEquals("Mp4 lyric", TagLyrics.extractMp4(lyr))
    }

    @Test
    fun filesWithoutLyricsReturnNull() {
        assertNull(TagLyrics.extract(ByteArray(0)))
        assertNull(TagLyrics.extract("not audio at all".toByteArray()))
        assertNull(TagLyrics.extractMp4(ByteArray(64)))
    }

    // --- Lyrics display settings ------------------------------------------------

    @Test
    fun textScaleIsClampedAndSnappedToFivePercentSteps() {
        assertEquals(1.0f, sanitizeLyricsTextScale(1.0f), 0.001f)
        assertEquals(0.80f, sanitizeLyricsTextScale(0.3f), 0.001f)
        assertEquals(1.50f, sanitizeLyricsTextScale(4f), 0.001f)
        assertEquals(1.10f, sanitizeLyricsTextScale(1.12f), 0.001f)
        assertEquals(1.15f, sanitizeLyricsTextScale(1.13f), 0.001f)
        assertEquals(1.0f, sanitizeLyricsTextScale(Float.NaN), 0.001f)
    }

    @Test
    fun textScaleReadsAsAPercentAndMapsToTheSlider() {
        assertEquals(100, lyricsTextPercent(1.0f))
        assertEquals(80, lyricsTextPercent(0.80f))
        assertEquals(150, lyricsTextPercent(1.5f))
        assertEquals(105, lyricsTextPercent(1.04f))
        // The slider ends are the smallest and largest sizes; the normal size sits near a third.
        assertEquals(0f, lyricsTextFraction(0.80f), 0.001f)
        assertEquals(1f, lyricsTextFraction(1.50f), 0.001f)
        assertEquals(2f / 7f, lyricsTextFraction(1.0f), 0.001f)
        // Moving the slider snaps the size to a 5% step.
        assertEquals(0.80f, lyricsTextScaleAt(0f), 0.001f)
        assertEquals(1.50f, lyricsTextScaleAt(1f), 0.001f)
        assertEquals(1.15f, lyricsTextScaleAt(0.5f), 0.001f)
        assertEquals(1.0f, lyricsTextScaleAt(Float.NaN), 0.001f)
    }

    @Test
    fun delayStepsByTenthsOfASecondAndStopsAtTheLimit() {
        assertEquals(100, stepLyricsDelayMs(0, 1))
        assertEquals(-100, stepLyricsDelayMs(0, -1))
        assertEquals(5000, stepLyricsDelayMs(5000, 1))
        assertEquals(-5000, stepLyricsDelayMs(-5000, -1))
        assertEquals(300, stepLyricsDelayMs(240, 1))
        assertEquals(-5000, stepLyricsDelayMs(-5000, 0))
        assertEquals(5000, sanitizeLyricsDelayMs(9000))
        assertEquals(0, sanitizeLyricsDelayMs(0))
    }

    @Test
    fun delayLabelShowsSignAndSeconds() {
        assertEquals("0.0 s", lyricsDelayLabel(0))
        assertEquals("+0.3 s", lyricsDelayLabel(300))
        assertEquals("-0.2 s", lyricsDelayLabel(-200))
        assertEquals("+5.0 s", lyricsDelayLabel(5000))
        assertEquals("-5.0 s", lyricsDelayLabel(-5000))
        assertEquals("+0.1 s", lyricsDelayLabel(120))
    }

    @Test
    fun laterDelayShowsLinesLaterAndSeeksLater() {
        // A line timed at 10 s is read at 10 s with no delay, at 10.5 s with a 0.5 s later delay.
        assertEquals(10_000L, lyricsTimeMs(10_000L, 0))
        assertEquals(10_000L, lyricsTimeMs(10_500L, 500))
        assertEquals(10_000L, lyricsTimeMs(9_500L, -500))
        // Tapping the line seeks to the moment the delay makes that line active.
        assertEquals(10_500L, lyricsSeekMs(10_000L, 500))
        assertEquals(9_500L, lyricsSeekMs(10_000L, -500))
        // An early line with an earlier delay never seeks before the start.
        assertEquals(0L, lyricsSeekMs(200L, -500))
    }

    @Test
    fun songDelayAddsToTheGlobalDelay() {
        assertEquals(0, totalLyricsDelayMs(0, 0))
        assertEquals(800, totalLyricsDelayMs(500, 300))
        assertEquals(200, totalLyricsDelayMs(500, -300))
        assertEquals(-800, totalLyricsDelayMs(-500, -300))
        // Out-of-range values are clamped before they are added.
        assertEquals(10_000, totalLyricsDelayMs(5000, 9000))
    }

    @Test
    fun songDelaysSaveAndLoadAsPairs() {
        assertEquals("", encodeLyricsSongDelays(emptyMap()))
        assertEquals("", encodeLyricsSongDelays(mapOf(1L to 0)))
        val saved = encodeLyricsSongDelays(mapOf(9L to -200, 3L to 500, 5L to 0))
        assertEquals("3:500,9:-200", saved)
        assertEquals(mapOf(3L to 500, 9L to -200), decodeLyricsSongDelays(saved))
        // Broken pairs and zero delays are dropped.
        assertEquals(mapOf(2L to 300), decodeLyricsSongDelays("x:100,2:300,3:,4:abc,5:0,7"))
        assertEquals(emptyMap<Long, Int>(), decodeLyricsSongDelays(null))
        assertEquals(emptyMap<Long, Int>(), decodeLyricsSongDelays("  "))
        // Out-of-range values are clamped on the way in.
        assertEquals(mapOf(1L to 5000), decodeLyricsSongDelays("1:9000"))
    }

    // --- Helpers ----------------------------------------------------------------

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

    private fun syncSafe(value: Int) = byteArrayOf(
        ((value shr 21) and 0x7F).toByte(),
        ((value shr 14) and 0x7F).toByte(),
        ((value shr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte(),
    )

    @Suppress("unused")
    private fun join(vararg parts: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        parts.forEach { out.write(it) }
        return out.toByteArray()
    }
}
