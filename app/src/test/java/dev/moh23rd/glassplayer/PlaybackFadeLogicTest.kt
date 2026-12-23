package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.playback.DEFAULT_PLAY_PAUSE_FADE_MS
import dev.moh23rd.glassplayer.playback.MAX_PLAY_PAUSE_FADE_MS
import dev.moh23rd.glassplayer.playback.PLAY_PAUSE_FADE_OPTIONS_MS
import dev.moh23rd.glassplayer.playback.playPauseFadeLabel
import dev.moh23rd.glassplayer.playback.playPauseFadeVolume
import dev.moh23rd.glassplayer.playback.sanitizePlayPauseFadeMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackFadeLogicTest {

    @Test
    fun fadeOptionsStartWithOffAndIncludeTheDefault() {
        assertEquals(0, PLAY_PAUSE_FADE_OPTIONS_MS.first())
        assertTrue(DEFAULT_PLAY_PAUSE_FADE_MS in PLAY_PAUSE_FADE_OPTIONS_MS)
        assertEquals(listOf(0, 100, 250, 500, 1_000), PLAY_PAUSE_FADE_OPTIONS_MS)
        assertTrue(PLAY_PAUSE_FADE_OPTIONS_MS.all { it in 0..MAX_PLAY_PAUSE_FADE_MS })
    }

    @Test
    fun fadeLengthIsClampedToTheAllowedRange() {
        assertEquals(0, sanitizePlayPauseFadeMs(-50))
        assertEquals(0, sanitizePlayPauseFadeMs(0))
        assertEquals(250, sanitizePlayPauseFadeMs(250))
        assertEquals(MAX_PLAY_PAUSE_FADE_MS, sanitizePlayPauseFadeMs(MAX_PLAY_PAUSE_FADE_MS))
        assertEquals(MAX_PLAY_PAUSE_FADE_MS, sanitizePlayPauseFadeMs(99_000))
    }

    @Test
    fun fadeLengthsReadClearlyInSettings() {
        assertEquals("Off", playPauseFadeLabel(0))
        assertEquals("Off", playPauseFadeLabel(-10))
        assertEquals("100 ms", playPauseFadeLabel(100))
        assertEquals("250 ms", playPauseFadeLabel(250))
        assertEquals("500 ms", playPauseFadeLabel(500))
        assertEquals("1 s", playPauseFadeLabel(1_000))
        assertEquals("2 s", playPauseFadeLabel(2_000))
        assertEquals("2 s", playPauseFadeLabel(9_000))
    }

    @Test
    fun fadeOutMovesInALineFromFullVolumeToSilence() {
        assertEquals(1f, playPauseFadeVolume(1f, 0f, 0L, 100L), 0.0001f)
        assertEquals(0.75f, playPauseFadeVolume(1f, 0f, 25L, 100L), 0.0001f)
        assertEquals(0.5f, playPauseFadeVolume(1f, 0f, 50L, 100L), 0.0001f)
        assertEquals(0.25f, playPauseFadeVolume(1f, 0f, 75L, 100L), 0.0001f)
        assertEquals(0f, playPauseFadeVolume(1f, 0f, 100L, 100L), 0.0001f)
    }

    @Test
    fun fadeInMovesInALineFromSilenceToTheRestingVolume() {
        assertEquals(0f, playPauseFadeVolume(0f, 1f, 0L, 500L), 0.0001f)
        assertEquals(0.25f, playPauseFadeVolume(0f, 1f, 125L, 500L), 0.0001f)
        assertEquals(0.5f, playPauseFadeVolume(0f, 1f, 250L, 500L), 0.0001f)
        assertEquals(1f, playPauseFadeVolume(0f, 1f, 500L, 500L), 0.0001f)
    }

    @Test
    fun aFadeCutShortStartsFromWhereTheVolumeIsNow() {
        // A pause fade cut short at 0.4, then played again: ramp up from 0.4.
        assertEquals(0.4f, playPauseFadeVolume(0.4f, 1f, 0L, 100L), 0.0001f)
        assertEquals(0.7f, playPauseFadeVolume(0.4f, 1f, 50L, 100L), 0.0001f)
        assertEquals(1f, playPauseFadeVolume(0.4f, 1f, 100L, 100L), 0.0001f)
    }

    @Test
    fun fadeVolumeStaysInRangeWhenTimeRunsPastTheEndOrBeforeTheStart() {
        assertEquals(1f, playPauseFadeVolume(1f, 0f, -20L, 100L), 0.0001f)
        assertEquals(0f, playPauseFadeVolume(1f, 0f, 500L, 100L), 0.0001f)
        assertEquals(1f, playPauseFadeVolume(0f, 1f, 900L, 100L), 0.0001f)
    }

    @Test
    fun aZeroLengthFadeJumpsToTheTargetAtOnce() {
        assertEquals(0f, playPauseFadeVolume(1f, 0f, 0L, 0L), 0.0001f)
        assertEquals(1f, playPauseFadeVolume(0f, 1f, 50L, -1L), 0.0001f)
    }
}
