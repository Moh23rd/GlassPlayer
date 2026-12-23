package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.player.QueueState
import dev.moh23rd.glassplayer.player.ShuffleConfig
import dev.moh23rd.glassplayer.player.ShuffleRules
import dev.moh23rd.glassplayer.player.ShuffleScope
import dev.moh23rd.glassplayer.player.artistKey
import dev.moh23rd.glassplayer.player.decodeTrackIds
import dev.moh23rd.glassplayer.player.encodeTrackIds
import dev.moh23rd.glassplayer.player.moveTo
import dev.moh23rd.glassplayer.player.restoreOriginalOrder
import dev.moh23rd.glassplayer.player.shuffleAllQueue
import dev.moh23rd.glassplayer.player.shuffleScopeLabel
import dev.moh23rd.glassplayer.player.shuffleStartQueue
import dev.moh23rd.glassplayer.player.shuffledWithRules
import dev.moh23rd.glassplayer.player.startQueue
import dev.moh23rd.glassplayer.player.withShuffle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Unit tests for Segment 5 Shuffle 2.0: scope, rules, liked weight, saved ids and persistent state. */
class ShuffleLogicTest {

    private fun track(id: Long, artist: String = "Artist $id") = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = "Song $id",
        artist = artist,
        album = "Album",
        durationMs = 180_000L,
        dateAddedSec = id,
    )

    private fun artistList(tracks: List<Track>): List<String> = tracks.map { it.artist }

    private fun adjacentSameArtist(tracks: List<Track>): Int =
        tracks.zipWithNext().count { (first, second) -> artistKey(first) == artistKey(second) }

    // --- Config and labels -----------------------------------------------------

    @Test
    fun defaultShuffleConfigIsCurrentQueuePlainAndPersistent() {
        val config = ShuffleConfig()
        assertFalse(config.enabled)
        assertEquals(ShuffleScope.CurrentQueue, config.scope)
        assertEquals(ShuffleRules(favorLiked = false, spreadArtists = false), config.rules)
        assertTrue(config.persistent)
        // Copying keeps the other choices.
        val changed = config.copy(enabled = true, scope = ShuffleScope.WholeLibrary)
        assertTrue(changed.enabled)
        assertEquals(ShuffleScope.WholeLibrary, changed.scope)
        assertTrue(changed.persistent)
    }

    @Test
    fun scopeLabelsReadClearly() {
        assertEquals("Current queue", shuffleScopeLabel(ShuffleScope.CurrentQueue))
        assertEquals("Whole library", shuffleScopeLabel(ShuffleScope.WholeLibrary))
    }

    @Test
    fun artistKeyGroupsNamedArtistsAndIgnoresUnknownOnes() {
        assertEquals("daft punk", artistKey(track(1, "  Daft Punk ")))
        assertEquals("daft punk", artistKey(track(2, "Daft Punk")))
        assertNull(artistKey(track(3, "")))
        assertNull(artistKey(track(4, "   ")))
    }

    // --- shuffledWithRules -------------------------------------------------------

    @Test
    fun plainShuffleKeepsEverySongOnceAndRepeatsWithASeed() {
        val tracks = (1L..12L).map { track(it) }
        val first = shuffledWithRules(tracks, random = Random(5))
        val second = shuffledWithRules(tracks, random = Random(5))
        assertEquals(first, second)
        assertEquals(tracks.toSet(), first.toSet())
        assertEquals(tracks.size, first.size)
        assertNotEquals(tracks, first)
        assertNotEquals(first, shuffledWithRules(tracks, random = Random(6)))
    }

    @Test
    fun emptyAndSingleSongListsAreUnchanged() {
        assertEquals(emptyList<Track>(), shuffledWithRules(emptyList()))
        val one = listOf(track(1))
        assertEquals(one, shuffledWithRules(one, random = Random(1)))
    }

    @Test
    fun favorLikedOffIgnoresTheLikedList() {
        val tracks = (1L..10L).map { track(it) }
        val rules = ShuffleRules(favorLiked = false, spreadArtists = true)
        val plain = shuffledWithRules(tracks, likedIds = emptySet(), rules = rules, random = Random(21))
        val withLikes = shuffledWithRules(tracks, likedIds = setOf(2L, 5L, 9L), rules = rules, random = Random(21))
        assertEquals(plain, withLikes)
    }

    @Test
    fun unknownLikedIdsDoNotChangeTheShuffle() {
        val tracks = (1L..10L).map { track(it) }
        val rules = ShuffleRules(favorLiked = true)
        val none = shuffledWithRules(tracks, likedIds = emptySet(), rules = rules, random = Random(8))
        val missing = shuffledWithRules(tracks, likedIds = setOf(101L, 202L), rules = rules, random = Random(8))
        assertEquals(none, missing)
    }

    @Test
    fun favorLikedMovesLikedSongsEarlier() {
        val tracks = (1L..10L).map { track(it) }
        val liked = setOf(3L, 8L)
        val rules = ShuffleRules(favorLiked = true)
        var likedPositionSum = 0
        var otherPositionSum = 0
        var likedFirst = 0
        val seeds = 300
        for (seed in 0 until seeds) {
            val order = shuffledWithRules(tracks, likedIds = liked, rules = rules, random = Random(seed))
            assertEquals(tracks.toSet(), order.toSet())
            order.forEachIndexed { index, item ->
                if (item.id in liked) likedPositionSum += index else otherPositionSum += index
            }
            if (order.first().id in liked) likedFirst++
        }
        val likedAverage = likedPositionSum / (seeds * liked.size).toDouble()
        val otherAverage = otherPositionSum / (seeds * (tracks.size - liked.size)).toDouble()
        assertTrue(
            "liked average $likedAverage should be clearly before other average $otherAverage",
            likedAverage < otherAverage - 0.5,
        )
        // 2 of 10 songs are liked: chance alone gives 20% first place; the weight gives about 43%.
        assertTrue("liked songs came first $likedFirst of $seeds times", likedFirst > 90)
    }

    @Test
    fun favorLikedWithoutLikedSongsMatchesAPlainShuffle() {
        val tracks = (1L..10L).map { track(it) }
        val rules = ShuffleRules(favorLiked = true)
        val withRule = shuffledWithRules(tracks, likedIds = emptySet(), rules = rules, random = Random(33))
        val plain = shuffledWithRules(tracks, random = Random(33))
        assertEquals(plain, withRule)
    }

    @Test
    fun spreadArtistsNeverPutsTwoSongsByOneArtistSideBySide() {
        // Three A songs fit between two B songs and one C song.
        val tracks = listOf(
            track(1, "A"), track(2, "A"), track(3, "A"),
            track(4, "B"), track(5, "B"),
            track(6, "C"),
        )
        val rules = ShuffleRules(spreadArtists = true)
        for (seed in 0 until 100) {
            val order = shuffledWithRules(tracks, rules = rules, random = Random(seed))
            assertEquals(tracks.toSet(), order.toSet())
            assertEquals("seed $seed: ${artistList(order)}", 0, adjacentSameArtist(order))
        }
    }

    @Test
    fun spreadArtistsForcesTheOnlyOrderThatSeparatesTwoArtists() {
        // A, A, B can only avoid a repeat as A, B, A.
        val a1 = track(1, "A")
        val a2 = track(2, "A")
        val b = track(3, "B")
        val tracks = listOf(a1, a2, b)
        val rules = ShuffleRules(spreadArtists = true)
        for (seed in 0 until 50) {
            val order = shuffledWithRules(tracks, rules = rules, random = Random(seed))
            assertEquals("B", order[1].artist)
            assertEquals("A", order[0].artist)
            assertEquals("A", order[2].artist)
            assertEquals(setOf(a1, a2), setOf(order[0], order[2]))
        }
    }

    @Test
    fun spreadArtistsRepeatsOnlyWhenOneArtistIsLeft() {
        // Four A songs and one B song: the A songs sit together once B has played.
        val tracks = listOf(
            track(1, "A"), track(2, "A"), track(3, "A"), track(4, "A"),
            track(5, "B"),
        )
        val rules = ShuffleRules(spreadArtists = true)
        var sawARepeat = false
        for (seed in 0 until 50) {
            val order = shuffledWithRules(tracks, rules = rules, random = Random(seed))
            assertEquals(tracks.toSet(), order.toSet())
            val firstRepeat = (0 until order.size - 1).firstOrNull { order[it].artist == order[it + 1].artist }
            if (firstRepeat != null) {
                sawARepeat = true
                assertTrue("seed $seed: ${artistList(order)}", order.drop(firstRepeat + 1).all { it.artist == "A" })
                assertEquals("seed $seed: ${artistList(order)}", "B", order[firstRepeat - 1].artist)
            }
        }
        assertTrue(sawARepeat)
    }

    @Test
    fun spreadArtistsOffAllowsTwoSongsByOneArtistSideBySide() {
        val tracks = listOf(track(1, "A"), track(2, "A"), track(3, "B"))
        val rules = ShuffleRules(spreadArtists = false)
        var sawRepeat = false
        for (seed in 0 until 20) {
            if (adjacentSameArtist(shuffledWithRules(tracks, rules = rules, random = Random(seed))) > 0) {
                sawRepeat = true
            }
        }
        assertTrue(sawRepeat)
    }

    @Test
    fun blankArtistNamesNeverCountAsTheSameArtist() {
        // Two unknown artists and one B: all six orders stay possible.
        val tracks = listOf(track(1, ""), track(2, " "), track(3, "B"))
        val orders = (0 until 40).map { seed ->
            shuffledWithRules(tracks, rules = ShuffleRules(spreadArtists = true), random = Random(seed))
        }
        assertTrue(orders.all { it.toSet() == tracks.toSet() })
        assertTrue(orders.map { order -> order.map { it.id } }.distinct().size > 1)
    }

    @Test
    fun bothRulesTogetherKeepArtistSpacingAndFavorLikedSongs() {
        val tracks = listOf(
            track(1, "A"), track(2, "B"), track(3, "C"), track(4, "A"),
            track(5, "B"), track(6, "C"), track(7, "A"), track(8, "B"),
        )
        val liked = setOf(4L, 7L, 8L)
        val both = ShuffleRules(favorLiked = true, spreadArtists = true)
        val spreadOnly = ShuffleRules(favorLiked = false, spreadArtists = true)
        var likedWithFavor = 0
        var likedWithoutFavor = 0
        val seeds = 200
        for (seed in 0 until seeds) {
            val withFavor = shuffledWithRules(tracks, likedIds = liked, rules = both, random = Random(seed))
            assertEquals(tracks.toSet(), withFavor.toSet())
            assertEquals("seed $seed: ${artistList(withFavor)}", 0, adjacentSameArtist(withFavor))
            likedWithFavor += withFavor.withIndex().filter { it.value.id in liked }.sumOf { it.index }
            val withoutFavor = shuffledWithRules(tracks, likedIds = liked, rules = spreadOnly, random = Random(seed))
            likedWithoutFavor += withoutFavor.withIndex().filter { it.value.id in liked }.sumOf { it.index }
        }
        assertTrue(
            "liked position sum with favor $likedWithFavor should be lower than without $likedWithoutFavor",
            likedWithFavor < likedWithoutFavor,
        )
    }

    // --- withShuffle: scope and rules -------------------------------------------

    @Test
    fun shuffleOnCurrentQueueKeepsPlayedAndCurrentAndUsesTheRules() {
        val a = track(1, "X")
        val b = track(2, "Y")
        val x1 = track(3, "A")
        val x2 = track(4, "A")
        val y1 = track(5, "B")
        val y2 = track(6, "B")
        val state = moveTo(startQueue(listOf(a, b, x1, x2, y1, y2), 0), 1) // a played, b current
        val shuffled = withShuffle(
            state = state,
            enabled = true,
            random = Random(17),
            scope = ShuffleScope.CurrentQueue,
            rules = ShuffleRules(favorLiked = true, spreadArtists = true),
            likedIds = setOf(x1.id, x2.id),
        )
        assertTrue(shuffled.shuffled)
        assertEquals(listOf(a, b), shuffled.items.take(2))
        assertEquals(b, shuffled.current)
        assertEquals(setOf(x1, x2, y1, y2), shuffled.items.drop(2).toSet())
        assertEquals(state.items, shuffled.originalOrder)
        // Spread out artists works on the shuffled part: the two A and two B songs alternate.
        assertEquals(0, adjacentSameArtist(shuffled.items.drop(2)))
    }

    @Test
    fun shuffleOnWholeLibraryKeepsThePlayingSongThenAddsTheLibraryShuffled() {
        val a = track(1, "A")
        val b = track(2, "B")
        val c = track(3, "C")
        val d = track(4, "D")
        val e = track(5, "E")
        val state = moveTo(startQueue(listOf(a, b, c), 0), 1) // a played, b current, c ahead
        val library = listOf(a, b, c, d, e)
        val shuffled = withShuffle(
            state = state,
            enabled = true,
            random = Random(9),
            scope = ShuffleScope.WholeLibrary,
            library = library,
        )
        assertTrue(shuffled.shuffled)
        assertEquals(listOf(a, b), shuffled.items.take(2))
        assertEquals(b, shuffled.current)
        assertEquals(1, shuffled.currentIndex)
        assertEquals(5, shuffled.items.size)
        assertEquals(library.toSet(), shuffled.items.toSet())
        assertEquals(state.items, shuffled.originalOrder)
    }

    @Test
    fun shuffleOnWholeLibrarySkipsSongsAlreadyInTheKeptPart() {
        val a = track(1)
        val b = track(2)
        val c = track(3)
        val state = moveTo(startQueue(listOf(a, b, c), 0), 1)
        val shuffled = withShuffle(
            state = state,
            enabled = true,
            random = Random(4),
            scope = ShuffleScope.WholeLibrary,
            library = listOf(a, b, c),
        )
        assertEquals(listOf(a, b, c), shuffled.items)
        assertEquals(1, shuffled.currentIndex)
    }

    @Test
    fun shuffleOnWholeLibraryWithoutALibraryKeepsTheQueueSongs() {
        val tracks = (1L..4L).map { track(it) }
        val state = startQueue(tracks, 0)
        val wholeLibrary = withShuffle(state, enabled = true, random = Random(12), scope = ShuffleScope.WholeLibrary)
        val queueOnly = withShuffle(state, enabled = true, random = Random(12), scope = ShuffleScope.CurrentQueue)
        assertEquals(queueOnly, wholeLibrary)
    }

    @Test
    fun turningShuffleOffRestoresTheOriginalQueueOrderAndLeavesNewLibrarySongsAtTheEnd() {
        val a = track(1)
        val b = track(2)
        val c = track(3)
        val d = track(4)
        val e = track(5)
        val original = startQueue(listOf(a, b, c), 0)
        val shuffled = withShuffle(
            state = moveTo(original, 1),
            enabled = true,
            random = Random(6),
            scope = ShuffleScope.WholeLibrary,
            library = listOf(a, b, c, d, e),
        )
        val restored = withShuffle(shuffled, enabled = false)
        assertFalse(restored.shuffled)
        assertNull(restored.originalOrder)
        // The original queue comes back in its order; the library songs added by the shuffle follow.
        assertEquals(listOf(a, b, c), restored.items.take(3))
        assertEquals(setOf(d, e), restored.items.drop(3).toSet())
        assertEquals(b, restored.current)
    }

    @Test
    fun turningShuffleOffWithoutASavedOrderJustTurnsTheFlagOff() {
        val state = QueueState(items = listOf(track(1), track(2)), currentIndex = 1, shuffled = true)
        val restored = withShuffle(state, enabled = false)
        assertFalse(restored.shuffled)
        assertEquals(state.items, restored.items)
        assertEquals(1, restored.currentIndex)
    }

    @Test
    fun shuffleOnCurrentQueueWithFavorLikedMovesLikedUpcomingSongsEarlier() {
        val current = track(1, "Z")
        val liked = setOf(2L, 6L)
        val upcoming = (2L..9L).map { track(it) }
        val state = startQueue(listOf(current) + upcoming, 0)
        var likedSum = 0
        var otherSum = 0
        val seeds = 200
        for (seed in 0 until seeds) {
            val shuffled = withShuffle(
                state = state,
                enabled = true,
                random = Random(seed),
                rules = ShuffleRules(favorLiked = true),
                likedIds = liked,
            )
            assertEquals(current, shuffled.items.first())
            shuffled.items.drop(1).forEachIndexed { index, item ->
                if (item.id in liked) likedSum += index else otherSum += index
            }
        }
        val likedAverage = likedSum / (seeds * liked.size).toDouble()
        val otherAverage = otherSum / (seeds * (upcoming.size - liked.size)).toDouble()
        assertTrue("liked average $likedAverage other average $otherAverage", likedAverage < otherAverage - 0.5)
    }

    // --- shuffleStartQueue / shuffleAllQueue -------------------------------------

    @Test
    fun shuffleStartQueueKeepsTheChosenSongFirstAndShufflesTheRest() {
        val a = track(1)
        val b = track(2)
        val c = track(3)
        val d = track(4)
        val tracks = listOf(a, b, c, d)
        val state = shuffleStartQueue(tracks, startIndex = 2, random = Random(14))
        assertEquals(c, state.items.first())
        assertEquals(0, state.currentIndex)
        assertTrue(state.shuffled)
        assertEquals(setOf(a, b, d), state.items.drop(1).toSet())
        assertEquals(tracks, state.originalOrder)
    }

    @Test
    fun shuffleStartQueueWithWholeLibraryScopeAddsTheLibraryAfterTheChosenSong() {
        val a = track(1)
        val b = track(2)
        val c = track(3)
        val d = track(4)
        val e = track(5)
        val tracks = listOf(a, b, c)
        val library = listOf(a, b, c, d, e)
        val state = shuffleStartQueue(
            tracks = tracks,
            startIndex = 1,
            scope = ShuffleScope.WholeLibrary,
            library = library,
            random = Random(3),
        )
        assertEquals(b, state.items.first())
        assertEquals(5, state.items.size)
        assertEquals(library.toSet(), state.items.toSet())
        assertEquals(tracks, state.originalOrder)
    }

    @Test
    fun shuffleStartQueueOnEmptyIsShuffledAndEmpty() {
        val state = shuffleStartQueue(emptyList())
        assertTrue(state.shuffled)
        assertTrue(state.isEmpty)
    }

    @Test
    fun shuffleAllQueueShufflesEverythingAndStartsAtTheTop() {
        val tracks = (1L..6L).map { track(it) }
        val state = shuffleAllQueue(tracks, random = Random(19))
        assertTrue(state.shuffled)
        assertEquals(0, state.currentIndex)
        assertEquals(tracks.toSet(), state.items.toSet())
        assertEquals(tracks, state.originalOrder)
        // Repeatable with the same seed.
        assertEquals(state.items, shuffleAllQueue(tracks, random = Random(19)).items)
    }

    @Test
    fun shuffleAllQueueWithWholeLibraryScopeUsesTheWholeLibrary() {
        val tracks = (1L..3L).map { track(it) }
        val library = (1L..8L).map { track(it) }
        val state = shuffleAllQueue(tracks, scope = ShuffleScope.WholeLibrary, library = library, random = Random(2))
        assertEquals(library.toSet(), state.items.toSet())
        assertEquals(8, state.items.size)
        assertEquals(tracks, state.originalOrder)
    }

    @Test
    fun shuffleAllQueueUsesTheLikedRule() {
        val tracks = (1L..10L).map { track(it) }
        val liked = setOf(4L, 9L)
        var likedFirst = 0
        val seeds = 300
        for (seed in 0 until seeds) {
            val state = shuffleAllQueue(
                tracks = tracks,
                rules = ShuffleRules(favorLiked = true),
                likedIds = liked,
                random = Random(seed),
            )
            val firstId = state.current?.id ?: -1L
            if (firstId in liked) likedFirst++
        }
        assertTrue("liked songs started $likedFirst of $seeds shuffles", likedFirst > 90)
    }

    // --- Saved ids ---------------------------------------------------------------

    @Test
    fun trackIdsEncodeAndDecodeAsText() {
        assertEquals("3,1,2", encodeTrackIds(listOf(3L, 1L, 2L)))
        assertEquals(listOf(3L, 1L, 2L), decodeTrackIds("3,1,2"))
        assertEquals(listOf(7L, 8L), decodeTrackIds(" 7 , 8 "))
        assertEquals("", encodeTrackIds(emptyList()))
        assertEquals(emptyList<Long>(), decodeTrackIds(null))
        assertEquals(emptyList<Long>(), decodeTrackIds(""))
        assertEquals(emptyList<Long>(), decodeTrackIds("abc"))
        assertEquals(listOf(1L, 3L), decodeTrackIds("1, x, 3,,"))
    }

    @Test
    fun restoreOriginalOrderRebuildsTheSavedOrderFromQueueSongs() {
        val a = track(1)
        val b = track(2)
        val c = track(3)
        val d = track(4)
        val items = listOf(c, a, d, b)
        assertEquals(listOf(a, b, c, d), restoreOriginalOrder(items, listOf(1L, 2L, 3L, 4L)))
        assertEquals(listOf(a, b, c), restoreOriginalOrder(items, listOf(1L, 2L, 3L)))
        // Saved songs that are no longer in the queue are skipped.
        assertEquals(listOf(a, b), restoreOriginalOrder(items, listOf(1L, 99L, 2L)))
        assertNull(restoreOriginalOrder(items, listOf(98L, 99L)))
        assertNull(restoreOriginalOrder(items, emptyList()))
    }

    @Test
    fun savedOrderSurvivesEncodeAndDecodeRoundTrip() {
        val ids = listOf(5L, 2L, 9L, 1L)
        assertEquals(ids, decodeTrackIds(encodeTrackIds(ids)))
    }
}
