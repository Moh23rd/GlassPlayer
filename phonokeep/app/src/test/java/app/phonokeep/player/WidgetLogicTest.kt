package app.phonokeep.player

import app.phonokeep.player.widget.WidgetSnapshot
import app.phonokeep.player.widget.fitWidgetText
import app.phonokeep.player.widget.widgetArtistLabel
import app.phonokeep.player.widget.widgetLineCount
import app.phonokeep.player.widget.widgetTitleLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The home screen widget's pure logic: labels, idle snapshot and text fitting. */
class WidgetLogicTest {

    /** A fake font: every character is 0.4 times the text size in dp wide. */
    private val measure: (String, Float) -> Float = { s, sizeDp -> s.length * sizeDp * 0.4f }

    @Test
    fun labelsFallBackWhenBlank() {
        assertEquals("Unknown title", widgetTitleLabel(""))
        assertEquals("Unknown title", widgetTitleLabel("   "))
        assertEquals("Unknown artist", widgetArtistLabel(""))
        assertEquals("Unknown artist", widgetArtistLabel(" \t"))
        assertEquals("Night Drive", widgetTitleLabel("Night Drive"))
        assertEquals("M83", widgetArtistLabel(" M83 "))
    }

    @Test
    fun emptySnapshotIsIdle() {
        val snapshot = WidgetSnapshot()
        assertFalse(snapshot.hasTrack)
        assertFalse(snapshot.isPlaying)
        assertEquals(0L, snapshot.durationMs)
        assertEquals(0L, snapshot.positionMs)
    }

    @Test
    fun shortTextKeepsTheBaseSizeOnOneLine() {
        val fit = fitWidgetText("Night Drive", baseDp = 10f, minDp = 7f, maxWidthDp = 100f, maxHeightDp = 40f, lineHeight = 1.4f, measure = measure)
        assertEquals(10f, fit.sizeDp, 0.001f)
        assertEquals(1, fit.lines)
    }

    @Test
    fun emptyTextKeepsTheBaseSizeOnOneLine() {
        val fit = fitWidgetText("", baseDp = 10f, minDp = 7f, maxWidthDp = 100f, maxHeightDp = 40f, lineHeight = 1.4f, measure = measure)
        assertEquals(10f, fit.sizeDp, 0.001f)
        assertEquals(1, fit.lines)
    }

    @Test
    fun longTextWrapsOntoMoreLinesBeforeItShrinks() {
        // At 10 dp each character is 4 dp wide: "one two three" is 52 dp and "three four five" is 60 dp.
        val text = "one two three four five"
        assertEquals(3, widgetLineCount(text, 10f, 50f, measure))
        val fit = fitWidgetText(text, baseDp = 10f, minDp = 7f, maxWidthDp = 50f, maxHeightDp = 60f, lineHeight = 1.4f, measure = measure)
        assertEquals("the base size stays when the wrapped text fits the height", 10f, fit.sizeDp, 0.001f)
        assertEquals(3, fit.lines)
    }

    @Test
    fun longTitleShrinksToStayOnOneLineWhenTheHeightIsSmall() {
        // 30 characters at 10 dp take 120 dp: two lines, which is too tall for 20 dp at 10 dp text.
        val text = "ABCDEFGHIJKLMNOPQRSTUVWXYZABCD"
        val fit = fitWidgetText(text, baseDp = 10f, minDp = 7f, maxWidthDp = 100f, maxHeightDp = 20f, lineHeight = 1.4f, measure = measure)
        assertEquals(8.25f, fit.sizeDp, 0.001f) // 30 chars * 8.25 dp * 0.4 = 99 dp: one line.
        assertEquals(1, fit.lines)
        assertTrue(fit.lines * fit.sizeDp * 1.4f <= 20f + 0.001f)
    }

    @Test
    fun longTitleInASmallCardShrinksAndWrapsUntilItFits() {
        // A 2 x 2 style column: 57 dp wide, 48 dp of height for the title.
        val text = "A Very Long Song Title That Keeps Going"
        val fit = fitWidgetText(text, baseDp = 11f, minDp = 7.5f, maxWidthDp = 57f, maxHeightDp = 48f, lineHeight = 1.4f, measure = measure)
        assertTrue("long title shrinks below the base size", fit.sizeDp < 11f)
        assertTrue("long title wraps", fit.lines >= 3)
        assertTrue("every line fits the column", widgetLineCount(text, fit.sizeDp, 57f, measure) == fit.lines)
        assertTrue("the block fits the height", fit.lines * fit.sizeDp * 1.4f <= 48f + 0.001f)
        assertTrue("the size stays readable", fit.sizeDp >= 7.5f)
    }

    @Test
    fun textTooLongForTheCardStopsAtTheMinimumAndTheHeightLimit() {
        val text = "x".repeat(300)
        val fit = fitWidgetText(text, baseDp = 10f, minDp = 7f, maxWidthDp = 50f, maxHeightDp = 30f, lineHeight = 1.4f, measure = measure)
        assertEquals(7f, fit.sizeDp, 0.001f)
        assertEquals(3, fit.lines) // 30 dp / (7 dp * 1.4) = 3 lines at the smallest size.
        assertTrue(fit.lines * fit.sizeDp * 1.4f <= 30f + 0.001f)
    }

    @Test
    fun aWordWiderThanTheLineBreaksBetweenCharacters() {
        // At 10 dp each character is 4 dp wide, so 3 characters fit in 12 dp: 10 characters take 4 lines.
        assertEquals(4, widgetLineCount("abcdefghij", 10f, 12f, measure))
        assertEquals(1, widgetLineCount("", 10f, 12f, measure))
        assertEquals(1, widgetLineCount("   ", 10f, 12f, measure))
        // A long word after a short one starts on a new line and fills the lines by characters: "hi" / "abc" / "def" / "ghi" / "j".
        assertEquals(5, widgetLineCount("hi abcdefghij", 10f, 12f, measure))
    }
}
