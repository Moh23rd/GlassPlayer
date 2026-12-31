package app.phonokeep.player.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rules for saving and resuming the position of long tracks. */
class LongTrackLogicTest {

    private val minute = 60_000L
    private val longDuration = 20L * minute
    private val shortDuration = 3L * minute

    @Test
    fun onlyTracksOfFifteenMinutesOrMoreAreLong() {
        assertFalse(isLongTrack(0L))
        assertFalse(isLongTrack(-1L))
        assertFalse(isLongTrack(LONG_TRACK_MIN_MS - 1L))
        assertTrue(isLongTrack(LONG_TRACK_MIN_MS))
        assertTrue(isLongTrack(longDuration))
    }

    @Test
    fun resumePositionIsTheSavedPositionOfALongTrack() {
        val positions = mapOf(1L to 5L * minute, 2L to 5L * minute)
        assertEquals(5L * minute, resumePositionFor(positions, 1L, longDuration))
        // A short track, a long track with no saved position, and an unknown id start at zero.
        assertEquals(0L, resumePositionFor(positions, 2L, shortDuration))
        assertEquals(0L, resumePositionFor(positions, 3L, longDuration))
        assertEquals(0L, resumePositionFor(emptyMap(), 1L, longDuration))
    }

    @Test
    fun resumePositionIgnoresZeroAndPositionsAtOrNearTheEnd() {
        assertEquals(0L, resumePositionFor(mapOf(1L to 0L), 1L, longDuration))
        assertEquals(0L, resumePositionFor(mapOf(1L to longDuration), 1L, longDuration))
        assertEquals(0L, resumePositionFor(mapOf(1L to longDuration - LONG_TRACK_END_GAP_MS), 1L, longDuration))
        assertEquals(0L, resumePositionFor(mapOf(1L to longDuration + 50L), 1L, longDuration))
        assertEquals(
            longDuration - LONG_TRACK_END_GAP_MS - 1L,
            resumePositionFor(mapOf(1L to longDuration - LONG_TRACK_END_GAP_MS - 1L), 1L, longDuration),
        )
    }

    @Test
    fun withLongTrackPositionSavesAndUpdatesALongTrack() {
        val first = withLongTrackPosition(emptyMap(), 7L, 4L * minute, longDuration)
        assertEquals(mapOf(7L to 4L * minute), first)
        val moved = withLongTrackPosition(first, 7L, 6L * minute, longDuration)
        assertEquals(mapOf(7L to 6L * minute), moved)
        // Other saved tracks stay.
        val other = withLongTrackPosition(moved, 8L, minute, longDuration)
        assertEquals(mapOf(7L to 6L * minute, 8L to minute), other)
        // The same position and a short track change nothing, and give the same map back.
        assertSame(other, withLongTrackPosition(other, 7L, 6L * minute, longDuration))
        assertSame(other, withLongTrackPosition(other, 9L, minute, shortDuration))
    }

    @Test
    fun withLongTrackPositionClearsOnRestartAndNearTheEnd() {
        val saved = mapOf(7L to 6L * minute, 8L to minute)
        // Back to the start: forget the old place.
        val restarted = withLongTrackPosition(saved, 7L, 0L, longDuration)
        assertEquals(mapOf(8L to minute), restarted)
        // A position at or near the end counts as the track being over.
        assertEquals(mapOf(8L to minute), withLongTrackPosition(saved, 7L, longDuration, longDuration))
        assertEquals(
            mapOf(8L to minute),
            withLongTrackPosition(saved, 7L, longDuration - LONG_TRACK_END_GAP_MS, longDuration),
        )
        // Clearing an entry that is not there keeps the same map.
        val one = mapOf(8L to minute)
        assertSame(one, withLongTrackPosition(one, 7L, 0L, longDuration))
    }

    @Test
    fun sessionResumesALongTrackStartedFromTheTop() {
        val session = LongTrackSession(mapOf(7L to 5L * minute))
        assertEquals(5L * minute, session.started(7L, longDuration, 0L))
        assertEquals(LongTrackActive(7L, longDuration, 0L), session.active)
        // A few milliseconds into the start still count as the top.
        assertEquals(5L * minute, session.started(7L, longDuration, 250L))
        // A short track, or a long track without a saved place, does not resume.
        assertNull(session.started(9L, shortDuration, 0L))
        assertNull(session.started(8L, longDuration, 0L))
    }

