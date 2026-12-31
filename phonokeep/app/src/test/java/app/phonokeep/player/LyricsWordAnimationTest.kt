package app.phonokeep.player

import app.phonokeep.player.lyrics.LyricLine
import app.phonokeep.player.lyrics.LyricWord
import app.phonokeep.player.lyrics.LyricWordState
import app.phonokeep.player.lyrics.LyricsParser
import app.phonokeep.player.lyrics.duetTintSlot
import app.phonokeep.player.lyrics.lyricWordLift
import app.phonokeep.player.lyrics.lyricWordSlots
import app.phonokeep.player.lyrics.lyricWordState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsWordAnimationTest {
    @Test
    fun enhancedLrcWordsKeepTheirSpacesAndJoinSplitSyllables() {
        val lyrics = LyricsParser.parse("[00:01.00] <00:01.00>Hel<00:01.30>lo <00:01.60>big <00:02.00>world")!!
        val line = lyrics.lines.single()
        assertTrue(lyrics.wordSynced)
        assertEquals("Hello big world", line.text)
        assertEquals(listOf("Hel", "lo", "big", "world"), line.words.map { it.text })
        val slots = lyricWordSlots(line)
        // "Hel" and "lo" join with no gap; the word pieces get their spaces back.
        assertEquals(listOf(false, true, true, false), slots.map { it.spaceAfter })
        // Each word ends where the next word starts.
        assertEquals(1_300L, line.words[0].endMs)
        assertEquals(1_600L, line.words[1].endMs)
        assertEquals(2_000L, line.words[2].endMs)
    }

    @Test
    fun lineWordsTakeTheirSpacesFromTheLineText() {
        val words = listOf("Night", "falls", "on", "the", "city").mapIndexed { i, text ->
            LyricWord(i * 1_000L, (i + 1) * 1_000L, text)
        }
        val line = LyricLine(timeMs = 0L, text = "Night falls on the city", words = words)
        assertEquals(listOf(true, true, true, true, false), lyricWordSlots(line).map { it.spaceAfter })
    }

    @Test
    fun wordsThatAreMissingFromTheTextStayApart() {
        val words = listOf(LyricWord(0L, 500L, "One"), LyricWord(500L, 900L, "two"))
        val line = LyricLine(timeMs = 0L, text = "different text", words = words)
        assertEquals(listOf(true, false), lyricWordSlots(line).map { it.spaceAfter })
    }

    @Test
    fun wordFillRunsFromZeroToFullAcrossTheWord() {
        val word = LyricWord(startMs = 1_000L, endMs = 1_600L, text = "glow")
        assertEquals(LyricWordState(0f, false), lyricWordState(word, 0L))
        assertEquals(LyricWordState(0f, false), lyricWordState(word, 999L))
        val start = lyricWordState(word, 1_000L)
        assertEquals(0f, start.fill, 0.001f)
        assertTrue(start.singing)
        val middle = lyricWordState(word, 1_300L)
        assertEquals(0.5f, middle.fill, 0.001f)
        assertTrue(middle.singing)
        val almost = lyricWordState(word, 1_540L)
        assertEquals(0.9f, almost.fill, 0.001f)
        assertEquals(LyricWordState(1f, false), lyricWordState(word, 1_600L))
        assertEquals(LyricWordState(1f, false), lyricWordState(word, 9_000L))
    }

    @Test
    fun aWordWithNoLengthLightsAtItsStart() {
        val word = LyricWord(startMs = 500L, endMs = 500L, text = "oh")
        assertEquals(LyricWordState(0f, false), lyricWordState(word, 499L))
        assertEquals(LyricWordState(1f, false), lyricWordState(word, 500L))
        assertEquals(0f, lyricWordLift(lyricWordState(word, 500L)), 0.001f)
    }

    @Test
    fun theSungWordFloatsUpInTheMiddleOfTheWord() {
        val word = LyricWord(startMs = 1_000L, endMs = 1_400L, text = "float")
        // Not singing (before or after the word): no float.
        assertEquals(0f, lyricWordLift(lyricWordState(word, 900L)), 0.001f)
        assertEquals(0f, lyricWordLift(lyricWordState(word, 1_500L)), 0.001f)
        // At the word's edges the float eases to nearly nothing; at the middle it is full.
        assertTrue(lyricWordLift(lyricWordState(word, 1_010L)) < 0.2f)
        assertEquals(1f, lyricWordLift(lyricWordState(word, 1_200L)), 0.001f)
        assertTrue(lyricWordLift(lyricWordState(word, 1_390L)) < 0.2f)
    }

    @Test
    fun duetTintSlotFollowsTheSingersInOrder() {
        // Solo songs, lines with no singer and unknown singers stay white (no slot).
        assertNull(duetTintSlot("v1", listOf("v1")))
        assertNull(duetTintSlot("v1", emptyList()))
        assertNull(duetTintSlot(null, listOf("v1", "v2")))
        assertNull(duetTintSlot("v9", listOf("v1", "v2")))
        // A duet gives the first singer slot 0 and the second singer slot 1, and so on.
        val agents = listOf("v1", "v2", "v3")
        assertEquals(0, duetTintSlot("v1", agents))
        assertEquals(1, duetTintSlot("v2", agents))
        assertEquals(2, duetTintSlot("v3", agents))
    }
}
