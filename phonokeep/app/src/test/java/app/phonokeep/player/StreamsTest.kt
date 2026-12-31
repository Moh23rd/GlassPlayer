package app.phonokeep.player

import app.phonokeep.player.data.readAtMost
import java.io.ByteArrayInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** Reading a byte cap from a stream, used for artwork and lyric files on every Android version. */
class StreamsTest {
    @Test
    fun readsWholeStreamWhenShorterThanCap() {
        val bytes = ByteArray(100) { it.toByte() }
        assertArrayEquals(bytes, ByteArrayInputStream(bytes).readAtMost(4096))
    }

    @Test
    fun readsExactlyTheCapWhenStreamIsLonger() {
        val bytes = ByteArray(10_000) { (it % 251).toByte() }
        val read = ByteArrayInputStream(bytes).readAtMost(4096)
        assertEquals(4096, read.size)
        assertArrayEquals(bytes.copyOfRange(0, 4096), read)
    }

    @Test
    fun readsLargeCapPastTheBufferSize() {
        val bytes = ByteArray(40_000) { (it % 241).toByte() }
        val read = ByteArrayInputStream(bytes).readAtMost(32_000)
        assertArrayEquals(bytes.copyOfRange(0, 32_000), read)
    }

    @Test
    fun emptyStreamGivesNoBytes() {
        assertEquals(0, ByteArrayInputStream(ByteArray(0)).readAtMost(4096).size)
    }

    @Test
    fun zeroCapGivesNoBytes() {
        assertEquals(0, ByteArrayInputStream(ByteArray(10)).readAtMost(0).size)
    }
}
