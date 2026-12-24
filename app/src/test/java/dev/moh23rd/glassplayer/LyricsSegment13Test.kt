package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.lyrics.LYRICS_SYNC_FINE_STEP_MS
import dev.moh23rd.glassplayer.lyrics.LYRICS_SYNC_STEP_MS
import dev.moh23rd.glassplayer.lyrics.LyricLine
import dev.moh23rd.glassplayer.lyrics.LyricsDisplaySettings
import dev.moh23rd.glassplayer.lyrics.LyricsFontSize
import dev.moh23rd.glassplayer.lyrics.LyricsHighlightStyle
import dev.moh23rd.glassplayer.lyrics.LyricsParser
import dev.moh23rd.glassplayer.lyrics.TtmlParser
import dev.moh23rd.glassplayer.lyrics.decodeImportedLyrics
import dev.moh23rd.glassplayer.lyrics.decodeLyricsDisplaySettings
import dev.moh23rd.glassplayer.lyrics.encodeImportedLyrics
import dev.moh23rd.glassplayer.lyrics.encodeLyricsDisplaySettings
import dev.moh23rd.glassplayer.lyrics.lyricsAutoHideLabel
import dev.moh23rd.glassplayer.lyrics.lyricsFileStem
import dev.moh23rd.glassplayer.lyrics.lyricsOffsetLabel
import dev.moh23rd.glassplayer.lyrics.sanitizeLyricsDisplaySettings
import dev.moh23rd.glassplayer.lyrics.searchLyrics
import dev.moh23rd.glassplayer.lyrics.shiftLyricsTimes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsSegment13Test {
    // --- TTML parsing -----------------------------------------------------------

    private val wordTtml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" xml:lang="en">
          <head><metadata>
            <ttm:agent xml:id="v1" type="person"/>
            <ttm:agent xml:id="v2" type="person"/>
          </metadata></head>
          <body><div>
            <p begin="00:00:01.000" end="00:00:03.500" ttm:agent="v1"><span begin="1.0s" end="1.5s">Hel</span><span begin="1.5s" end="2.2s">lo</span> <span begin="2.2s" end="3.0s">world</span></p>
            <p begin="2.2s" end="4s" ttm:agent="v2">Second &amp; last</p>
          </div></body>
        </tt>
    """.trimIndent()

    @Test
    fun ttml_wordTimedLinesTimesAgentsAndEntities() {
        assertTrue(TtmlParser.looksLikeTtml(wordTtml))
        val lyrics = LyricsParser.parse(wordTtml)
        assertNotNull(lyrics)
        lyrics!!
        assertTrue(lyrics.synced)
        assertTrue(lyrics.wordSynced)
        assertEquals(listOf("v1", "v2"), lyrics.agents)
        assertEquals(listOf("Hello world", "Second & last"), lyrics.lines.map { it.text })
        assertEquals(listOf(1_000L, 2_200L), lyrics.lines.map { it.timeMs })
        assertEquals(listOf(3_500L, 4_000L), lyrics.lines.map { it.endMs })
        assertEquals(listOf("v1", "v2"), lyrics.lines.map { it.agent })
        assertTrue(lyrics.lines.none { it.background })

        val words = lyrics.lines[0].words
        assertEquals(listOf("Hel", "lo", "world"), words.map { it.text })
        assertEquals(listOf(1_000L, 1_500L, 2_200L), words.map { it.startMs })
        assertEquals(listOf(1_500L, 2_200L, 3_000L), words.map { it.endMs })
        assertTrue(lyrics.lines[1].words.isEmpty())
    }

    @Test
    fun ttmlBackgroundVocalsFromParagraphAndNestedSpan() {
        val raw = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <body><div>
                <p begin="10s" end="14s" ttm:agent="v1"><span begin="10s" end="11s">Main</span><span begin="10s" end="12s" ttm:role="x-bg">Ooh</span></p>
                <p begin="20s" end="24s" ttm:agent="v2" ttm:role="x-bg">Backing line</p>
              </div></body>
            </tt>
        """.trimIndent()
        val lyrics = TtmlParser.parse(raw)!!
        assertEquals(listOf("Main", "Ooh", "Backing line"), lyrics.lines.map { it.text })
        assertEquals(listOf(false, true, true), lyrics.lines.map { it.background })
        assertEquals(10_000L, lyrics.lines[1].timeMs)
        assertEquals(12_000L, lyrics.lines[1].endMs)
        assertEquals("v1", lyrics.lines[1].agent)
        // The background line has line timing only; its inner text has no word tags.
        assertTrue(lyrics.lines[1].words.isEmpty())
        assertTrue(lyrics.lines[2].words.isEmpty())
        assertTrue(lyrics.wordSynced)
    }

    @Test
    fun ttmlPlainAndUntimedLinesAndMalformedInput() {
        val plain = TtmlParser.parse(
            "<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div><p>Line one</p><p>Line two</p></div></body></tt>",
        )!!
        assertFalse(plain.synced)
        assertFalse(plain.wordSynced)
        assertNull(plain.lines[0].timeMs)
        assertEquals(listOf("Line one", "Line two"), plain.lines.map { it.text })

        assertNull(TtmlParser.parse("<tt><body><p>broken"))
        assertNull(TtmlParser.parse("<tt><body></body></tt>"))
        assertNull(LyricsParser.parse("<tt><body><p>broken"))
        assertFalse(TtmlParser.looksLikeTtml("[00:01.00]plain lrc"))
        assertFalse(TtmlParser.looksLikeTtml("<foo><bar/></foo>"))
    }

    @Test
    fun ttmlTimeFormats() {
        assertEquals(1_500L, TtmlParser.parseTime("00:01.500"))
        assertEquals(1_500L, TtmlParser.parseTime("00:01.5"))
        assertEquals(3_723_250L, TtmlParser.parseTime("01:02:03.250"))
        assertEquals(1_500L, TtmlParser.parseTime("1.5s"))
        assertEquals(1_250L, TtmlParser.parseTime("1250ms"))
        assertEquals(90_000L, TtmlParser.parseTime("1.5m"))
        assertEquals(3_600_000L, TtmlParser.parseTime("1h"))
        assertEquals(2_000L, TtmlParser.parseTime(" 2 "))
        assertNull(TtmlParser.parseTime("abc"))
        assertNull(TtmlParser.parseTime("-1s"))
        assertEquals("01:02:03.250", TtmlParser.formatTime(3_723_250L))
        assertEquals("00:00:00.000", TtmlParser.formatTime(-5L))
        val round = TtmlParser.parse(
            "<tt><body><p begin=\"00:00:05.000\" end=\"00:00:07.000\">Hi</p></body></tt>",
        )!!
        assertEquals(5_000L, round.lines[0].timeMs)
        assertEquals(7_000L, round.lines[0].endMs)
    }

    // --- Enhanced LRC word timing and active positions --------------------------

    @Test
    fun enhancedLrcWordTagsUseNextWordOrNextLineForEnd() {
        val lyrics = LyricsParser.parse(
            "[00:10.00]<00:10.00>Hel<00:10.40>lo <00:11.00>world\n[00:13.00]Next",
        )!!
        assertTrue(lyrics.synced)
        assertTrue(lyrics.wordSynced)
        val line = lyrics.lines[0]
        assertEquals("Hello world", line.text)
        assertEquals(listOf("Hel", "lo", "world"), line.words.map { it.text })
        assertEquals(listOf(10_000L, 10_400L, 11_000L), line.words.map { it.startMs })
        assertEquals(listOf(10_400L, 11_000L, 13_000L), line.words.map { it.endMs })
        assertTrue(lyrics.lines[1].words.isEmpty())

        assertEquals(0, LyricsParser.activeWordIndex(line, 9_900L) ?: 0)
        assertNull(LyricsParser.activeWordIndex(line, 9_999L))
        assertEquals(0, LyricsParser.activeWordIndex(line, 10_000L))
        assertEquals(1, LyricsParser.activeWordIndex(line, 10_500L))
        assertEquals(2, LyricsParser.activeWordIndex(line, 12_900L))
    }

    @Test
    fun activeLinePrefersMainLineOverBackgroundAtSameTime() {
        val lines = listOf(
            LyricLine(10_000L, "Ooh", background = true),
            LyricLine(10_000L, "Main"),
            LyricLine(12_000L, "Next"),
        )
        assertEquals(1, LyricsParser.activeLineIndex(lines, 10_500L))
        assertEquals(2, LyricsParser.activeLineIndex(lines, 12_000L))
        assertNull(LyricsParser.activeLineIndex(listOf(LyricLine(null, "Plain")), 5_000L))
    }

    @Test
    fun ttmlFilesAreStemmedForMatching() {
        assertEquals("Night Drive", lyricsFileStem("Night Drive.ttml"))
        assertEquals("Night Drive", lyricsFileStem("Music/Lyrics/Night Drive.TTML"))
        assertEquals("Night Drive", lyricsFileStem("Night Drive.lrc"))
    }

    // --- Sync offset ------------------------------------------------------------

    @Test
    fun shiftLyricsTimesMovesLrcLineTagsAndClampsAtZero() {
        val raw = "[00:01.50]Hi\n[00:00.20]Early"
        assertEquals("[00:02.00]Hi\n[00:00.70]Early", shiftLyricsTimes(raw, LYRICS_SYNC_STEP_MS))
        assertEquals("[00:01.00]Hi\n[00:00.00]Early", shiftLyricsTimes(raw, -LYRICS_SYNC_FINE_STEP_MS * 5))
        assertEquals(raw, shiftLyricsTimes(raw, 0L))
    }

    @Test
    fun shiftLyricsTimesMovesEnhancedLrcWordTagsAndKeepsDigits() {
        val raw = "[00:10.00]<00:10.00>Hel<00:10.50>lo\n[00:20.125]Tail"
        assertEquals(
            "[00:09.50]<00:09.50>Hel<00:10.00>lo\n[00:19.625]Tail",
            shiftLyricsTimes(raw, -LYRICS_SYNC_STEP_MS),
        )
        assertEquals(
            "[00:01.350]One",
            shiftLyricsTimes("[00:01.250]One", 100L),
        )
    }

    @Test
    fun shiftLyricsTimesMovesTtmlBeginAndEndAndLeavesPlainText() {
        val raw = "<tt><body><p begin=\"00:00:01.000\" end=\"2.5s\">Hi</p></body></tt>"
        assertEquals(
            "<tt><body><p begin=\"00:00:01.500\" end=\"00:00:03.000\">Hi</p></body></tt>",
            shiftLyricsTimes(raw, 500L),
        )
        assertEquals("Just words\nNo times", shiftLyricsTimes("Just words\nNo times", 500L))
        assertEquals("", shiftLyricsTimes("", 500L))
    }

    @Test
    fun offsetLabelsAndSteps() {
        assertEquals(500L, LYRICS_SYNC_STEP_MS)
        assertEquals(100L, LYRICS_SYNC_FINE_STEP_MS)
        assertEquals("0 s", lyricsOffsetLabel(0L))
        assertEquals("+0.5 s", lyricsOffsetLabel(500L))
        assertEquals("−1.2 s", lyricsOffsetLabel(-1_200L))
        assertEquals("+2 s", lyricsOffsetLabel(2_000L))
        assertEquals("−0.1 s", lyricsOffsetLabel(-100L))
    }

    // --- Search and imported lyrics ---------------------------------------------

    @Test
    fun searchLyricsFindsMatchingLinesIgnoringCase() {
        val lines = listOf(
            LyricLine(1_000L, "Hello world"),
            LyricLine(2_000L, "Goodbye"),
            LyricLine(3_000L, "Say hello again"),
        )
        assertEquals(listOf(0, 2), searchLyrics(lines, "HELLO"))
        assertEquals(listOf(1), searchLyrics(lines, "bye"))
        assertTrue(searchLyrics(lines, "   ").isEmpty())
        assertTrue(searchLyrics(lines, "missing").isEmpty())
    }

    @Test
    fun importedLyricsRoundTripEscapesAndSkipsBadLines() {
        val saved = mapOf(
            7L to "[00:01.00]Hi\nLine\twith\\slash 😀\r\nEnd",
            2L to "Plain words",
            9L to "   ",
        )
        val encoded = encodeImportedLyrics(saved)
        assertTrue(encoded.lines().isNotEmpty())
        assertEquals(2, encoded.lines().size)
        val decoded = decodeImportedLyrics(encoded)
        assertEquals(2, decoded.size)
        assertEquals("[00:01.00]Hi\nLine\twith\\slash 😀\r\nEnd", decoded[7L])
        assertEquals("Plain words", decoded[2L])

        val broken = "notanid\tfoo\n-3\tx\n5\t\n6 NoTab\n4\tFine\n4\t\n"
        assertEquals(mapOf(4L to "Fine"), decodeImportedLyrics(broken))
        assertTrue(decodeImportedLyrics(null).isEmpty())
        assertTrue(decodeImportedLyrics("").isEmpty())
    }

    // --- Display settings -------------------------------------------------------

    @Test
    fun displaySettingsDefaultsAndEncoding() {
        val defaults = LyricsDisplaySettings()
        assertEquals(LyricsFontSize.Medium, defaults.fontSize)
        assertEquals(LyricsHighlightStyle.Bold, defaults.highlightStyle)
        assertTrue(defaults.wordHighlight)
        assertTrue(defaults.wordGlow)
        assertTrue(defaults.duetLayout)
        assertTrue(defaults.backgroundVocals)
        assertTrue(defaults.animatedBlur)
        assertEquals(5, defaults.autoHideDelaySec)
        assertFalse(defaults.immersiveMode)
        assertEquals(
            "size=Medium;style=Bold;word=1;glow=1;duet=1;bg=1;blur=1;hide=5;immersive=0",
            encodeLyricsDisplaySettings(defaults),
        )
        assertEquals(defaults, decodeLyricsDisplaySettings(null))
        assertEquals(defaults, decodeLyricsDisplaySettings(""))

        val custom = LyricsDisplaySettings(
            fontSize = LyricsFontSize.ExtraLarge,
            highlightStyle = LyricsHighlightStyle.Glow,
            wordHighlight = false,
            wordGlow = false,
            duetLayout = false,
            backgroundVocals = false,
            animatedBlur = false,
            autoHideDelaySec = 10,
            immersiveMode = true,
        )
        assertEquals(custom, decodeLyricsDisplaySettings(encodeLyricsDisplaySettings(custom)))
    }

    @Test
    fun displaySettingsDecodeKeepsDefaultsForBadPartsAndClampsDelay() {
        val decoded = decodeLyricsDisplaySettings("size=Huge;style=Nope;word=0;hide=999;immersive=1")
        assertEquals(LyricsFontSize.Medium, decoded.fontSize)
        assertEquals(LyricsHighlightStyle.Bold, decoded.highlightStyle)
        assertFalse(decoded.wordHighlight)
        assertTrue(decoded.wordGlow)
        assertEquals(60, decoded.autoHideDelaySec)
        assertTrue(decoded.immersiveMode)
        assertEquals(0, decodeLyricsDisplaySettings("hide=-4").autoHideDelaySec)
        assertEquals(0, sanitizeLyricsDisplaySettings(LyricsDisplaySettings(autoHideDelaySec = -9)).autoHideDelaySec)
        assertEquals("Never", lyricsAutoHideLabel(0))
        assertEquals("5 s", lyricsAutoHideLabel(5))
        assertEquals(1.38f, LyricsFontSize.ExtraLarge.scale)
        assertTrue(LyricsHighlightStyle.entries.all { it.label.isNotBlank() && it.description.isNotBlank() })
    }
}
