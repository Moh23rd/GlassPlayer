package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.stats.HomeCard
import dev.moh23rd.glassplayer.stats.HomeCards
import dev.moh23rd.glassplayer.stats.decodeHomeCards
import dev.moh23rd.glassplayer.stats.encodeHomeCards
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeCardsTest {
    @Test
    fun defaults_showEveryCard() {
        val cards = HomeCards()
        HomeCard.entries.forEach { assertTrue(cards.shows(it)) }
        assertTrue(cards.hiddenCards.isEmpty())
        assertEquals(8, HomeCard.entries.size)
        assertTrue(cards.shows(HomeCard.DailyMix))
        assertTrue(cards.shows(HomeCard.YourMix))
    }

    @Test
    fun with_hidesAndShowsOnlyThatCard() {
        val hidden = HomeCards().with(HomeCard.SmartMix, false)
        assertFalse(hidden.shows(HomeCard.SmartMix))
        assertTrue(hidden.shows(HomeCard.RecentlyAdded))
        assertEquals(setOf(HomeCard.SmartMix), hidden.hiddenCards)

        val back = hidden.with(HomeCard.SmartMix, true)
        assertTrue(back.shows(HomeCard.SmartMix))
        assertTrue(back.hiddenCards.isEmpty())
        assertEquals(hidden, HomeCards().with(HomeCard.SmartMix, false))
    }

    @Test
    fun encodeDecode_roundTrip() {
        val cards = HomeCards().with(HomeCard.SmartMix, false).with(HomeCard.RecentlyAdded, false)
        assertEquals("SmartMix,RecentlyAdded", encodeHomeCards(cards))
        assertEquals(cards, decodeHomeCards(encodeHomeCards(cards)))
        assertEquals("", encodeHomeCards(HomeCards()))
        assertEquals(HomeCards(), decodeHomeCards(""))
        assertEquals(HomeCards(), decodeHomeCards(null))
    }

    @Test
    fun decode_ignoresUnknownNames() {
        val cards = decodeHomeCards("SmartMix, Nope, ListeningStats")
        assertFalse(cards.shows(HomeCard.SmartMix))
        assertFalse(cards.shows(HomeCard.ListeningStats))
        assertTrue(cards.shows(HomeCard.RecentlyPlayed))
        assertEquals(2, cards.hiddenCards.size)
    }
}
