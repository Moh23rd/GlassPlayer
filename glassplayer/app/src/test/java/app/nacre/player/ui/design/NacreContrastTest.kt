package app.nacre.player.ui.design

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NacreContrastTest {
    @Test
    fun blackOnWhiteIsTwentyOne() {
        assertEquals(21f, contrastRatio(Color.Black, Color.White), 0.01f)
    }

    @Test
    fun contrastIsSymmetric() {
        val a = contrastRatio(NacreColors.MusicRed, Color.White)
        val b = contrastRatio(Color.White, NacreColors.MusicRed)
        assertEquals(a, b, 0.0001f)
    }

    @Test
    fun translucentTextIsScoredAfterCompositing() {
        val grey = Color.Black.copy(alpha = 0.60f)
        val raw = contrastRatio(grey, Color.White)
        val composited = contrastRatio(compositeOver(grey, Color.White), Color.White)
        assertEquals(composited, raw, 0.0001f)
        assertTrue(raw > 5f && raw < 6f)
    }

    @Test
    fun ensureContrastKeepsAColourThatPasses() {
        assertEquals(Color.Black, ensureContrast(Color.Black, Color.White))
    }

    @Test
    fun musicRedTextPassesOnWhiteAfterAdjustment() {
        assertTrue(contrastRatio(NacreColors.MusicRed, Color.White) < 4.5f)
        assertTrue(contrastRatio(NacreColors.light().accentText, Color.White) >= 4.5f)
    }

    @Test
    fun lightPaletteTextPassesOnBackground() {
        val colors = NacreColors.light()
        assertTrue(contrastRatio(colors.label, colors.bg) >= 20.9f)
        assertTrue(contrastRatio(colors.label2, colors.bg) >= 4.5f)
        assertTrue(contrastRatio(colors.destructiveText, colors.bg) >= 4.5f)
    }

    @Test
    fun darkPaletteTextPassesOnBackground() {
        for (amoled in listOf(false, true)) {
            val colors = NacreColors.dark(amoled = amoled)
            assertTrue(contrastRatio(colors.label, colors.bg) >= 20.9f)
            assertTrue(contrastRatio(colors.label2, colors.bg) >= 4.5f)
            assertTrue(contrastRatio(colors.accentText, colors.bg) >= 4.5f)
            assertTrue(contrastRatio(colors.destructiveText, colors.bg) >= 4.5f)
        }
    }
}
