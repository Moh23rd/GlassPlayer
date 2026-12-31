package app.phonokeep.player

import app.phonokeep.player.data.Track
import app.phonokeep.player.player.QueueState
import app.phonokeep.player.player.RepeatMode
import app.phonokeep.player.player.SongArrival
import app.phonokeep.player.player.SongSide
import app.phonokeep.player.player.SongSlidePart
import app.phonokeep.player.player.addToQueue
import app.phonokeep.player.player.effectiveRepeatMode
import app.phonokeep.player.player.miniPlayerLiftCommits
import app.phonokeep.player.player.moveSide
import app.phonokeep.player.player.moveTo
import app.phonokeep.player.player.nextIndex
import app.phonokeep.player.player.playNext
import app.phonokeep.player.player.previousIndex
import app.phonokeep.player.player.removeFromQueue
import app.phonokeep.player.player.reorderQueue
import app.phonokeep.player.player.songEntrance
import app.phonokeep.player.player.startQueue
import app.phonokeep.player.player.startShuffledQueue
import app.phonokeep.player.player.swipeCommits
import app.phonokeep.player.player.swipeForward
import app.phonokeep.player.player.swipeNeighbour
import app.phonokeep.player.player.withShuffle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QueueLogicTest {
    private fun track(id: Long) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = "Song $id",
        artist = "Artist $id",
        album = "Album",
        durationMs = 120_000L,
        dateAddedSec = id,
    )

    private val a = track(1)
    private val b = track(2)
    private val c = track(3)
    private val d = track(4)
    private val tracks = listOf(a, b, c)

    // --- startQueue / shuffle ----------------------------------------------

    @Test
    fun startQueue_emptyGivesEmptyState() {
        val state = startQueue(emptyList(), 0)
        assertTrue(state.isEmpty)
        assertNull(state.current)
        assertEquals(-1, state.currentIndex)
    }

    @Test
    fun startQueue_withoutShuffleKeepsOrderAndStart() {
        val state = startQueue(tracks, 1)
        assertEquals(tracks, state.items)
        assertEquals(1, state.currentIndex)
        assertEquals(b, state.current)
        assertFalse(state.shuffled)
    }

    @Test
    fun startQueue_clampsOutOfRangeStart() {
        assertEquals(2, startQueue(tracks, 99).currentIndex)
        assertEquals(0, startQueue(tracks, -5).currentIndex)
    }

    @Test
    fun startQueue_shufflePlaysChosenTrackFirstAndKeepsRemaining() {
        val state = startQueue(tracks, startIndex = 1, shuffle = true, random = Random(42))
        assertEquals(b, state.items.first())
        assertEquals(0, state.currentIndex)
        assertTrue(state.shuffled)
        assertEquals(tracks.toSet(), state.items.toSet())
        assertEquals(3, state.items.size)
        assertEquals(tracks, state.originalOrder)
    }

    @Test
    fun startShuffledQueue_isRepeatableWithASeed() {
        val first = startShuffledQueue(tracks, Random(7))
        val second = startShuffledQueue(tracks, Random(7))
        assertEquals(first.items, second.items)
        assertEquals(tracks.toSet(), first.items.toSet())
        assertTrue(first.shuffled)
    }

    // --- playNext / addToQueue ---------------------------------------------

    @Test
    fun playNext_insertsRightAfterCurrent() {
        val state = startQueue(tracks, 0)
        val updated = playNext(state, d)
        assertEquals(listOf(a, d, b, c), updated.items)
        assertEquals(0, updated.currentIndex)
        assertEquals(a, updated.current)
    }

    @Test
    fun playNext_fromLastTrackAppends() {
        val state = startQueue(tracks, 2)
        assertEquals(listOf(a, b, c, d), playNext(state, d).items)
    }

    @Test
    fun playNext_onEmptyQueueStartsTheTrack() {
        val updated = playNext(QueueState(), d)
        assertEquals(listOf(d), updated.items)
        assertEquals(0, updated.currentIndex)
    }

    @Test
    fun addToQueue_appendsAtTheEnd() {
        val state = startQueue(tracks, 1)
        val updated = addToQueue(state, d)
        assertEquals(listOf(a, b, c, d), updated.items)
        assertEquals(1, updated.currentIndex)
    }

    @Test
    fun addToQueue_onEmptyQueueStartsTheTrack() {
        val updated = addToQueue(QueueState(), d)
        assertEquals(listOf(d), updated.items)
        assertEquals(0, updated.currentIndex)
    }

    @Test
    fun addToQueue_listAppendsAllInOrderAndKeepsCurrent() {
        val state = startQueue(tracks, 1)
        val updated = addToQueue(state, listOf(d, a))
        assertEquals(listOf(a, b, c, d, a), updated.items)
        assertEquals(1, updated.currentIndex)

        // A shuffled queue also takes every track into its saved original order.
        val shuffled = state.copy(shuffled = true, originalOrder = tracks, items = listOf(b, a, c))
        assertEquals(listOf(a, b, c, d), addToQueue(shuffled, listOf(d)).originalOrder)

        val fromEmpty = addToQueue(QueueState(), listOf(d, a))
        assertEquals(listOf(d, a), fromEmpty.items)
        assertEquals(0, fromEmpty.currentIndex)
        assertEquals(state, addToQueue(state, emptyList()))
    }

    // --- removeFromQueue / moveTo ------------------------------------------

    @Test
    fun remove_beforeCurrentShiftsIndexBack() {
        val state = startQueue(tracks, 1)
        val updated = removeFromQueue(state, 0)
        assertEquals(listOf(b, c), updated.items)
        assertEquals(0, updated.currentIndex)
        assertEquals(b, updated.current)
    }

    @Test
    fun remove_currentMovesToNextTrack() {
        val state = startQueue(tracks, 1)
        val updated = removeFromQueue(state, 1)
        assertEquals(listOf(a, c), updated.items)
        assertEquals(1, updated.currentIndex)
        assertEquals(c, updated.current)
    }

    @Test
    fun remove_lastCurrentFallsBackToNewLast() {
        val state = startQueue(tracks, 2)
        val updated = removeFromQueue(state, 2)
        assertEquals(listOf(a, b), updated.items)
        assertEquals(1, updated.currentIndex)
        assertEquals(b, updated.current)
    }

    @Test
    fun remove_onlyTrackLeavesEmptyQueue() {
        val state = startQueue(tracks, 0).let { removeFromQueue(it, 1) }.let { removeFromQueue(it, 1) }
        val updated = removeFromQueue(state, 0)
        assertTrue(updated.isEmpty)
        assertEquals(-1, updated.currentIndex)
    }

    @Test
    fun remove_outOfRangeDoesNothing() {
        val state = startQueue(tracks, 0)
        assertEquals(state, removeFromQueue(state, 5))
        assertEquals(state, removeFromQueue(state, -1))
    }

    @Test
    fun moveTo_validIndexChangesCurrent() {
        val state = moveTo(startQueue(tracks, 0), 2)
        assertEquals(2, state.currentIndex)
        assertEquals(c, state.current)
    }

    @Test
    fun moveTo_invalidIndexDoesNothing() {
        val state = startQueue(tracks, 0)
        assertEquals(state, moveTo(state, 9))
    }

    // --- nextIndex ----------------------------------------------------------

    @Test
    fun next_movesForward() {
        assertEquals(1, nextIndex(startQueue(tracks, 0), RepeatMode.Off, auto = false))
        assertEquals(2, nextIndex(startQueue(tracks, 1), RepeatMode.All, auto = true))
    }

    @Test
    fun next_atLastTrackDependsOnRepeat() {
        val last = startQueue(tracks, 2)
        assertNull(nextIndex(last, RepeatMode.Off, auto = true))
        assertNull(nextIndex(last, RepeatMode.Off, auto = false))
        assertEquals(0, nextIndex(last, RepeatMode.All, auto = true))
        assertEquals(0, nextIndex(last, RepeatMode.All, auto = false))
    }

    @Test
    fun next_repeatOneRepeatsOnlyWhenTrackEndsByItself() {
        val state = startQueue(tracks, 0)
        assertEquals(0, nextIndex(state, RepeatMode.One, auto = true))
        assertEquals(1, nextIndex(state, RepeatMode.One, auto = false))
        // A manual next keeps the music going, so at the last track it wraps like Repeat All.
        assertEquals(0, nextIndex(startQueue(tracks, 2), RepeatMode.One, auto = false))
    }

    @Test
    fun next_emptyQueueHasNoNext() {
        assertNull(nextIndex(QueueState(), RepeatMode.All, auto = true))
        assertNull(nextIndex(QueueState(), RepeatMode.Off, auto = true, circular = true))
    }

    @Test
    fun next_circularQueueWrapsFromLastToFirstWithRepeatOff() {
        val last = startQueue(tracks, 2)
        assertEquals(0, nextIndex(last, RepeatMode.Off, auto = true, circular = true))
        assertEquals(0, nextIndex(last, RepeatMode.Off, auto = false, circular = true))
        assertEquals(1, nextIndex(startQueue(tracks, 0), RepeatMode.Off, auto = true, circular = true))
        assertEquals(2, nextIndex(startQueue(tracks, 1), RepeatMode.Off, auto = false, circular = true))
    }

    @Test
    fun next_circularQueueLeavesRepeatOneAndRepeatAllAlone() {
        val first = startQueue(tracks, 0)
        assertEquals(0, nextIndex(first, RepeatMode.One, auto = true, circular = true))
        assertEquals(1, nextIndex(first, RepeatMode.One, auto = false, circular = true))
        assertEquals(0, nextIndex(startQueue(tracks, 2), RepeatMode.All, auto = true, circular = true))
    }

    // --- previousIndex ------------------------------------------------------

    @Test
    fun previous_movesBack() {
        assertEquals(1, previousIndex(startQueue(tracks, 2), RepeatMode.Off))
        assertEquals(0, previousIndex(startQueue(tracks, 1), RepeatMode.Off))
    }

    @Test
    fun previous_atFirstTrackDependsOnRepeat() {
        val first = startQueue(tracks, 0)
        assertNull(previousIndex(first, RepeatMode.Off))
        assertEquals(2, previousIndex(first, RepeatMode.All))
        assertEquals(2, previousIndex(first, RepeatMode.One))
    }

    @Test
    fun previous_emptyQueueHasNoPrevious() {
        assertNull(previousIndex(QueueState(), RepeatMode.All))
        assertNull(previousIndex(QueueState(), RepeatMode.Off, circular = true))
    }

    @Test
    fun previous_circularQueueWrapsFromFirstToLastWithRepeatOff() {
        val first = startQueue(tracks, 0)
        assertEquals(2, previousIndex(first, RepeatMode.Off, circular = true))
        assertEquals(0, previousIndex(startQueue(tracks, 1), RepeatMode.Off, circular = true))
        assertEquals(2, previousIndex(first, RepeatMode.All, circular = true))
        assertEquals(2, previousIndex(first, RepeatMode.One, circular = true))
    }

    // --- swipeNeighbour -----------------------------------------------------

    @Test
    fun swipeNeighbour_givesTheNextAndPreviousSongs() {
        val middle = startQueue(tracks, 1)
        assertEquals(c, swipeNeighbour(middle, RepeatMode.Off, circular = false, forward = true))
        assertEquals(a, swipeNeighbour(middle, RepeatMode.Off, circular = false, forward = false))
        val first = startQueue(tracks, 0)
        assertEquals(b, swipeNeighbour(first, RepeatMode.Off, circular = false, forward = true))
        assertNull(swipeNeighbour(first, RepeatMode.Off, circular = false, forward = false))
    }

    @Test
    fun swipeNeighbour_followsRepeatAndCircularQueue() {
        val last = startQueue(tracks, 2)
        assertNull(swipeNeighbour(last, RepeatMode.Off, circular = false, forward = true))
        assertEquals(a, swipeNeighbour(last, RepeatMode.All, circular = false, forward = true))
        assertEquals(a, swipeNeighbour(last, RepeatMode.One, circular = false, forward = true))
        assertEquals(a, swipeNeighbour(last, RepeatMode.Off, circular = true, forward = true))
        val first = startQueue(tracks, 0)
        assertNull(swipeNeighbour(first, RepeatMode.Off, circular = false, forward = false))
        assertEquals(c, swipeNeighbour(first, RepeatMode.All, circular = false, forward = false))
        assertEquals(c, swipeNeighbour(first, RepeatMode.Off, circular = true, forward = false))
    }

    @Test
    fun swipeNeighbour_hasNothingForAQueueOfOneOrAnEmptyQueue() {
        val single = startQueue(listOf(a), 0)
        assertNull(swipeNeighbour(single, RepeatMode.All, circular = true, forward = true))
        assertNull(swipeNeighbour(single, RepeatMode.One, circular = true, forward = false))
        assertNull(swipeNeighbour(QueueState(), RepeatMode.All, circular = true, forward = true))
        assertNull(swipeNeighbour(QueueState(), RepeatMode.All, circular = true, forward = false))
    }

    @Test
    fun effectiveRepeatMode_raisesOffToAllOnlyWhenCircular() {
        assertEquals(RepeatMode.All, effectiveRepeatMode(RepeatMode.Off, circular = true))
        assertEquals(RepeatMode.All, effectiveRepeatMode(RepeatMode.All, circular = true))
        assertEquals(RepeatMode.One, effectiveRepeatMode(RepeatMode.One, circular = true))
        assertEquals(RepeatMode.Off, effectiveRepeatMode(RepeatMode.Off, circular = false))
        assertEquals(RepeatMode.All, effectiveRepeatMode(RepeatMode.All, circular = false))
        assertEquals(RepeatMode.One, effectiveRepeatMode(RepeatMode.One, circular = false))
    }

    // --- shuffle toggle -----------------------------------------------------

    @Test
    fun withShuffle_onKeepsPlayedTracksAndShufflesWhatIsAhead() {
        val state = moveTo(startQueue(tracks, 0), 1) // a played, b current, c ahead
        val four = addToQueue(state, d)             // a, b (current), c, d
        val shuffled = withShuffle(four, enabled = true, random = Random(11))
        assertTrue(shuffled.shuffled)
        assertEquals(listOf(a, b), shuffled.items.take(2))
        assertEquals(setOf(c, d), shuffled.items.drop(2).toSet())
        assertEquals(b, shuffled.current)
        assertEquals(four.items, shuffled.originalOrder)
    }

    @Test
    fun withShuffle_offRestoresOriginalOrderAndKeepsCurrentTrack() {
        val original = startQueue(listOf(a, b, c, d), 0)
        val shuffled = withShuffle(moveTo(original, 2), enabled = true, random = Random(3))
        val currentId = shuffled.current?.id
        val restored = withShuffle(shuffled, enabled = false)
        assertFalse(restored.shuffled)
        assertEquals(listOf(a, b, c, d), restored.items)
        assertEquals(currentId, restored.current?.id)
        assertNull(restored.originalOrder)
    }

    @Test
    fun withShuffle_sameValueIsANoOp() {
        val state = startQueue(tracks, 0)
        assertEquals(state, withShuffle(state, enabled = false))
    }

    @Test
    fun withShuffle_onEmptyQueueJustRecordsTheFlag() {
        val state = withShuffle(QueueState(), enabled = true)
        assertTrue(state.shuffled)
        assertTrue(state.isEmpty)
    }

    @Test
    fun withShuffle_keepsTracksAddedWhileShuffled() {
        val original = startQueue(tracks, 0)
        val shuffled = withShuffle(original, enabled = true, random = Random(5))
        val added = addToQueue(shuffled, d)
        val restored = withShuffle(added, enabled = false)
        assertEquals(tracks + d, restored.items)
        assertEquals(original.current?.id, restored.current?.id)
    }

    // --- RepeatMode ---------------------------------------------------------

    @Test
    fun repeatMode_cyclesOffAllOne() {
        assertEquals(RepeatMode.All, RepeatMode.Off.next())
        assertEquals(RepeatMode.One, RepeatMode.All.next())
        assertEquals(RepeatMode.Off, RepeatMode.One.next())
    }

    // --- drag to reorder -----------------------------------------------------

    @Test
    fun reorderQueue_movesTheTrackAndKeepsTheCurrentSong() {
        val list = (1L..5L).map(::track)
        val state = QueueState(items = list, currentIndex = 2) // 3 plays

        // A later row moved up past the current one: the current song stays current.
        val up = reorderQueue(state, from = 4, to = 1)
        assertEquals(listOf(1L, 5L, 2L, 3L, 4L), up.items.map { it.id })
        assertEquals(3L, up.current?.id)
        assertEquals(3, up.currentIndex)

        // The current row itself moved down.
        val down = reorderQueue(state, from = 2, to = 4)
        assertEquals(listOf(1L, 2L, 4L, 5L, 3L), down.items.map { it.id })
        assertEquals(3L, down.current?.id)
        assertEquals(4, down.currentIndex)

        // The first row dragged to the end.
        val end = reorderQueue(state, from = 0, to = 4)
        assertEquals(listOf(2L, 3L, 4L, 5L, 1L), end.items.map { it.id })
        assertEquals(3L, end.current?.id)
        assertEquals(1, end.currentIndex)

        // An earlier row moved to the top leaves the current index alone.
        val top = reorderQueue(QueueState(items = list, currentIndex = 3), from = 2, to = 0)
        assertEquals(listOf(3L, 1L, 2L, 4L, 5L), top.items.map { it.id })
        assertEquals(4L, top.current?.id)
        assertEquals(3, top.currentIndex)
    }

    @Test
    fun reorderQueue_ignoresMissingRows() {
        val state = QueueState(items = (1L..3L).map(::track), currentIndex = 1)
        assertEquals(state, reorderQueue(state, from = 1, to = 1))
        assertEquals(state, reorderQueue(state, from = -1, to = 2))
        assertEquals(state, reorderQueue(state, from = 0, to = 3))
    }

    @Test
    fun reorderQueue_keepsThePreShuffleOrderForShuffleOff() {
        val list = (1L..4L).map(::track)
        val shuffled = QueueState(items = listOf(list[2], list[0], list[3], list[1]), currentIndex = 0, shuffled = true, originalOrder = list)
        val moved = reorderQueue(shuffled, from = 3, to = 1)
        assertEquals(listOf(3L, 2L, 1L, 4L), moved.items.map { it.id })
        assertTrue(moved.shuffled)
        assertEquals(list, moved.originalOrder)
    }

    // --- swipe release -------------------------------------------------------

    @Test
    fun swipeForward_followsTheDragThenTheFlick() {
        assertTrue(swipeForward(distance = -10f, velocity = 0f))
        assertFalse(swipeForward(distance = 10f, velocity = 0f))
        assertTrue(swipeForward(distance = 0f, velocity = -50f))
        assertFalse(swipeForward(distance = 0f, velocity = 50f))
        assertFalse(swipeForward(distance = 0f, velocity = 0f))
    }

    @Test
    fun swipeCommits_pastTheDistanceOrWithAFlickTowardTheSide() {
        // A left drag past the commit point carries the next song in.
        assertTrue(swipeCommits(forward = true, distance = -120f, velocity = 0f, commitAt = 87f, flingAt = 480f))
        // A short, slow left drag springs back.
        assertFalse(swipeCommits(forward = true, distance = -30f, velocity = -100f, commitAt = 87f, flingAt = 480f))
        // A short, fast left flick carries the next song in.
        assertTrue(swipeCommits(forward = true, distance = -30f, velocity = -800f, commitAt = 87f, flingAt = 480f))
        // A short left pull let go with a fast flick back to the right springs back.
        assertFalse(swipeCommits(forward = true, distance = -30f, velocity = 800f, commitAt = 87f, flingAt = 480f))
        // The same on the previous side: a fast right flick carries it in, a flick back left does not.
        assertTrue(swipeCommits(forward = false, distance = 30f, velocity = 800f, commitAt = 87f, flingAt = 480f))
        assertFalse(swipeCommits(forward = false, distance = 30f, velocity = -800f, commitAt = 87f, flingAt = 480f))
    }

    @Test
    fun miniPlayerLiftCommits_pastTheDistanceOrWithAnUpwardFlick() {
        // A drag past the mark opens the player.
        assertTrue(miniPlayerLiftCommits(lift = 120f, velocityY = 0f, liftAt = 48f, flingAt = 700f))
        // A short, slow lift springs back.
        assertFalse(miniPlayerLiftCommits(lift = 20f, velocityY = -100f, liftAt = 48f, flingAt = 700f))
        // A short, fast upward flick opens the player.
        assertTrue(miniPlayerLiftCommits(lift = 20f, velocityY = -1200f, liftAt = 48f, flingAt = 700f))
        // A downward flick back does not count as an upward flick.
        assertFalse(miniPlayerLiftCommits(lift = 20f, velocityY = 1200f, liftAt = 48f, flingAt = 700f))
        // A lift past the mark opens even when the finger slows or flicks down at release.
        assertTrue(miniPlayerLiftCommits(lift = 60f, velocityY = 900f, liftAt = 48f, flingAt = 700f))
        // A lift right at the mark with no speed does not open.
        assertFalse(miniPlayerLiftCommits(lift = 48f, velocityY = 0f, liftAt = 48f, flingAt = 700f))
    }

    // --- slide-in sides ------------------------------------------------------

    @Test
    fun moveSide_followsAForwardOrBackStepAndItsWraps() {
        assertEquals(SongSide.Right, moveSide(0, 1, 3))
        assertEquals(SongSide.Right, moveSide(2, 0, 3)) // Next on the last song wraps to the first
        assertEquals(SongSide.Left, moveSide(2, 1, 3))
        assertEquals(SongSide.Left, moveSide(0, 2, 3)) // Previous on the first song wraps to the last
        assertEquals(SongSide.Right, moveSide(1, 3, 5)) // a jump down the queue follows the queue order
        assertEquals(SongSide.Left, moveSide(3, 1, 5)) // a jump up the queue follows the queue order
    }

    @Test
    fun moveSide_withTwoSongsFollowsTheQueueOrder() {
        assertEquals(SongSide.Right, moveSide(0, 1, 2))
        assertEquals(SongSide.Left, moveSide(1, 0, 2))
    }

    @Test
    fun songEntrance_slidesOnceOnEachPartFromTheSideOfTheArrival() {
        val arrival = SongArrival(trackId = 7L, side = SongSide.Right)
        assertEquals(1f, songEntrance(arrival, 7L, swipedIn = false, SongSlidePart.NowPlaying))
        assertEquals(0f, songEntrance(arrival, 7L, swipedIn = false, SongSlidePart.NowPlaying))
        assertEquals(1f, songEntrance(arrival, 7L, swipedIn = false, SongSlidePart.Pill))
        assertEquals(0f, songEntrance(arrival, 7L, swipedIn = false, SongSlidePart.Pill))
        assertEquals(-1f, songEntrance(SongArrival(trackId = 8L, side = SongSide.Left), 8L, swipedIn = false, SongSlidePart.Pill))
    }

    @Test
    fun songEntrance_ignoresOtherSongsAndNewQueues() {
        assertEquals(0f, songEntrance(null, 7L, swipedIn = false, SongSlidePart.NowPlaying))
        assertEquals(0f, songEntrance(SongArrival(trackId = 9L, side = SongSide.Right), 7L, swipedIn = false, SongSlidePart.NowPlaying))
        val newQueue = SongArrival(trackId = 7L, side = null)
        assertEquals(0f, songEntrance(newQueue, 7L, swipedIn = false, SongSlidePart.NowPlaying))
        assertEquals(0f, songEntrance(newQueue, 7L, swipedIn = false, SongSlidePart.Pill))
    }

    @Test
    fun songEntrance_aSwipeBringsTheSongInAndCountsAsShown() {
        val arrival = SongArrival(trackId = 7L, side = SongSide.Right)
        assertEquals(0f, songEntrance(arrival, 7L, swipedIn = true, SongSlidePart.NowPlaying))
        // Now Playing has shown this song; the pill still slides it in once.
        assertEquals(1f, songEntrance(arrival, 7L, swipedIn = false, SongSlidePart.Pill))
    }
}
