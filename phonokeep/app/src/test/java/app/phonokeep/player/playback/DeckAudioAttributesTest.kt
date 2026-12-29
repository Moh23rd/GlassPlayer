package app.phonokeep.player.playback

import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The decks play music as media; the haptic channels stay at their default (muted). */
class DeckAudioAttributesTest {

    @Test
    fun deckAudioAttributesPlayMusicAsMedia() {
        val attributes = deckAudioAttributes()
        assertTrue(attributes.hapticChannelsMuted)
        assertEquals(C.USAGE_MEDIA, attributes.usage)
        assertEquals(C.AUDIO_CONTENT_TYPE_MUSIC, attributes.contentType)
    }
}
