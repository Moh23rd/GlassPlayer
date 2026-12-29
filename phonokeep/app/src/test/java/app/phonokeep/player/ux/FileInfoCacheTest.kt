package app.phonokeep.player.ux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Tests for the file info cache behind FileInfoStore. A ConcurrentHashMap
 * refuses null values, so an unreadable file (a null result) used to throw a
 * NullPointerException on store and crash the app while Now Playing was open.
 */
class FileInfoCacheTest {

    @Test
    fun unreadableFile_isLoadedWithoutCrash() {
        val cache = FileInfoCache()
        val runs = AtomicInteger(0)

        val first = cache.ensure(7L) {
            runs.incrementAndGet()
            null
        }
        val second = cache.ensure(7L) {
            runs.incrementAndGet()
            null
        }

        assertTrue(first)
        assertFalse(second)
        assertEquals(1, runs.get())
        assertTrue(cache.isLoaded(7L))
        assertNull(cache.info(7L))
    }

    @Test
    fun readableFile_keepsItsInfo_andReadsOnlyOnce() {
        val cache = FileInfoCache()
        val info = AudioFileInfo(
            mime = "audio/flac",
            bitrateKbps = 850,
            sampleRateHz = 44100,
            bitDepth = 16,
            channels = 2,
            fileName = "gamma.flac",
            sizeBytes = 4096L,
        )

        assertTrue(cache.ensure(3L) { info })
        assertTrue(cache.isLoaded(3L))
        assertEquals(info, cache.info(3L))
        assertFalse(cache.ensure(3L) { error("must not read again") })
    }

    @Test
    fun failingRead_isTreatedAsUnreadable() {
        val cache = FileInfoCache()

        assertTrue(cache.ensure(5L) { throw IllegalStateException("MediaExtractor failed") })
        assertTrue(cache.isLoaded(5L))
        assertNull(cache.info(5L))
    }

    @Test
    fun concurrentEnsure_readsTheFileOnce() {
        val cache = FileInfoCache()
        val runs = AtomicInteger(0)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val worker = Thread {
            cache.ensure(9L) {
                runs.incrementAndGet()
                started.countDown()
                release.await(5, TimeUnit.SECONDS)
                AudioFileInfo(mime = "audio/mpeg", fileName = "alpha.mp3")
            }
        }
        worker.start()
        assertTrue(started.await(5, TimeUnit.SECONDS))

        // A second call while the first is still reading returns at once.
        assertFalse(cache.ensure(9L) { runs.incrementAndGet(); null })
        release.countDown()
        worker.join(5_000)

        assertEquals(1, runs.get())
        assertTrue(cache.isLoaded(9L))
        assertEquals("alpha.mp3", cache.info(9L)?.fileName)
    }

    @Test
    fun unreadableFile_canBeReadAgainWhenTheIdWasNeverLoaded() {
        val cache = FileInfoCache()
        assertNull(cache.info(11L))
        assertFalse(cache.isLoaded(11L))
        assertTrue(cache.ensure(11L) { AudioFileInfo(fileName = "beta.m4a") })
        assertEquals("beta.m4a", cache.info(11L)?.fileName)
    }
}