    @Test
    fun sessionKeepsAnExplicitStartPosition() {
        val session = LongTrackSession(mapOf(7L to 5L * minute))
        assertNull(session.started(7L, longDuration, 6L * minute))
        assertEquals(LongTrackActive(7L, longDuration, 6L * minute), session.active)
        assertEquals(mapOf(7L to 5L * minute), session.positions)
    }

    @Test
    fun sessionResumesTheSameTrackAfterAQueueRebuild() {
        // Paused at 7:07 in a restored last queue, then the row is tapped in the
        // library: the queue is rebuilt and the same track starts from the top.
        val session = LongTrackSession(mapOf(7L to 5L * minute))
        session.focus(7L, longDuration, 2L * minute)
        session.tracked(427_083L)
        // What the keeper does for a rebuilt queue: save the old place, start from 0.
        session.left()
        assertEquals(427_083L, session.started(7L, longDuration, 0L))
        assertEquals(427_083L, session.positions[7L])
    }

    @Test
    fun sessionSeekToTopAndEndClearThePlaceAndOtherSeeksSaveIt() {
        val session = LongTrackSession()
        session.started(7L, longDuration, 0L)
        assertNull(session.positions[7L])
        session.moved(5L * minute)
        assertEquals(5L * minute, session.positions[7L])
        session.moved(0L) // The Previous button restarts the track.
        assertTrue(7L !in session.positions)
        session.moved(6L * minute)
        session.moved(longDuration) // The track reached its end.
        assertTrue(7L !in session.positions)
        session.moved(longDuration - LONG_TRACK_END_GAP_MS)
        assertTrue(7L !in session.positions)
    }

    @Test
    fun sessionSaveSkipsTheTopAndSavesTheTrackedPlace() {
        val session = LongTrackSession(mapOf(7L to 5L * minute))
        session.started(7L, longDuration, 0L)
        session.tracked(0L) // Still buffering: the saved place stays.
        session.save()
        assertEquals(5L * minute, session.positions[7L])
        session.tracked(5L * minute + 4_000L)
        session.save()
        assertEquals(5L * minute + 4_000L, session.positions[7L])
    }

    @Test
    fun sessionLeftSavesThePlaceAndEndClearsIt() {
        val session = LongTrackSession(mapOf(7L to 5L * minute, 8L to minute))
        session.focus(7L, longDuration, 6L * minute)
        session.left() // Left for another song.
        assertEquals(6L * minute, session.positions[7L])
        assertEquals(minute, session.positions[8L])
        session.focus(7L, longDuration, 7L * minute)
        session.left(ended = true) // Ended.
        assertTrue(7L !in session.positions)
        // A short track, and leaving at the top, change nothing.
        val short = LongTrackSession(mapOf(9L to minute))
        short.focus(9L, shortDuration, minute)
        short.left()
        assertEquals(mapOf(9L to minute), short.positions)
        val top = LongTrackSession(mapOf(7L to 5L * minute))
        top.focus(7L, longDuration, 0L)
        top.left()
        assertEquals(mapOf(7L to 5L * minute), top.positions)
    }

    @Test
    fun sessionEndedClearsThePlace() {
        val session = LongTrackSession()
        session.started(7L, longDuration, 0L)
        session.tracked(10L * minute)
        session.save()
        assertEquals(10L * minute, session.positions[7L])
        session.ended()
        assertTrue(7L !in session.positions)
        assertEquals(LongTrackActive(7L, longDuration, 0L), session.active)
    }

    @Test
    fun positionsRoundTripThroughText() {
        val positions = mapOf(12L to 1_234_567L, 3L to 90_000L)
        val text = encodeLongTrackPositions(positions)
        assertEquals("3|90000\n12|1234567", text)
        assertEquals(positions, decodeLongTrackPositions(text))
    }

    @Test
    fun emptyAndBadTextGivesAnEmptyMapOrSkipsBadLines() {
        assertEquals("", encodeLongTrackPositions(emptyMap()))
        assertEquals(emptyMap<Long, Long>(), decodeLongTrackPositions(null))
        assertEquals(emptyMap<Long, Long>(), decodeLongTrackPositions(""))
        assertEquals(emptyMap<Long, Long>(), decodeLongTrackPositions("   "))
        assertEquals(emptyMap<Long, Long>(), decodeLongTrackPositions("garbage\n1|2|3\n0|500\n1|0\n-5|100\nx|10\n4|-20"))
        assertEquals(
            mapOf(5L to 10_000L, 6L to 20_000L),
            decodeLongTrackPositions("5|10000\nbad\n6|20000\n5|10000"),
        )
    }
}
