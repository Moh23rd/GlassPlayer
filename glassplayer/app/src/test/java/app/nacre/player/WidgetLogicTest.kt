package app.nacre.player

import app.nacre.player.widget.WIDGET_PROGRESS_MAX
import app.nacre.player.widget.WidgetSnapshot
import app.nacre.player.widget.widgetArtistLabel
import app.nacre.player.widget.widgetProgressPerMille
import app.nacre.player.widget.widgetTitleLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** The home screen widget's pure logic: the progress line and the fallback labels. */
class WidgetLogicTest {

    @Test
    fun progressIsPerMilleOfTheSongLength() {
        assertEquals(0, widgetProgressPerMille(0L, 200_000L))
        assertEquals(500, widgetProgressPerMille(100_000L, 200_000L))
        assertEquals(250, widgetProgressPerMille(30_000L, 120_000L))
        assertEquals(WIDGET_PROGRESS_MAX, widgetProgressPerMille(200_000L, 200_000L))
    }

    @Test
    fun progressClampsPastTheEnds() {
        assertEquals(0, widgetProgressPerMille(-5_000L, 200_000L))
        assertEquals(WIDGET_PROGRESS_MAX, widgetProgressPerMille(250_000L, 200_000L))
    }

    @Test
    fun progressIsHiddenWithoutAKnownLength() {
        assertNull(widgetProgressPerMille(10_000L, 0L))
        assertNull(widgetProgressPerMille(10_000L, -1L))
        // C.TIME_UNSET comes through as a negative length.
        assertNull(widgetProgressPerMille(0L, Long.MIN_VALUE + 1))
    }

    @Test
    fun labelsFallBackWhenBlank() {
        assertEquals("Unknown title", widgetTitleLabel(""))
        assertEquals("Unknown title", widgetTitleLabel("   "))
        assertEquals("Unknown artist", widgetArtistLabel(""))
        assertEquals("Unknown artist", widgetArtistLabel(" \t"))
        assertEquals("Night Drive", widgetTitleLabel("Night Drive"))
        assertEquals("Nacre", widgetArtistLabel(" Nacre "))
    }

    @Test
    fun emptySnapshotIsIdle() {
        val snapshot = WidgetSnapshot()
        assertFalse(snapshot.hasTrack)
        assertFalse(snapshot.isPlaying)
        assertEquals(0L, snapshot.durationMs)
        assertEquals(0L, snapshot.positionMs)
    }
}
