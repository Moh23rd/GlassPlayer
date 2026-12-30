package app.phonokeep.player

import app.phonokeep.player.library.LIBRARY_REFRESH_DELAY_MS
import app.phonokeep.player.library.isAudioChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LibraryRefreshTest {
    private val newEmptyText = "Add audio files to your phone. New songs show up here on their own."

    // --- Which MediaStore notices mean the song list may have changed ----------

    @Test
    fun audioCollectionAndVolumeNotices_countAsSongChanges() {
        listOf(
            "content://media/external/audio/media",
            "content://media/external/audio/media/123",
            "content://media/external_primary/audio/media/123",
            "content://media/external/audio/media/123?foo=bar",
            "content://media/external/audio",
            "content://media/external",
            "content://media/external_primary",
            "content://media/1234-5678",
        ).forEach { uri -> assertTrue("$uri should count", isAudioChange(uri)) }
    }

    @Test
    fun pictureVideoAndDownloadNotices_areLeftOut() {
        listOf(
            "content://media/external/images/media/5",
            "content://media/external_primary/images/media/8",
            "content://media/external/video/media/7",
            "content://media/external/file/42",
            "content://media/external_primary/downloads/9",
        ).forEach { uri -> assertFalse("$uri should not count", isAudioChange(uri)) }
    }

    @Test
    fun missingAndUnfamiliarUris_countAsPossibleSongChanges() {
        assertTrue(isAudioChange(null))
        assertTrue(isAudioChange(""))
        assertTrue(isAudioChange("content://com.example.other/thing"))
    }

    // --- Wiring: watcher, debounce, queued reload and return from background ---

    @Test
    fun watcherAndAutoRefreshAreWiredIntoTheApp() {
        val watcher = sourceFile("library/LibraryWatcher.kt").readText()
        listOf(
            "class LibraryWatcher(context: Context, private val onSongsChanged: () -> Unit)",
            "override fun onChange(selfChange: Boolean, uri: Uri?)",
            "if (isAudioChange(uri?.toString())) onSongsChanged()",
            "val MEDIA_STORE_URI: Uri = Uri.parse(\"content://media\")",
            "registerContentObserver(MEDIA_STORE_URI, true, observer)",
            "unregisterContentObserver(observer)",
        ).forEach { line -> assertTrue("LibraryWatcher.kt should contain $line", watcher.contains(line)) }

        val app = sourceFile("ui/CodaApp.kt").readText()
        listOf(
            "val hasAudioAccess = controller.hasPermission",
            "DisposableEffect(onboardingDone, hasAudioAccess)",
            "val watcher = LibraryWatcher(context) { controller.refreshLibrarySoon() }",
            "watcher.start()",
            "watcher.stop()",
            "fun refreshLibrarySoon()",
            "refreshJob?.cancel()",
            "delay(LIBRARY_REFRESH_DELAY_MS)",
            "fun refreshLibrary()",
            "reloadQueued = true",
            "} while (reloadQueued)",
            "if (event == Lifecycle.Event.ON_STOP) wasStopped = true",
        ).forEach { line -> assertTrue("CodaApp.kt should contain $line", app.contains(line)) }
        assertTrue(
            "CodaApp.kt should refresh the library when the app returns from the background",
            app.contains(
                "} else if (wasStopped) {\n" +
                    "                        // Songs may have come or gone while the app was in the background.\n" +
                    "                        controller.refreshLibrarySoon()",
            ),
        )
        assertEquals(800L, LIBRARY_REFRESH_DELAY_MS)
    }

    // --- The empty library no longer tells the user to refresh by hand ---------

    @Test
    fun emptyStateDoesNotAskForARefreshTap() {
        val common = sourceFile("ui/CodaCommon.kt").readText()
        val map = sourceFile("ui/UiTextMap.kt").readText()
        val res = File("src/main/res").let { if (it.isDirectory) it else File("app/src/main/res") }
        val defaultStrings = File(res, "values/strings.xml").readText()
        assertTrue("CodaCommon.kt should show the new empty-state text", common.contains("\"$newEmptyText\""))
        assertTrue("UiTextMap.kt should map the new empty-state text", map.contains("\"$newEmptyText\" to R.string.ui_0012"))
        assertTrue("values/strings.xml should hold the new empty-state text", defaultStrings.contains(">$newEmptyText</string>"))
        assertFalse("CodaCommon.kt should not ask for a refresh tap", common.contains("then tap Refresh library"))
    }

    private fun sourceFile(relative: String): File {
        val direct = File("src/main/java/app/phonokeep/player/$relative")
        return if (direct.isFile) direct else File("app/src/main/java/app/phonokeep/player/$relative")
    }
}
