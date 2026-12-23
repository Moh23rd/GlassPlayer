package dev.moh23rd.glassplayer.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Equaliser band levels, labels, presets and the saved band text. */
class EqualizerLogicTest {

    @Test
    fun presetsBelowZeroMeanCustom() {
        assertEquals(EQ_PRESET_CUSTOM, sanitizeEqPreset(-1))
        assertEquals(EQ_PRESET_CUSTOM, sanitizeEqPreset(-7))
        assertEquals(EQ_DEFAULT_PRESET, sanitizeEqPreset(0))
        assertEquals(4, sanitizeEqPreset(4))
    }

    @Test
    fun bandLevelsAreClampedToTheDeviceRange() {
        assertEquals(1500.toShort(), sanitizeEqLevel(2000, -1500, 1500))
        assertEquals((-1500).toShort(), sanitizeEqLevel(-2000, -1500, 1500))
        assertEquals(250.toShort(), sanitizeEqLevel(250, -1500, 1500))
        assertEquals(1200.toShort(), sanitizeEqLevel(1500, -1200, 1200))
        assertEquals((-1200).toShort(), sanitizeEqLevel(-1500, 1200, -1200))
    }

    @Test
    fun snappingMovesToTheNearestDbStep() {
        assertEquals(100.toShort(), snapEqLevel(140f, -1500, 1500))
        assertEquals(200.toShort(), snapEqLevel(160f, -1500, 1500))
        assertEquals((-200).toShort(), snapEqLevel(-160f, -1500, 1500))
        assertEquals(0.toShort(), snapEqLevel(40f, -1500, 1500))
        assertEquals(1500.toShort(), snapEqLevel(3000f, -1500, 1500))
        assertEquals(0.toShort(), snapEqLevel(Float.NaN, -1500, 1500))
        assertEquals(0.toShort(), snapEqLevel(Float.POSITIVE_INFINITY, -1500, 1500))
    }

    @Test
    fun sliderStepsCountTheStopsBetweenTheEnds() {
        assertEquals(29, eqSliderSteps(-1500, 1500))
        assertEquals(11, eqSliderSteps(-600, 600))
        assertEquals(1, eqSliderSteps(-100, 100))
        assertEquals(0, eqSliderSteps(0, 0))
        assertEquals(29, eqSliderSteps(1500, -1500))
    }

    @Test
    fun bandLevelLabelsReadInDb() {
        assertEquals(3.0, eqBandDb(300), 1e-9)
        assertEquals(-2.5, eqBandDb(-250), 1e-9)
        assertEquals("0 dB", eqBandDbLabel(0))
        assertEquals("0 dB", eqBandDbLabel(4))
        assertEquals("+3.0 dB", eqBandDbLabel(300))
        assertEquals("-2.5 dB", eqBandDbLabel(-250))
        assertEquals("+15.0 dB", eqBandDbLabel(1500))
    }

    @Test
    fun frequencyLabelsUseHzOrKHz() {
        assertEquals("", eqFrequencyLabel(0))
        assertEquals("", eqFrequencyLabel(-10))
        assertEquals("60 Hz", eqFrequencyLabel(60))
        assertEquals("910 Hz", eqFrequencyLabel(910))
        assertEquals("1 kHz", eqFrequencyLabel(1_000))
        assertEquals("14 kHz", eqFrequencyLabel(14_000))
        assertEquals("12.5 kHz", eqFrequencyLabel(12_500))
    }

    @Test
    fun flatAndActiveStates() {
        assertTrue(eqIsFlat(emptyList()))
        assertTrue(eqIsFlat(listOf(0.toShort(), 0.toShort())))
        assertFalse(eqIsFlat(listOf(0.toShort(), 100.toShort())))
        assertFalse(eqIsActive(enabled = false, levelsMb = listOf(100.toShort())))
        assertFalse(eqIsActive(enabled = true, levelsMb = listOf(0.toShort(), 0.toShort())))
        assertTrue(eqIsActive(enabled = true, levelsMb = listOf(0.toShort(), 100.toShort())))
        assertTrue(eqIsActive(enabled = true, levelsMb = listOf((-100).toShort())))
    }

    @Test
    fun presetNamesPutCustomFirst() {
        val names = eqPresetNames(listOf("Normal", "Bass", "Treble"))
        assertEquals(listOf("Custom", "Normal", "Bass", "Treble"), names)
        assertEquals("Custom", eqPresetNames(emptyList()).first())
        assertEquals("Custom", eqPresetLabel(EQ_PRESET_CUSTOM, names.drop(1)))
        assertEquals("Bass", eqPresetLabel(1, names.drop(1)))
        assertEquals("Normal", eqPresetLabel(0, names.drop(1)))
        assertEquals("Custom", eqPresetLabel(9, names.drop(1)))
        assertEquals("Custom", eqPresetLabel(0, emptyList()))
    }

    @Test
    fun bandTextRoundTrips() {
        val levels = listOf(0.toShort(), (-150).toShort(), 200.toShort(), 1200.toShort())
        val text = encodeEqBands(levels)
        assertEquals("0,-150,200,1200", text)
        assertEquals(levels, decodeEqBands(text))
        assertEquals(emptyList<Short>(), decodeEqBands(null))
        assertEquals(emptyList<Short>(), decodeEqBands(""))
        assertEquals(listOf(0.toShort(), 200.toShort()), decodeEqBands("0, x, 200"))
    }

    @Test
    fun settingsDefaults() {
        val settings = EqualizerSettings()
        assertFalse(settings.enabled)
        assertEquals(EQ_DEFAULT_PRESET, settings.preset)
        assertTrue(settings.bandLevelsMb.isEmpty())
        val snapshot = EqualizerSnapshot()
        assertFalse(snapshot.ready)
        assertFalse(snapshot.available)
        assertFalse(snapshot.enabled)
        assertEquals((EQ_LEVEL_MIN_MB).toShort(), snapshot.minLevelMb)
        assertEquals((EQ_LEVEL_MAX_MB).toShort(), snapshot.maxLevelMb)
    }
}
