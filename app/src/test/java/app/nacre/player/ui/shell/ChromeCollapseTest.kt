package app.nacre.player.ui.shell

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChromeCollapseTest {

    @Test
    fun smallForwardScrollDoesNotCollapse() {
        val logic = ChromeCollapseLogic(collapsePx = 24f, expandPx = 16f)
        assertFalse(logic.onScroll(10f))
        assertFalse(logic.onScroll(10f))
        assertFalse(logic.collapsed)
    }

    @Test
    fun forwardScrollPastThresholdCollapses() {
        val logic = ChromeCollapseLogic(collapsePx = 24f, expandPx = 16f)
        assertFalse(logic.onScroll(20f))
        assertTrue(logic.onScroll(4f))
        assertTrue(logic.collapsed)
        // Staying forward keeps it collapsed.
        assertTrue(logic.onScroll(100f))
    }

    @Test
    fun backwardScrollPastThresholdExpands() {
        val logic = ChromeCollapseLogic(collapsePx = 24f, expandPx = 16f)
        logic.onScroll(30f)
        assertTrue(logic.collapsed)
        assertTrue(logic.onScroll(-10f))
        assertFalse(logic.onScroll(-6f))
        assertFalse(logic.collapsed)
    }

    @Test
    fun directionChangeResetsTravel() {
        val logic = ChromeCollapseLogic(collapsePx = 24f, expandPx = 16f)
        logic.onScroll(20f)
        // A backward delta while expanded starts the travel over.
        assertFalse(logic.onScroll(-5f))
        assertFalse(logic.onScroll(10f))
        assertFalse(logic.collapsed)
        assertTrue(logic.onScroll(14f))
    }

    @Test
    fun resetExpandsAtOnceAndClearsTravel() {
        val logic = ChromeCollapseLogic(collapsePx = 24f, expandPx = 16f)
        logic.onScroll(40f)
        assertTrue(logic.collapsed)
        logic.reset()
        assertFalse(logic.collapsed)
        assertFalse(logic.onScroll(20f))
    }

    @Test
    fun contentInsetFollowsMiniPlayerPresence() {
        // 10 bottom margin + 56 tab row + 8 gap + 56 mini player + 8 gap.
        assertTrue(AmChrome.contentInset(hasTrack = true) == androidx.compose.ui.unit.Dp(138f))
        // 10 bottom margin + 56 tab row.
        assertTrue(AmChrome.contentInset(hasTrack = false) == androidx.compose.ui.unit.Dp(66f))
    }
}
