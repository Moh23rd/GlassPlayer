package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.mixes.COLLAGE_PAGE_SIZE
import dev.moh23rd.glassplayer.mixes.COLLAGE_ROTATE_MS
import dev.moh23rd.glassplayer.mixes.CollageMotion
import dev.moh23rd.glassplayer.mixes.CollageSettings
import dev.moh23rd.glassplayer.mixes.CollageShape
import dev.moh23rd.glassplayer.mixes.CollageSpacing
import dev.moh23rd.glassplayer.mixes.collagePageCount
import dev.moh23rd.glassplayer.mixes.collagePageOfTrack
import dev.moh23rd.glassplayer.mixes.collagePages
import dev.moh23rd.glassplayer.mixes.decodeCollageSettings
import dev.moh23rd.glassplayer.mixes.encodeCollageSettings
import dev.moh23rd.glassplayer.mixes.nextCollagePage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CollageLogicTest {
    private fun track(id: Long) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = "Song $id",
        artist = "Artist $id",
        album = "Album $id",
        durationMs = 180_000,
        dateAddedSec = 1_000,
    )

    @Test
    fun shapes_twelveDistinctStyles() {
        assertTrue(CollageShape.entries.size >= 10)
        assertEquals(12, CollageShape.entries.size)
        assertEquals(12, CollageShape.entries.map { it.label }.distinct().size)
        assertEquals(12, CollageShape.entries.map { it.name }.distinct().size)
        CollageShape.entries.forEach { assertTrue(it.label.isNotBlank()) }
        assertTrue(CollageShape.entries.contains(CollageShape.Star))
        assertTrue(CollageShape.entries.contains(CollageShape.Flower))
    }

    @Test
    fun motion_threeChoicesWithGrowingMotion() {
        assertEquals(listOf("Still", "Gentle", "Lively"), CollageMotion.entries.map { it.label })
        assertEquals(0, CollageMotion.Still.periodMs)
        assertEquals(0f, CollageMotion.Still.scaleAmount)
        assertEquals(0f, CollageMotion.Still.rotationDegrees)
        assertTrue(CollageMotion.Gentle.periodMs > CollageMotion.Lively.periodMs)
        assertTrue(CollageMotion.Lively.scaleAmount > CollageMotion.Gentle.scaleAmount)
        assertTrue(CollageMotion.Lively.rotationDegrees > CollageMotion.Gentle.rotationDegrees)
        assertTrue(CollageMotion.Gentle.scaleAmount > 0f)
        assertTrue(CollageMotion.Gentle.rotationDegrees > 0f)
    }

    @Test
    fun spacing_threeGapsInOrder() {
        assertEquals(listOf("Compact", "Balanced", "Airy"), CollageSpacing.entries.map { it.label })
        assertTrue(CollageSpacing.Airy.gapDp > CollageSpacing.Balanced.gapDp)
        assertTrue(CollageSpacing.Balanced.gapDp > CollageSpacing.Compact.gapDp)
        assertTrue(CollageSpacing.Compact.gapDp > 0)
    }

    @Test
    fun defaults_shapeMotionSpacingAndAutoRotate() {
        val defaults = CollageSettings()
        assertEquals(CollageShape.RoundedSquare, defaults.shape)
        assertEquals(CollageMotion.Gentle, defaults.motion)
        assertEquals(CollageSpacing.Balanced, defaults.spacing)
        assertTrue(defaults.autoRotate)
        assertEquals(9, COLLAGE_PAGE_SIZE)
        assertEquals(6000L, COLLAGE_ROTATE_MS)
    }

    @Test
    fun encodeDecode_roundTrip() {
        val settings = CollageSettings(
            shape = CollageShape.Flower,
            motion = CollageMotion.Lively,
            spacing = CollageSpacing.Airy,
            autoRotate = false,
        )
        val text = encodeCollageSettings(settings)
        assertEquals("Flower|Lively|Airy|false", text)
        assertEquals(settings, decodeCollageSettings(text))
        assertEquals(CollageSettings(), decodeCollageSettings(encodeCollageSettings(CollageSettings())))
    }

    @Test
    fun decode_defaultsAndUnknownParts() {
        assertEquals(CollageSettings(), decodeCollageSettings(null))
        assertEquals(CollageSettings(), decodeCollageSettings(""))
        assertEquals(CollageSettings(), decodeCollageSettings("Nope|Fast|Huge|maybe"))
        assertEquals(
            CollageSettings(shape = CollageShape.Star, motion = CollageMotion.Gentle, spacing = CollageSpacing.Compact, autoRotate = true),
            decodeCollageSettings("Star|Nope|Compact"),
        )
        assertFalse(decodeCollageSettings("Star|Still|Compact|false").autoRotate)
    }

    @Test
    fun collagePages_splitsIntoSlicesOfNine() {
        val tracks = (1L..20L).map { track(it) }
        val pages = collagePages(tracks)
        assertEquals(3, pages.size)
        assertEquals(listOf(9, 9, 2), pages.map { it.size })
        assertEquals(1L, pages[0].first().id)
        assertEquals(20L, pages[2].last().id)
        assertEquals(3, collagePageCount(20))
        assertEquals(1, collagePageCount(9))
        assertEquals(2, collagePageCount(10))
        assertEquals(0, collagePageCount(0))
        assertTrue(collagePages(emptyList()).isEmpty())
        assertTrue(collagePages(tracks, pageSize = 0).isEmpty())
        assertEquals(0, collagePageCount(5, pageSize = 0))
    }

    @Test
    fun collagePages_customPageSize() {
        val tracks = (1L..5L).map { track(it) }
        assertEquals(listOf(2, 2, 1), collagePages(tracks, pageSize = 2).map { it.size })
        assertEquals(3, collagePageCount(5, pageSize = 2))
    }

    @Test
    fun nextCollagePage_rotatesAndWraps() {
        assertEquals(1, nextCollagePage(0, 3))
        assertEquals(2, nextCollagePage(1, 3))
        assertEquals(0, nextCollagePage(2, 3))
        assertEquals(0, nextCollagePage(0, 1))
        assertEquals(0, nextCollagePage(5, 0))
        // A negative current page counts as the first page.
        assertEquals(1, nextCollagePage(-2, 3))
    }

    @Test
    fun collagePageOfTrack_findsThePage() {
        assertEquals(0, collagePageOfTrack(0))
        assertEquals(0, collagePageOfTrack(8))
        assertEquals(1, collagePageOfTrack(9))
        assertEquals(3, collagePageOfTrack(35))
        assertEquals(0, collagePageOfTrack(-1))
        assertEquals(0, collagePageOfTrack(5, pageSize = 0))
    }
}
