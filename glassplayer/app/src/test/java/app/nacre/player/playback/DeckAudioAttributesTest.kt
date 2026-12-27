package app.nacre.player.playback

import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The decks keep haptic channels open so Rhythm haptics can reach the haptic motor. */
class DeckAudioAttributesTest {

    @Test
    fun deckAudioAttributesKeepHapticChannelsOpenForRhythmHaptics() {
        val attributes = deckAudioAttributes()
        assertFalse(attributes.hapticChannelsMuted)
        assertEquals(C.USAGE_MEDIA, attributes.usage)
        assertEquals(C.AUDIO_CONTENT_TYPE_MUSIC, attributes.contentType)
    }
}
