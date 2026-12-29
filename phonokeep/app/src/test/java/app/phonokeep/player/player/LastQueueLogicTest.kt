package app.phonokeep.player.player

import app.phonokeep.player.data.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Saving and restoring the last queue as text. */
class LastQueueLogicTest {

    private fun track(id: Long, title: String = "Song $id", artist: String = "Artist") = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = "Album",
        durationMs = 180_000L + id,
        dateAddedSec = 1_700_000_000L + id,
    )

    @Test
    fun snapshotFromQueueNeedsASong() {
        assertNull(snapshotFromQueue(QueueState(), 0L, RepeatMode.Off, false))
        assertNull(snapshotFromQueue(QueueState(items = listOf(track(1)), currentIndex = -1), 0L, RepeatMode.Off, false))
        val queue = QueueState(items = listOf(track(1)), currentIndex = 0)
        val snapshot = snapshotFromQueue(queue, positionMs = -50L, repeatMode = RepeatMode.All, circularQueue = true)
        assertNotNull(snapshot)
        assertEquals(0L, snapshot!!.positionMs)
        assertEquals(RepeatMode.All, snapshot.repeatMode)
        assertTrue(snapshot.circularQueue)
        assertFalse(snapshot.shuffled)
        assertNull(snapshot.originalOrder)
    }

    @Test
    fun snapshotKeepsShuffleAndOriginalOrderOnlyWhenShuffled() {
        val a = track(1)
        val b = track(2)
        val c = track(3)
        val shuffled = QueueState(items = listOf(b, a, c), currentIndex = 1, shuffled = true, originalOrder = listOf(a, b, c))
        val withShuffle = snapshotFromQueue(shuffled, 12_000L, RepeatMode.One, false)!!
        assertTrue(withShuffle.shuffled)
        assertEquals(listOf(a, b, c), withShuffle.originalOrder)

        val plain = QueueState(items = listOf(a, b), currentIndex = 0, shuffled = false, originalOrder = listOf(a, b))
        assertNull(snapshotFromQueue(plain, 0L, RepeatMode.Off, false)!!.originalOrder)
    }

    @Test
    fun textRoundTripKeepsEveryField() {
        val rich = Track(
            id = 42,
            uri = "content://media/external/audio/media/42",
            title = "Tabs\tand\nlines | pipes",
            artist = "Artist + 50% ünïcode",
            album = "Album, with commas",
            durationMs = 245_678L,
            dateAddedSec = 1_700_000_123L,
            bpm = 128.5,
            sizeBytes = 8_123_456L,
            fileModifiedSec = 1_700_000_999L,
            rgTrackGainDb = -6.25,
            rgAlbumGainDb = -5.5,
            rgTrackPeak = 0.98765,
            rgAlbumPeak = 0.91234,
            genre = "Ambient",
            folder = "Music/Album Name",
            trackNumber = 7,
            displayName = "07 - Song with spaces.flac",
        )
        val plain = track(7)
        val snapshot = QueueSnapshot(
            items = listOf(rich, plain),
            currentIndex = 1,
            positionMs = 61_000L,
            shuffled = false,
            repeatMode = RepeatMode.All,
            circularQueue = true,
        )
        val decoded = decodeQueueSnapshot(encodeQueueSnapshot(snapshot))
        assertNotNull(decoded)
        assertEquals(snapshot, decoded)
    }

    @Test
    fun oldSnapshotWithoutFileFactsStillDecodes() {
        // GPQ1 track lines stop after the ReplayGain fields: 15 values, no file name.
        val oldTrack = "T\t5\tcontent%3A%2F%2Fmedia%2Fexternal%2Faudio%2Fmedia%2F5\tOld+Songs\tArtist\tAlbum\t50000\t1700000005\t0.0\t1000\t1700000000\t\t\t\t"
        val text = "GPQ1\t0\t1234\t0\tOff\t0\t\n" + oldTrack
        val decoded = decodeQueueSnapshot(text)
        assertNotNull(decoded)
        val item = decoded!!.items.single()
        assertEquals("Old Songs", item.title)
        assertEquals(50_000L, item.durationMs)
        assertEquals("", item.displayName)
        assertEquals("", item.genre)
        assertEquals(0, item.trackNumber)
    }

    @Test
    fun roundTripKeepsShuffleOrderAndOriginalQueue() {
        val a = track(1)
        val b = track(2)
        val c = track(3)
        val snapshot = QueueSnapshot(
            items = listOf(c, a, b),
            currentIndex = 2,
            positionMs = 5_000L,
            shuffled = true,
            originalOrder = listOf(a, b, c),
            repeatMode = RepeatMode.One,
            circularQueue = false,
        )
        val decoded = decodeQueueSnapshot(encodeQueueSnapshot(snapshot))!!
        assertEquals(snapshot.items, decoded.items)
        assertEquals(2, decoded.currentIndex)
        assertEquals(5_000L, decoded.positionMs)
        assertTrue(decoded.shuffled)
        assertEquals(listOf(a, b, c), decoded.originalOrder)
        assertEquals(RepeatMode.One, decoded.repeatMode)
        assertFalse(decoded.circularQueue)

        val queue = queueFromSnapshot(decoded)
        assertEquals(listOf(c, a, b), queue.items)
        assertEquals(2, queue.currentIndex)
        assertTrue(queue.shuffled)
        assertEquals(listOf(a, b, c), queue.originalOrder)
        assertEquals(b, queue.current)
    }

    @Test
    fun emptySnapshotIsEmptyTextAndDecodesToNull() {
        val empty = QueueSnapshot(items = emptyList(), currentIndex = 0, positionMs = 0L)
        assertEquals("", encodeQueueSnapshot(empty))
        assertNull(decodeQueueSnapshot(null))
        assertNull(decodeQueueSnapshot(""))
        assertNull(decodeQueueSnapshot("   "))
    }

    @Test
    fun malformedTextIsRejected() {
        val good = encodeQueueSnapshot(
            QueueSnapshot(items = listOf(track(1)), currentIndex = 0, positionMs = 10L, repeatMode = RepeatMode.All),
        )
        val lines = good.split("\n")
        assertNull(decodeQueueSnapshot("GPQ9\t0\t10\t0\tOff\t0\t\n" + lines[1]))
        assertNull(decodeQueueSnapshot("GPQ1\tonly\tshort"))
        assertNull(decodeQueueSnapshot("GPQ1\tzero\t10\t0\tOff\t0\t\n" + lines[1]))
        assertNull(decodeQueueSnapshot("GPQ1\t0\tten\t0\tOff\t0\t\n" + lines[1]))
        assertNull(decodeQueueSnapshot("GPQ1\t0\t10\t0\tSideways\t0\t\n" + lines[1]))
        assertNull(decodeQueueSnapshot(lines[0]))
        assertNull(decodeQueueSnapshot(lines[0] + "\nT\tbroken"))
        assertNull(decodeQueueSnapshot(lines[0] + "\nX\t1\tcontent\tA\tB\tC\t0\t0\t0\t0\t0\t\t\t\t"))
    }

    @Test
    fun decodeClampsIndexAndPositionAndSkipsBadLines() {
        val good = encodeQueueSnapshot(QueueSnapshot(items = listOf(track(1), track(2)), currentIndex = 0, positionMs = 0L))
        val lines = good.split("\n")
        val text = "GPQ1\t99\t-25\t0\tOff\t0\t\n" + lines[1] + "\nT\tbroken\n" + lines[2] + "\ngarbage"
        val decoded = decodeQueueSnapshot(text)
        assertNotNull(decoded)
        assertEquals(2, decoded!!.items.size)
        assertEquals(1, decoded.currentIndex)
        assertEquals(0L, decoded.positionMs)
    }

    @Test
    fun originalOrderIgnoresIdsThatAreNoLongerInTheQueue() {
        val a = track(1)
        val b = track(2)
        val snapshot = QueueSnapshot(
            items = listOf(b, a),
            currentIndex = 0,
            positionMs = 0L,
            shuffled = true,
            originalOrder = listOf(a, b),
        )
        val lines = encodeQueueSnapshot(snapshot).split("\n")
        // Drop track 2's line: its id no longer exists in the queue, so the original order keeps only track 1.
        val withoutB = (listOf(lines[0]) + lines.drop(1).filter { !it.contains("media%2F2") }).joinToString("\n")
        val decoded = decodeQueueSnapshot(withoutB)!!
        assertEquals(1, decoded.items.size)
        assertEquals(listOf(a), decoded.originalOrder)
        assertEquals(0, decoded.currentIndex)
    }

    private fun fileTrack(
        id: Long,
        folder: String = "Music",
        name: String = "Song $id.mp3",
        title: String = "Song",
        artist: String = "Artist",
    ) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = "Album",
        durationMs = 180_000L,
        dateAddedSec = 1_700_000_000L + id,
        folder = folder,
        displayName = name,
    )

    @Test
    fun reconcileKeepsSongsThatStillExist() {
        val a = fileTrack(1, name = "a.mp3")
        val b = fileTrack(2, name = "b.mp3")
        val queue = QueueState(items = listOf(a, b), currentIndex = 1)
        val result = reconcileQueue(queue, listOf(a, b))
        assertFalse(result.changed)
        assertFalse(result.currentDropped)
        assertEquals(queue, result.queue)
    }

    @Test
    fun fileCopiedBackUnderANewIdTakesTheLibraryCopy() {
        val saved = fileTrack(100, name = "long.mp3", title = "Long Title", artist = "Band")
        val live = fileTrack(200, name = "long.mp3", title = "Long Title", artist = "Band")
        val other = fileTrack(1, name = "other.mp3")
        val queue = QueueState(items = listOf(other, saved), currentIndex = 1)
        val result = reconcileQueue(queue, listOf(other, live))
        assertTrue(result.changed)
        assertFalse(result.currentDropped)
        assertEquals(listOf(other, live), result.queue.items)
        assertEquals(1, result.queue.currentIndex)
        assertEquals("content://media/external/audio/media/200", result.queue.current!!.uri)
    }

    @Test
    fun songGoneFromTheLibraryLeavesTheQueueAndTheNextSongTakesOver() {
        val a = fileTrack(1, name = "a.mp3")
        val b = fileTrack(2, name = "b.mp3")
        val c = fileTrack(3, name = "c.mp3")
        val queue = QueueState(items = listOf(a, b, c), currentIndex = 1)
        val result = reconcileQueue(queue, listOf(a, c))
        assertTrue(result.changed)
        assertTrue(result.currentDropped)
        assertEquals(listOf(a, c), result.queue.items)
        assertEquals(1, result.queue.currentIndex)
        assertEquals(c, result.queue.current)
    }

    @Test
    fun goneCurrentSongAtTheEndTakesTheSongBeforeIt() {
        val a = fileTrack(1, name = "a.mp3")
        val b = fileTrack(2, name = "b.mp3")
        val queue = QueueState(items = listOf(a, b), currentIndex = 1)
        val result = reconcileQueue(queue, listOf(a))
        assertTrue(result.currentDropped)
        assertEquals(listOf(a), result.queue.items)
        assertEquals(0, result.queue.currentIndex)
    }

    @Test
    fun libraryWithNoSongLeftEmptiesTheQueue() {
        val queue = QueueState(items = listOf(fileTrack(1), fileTrack(2)), currentIndex = 0)
        val result = reconcileQueue(queue, listOf(fileTrack(9)))
        assertTrue(result.changed)
        assertTrue(result.currentDropped)
        assertTrue(result.queue.isEmpty)
        assertNull(result.queue.current)
    }

    @Test
    fun shuffledOriginalOrderFollowsTheLibrary() {
        val a = fileTrack(1, name = "a.mp3")
        val bSaved = fileTrack(2, name = "b.mp3")
        val cSaved = fileTrack(300, name = "c.mp3")
        val bLive = fileTrack(20, name = "b.mp3")
        val cLive = fileTrack(400, name = "c.mp3")
        val queue = QueueState(
            items = listOf(cSaved, a, bSaved),
            currentIndex = 0,
            shuffled = true,
            originalOrder = listOf(a, bSaved, cSaved),
        )
        val result = reconcileQueue(queue, listOf(a, bLive, cLive))
        assertFalse(result.currentDropped)
        assertTrue(result.queue.shuffled)
        assertEquals(listOf(cLive, a, bLive), result.queue.items)
        assertEquals(0, result.queue.currentIndex)
        assertEquals(listOf(a, bLive, cLive), result.queue.originalOrder)
    }

    @Test
    fun savedSongWithoutFileFactsThatIsGoneIsDropped() {
        // An old snapshot has no folder or file name, so the same file under a new id cannot be told apart.
        val saved = track(100)
        val live = fileTrack(200, folder = "Music", name = "Song 100.mp3")
        val result = reconcileQueue(QueueState(items = listOf(saved), currentIndex = 0), listOf(live))
        assertTrue(result.currentDropped)
        assertTrue(result.queue.isEmpty)
    }

    @Test
    fun sameFileNameInAnotherFolderDoesNotMatch() {
        val saved = fileTrack(100, folder = "Music/Album", name = "01.mp3")
        val elsewhere = fileTrack(200, folder = "Music/Other", name = "01.mp3")
        val result = reconcileQueue(QueueState(items = listOf(saved), currentIndex = 0), listOf(elsewhere))
        assertTrue(result.queue.isEmpty)
    }

    @Test
    fun duplicateFileNameTakesTheClosestMatch() {
        val saved = fileTrack(100, name = "01.mp3", title = "Right", artist = "Band")
        val wrong = fileTrack(201, name = "01.mp3", title = "Other", artist = "Band").copy(durationMs = 99_000L)
        val right = fileTrack(202, name = "01.mp3", title = "Right", artist = "Band")
        val result = reconcileQueue(QueueState(items = listOf(saved), currentIndex = 0), listOf(wrong, right))
        assertEquals(right, result.queue.current)
    }

    @Test
    fun reconcileTracksFollowsTheLibraryAndDropsMissingSongs() {
        val a = fileTrack(1, name = "a.mp3")
        val bSaved = fileTrack(2, name = "b.mp3")
        val bLive = fileTrack(20, name = "b.mp3")
        val gone = fileTrack(3, name = "c.mp3")
        assertEquals(listOf(a, bLive), reconcileTracksWithLibrary(listOf(a, bSaved, gone), listOf(a, bLive)))
        assertEquals(emptyList<Track>(), reconcileTracksWithLibrary(listOf(gone), listOf(a)))
        assertEquals(listOf(a), reconcileTracksWithLibrary(listOf(a), emptyList()))
    }

    @Test
    fun checkedSnapshotKeepsQueueAndPositionWhenSongsExist() {
        val a = fileTrack(1, name = "a.mp3")
        val b = fileTrack(2, name = "b.mp3")
        val snapshot = QueueSnapshot(items = listOf(a, b), currentIndex = 1, positionMs = 42_000L)
        val checked = checkSnapshotWithLibrary(snapshot, listOf(a, b), shuffled = false)
        assertEquals(listOf(a, b), checked.queue.items)
        assertEquals(1, checked.queue.currentIndex)
        assertEquals(42_000L, checked.positionMs)
        assertFalse(checked.queue.shuffled)
        assertNull(checked.queue.originalOrder)
    }

    @Test
    fun checkedSnapshotTakesTheLibraryCopyOfACopiedBackFileAndKeepsShuffle() {
        val a = fileTrack(1, name = "a.mp3")
        val bSaved = fileTrack(100, name = "b.mp3")
        val bLive = fileTrack(200, name = "b.mp3")
        val snapshot = QueueSnapshot(
            items = listOf(bSaved, a),
            currentIndex = 0,
            positionMs = 7_500L,
            shuffled = true,
            originalOrder = listOf(a, bSaved),
        )
        val checked = checkSnapshotWithLibrary(snapshot, listOf(a, bLive), shuffled = true)
        assertEquals(listOf(bLive, a), checked.queue.items)
        assertEquals(0, checked.queue.currentIndex)
        assertEquals(7_500L, checked.positionMs)
        assertTrue(checked.queue.shuffled)
        assertEquals(listOf(a, bLive), checked.queue.originalOrder)
    }

    @Test
    fun checkedSnapshotDropsTheGoneCurrentSongAndStartsTheNextAtZero() {
        val a = fileTrack(1, name = "a.mp3")
        val b = fileTrack(2, name = "b.mp3")
        val c = fileTrack(3, name = "c.mp3")
        val snapshot = QueueSnapshot(items = listOf(a, b, c), currentIndex = 1, positionMs = 30_000L)
        val checked = checkSnapshotWithLibrary(snapshot, listOf(a, c), shuffled = false)
        assertEquals(listOf(a, c), checked.queue.items)
        assertEquals(c, checked.queue.current)
        assertEquals(1, checked.queue.currentIndex)
        assertEquals(0L, checked.positionMs)
    }

    @Test
    fun checkedSnapshotWithNoSongLeftIsEmpty() {
        val snapshot = QueueSnapshot(
            items = listOf(fileTrack(1), fileTrack(2)),
            currentIndex = 0,
            positionMs = 5_000L,
        )
        val checked = checkSnapshotWithLibrary(snapshot, listOf(fileTrack(9)), shuffled = false)
        assertTrue(checked.queue.isEmpty)
        assertEquals(0L, checked.positionMs)
    }

    @Test
    fun checkedSnapshotWithAnEmptyLibraryKeepsTheSavedQueueAsItIs() {
        val a = fileTrack(100, name = "a.mp3")
        val b = fileTrack(200, name = "b.mp3")
        val snapshot = QueueSnapshot(items = listOf(a, b), currentIndex = 1, positionMs = 12_345L)
        val checked = checkSnapshotWithLibrary(snapshot, emptyList(), shuffled = false)
        assertEquals(listOf(a, b), checked.queue.items)
        assertEquals(1, checked.queue.currentIndex)
        assertEquals(12_345L, checked.positionMs)
    }

    @Test
    fun checkedSnapshotDropsShuffleWhenPersistentShuffleIsOff() {
        val a = fileTrack(1, name = "a.mp3")
        val b = fileTrack(2, name = "b.mp3")
        val snapshot = QueueSnapshot(
            items = listOf(b, a),
            currentIndex = 0,
            positionMs = 1_000L,
            shuffled = true,
            originalOrder = listOf(a, b),
        )
        val checked = checkSnapshotWithLibrary(snapshot, listOf(a, b), shuffled = false)
        assertEquals(listOf(b, a), checked.queue.items)
        assertFalse(checked.queue.shuffled)
        assertNull(checked.queue.originalOrder)
    }

    @Test
    fun checkedSnapshotResetsAPositionPastTheEndOfTheSong() {
        val a = fileTrack(1, name = "a.mp3")
        val snapshot = QueueSnapshot(items = listOf(a), currentIndex = 0, positionMs = 500_000L)
        val checked = checkSnapshotWithLibrary(snapshot, listOf(a), shuffled = false)
        assertEquals(0L, checked.positionMs)
    }
}
