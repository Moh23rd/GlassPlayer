package app.nacre.player

import app.nacre.player.widget.WidgetSnapshot
import app.nacre.player.widget.widgetArtistLabel
import app.nacre.player.widget.widgetTitleLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The home screen widget's pure logic: the fallback labels and the idle snapshot. */
class WidgetLogicTest {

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
