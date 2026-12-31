@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package app.phonokeep.player

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaBrowser
import androidx.media3.session.SessionToken
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import app.phonokeep.player.playback.BrowseIds
import app.phonokeep.player.playback.PlaybackService
import app.phonokeep.player.playlist.PlaylistStore
import app.phonokeep.player.settings.AppSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * The media library session on the real service, driven by a MediaBrowser the
 * way Android Auto, Android Automotive OS and voice assistants use it: browse
 * the tree (Artists, Albums, Playlists, Made For You), page through it, search,
 * and play a song and a whole album from the browse items.
 */
@RunWith(AndroidJUnit4::class)
class CarLibraryBrowseTest {
    @get:Rule
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var browser: MediaBrowser

    /** Runs [block] on the main thread: Media3 controllers belong to the application thread. */
    private fun <T> onMain(block: () -> T): T {
        val result = AtomicReference<T>()
        val failure = AtomicReference<Throwable>()
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            try {
                result.set(block())
            } catch (t: Throwable) {
                failure.set(t)
            }
        }
        failure.get()?.let { throw it }
        return result.get()
    }

    /** Starts [block] on the main thread and waits on this thread for its result. */
    private fun <T> await(block: () -> com.google.common.util.concurrent.ListenableFuture<T>): T =
        onMain(block).get(30, TimeUnit.SECONDS)

    @Before
    fun connect() {
        AppSettings.load(context)
        PlaylistStore.load(context)
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        browser = await { MediaBrowser.Builder(context, token).buildAsync() }
    }

    @After
    fun disconnect() {
        onMain {
            runCatching {
                browser.pause()
                browser.stop()
                browser.clearMediaItems()
            }
            browser.release()
        }
    }

    private fun childrenPage(parentId: String, page: Int, pageSize: Int): List<MediaItem> {
        val result = await { browser.getChildren(parentId, page, pageSize, null) }
        assertEquals("getChildren($parentId, page $page) failed with code ${result.resultCode}", LibraryResult.RESULT_SUCCESS, result.resultCode)
        return result.value.orEmpty()
    }

    private fun children(parentId: String): List<MediaItem> = childrenPage(parentId, 0, 200)

    private fun titles(items: List<MediaItem>): List<String> = items.map { it.mediaMetadata.title?.toString().orEmpty() }

    private fun waitUntil(what: String, timeoutMs: Long = 20_000, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (!onMain(condition)) {
            if (SystemClock.uptimeMillis() > deadline) throw AssertionError("Timed out waiting for $what")
            SystemClock.sleep(50)
        }
    }

    @Test
    fun browsesTheLibrarySearchesAndPlaysBrowsedItems() {
        val root = await { browser.getLibraryRoot(null) }
        assertEquals(LibraryResult.RESULT_SUCCESS, root.resultCode)
        val rootItem = root.value
        assertNotNull("The library root should exist", rootItem)
        assertEquals(BrowseIds.ROOT, rootItem!!.mediaId)

        // Four tabs, so a car shows all of them (Artists, Albums, Playlists and Made For You).
        val sections = children(BrowseIds.ROOT)
        assertEquals(
            listOf(BrowseIds.ARTISTS, BrowseIds.ALBUMS, BrowseIds.PLAYLISTS, BrowseIds.MIXES),
            sections.map { it.mediaId },
        )
        sections.forEach { assertTrue("${it.mediaId} should open", it.mediaMetadata.isBrowsable == true) }

        val artists = children(BrowseIds.ARTISTS)
        val artistSongs = children(artists.first().mediaId)
        assertTrue("An artist should list playable songs", artistSongs.isNotEmpty() && artistSongs.all { it.mediaMetadata.isPlayable == true })
        val albums = children(BrowseIds.ALBUMS)
        val albumSongs = children(albums.first().mediaId)
        assertTrue("An album should list playable songs", albumSongs.isNotEmpty() && albumSongs.all { it.mediaMetadata.isPlayable == true })

        // Media3 pages start at 0: the pages of two albums split the album list in order.
        if (albums.size >= 3) {
            val firstPage = childrenPage(BrowseIds.ALBUMS, 0, 2)
            val secondPage = childrenPage(BrowseIds.ALBUMS, 1, 2)
            assertEquals(titles(albums.take(2)), titles(firstPage))
            assertEquals(titles(albums.drop(2)), titles(secondPage))
            assertTrue("A page past the end is empty", childrenPage(BrowseIds.ALBUMS, 9, 2).isEmpty())
        }

        // A new playlist appears under Playlists with its songs in playlist order.
        val playlistSongs = albumSongs.take(2)
        val playlistIds = playlistSongs.map { BrowseIds.trackIdOf(it.mediaId)!! }
        val playlist = PlaylistStore.create(context, "Car Test", playlistIds)
        try {
            val entry = children(BrowseIds.PLAYLISTS).firstOrNull { it.mediaId == BrowseIds.playlist(playlist.id) }
            assertNotNull("The new playlist should be listed", entry)
            assertEquals("Car Test", entry!!.mediaMetadata.title.toString())
            assertEquals(titles(playlistSongs), titles(children(entry.mediaId)))
        } finally {
            PlaylistStore.delete(context, playlist.id)
        }

        val mixes = children(BrowseIds.MIXES)
        assertEquals("Made For You should list every personal mix", 7, mixes.size)
        assertTrue("A mix should list songs", children(mixes.first().mediaId).isNotEmpty())

        val search = await { browser.search("paper", null) }
        assertEquals(LibraryResult.RESULT_SUCCESS, search.resultCode)
        val found = await { browser.getSearchResult("paper", 0, 50, null) }
        assertEquals(LibraryResult.RESULT_SUCCESS, found.resultCode)
        assertTrue(
            "Search should find a song with Paper in its title",
            found.value.orEmpty().any { it.mediaMetadata.title.toString().contains("Paper", ignoreCase = true) },
        )

        // Tapping a song plays it.
        val first = albumSongs.first()
        val firstTitle = first.mediaMetadata.title.toString()
        onMain {
            browser.setMediaItem(first)
            browser.prepare()
            browser.play()
        }
        waitUntil("song $firstTitle to play") {
            browser.currentMediaItem?.mediaMetadata?.title?.toString() == firstTitle && browser.playbackState == Player.STATE_READY
        }
        onMain { browser.pause() }

        // Tapping an album plays its songs in order, starting with the first.
        val album = albums.first()
        val albumTitles = titles(albumSongs)
        onMain {
            browser.setMediaItem(album)
            browser.prepare()
            browser.play()
        }
        waitUntil("album ${album.mediaMetadata.title} to play") {
            browser.mediaItemCount == albumTitles.size &&
                browser.currentMediaItem?.mediaMetadata?.title?.toString() == albumTitles.first() &&
                browser.playbackState == Player.STATE_READY
        }
        onMain { browser.pause() }
    }
}
