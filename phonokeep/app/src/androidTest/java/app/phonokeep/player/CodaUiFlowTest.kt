package app.phonokeep.player

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.ArtistPhotoStore
import app.phonokeep.player.library.LibraryCache
import app.phonokeep.player.library.SortOrder
import app.phonokeep.player.library.sortTracks
import app.phonokeep.player.library.trackArtistLinks
import app.phonokeep.player.lyrics.ExternalLyricsStore
import app.phonokeep.player.lyrics.ImportedLyricsStore
import app.phonokeep.player.lyrics.LyricsDisplaySettings
import app.phonokeep.player.playback.PreviousButtonMode
import app.phonokeep.player.playlist.PlaylistStore
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.sleep.SleepTimerSession
import app.phonokeep.player.sleep.SleepTimerState
import app.phonokeep.player.stats.ListeningStats
import app.phonokeep.player.stats.StatsStore
import app.phonokeep.player.stats.formatListenTime
import app.phonokeep.player.stats.recordListen
import app.phonokeep.player.ui.theme.CodaThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Compose UI tests for the main flows, run on a device or emulator:
 *
 *     ./gradlew :app:connectedDebugAndroidTest
 *
 * They drive the real activity, stores and playback service. The tests match the
 * English labels, so the app language must be English. The theme and the test
 * playlists are put back as they were found; a test that plays music pauses it
 * at the end, and the played songs stay as the saved last queue.
 */
@RunWith(AndroidJUnit4::class)
class CodaUiFlowTest {

    @get:Rule(order = 0)
    val mediaPermission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun waitForTheTabBar() {
        // The activity shows its icon until the playback service has connected, then the tabs.
        waitFor(textIs("Explore") and hasClickAction())
    }

    @Test
    fun launchShowsTheThreeTabsAndTheHomePage() {
        rule.onNode(textIs("Home") and hasClickAction()).assertIsDisplayed()
        rule.onNode(textIs("Explore") and hasClickAction()).assertIsDisplayed()
        rule.onNode(textIs("Library") and hasClickAction()).assertIsDisplayed()
        // The Home tab is selected at launch: its page title "Home" is on screen too.
        rule.onAllNodesWithText("Home").assertCountEquals(2)
    }

    @Test
    fun tabsSwitchThePage() {
        rule.onNode(textIs("Explore") and hasClickAction()).performClick()
        rule.waitUntil(WAIT) { count("Songs, artists, albums, playlists") == 1 }

        rule.onNode(textIs("Library") and hasClickAction()).performClick()
        rule.waitUntil(WAIT) { count(onLibraryPage) == 1 }

        rule.onNode(textIs("Home") and hasClickAction()).performClick()
        rule.waitUntil(WAIT) { count(onLibraryPage) == 0 }
        rule.onAllNodesWithText("Home").assertCountEquals(2)
    }

    @Test
    fun nowPlayingOpensFromTheMiniPlayerAndClosesBySwipingDown() {
        // Playing music keeps the progress loop running, which keeps Compose busy
        // under the automatic test clock. Drive the frames by hand in this test.
        rule.mainClock.autoAdvance = false

        // Play the whole library from Library > Songs, so the mini player shows.
        pumpClick(textIs("Library") and hasClickAction())
        pumpWaitFor(onLibraryPage)
        pump(30) // let the page transition finish
        pumpClick(descIs("Songs"))
        pumpWaitFor(textIs("Play"))
        pump(30)
        pumpClick(textIs("Play"))

        // The mini player pill carries the click label "Open player".
        pumpWaitFor(opensThePlayer)
        pump(45) // the mini player slides in; tap it only when it rests
        pumpClick(opensThePlayer)

        // Now Playing is up with its labelled buttons and the pause button of the playing song.
        pumpWaitFor(descIs("Queue"))
        pumpWaitFor(descIs("Pause"))
        pump(40) // let the slide-in finish
        rule.onNodeWithContentDescription("Queue").assertIsDisplayed()
        rule.onNodeWithContentDescription("Lyrics").assertIsDisplayed()
        rule.onNodeWithContentDescription("Previous song").assertIsDisplayed()
        rule.onNodeWithContentDescription("Pause").assertIsDisplayed()
        rule.onNodeWithContentDescription("Next song").assertIsDisplayed()

        // Swipe down from the cover to close it.
        rule.onRoot().performTouchInput {
            swipeDown(startY = height * 0.30f, endY = height * 0.86f, durationMillis = 350)
        }
        pump(4)
        pumpWaitUntilGone(descIs("Queue"))

        // Pause from the mini player so the test leaves no music playing.
        pumpWaitFor(descIs("Pause"))
        pumpClick(descIs("Pause"))
        pumpWaitFor(descIs("Play"))
    }

    @Test
    fun backStepsFromLyricsToThePlayerBeforeClosing() {
        // Playing music keeps the progress loop running, which keeps Compose busy
        // under the automatic test clock. Drive the frames by hand in this test.
        rule.mainClock.autoAdvance = false

        pumpClick(textIs("Library") and hasClickAction())
        pumpWaitFor(onLibraryPage)
        pump(30)
        pumpClick(descIs("Songs"))
        pumpWaitFor(textIs("Play"))
        pump(30)
        pumpClick(textIs("Play"))
        pumpWaitFor(opensThePlayer)
        pump(45)
        pumpClick(opensThePlayer)
        pumpWaitFor(descIs("Lyrics"))
        pump(40)

        // The lyrics page has a Back button in place of Close player.
        pumpClick(descIs("Lyrics"))
        pumpWaitFor(descIs("Back"))
        pump(40)
        rule.onNodeWithContentDescription("Close player").assertDoesNotExist()

        // System Back returns to the player page first ...
        pressBack()
        pump(40)
        pumpWaitFor(descIs("Close player"))
        rule.onNodeWithContentDescription("Queue").assertIsDisplayed()

        // ... and the next Back closes the player.
        pressBack()
        pump(4)
        pumpWaitUntilGone(descIs("Close player"))

        // Pause from the mini player so the test leaves no music playing.
        pumpWaitFor(descIs("Pause"))
        pumpClick(descIs("Pause"))
        pumpWaitFor(descIs("Play"))
    }

    @Test
    fun lyricsSettingsSheetChangesTheLookAndDelaysAndRemembersThem() {
        // Playing music keeps the progress loop running: drive the frames by hand.
        rule.mainClock.autoAdvance = false
        // Remember what the test changes so the app goes back to how it was found.
        val savedDisplay = AppSettings.lyricsDisplayState
        val track = firstSongs(1).first()
        val savedSongDelay = AppSettings.lyricsSongDelay(track.id)
        ImportedLyricsStore.ensureLoaded(context)
        val savedLyrics = ImportedLyricsStore.textFor(track.id)
        val lrc = "[00:00.00]First test line\n[00:04.00]Second test line\n[00:08.00]Third test line\n"
        // The sheet rows are merged for screen readers; the switch sits at the right end.
        fun toggle(label: String) = textIs(label) and SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)
        fun toggleState(label: String): ToggleableState? = rule.onAllNodes(toggle(label)).fetchSemanticsNodes().firstOrNull()
            ?.config?.getOrNull(SemanticsProperties.ToggleableState)
        fun pumpTapSwitch(label: String) {
            pump()
            rule.onNode(toggle(label)).performTouchInput { click(Offset(right - 54.dp.toPx(), centerY)) }
            pump(4)
        }
        val slider = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)
        try {
            AppSettings.setLyricsDisplay(context, LyricsDisplaySettings())
            AppSettings.setLyricsSongDelay(context, track.id, 0)
            // The seeded library has no lyrics; the test gives the first song three synced lines.
            ImportedLyricsStore.save(context, track.id, lrc)
            pumpPlayLibrarySongs()
            pumpOpenThePlayer()
            pumpClick(descIs("Lyrics"))
            pump(40)
            pumpWaitFor(textIs("First test line"))

            // The gear in the lyrics header opens the sheet on the current values.
            pumpClick(descIs("Lyrics settings"))
            pumpWaitFor(textIs("Lyrics settings"))
            pumpWaitFor(textIs("Bold lyrics"))
            pump(20)
            rule.onNodeWithText("100%").assertIsDisplayed()
            assertEquals(ToggleableState.On, toggleState("Bold lyrics"))
            assertEquals(ToggleableState.Off, toggleState("Center lyrics"))
            assertEquals(ToggleableState.On, toggleState("Blurred backdrop"))
            assertEquals(ToggleableState.On, toggleState("Follow the song"))
            assertEquals(2, count(textIs("0.0 s")))
            assertEquals(0, count(textIs("Reset delays") and hasClickAction()))

            // Each switch saves at once.
            pumpTapSwitch("Bold lyrics")
            assertEquals(ToggleableState.Off, toggleState("Bold lyrics"))
            assertFalse(AppSettings.lyricsDisplayState.bold)
            pumpTapSwitch("Center lyrics")
            assertEquals(ToggleableState.On, toggleState("Center lyrics"))
            assertTrue(AppSettings.lyricsDisplayState.centered)
            pumpTapSwitch("Blurred backdrop")
            assertEquals(ToggleableState.Off, toggleState("Blurred backdrop"))
            assertFalse(AppSettings.lyricsDisplayState.backdropBlur)
            pumpTapSwitch("Follow the song")
            assertEquals(ToggleableState.Off, toggleState("Follow the song"))
            assertFalse(AppSettings.lyricsDisplayState.follow)

            // The text size slider goes to the top: 150%.
            pump()
            rule.onAllNodes(slider).onFirst().performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
            pump(4)
            pumpWaitFor(textIs("150%"))
            assertEquals(1.5f, AppSettings.lyricsDisplayState.textScale, 0.001f)

            // The delay buttons move the lyrics a tenth of a second per tap, earlier or later.
            pumpClick(descIs("Lyrics later"))
            pumpWaitFor(textIs("+0.1 s"))
            assertEquals(100, AppSettings.lyricsDisplayState.delayMs)
            pumpClick(descIs("Lyrics later"))
            pumpClick(descIs("Lyrics later"))
            pumpWaitFor(textIs("+0.3 s"))
            assertEquals(300, AppSettings.lyricsDisplayState.delayMs)
            pumpClick(descIs("This song earlier"))
            pumpWaitFor(textIs("-0.1 s"))
            assertEquals(-100, AppSettings.lyricsSongDelay(track.id))

            // With a delay set, Reset delays shows; one tap clears both rows.
            pumpClick(textIs("Reset delays") and hasClickAction())
            pumpWaitUntilGone(textIs("Reset delays") and hasClickAction())
            assertEquals(0, AppSettings.lyricsDisplayState.delayMs)
            assertEquals(0, AppSettings.lyricsSongDelay(track.id))
            assertEquals(2, count(textIs("0.0 s")))

            // Set both rows, close the sheet and reload the settings from storage.
            pumpClick(descIs("Lyrics earlier"))
            pumpClick(descIs("This song later"))
            pumpWaitFor(textIs("-0.1 s"))
            pumpWaitFor(textIs("+0.1 s"))
            pressBack()
            pump(40)
            pumpWaitUntilGone(textIs("Lyrics settings"))
            // Loading again reads the saved values back from storage.
            AppSettings.load(context)
            val after = AppSettings.lyricsDisplayState
            assertEquals(1.5f, after.textScale, 0.001f)
            assertFalse(after.bold)
            assertTrue(after.centered)
            assertFalse(after.backdropBlur)
            assertFalse(after.follow)
            assertEquals(-100, after.delayMs)
            assertEquals(100, AppSettings.lyricsSongDelay(track.id))

            // Opened again, the sheet shows the saved values and both delays; Reset clears them.
            pumpClick(descIs("Lyrics settings"))
            pumpWaitFor(textIs("Lyrics settings"))
            pump(25) // let the sheet finish sliding in before its rows are tapped
            pumpWaitFor(textIs("150%"))
            pumpWaitFor(textIs("Reset delays") and hasClickAction())
            pumpWaitFor(textIs("-0.1 s"))
            pumpWaitFor(textIs("+0.1 s"))
            assertEquals(ToggleableState.Off, toggleState("Bold lyrics"))
            assertEquals(ToggleableState.On, toggleState("Center lyrics"))
            assertEquals(ToggleableState.Off, toggleState("Blurred backdrop"))
            assertEquals(ToggleableState.Off, toggleState("Follow the song"))
            pumpClick(textIs("Reset delays") and hasClickAction())
            pumpWaitUntilGone(textIs("Reset delays") and hasClickAction())
            assertEquals(0, AppSettings.lyricsDisplayState.delayMs)
            assertEquals(0, AppSettings.lyricsSongDelay(track.id))
            pressBack()
            pump(40)
            pumpWaitUntilGone(textIs("Lyrics settings"))

            // Back to the player page, close the player and pause the mini player.
            pressBack()
            pump(40)
            pumpWaitFor(descIs("Close player"))
            pumpCloseThePlayer()
            pumpPauseFromThePill()
        } finally {
            AppSettings.setLyricsDisplay(context, savedDisplay)
            AppSettings.setLyricsSongDelay(context, track.id, savedSongDelay)
            if (savedLyrics == null) ImportedLyricsStore.remove(context, track.id) else ImportedLyricsStore.save(context, track.id, savedLyrics)
            rule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun wordAnimationSplitsTimedWordsAndTheSheetSwitchTurnsItOff() {
        // Playing music keeps the progress loop running: drive the frames by hand.
        rule.mainClock.autoAdvance = false
        val savedDisplay = AppSettings.lyricsDisplayState
        val track = firstSongs(1).first()
        ImportedLyricsStore.ensureLoaded(context)
        val savedLyrics = ImportedLyricsStore.textFor(track.id)
        val lrc = "[00:00.00] <00:00.00>Golden <00:00.40>lanterns <00:00.80>drift <00:01.10>softly <00:01.40>home\n" +
            "[00:08.00] <00:08.00>Silver <00:08.50>rivers <00:08.90>hum <00:09.20>along\n"
        // The switch sits at the right end of its merged row.
        fun toggle(label: String) = textIs(label) and SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)
        fun toggleState(label: String): ToggleableState? = rule.onAllNodes(toggle(label)).fetchSemanticsNodes().firstOrNull()
            ?.config?.getOrNull(SemanticsProperties.ToggleableState)
        fun pumpTapSwitch(label: String) {
            pump()
            rule.onNode(toggle(label)).performTouchInput { click(Offset(right - 54.dp.toPx(), centerY)) }
            pump(4)
        }
        try {
            AppSettings.setLyricsDisplay(context, LyricsDisplaySettings(wordAnimation = true))
            // The seeded library has no lyrics; the test gives the first song word-timed lines.
            ImportedLyricsStore.save(context, track.id, lrc)
            // Pause at once after starting, so the two-minute song never advances on a slow phone
            // or emulator while the sheet is opened and closed again.
            pumpPlayLibrarySongsPaused()
            pumpOpenThePlayer()
            pumpClick(descIs("Lyrics"))
            pump(40)

            // Word animation is on: the timed line shows as single word nodes.
            pumpWaitFor(textIs("Golden"))
            assertTrue(count(textIs("lanterns")) >= 1)
            assertEquals(0, count(textIs("Golden lanterns drift softly home")))

            // The sheet switch turns word animation off; the line reads as one text again.
            pumpClick(descIs("Lyrics settings"))
            pumpWaitFor(textIs("Lyrics settings"))
            pump(25) // let the sheet finish sliding in before its rows are tapped
            pumpWaitFor(textIs("Word animation"))
            assertEquals(ToggleableState.On, toggleState("Word animation"))
            pumpTapSwitch("Word animation")
            assertEquals(ToggleableState.Off, toggleState("Word animation"))
            assertFalse(AppSettings.lyricsDisplayState.wordAnimation)
            pressBack()
            pump(40)
            pumpWaitUntilGone(textIs("Lyrics settings"))
            pumpWaitFor(textIs("Golden lanterns drift softly home"))
            assertEquals(0, count(textIs("Golden")))

            // Opened again, the switch is off; turning it on splits the line into words again.
            pumpClick(descIs("Lyrics settings"))
            pumpWaitFor(textIs("Lyrics settings"))
            pump(25)
            pumpWaitFor(textIs("Word animation"))
            assertEquals(ToggleableState.Off, toggleState("Word animation"))
            pumpTapSwitch("Word animation")
            assertEquals(ToggleableState.On, toggleState("Word animation"))
            assertTrue(AppSettings.lyricsDisplayState.wordAnimation)
            pressBack()
            pump(40)
            pumpWaitUntilGone(textIs("Lyrics settings"))
            pumpWaitFor(textIs("Golden"))
            assertEquals(0, count(textIs("Golden lanterns drift softly home")))

            // Back to the player page and close the player; the pill stays paused.
            pressBack()
            pump(40)
            pumpWaitFor(descIs("Close player"))
            pumpCloseThePlayer()
            pumpWaitFor(descIs("Play"))
        } finally {
            AppSettings.setLyricsDisplay(context, savedDisplay)
            if (savedLyrics == null) ImportedLyricsStore.remove(context, track.id) else ImportedLyricsStore.save(context, track.id, savedLyrics)
            rule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun lyricsGlideBackToTheActiveLineAfterAHandScroll() {
        // The song is paused, so the lines stay on the first line while the real clock runs.
        val track = firstSongs(1).first()
        ImportedLyricsStore.ensureLoaded(context)
        val savedLyrics = ImportedLyricsStore.textFor(track.id)
        // Fourteen plain lines, six seconds apart, so the list scrolls far past the lines in view.
        val lrc = (1..14).joinToString("\n") { i -> "[00:%02d.00]Line %02d of the quiet song".format((i - 1) * 6, i) }
        val firstLine = textIs("Line 01 of the quiet song")
        fun lineTop(): Float = rule.onNode(firstLine).fetchSemanticsNode().positionInRoot.y
        try {
            ImportedLyricsStore.save(context, track.id, lrc)
            pumpPlayLibrarySongsPaused()
            pumpOpenThePlayer()
            pumpClick(descIs("Lyrics"))
            pump(40)
            pumpWaitFor(firstLine)
            pump(60) // let the follow come to rest on the line being sung
            val firstTop = lineTop()

            // Scroll the lines up by hand, well past the lines in view.
            rule.onRoot().performTouchInput {
                swipe(start = Offset(width * 0.5f, height * 0.62f), end = Offset(width * 0.5f, height * 0.18f), durationMillis = 500)
            }
            rule.waitUntil(2000) { count(firstLine) == 0 }

            // While the reader reads, the list stays where the hand left it.
            Thread.sleep(1200)
            assertEquals("The lines should stay where the hand left them while the reader reads", 0, count(firstLine))

            // After the pause the list glides back to the line being sung.
            rule.waitUntil(5000) { count(firstLine) > 0 }
            Thread.sleep(800) // let the glide come to rest
            assertEquals("The lines should glide back to the line being sung", firstTop, lineTop(), 4f)

            // Back to the player page and close the player; the pill stays paused.
            pressBack()
            pump(40)
            pumpWaitFor(descIs("Close player"))
            pumpCloseThePlayer()
            pumpWaitFor(descIs("Play"))
        } finally {
            if (savedLyrics == null) ImportedLyricsStore.remove(context, track.id) else ImportedLyricsStore.save(context, track.id, savedLyrics)
        }
    }

    @Test
    fun lyricsEditorEditsShiftsSearchesSavesAndResetsLyrics() {
        // Playing music keeps the progress loop running: drive the frames by hand.
        rule.mainClock.autoAdvance = false
        val track = firstSongs(1).first()
        ImportedLyricsStore.ensureLoaded(context)
        val savedLyrics = ImportedLyricsStore.textFor(track.id)
        val savedFolder = AppSettings.lrcFolderUriState
        val lrc = "[00:00.00]Old line one\n[00:04.00]Old line two\n"
        val fresh = "[00:00.00]Fresh new line\n[00:03.00]Second fresh line"
        // The Lyrics page header's More options button sits next to the settings gear.
        val lyricsMore = descIs("More options") and hasAnySibling(descIs("Lyrics settings"))
        fun pumpOpenEditor() {
            pumpClick(lyricsMore)
            pumpWaitFor(textIs("Edit lyrics") and hasClickAction())
            pump(20)
            pumpClick(textIs("Edit lyrics") and hasClickAction())
            pumpWaitFor(textIs("Sync offset"))
            pump(20)
        }
        try {
            AppSettings.setLrcFolderUri(context, "")
            ImportedLyricsStore.save(context, track.id, lrc)
            pumpPlayLibrarySongs()
            pumpOpenThePlayer()
            pumpClick(descIs("Lyrics"))
            pump(40)
            pumpWaitFor(textIs("Old line one"))

            // More options -> Edit lyrics opens the editor on the song's synced lines.
            pumpOpenEditor()
            pumpWaitFor(textIs("Import lyrics file") and hasClickAction())
            pumpWaitFor(textIs("Reset imported lyrics") and hasClickAction())
            pumpWaitFor(textIs("Save") and hasClickAction())
            assertEquals(1, count(textIs("0 s")))

            // The offset buttons shift every time by half a second and show the offset.
            pumpClick(textIs("+0.5 s") and hasClickAction())
            pump(4)
            assertEquals(2, count(textIs("+0.5 s")))
            pumpClick(textIs("−0.5 s") and hasClickAction())
            pump(4)
            assertEquals(1, count(textIs("0 s")))

            // Search finds matching lines and says when nothing matches.
            assertEquals(1, count(textIs("Old line two")))
            rule.onNode(hintIs("Search in lyrics") and hasSetTextAction()).performTextInput("zzz")
            pump(4)
            pumpWaitFor(textIs("No matching lines"))
            rule.onNode(hintIs("Search in lyrics") and hasSetTextAction()).performTextReplacement("two")
            pump(4)
            pumpWaitFor(textIs("Old line two"))
            // The match row joins the lyric line shown on the page behind the sheet.
            assertEquals(2, count(textIs("Old line two")))

            // Replacing the text resets the offset, and Save keeps it as this song's lyrics.
            rule.onNode(hintIs("Lyrics text") and hasSetTextAction()).performTextReplacement(fresh)
            pump(4)
            assertEquals(1, count(textIs("0 s")))
            pumpClick(textIs("Save") and hasClickAction())
            pump(30)
            pumpWaitUntilGone(textIs("Sync offset"))
            assertEquals(fresh, ImportedLyricsStore.textFor(track.id))
            pumpWaitFor(textIs("Fresh new line"))

            // Opened again, Reset imported lyrics brings back the empty state.
            pumpOpenEditor()
            pumpWaitFor(textIs("Reset imported lyrics") and hasClickAction())
            pumpClick(textIs("Reset imported lyrics") and hasClickAction())
            pumpWaitFor(textIs("Imported lyrics removed"))
            assertNull(ImportedLyricsStore.textFor(track.id))
            pressBack()
            pump(40)
            pumpWaitUntilGone(textIs("Sync offset"))
            pumpWaitFor(textIs("No lyrics for this song"))
            pumpWaitFor(textIs("Import lyrics file") and hasClickAction())
            pumpWaitFor(textIs("Search lyrics folder"))
            assertEquals(0, count(textIs("Search lyrics folder") and hasClickAction()))
            pumpWaitFor(textIs("Choose a lyrics folder in Settings, then search it here."))

            // Back to the player page, close the player and pause the mini player.
            pressBack()
            pump(40)
            pumpWaitFor(descIs("Close player"))
            pumpCloseThePlayer()
            pumpPauseFromThePill()
        } finally {
            AppSettings.setLrcFolderUri(context, savedFolder)
            if (savedLyrics == null) ImportedLyricsStore.remove(context, track.id) else ImportedLyricsStore.save(context, track.id, savedLyrics)
            rule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun lyricsPageShowsFileTranslationsWithALanguageSwitchAndCopiesTheLyrics() {
        // Playing music keeps the progress loop running: drive the frames by hand.
        rule.mainClock.autoAdvance = false
        val savedDisplay = AppSettings.lyricsDisplayState
        val savedFolder = AppSettings.lrcFolderUriState
        val track = firstSongs(1).first()
        ImportedLyricsStore.ensureLoaded(context)
        val savedLyrics = ImportedLyricsStore.textFor(track.id)
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" xml:lang="en"><body><div>
            <p begin="00:00.000" end="00:04.000">Night falls<span ttm:role="x-translation" xml:lang="fr">La nuit tombe</span><span ttm:role="x-translation" xml:lang="de">Die Nacht fällt</span></p>
            <p begin="00:10.000" end="00:14.000">Stars appear<span ttm:role="x-translation" xml:lang="fr">Les étoiles brillent</span><span ttm:role="x-translation" xml:lang="de">Sterne erscheinen</span></p>
            </div></body></tt>
        """.trimIndent()
        val lyricsMore = descIs("More options") and hasAnySibling(descIs("Lyrics settings"))
        try {
            AppSettings.setLrcFolderUri(context, "")
            AppSettings.setLyricsDisplay(context, LyricsDisplaySettings(wordAnimation = false))
            ImportedLyricsStore.save(context, track.id, ttml)
            pumpPlayLibrarySongs()
            pumpOpenThePlayer()
            pumpClick(descIs("Lyrics"))
            pump(40)

            // The file holds French and German translations: the lines show in French first,
            // with a chip for each language under the header.
            pumpWaitFor(textIs("Night falls"))
            pumpWaitFor(textIs("La nuit tombe"))
            assertEquals(0, count(textIs("Die Nacht fällt")))
            pumpWaitFor(textIs("French") and hasClickAction())
            pumpWaitFor(textIs("German") and hasClickAction())

            // The German chip switches the translation lines under the same original lines.
            pumpClick(textIs("German") and hasClickAction())
            pump(60)
            pumpWaitFor(textIs("Die Nacht fällt"))
            assertEquals(0, count(textIs("La nuit tombe")))
            assertEquals(1, count(textIs("Night falls")))

            // More options -> Copy lyrics closes the sheet and copies the whole lyrics text.
            pumpClick(lyricsMore)
            pumpWaitFor(textIs("Copy lyrics") and hasClickAction())
            pump(20)
            pumpClick(textIs("Copy lyrics") and hasClickAction())
            pump(40)
            pumpWaitUntilGone(textIs("Copy lyrics"))
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            assertEquals("Night falls\nStars appear", clipboard.primaryClip?.getItemAt(0)?.text?.toString())

            // Back to the player page, close the player and pause the mini player.
            pressBack()
            pump(40)
            pumpWaitFor(descIs("Close player"))
            pumpCloseThePlayer()
            pumpPauseFromThePill()
        } finally {
            AppSettings.setLrcFolderUri(context, savedFolder)
            AppSettings.setLyricsDisplay(context, savedDisplay)
            if (savedLyrics == null) ImportedLyricsStore.remove(context, track.id) else ImportedLyricsStore.save(context, track.id, savedLyrics)
            rule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun lyricsSearchFindsWordsInLyricsAndOpensTheLyricsPage() {
        // Playing music keeps the progress loop running: drive the frames by hand.
        rule.mainClock.autoAdvance = false
        val savedDisplay = AppSettings.lyricsDisplayState
        val savedFolder = AppSettings.lrcFolderUriState
        val savedHistory = AppSettings.searchHistoryState.toList()
        val track = firstSongs(2).first()
        ImportedLyricsStore.ensureLoaded(context)
        val savedLyrics = ImportedLyricsStore.textFor(track.id)
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" xml:lang="en"><body><div>
            <p begin="00:00.000" end="00:04.000">Crimson zephyr drifts<span ttm:role="x-translation" xml:lang="fr">Zéphyr pourpre</span></p>
            <p begin="00:10.000" end="00:14.000">Quiet evening falls</p>
            </div></body></tt>
        """.trimIndent()
        try {
            AppSettings.setLrcFolderUri(context, "")
            AppSettings.setLyricsDisplay(context, LyricsDisplaySettings(wordAnimation = false))
            ImportedLyricsStore.save(context, track.id, ttml)
            pump(2)
            pumpClick(textIs("Explore") and hasClickAction())
            pump(30)
            pumpWaitFor(opensSearch)
            pumpClick(opensSearch)
            pump(40)
            val search = hintIs("Search") and hasSetTextAction()
            pumpWaitFor(search)
            rule.onNode(search).performTextInput("zephyr")
            pump(10)

            // Song search finds no title with that word ...
            pumpWaitFor(textIs("No results for \u201Czephyr\u201D"))

            // ... the Lyrics switch reads every song's lyrics and lists the line that holds it.
            pumpWaitFor(textIs("Lyrics") and hasClickAction())
            pumpClick(textIs("Lyrics") and hasClickAction())
            pump(10)
            pumpWaitFor(textIs("Crimson zephyr drifts"))

            // A tap on the hit plays the song and opens the player on its Lyrics page, with
            // the translation from the file under the matched line.
            pumpClick(textIs("Crimson zephyr drifts"))
            pump(40)
            pumpWaitFor(descIs("Lyrics settings"))
            pumpWaitFor(textIs("Zéphyr pourpre"))
            // The hit in the search page behind the player also holds the matched line.
            assertTrue(count(textIs("Crimson zephyr drifts")) >= 1)

            // Back to the player page. The search page stays open behind the player (it has
            // no mini player pill), so pause on the player page, then close the player.
            pressBack()
            pump(40)
            pumpWaitFor(descIs("Close player"))
            pumpWaitFor(descIs("Pause"))
            pumpClick(descIs("Pause"))
            pumpWaitFor(descIs("Play"))
            pumpClick(descIs("Close player"))
            pump(4)
            pumpWaitUntilGone(descIs("Queue"))
        } finally {
            AppSettings.setLrcFolderUri(context, savedFolder)
            AppSettings.setLyricsDisplay(context, savedDisplay)
            if (savedLyrics == null) ImportedLyricsStore.remove(context, track.id) else ImportedLyricsStore.save(context, track.id, savedLyrics)
            AppSettings.clearSearchHistory(context)
            for (term in savedHistory.reversed()) AppSettings.addSearchHistory(context, term)
            rule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun lyricsFolderSheetShowsFolderStateAndScanSwitch() {
        val savedFolder = AppSettings.lrcFolderUriState
        val savedAuto = AppSettings.lrcAutoScanState
        try {
            AppSettings.setLrcFolderUri(context, "")
            AppSettings.setLrcAutoScan(context, true)
            ExternalLyricsStore.clear()
            rule.onNode(textIs("Library") and hasClickAction()).performClick()
            rule.waitUntil(WAIT) { count(onLibraryPage) == 1 }
            rule.onNodeWithContentDescription("Settings").performClick()
            waitFor(textIs("Theme"))
            rule.onNodeWithText("Lyrics folder").performScrollTo().performClick()

            // With no folder chosen the sheet says so, and Scan now does nothing yet.
            waitFor(textIs("Scan the lyrics folder automatically"))
            waitFor(textIs("No lyrics folder chosen"))
            waitFor(textIs("Choose lyrics folder") and hasClickAction())
            waitFor(textIs("Choose the folder that holds your .lrc and .ttml files, then scan."))
            assertTrue(count(textIs("Scan now")) == 1)
            assertEquals(0, count(textIs("Scan now") and hasClickAction()))

            // The automatic-scan switch saves each flip.
            val toggle = textIs("Scan the lyrics folder automatically") and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)
            rule.onNode(toggle).performTouchInput { click(Offset(right - 54.dp.toPx(), centerY)) }
            rule.waitUntil(WAIT) { !AppSettings.lrcAutoScanState }
            rule.onNode(toggle).performTouchInput { click(Offset(right - 54.dp.toPx(), centerY)) }
            rule.waitUntil(WAIT) { AppSettings.lrcAutoScanState }

            // A chosen folder shows its name, Change folder and an enabled Scan now.
            AppSettings.setLrcFolderUri(context, "content://com.android.externalstorage.documents/tree/primary%3AMusic%2FLyrics")
            waitFor(textIs("Music/Lyrics"))
            waitFor(textIs("Change folder") and hasClickAction())
            waitFor(textIs("Scan now") and hasClickAction())

            // A finished scan states how many songs got lyrics.
            ExternalLyricsStore.publish(mapOf(1L to "[00:01.00]line"), files = 2, matched = 1)
            waitFor(hasText("Songs matched: 1 of", substring = true))
        } finally {
            ExternalLyricsStore.clear()
            AppSettings.setLrcFolderUri(context, savedFolder)
            AppSettings.setLrcAutoScan(context, savedAuto)
        }
    }

    @Test
    fun nowPlayingClosesWithTheAccessibleCloseButton() {
        // Playing music keeps the progress loop running, which keeps Compose busy
        // under the automatic test clock. Drive the frames by hand in this test.
        rule.mainClock.autoAdvance = false

        // Play the whole library from Library > Songs, so the mini player shows.
        pumpClick(textIs("Library") and hasClickAction())
        pumpWaitFor(onLibraryPage)
        pump(30) // let the page transition finish
        pumpClick(descIs("Songs"))
        pumpWaitFor(textIs("Play"))
        pump(30)
        pumpClick(textIs("Play"))

        // The mini player pill carries the click label "Open player".
        pumpWaitFor(opensThePlayer)
        pump(45) // the mini player slides in; tap it only when it rests
        pumpClick(opensThePlayer)

        // The close control is a labelled button, so screen readers can reach and activate it.
        val closePlayer = descIs("Close player") and hasClickAction() and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        pumpWaitFor(descIs("Queue"))
        pumpWaitFor(closePlayer)
        pump(40) // let the slide-in finish
        rule.onNode(closePlayer).assertIsDisplayed()

        // The seek bar is a slider with a spoken label and a value. Shuffle and repeat
        // live in the player menu behind the chevron button and report whether they
        // are on. The saved playback state decides whether they start on or off.
        val seek = descIs("Playback position") and SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)
        rule.onNode(seek).assertIsDisplayed()
        pumpClick(playerMore)
        pumpWaitFor(textIs("Sleep timer") and hasClickAction())
        val isToggle = SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)
        rule.onNode(descIs("Shuffle") and isToggle).assertExists()
        rule.onNode((descIs("Repeat") or descIs("Repeat one")) and isToggle).assertExists()
        // A tap on the dimmed rest of the player closes the menu again.
        rule.onRoot().performTouchInput { click(Offset(width * 0.14f, height * 0.5f)) }
        pump(20)
        pumpWaitUntilGone(descIs("Shuffle") and isToggle)

        pumpClick(closePlayer)
        pump(4)
        pumpWaitUntilGone(closePlayer)
        pumpWaitUntilGone(descIs("Queue"))
        pumpWaitUntilGone(descIs("Lyrics"))

        // The mini player is back; pause there so the test leaves no music playing.
        pumpWaitFor(descIs("Pause"))
        pumpClick(descIs("Pause"))
        pumpWaitFor(descIs("Play"))
    }

    @Test
    fun nowPlayingCoverSwipesBetweenSongs() {
        // Playing music keeps the progress loop running, which keeps Compose busy
        // under the automatic test clock. Drive the frames by hand in this test.
        rule.mainClock.autoAdvance = false
        val (first, second) = firstSongs(2)

        // Play the whole library from Library > Songs and open the player from the pill.
        pumpPlayLibrarySongs()
        pumpOpenThePlayer()

        // Shuffle and repeat off: the queue runs in song order from the first song, so
        // the next song waits on the left of the cover and nothing waits on the right.
        val savedShuffle = transportToggle(shuffleToggle)
        val savedRepeat = transportToggle(repeatToggle)
        pumpSetTransport(SHUFFLE_OFF, REPEAT_OFF)
        assertNowPlayingSong(first, second)

        // A short, slow drag left stays under the commit point: the cover springs back.
        dragCover(from = 0.56f, to = 0.42f, durationMillis = 800)
        pump(SETTLED)
        assertNowPlayingSong(first, second)

        // A left drag past the commit point slides the next song and its title in.
        dragCover(from = 0.72f, to = 0.24f, durationMillis = 700)
        pumpWaitForSong(second)
        assertNowPlayingSong(second, first)

        // A right drag slides the first song back in.
        dragCover(from = 0.28f, to = 0.76f, durationMillis = 700)
        pumpWaitForSong(first)
        assertNowPlayingSong(first, second)

        // The first song has nothing before it: a long right drag gives a little and springs back.
        dragCover(from = 0.20f, to = 0.80f, durationMillis = 400)
        pump(SETTLED)
        assertNowPlayingSong(first, second)

        // Put the toggles back, close the player, and pause from the mini player.
        pumpSetTransport(savedShuffle, savedRepeat)
        pumpCloseThePlayer()
        pumpPauseFromThePill()
    }

    @Test
    fun miniPlayerPillSwipesBetweenSongs() {
        // Playing music keeps the progress loop running, which keeps Compose busy
        // under the automatic test clock. Drive the frames by hand in this test.
        rule.mainClock.autoAdvance = false
        val (first, second) = firstSongs(2)

        // Play the whole library from Library > Songs; the pill shows the playing song.
        pumpPlayLibrarySongs()

        // Shuffle and repeat are toggles of the open player only. Turn both off there
        // (the queue runs in song order from the first song, so the next song waits on
        // the left of the pill and nothing waits on the right), then close it again.
        pumpOpenThePlayer()
        val savedShuffle = transportToggle(shuffleToggle)
        val savedRepeat = transportToggle(repeatToggle)
        pumpSetTransport(SHUFFLE_OFF, REPEAT_OFF)
        pumpCloseThePlayer()
        assertPillShows(first, second)

        // A short, slow drag left stays under the commit point: the song in the pill springs back.
        dragPill(from = 0.45f, to = 0.28f, durationMillis = 800)
        pump(SETTLED)
        assertPillShows(first, second)

        // A left drag slides the next song into the pill.
        dragPill(from = 0.62f, to = 0.16f, durationMillis = 700)
        pumpWaitForPillSong(second)
        assertPillShows(second, first)

        // A right drag slides the first song back into the pill.
        dragPill(from = 0.16f, to = 0.62f, durationMillis = 700)
        pumpWaitForPillSong(first)
        assertPillShows(first, second)

        // The first song has nothing before it: a long right drag gives a little and springs back.
        dragPill(from = 0.16f, to = 0.70f, durationMillis = 400)
        pump(SETTLED)
        assertPillShows(first, second)

        // Pause from the pill, then put the toggles back through the open player.
        pumpPauseFromThePill()
        pumpOpenThePlayer()
        pumpSetTransport(savedShuffle, savedRepeat)
        pumpCloseThePlayer()
    }

    @Test
    fun nowPlayingCoverFlingCommitsBySpeed() {
        // Playing music keeps the progress loop running, which keeps Compose busy
        // under the automatic test clock. Drive the frames by hand in this test.
        rule.mainClock.autoAdvance = false
        val (first, second) = firstSongs(2)

        pumpPlayLibrarySongs()
        pumpOpenThePlayer()
        val savedShuffle = transportToggle(shuffleToggle)
        val savedRepeat = transportToggle(repeatToggle)
        pumpSetTransport(SHUFFLE_OFF, REPEAT_OFF)
        assertNowPlayingSong(first, second)

        // A quick, short fling left: the finger moves 0.17 of the screen width (about 61 dp
        // on a 360 dp screen, under the 87 dp commit point) in 70 ms, about 870 dp/s. That
        // is over the 480 dp/s fling speed, so only the speed carries the next song in.
        dragCover(from = 0.50f, to = 0.33f, durationMillis = 70)
        pumpWaitForSong(second)
        assertNowPlayingSong(second, first)

        // Put the toggles back, close the player, and pause from the mini player.
        pumpSetTransport(savedShuffle, savedRepeat)
        pumpCloseThePlayer()
        pumpPauseFromThePill()
    }

    @Test
    fun miniPlayerPillFlingCommitsBySpeed() {
        // Playing music keeps the progress loop running, which keeps Compose busy
        // under the automatic test clock. Drive the frames by hand in this test.
        rule.mainClock.autoAdvance = false
        val (first, second) = firstSongs(2)

        // Play the whole library from Library > Songs, turn shuffle and repeat off in the
        // open player, and close it again so the pill is back.
        pumpPlayLibrarySongs()
        pumpOpenThePlayer()
        val savedShuffle = transportToggle(shuffleToggle)
        val savedRepeat = transportToggle(repeatToggle)
        pumpSetTransport(SHUFFLE_OFF, REPEAT_OFF)
        pumpCloseThePlayer()
        assertPillShows(first, second)

        // A quick, short fling left on the pill: the finger moves 0.16 of the pill width
        // (about 54 dp on a 360 dp screen, under the 67 dp commit point of the pill's
        // content window) in 70 ms, about 770 dp/s. That is over the 480 dp/s fling speed,
        // so only the speed carries the next song in.
        dragPill(from = 0.42f, to = 0.26f, durationMillis = 70)
        pumpWaitForPillSong(second)
        assertPillShows(second, first)

        // Pause from the pill, then put the toggles back through the open player.
        pumpPauseFromThePill()
        pumpOpenThePlayer()
        pumpSetTransport(savedShuffle, savedRepeat)
        pumpCloseThePlayer()
    }

    @Test
    fun miniPlayerPillSwipesUpToOpenThePlayer() {
        // Playing music keeps the progress loop running, which keeps Compose busy
        // under the automatic test clock. Drive the frames by hand in this test.
        rule.mainClock.autoAdvance = false
        pumpPlayLibrarySongs()

        // A short, slow lift stays under the commit point: the pill springs back and the player stays closed.
        liftPill(by = 20.dp, durationMillis = 800)
        pump(SETTLED)
        assertEquals("A short lift should not open the player", 0, count(descIs("Queue")))

        // A lift past the commit point opens Now Playing.
        liftPill(by = 90.dp, durationMillis = 600)
        pumpWaitFor(descIs("Queue"))
        pump(40) // let the slide-in finish
        rule.onNodeWithContentDescription("Queue").assertIsDisplayed()

        // Close the player, and pause from the mini player so the test leaves no music playing.
        pumpCloseThePlayer()
        pumpPauseFromThePill()
    }

    @Test
    fun pullDownOnHomeRefreshesTheLibrary() {
        // Make sure the Home tab is open, whatever an earlier test left behind.
        rule.onNode(textIs("Home") and hasClickAction()).performClick()
        // Pulling reloads the library under the manual clock, so the held spinner and
        // the return of the page can be checked frame by frame.
        rule.mainClock.autoAdvance = false
        pumpUntil(WAIT) { LibraryCache.tracks.size >= 2 }
        pump(40) // let the first load's page settle
        val restTop = rule.onNodeWithText("Top Picks").fetchSemanticsNode().positionInRoot.y
        val before = LibraryCache.allTracks

        // A short, slow pull stays under the arm point: the page springs back and nothing reloads.
        pullPageDown(by = 30.dp, durationMillis = 500)
        pump(6)
        pumpUntil(WAIT) { rule.onNodeWithText("Top Picks").fetchSemanticsNode().positionInRoot.y <= restTop + 1f }
        assertTrue("A short pull should not reload the library", before === LibraryCache.allTracks)
        assertEquals(
            "The page should spring back after a short pull",
            restTop,
            rule.onNodeWithText("Top Picks").fetchSemanticsNode().positionInRoot.y,
            1f,
        )

        // A pull past the arm point holds the page open while the library reloads, then closes.
        // The pull is long enough for a tall status bar inset: the arm point is the inset plus 48 dp.
        pullPageDown(by = 160.dp, durationMillis = 500)
        pump(3)
        val heldTop = rule.onNodeWithText("Top Picks").fetchSemanticsNode().positionInRoot.y
        assertTrue("The page should rest open while it refreshes, but moved from $restTop to $heldTop", heldTop > restTop + 40f)
        pumpUntil(WAIT) { LibraryCache.allTracks !== before }
        pumpUntil(WAIT) { rule.onNodeWithText("Top Picks").fetchSemanticsNode().positionInRoot.y <= restTop + 1f }
        assertEquals(
            "The page should close again after the refresh",
            restTop,
            rule.onNodeWithText("Top Picks").fetchSemanticsNode().positionInRoot.y,
            1f,
        )
    }

    @Test
    fun nextButtonSlidesTheSongInFromTheSideItComesFrom() {
        // Playing music keeps the progress loop running, which keeps Compose busy
        // under the automatic test clock. Drive the frames by hand in this test.
        rule.mainClock.autoAdvance = false
        val (first, second, third) = firstSongs(3)
        val minShift = with(rule.density) { MIN_SLIDE_SHIFT.toPx() }

        // Play the whole library from Library > Songs and open the player from the pill.
        pumpPlayLibrarySongs()
        pumpOpenThePlayer()
        val savedShuffle = transportToggle(shuffleToggle)
        val savedRepeat = transportToggle(repeatToggle)
        pumpSetTransport(SHUFFLE_OFF, REPEAT_OFF)
        assertNowPlayingSong(first, second)

        // The next song waits on the right of the first song, so the Next button slides it
        // in from the right: its cover starts a cover window to the right of the resting
        // place, moves left frame by frame, and lands where the first cover was.
        val restLeft = nowPlayingCover(first.title).positionInRoot.x
        pumpClick(descIs("Next song"))
        val startLeft = nowPlayingCover(second.title).positionInRoot.x
        assertTrue("The cover should start right of its resting place, but moved ${startLeft - restLeft} px", startLeft - restLeft > minShift)
        pump(4)
        val midLeft = nowPlayingCover(second.title).positionInRoot.x
        pump(SLIDE_FRAMES) // the entrance slide takes 260 ms
        val endLeft = nowPlayingCover(second.title).positionInRoot.x
        assertTrue("The cover should move left in steps ($startLeft, $midLeft, $endLeft)", midLeft <= startLeft && midLeft >= endLeft)
        assertEquals("The cover should land at the resting place", restLeft, endLeft, 0.5f)
        assertNowPlayingSong(second, first)

        // The same on the pill: the pill's buttons stay still and the song inside it slides
        // in from the right when Next is tapped there.
        pumpCloseThePlayer()
        assertPillShows(second, first)
        val pillRestLeft = pillTitle(second.title).positionInRoot.x
        pumpClick(descIs("Next song"))
        val pillStartLeft = pillTitle(third.title).positionInRoot.x
        assertTrue("The pill title should start right of its resting place, but moved ${pillStartLeft - pillRestLeft} px", pillStartLeft - pillRestLeft > minShift)
        pump(4)
        val pillMidLeft = pillTitle(third.title).positionInRoot.x
        pump(SLIDE_FRAMES)
        val pillEndLeft = pillTitle(third.title).positionInRoot.x
        assertTrue("The pill title should move left in steps ($pillStartLeft, $pillMidLeft, $pillEndLeft)", pillMidLeft <= pillStartLeft && pillMidLeft >= pillEndLeft)
        assertEquals("The pill title should land at the resting place", pillRestLeft, pillEndLeft, 0.5f)
        assertPillShows(third, second)

        // Put the toggles back through the open player, then pause from the pill.
        pumpOpenThePlayer()
        pumpSetTransport(savedShuffle, savedRepeat)
        pumpCloseThePlayer()
        pumpPauseFromThePill()
    }

    @Test
    fun previousButtonSlidesTheSongInFromTheLeftSide() {
        // Playing music keeps the progress loop running, which keeps Compose busy
        // under the automatic test clock. Drive the frames by hand in this test.
        rule.mainClock.autoAdvance = false
        val (first, second) = firstSongs(2)
        val minShift = with(rule.density) { MIN_SLIDE_SHIFT.toPx() }

        // Previous goes back at once in Previous track mode; in Restart track mode a press
        // past the first seconds only restarts the song. Put the saved mode back at the end.
        val savedPreviousMode = AppSettings.previousButtonMode(context)
        AppSettings.setPreviousButtonMode(context, PreviousButtonMode.PreviousTrack)
        try {
            // Play the whole library from Library > Songs and open the player from the pill.
            pumpPlayLibrarySongs()
            pumpOpenThePlayer()
            val savedShuffle = transportToggle(shuffleToggle)
            val savedRepeat = transportToggle(repeatToggle)
            pumpSetTransport(SHUFFLE_OFF, REPEAT_OFF)

            // Next moves to the second song; wait for its slide-in from the right to finish.
            pumpClick(descIs("Next song"))
            pumpWaitForSong(second)
            pump(SLIDE_FRAMES)
            assertNowPlayingSong(second, first)

            // The song before waits on the left, so the Previous button slides it in from the
            // left: its cover starts a cover window left of the resting place, moves right
            // frame by frame, and lands where the second cover was.
            val restLeft = nowPlayingCover(second.title).positionInRoot.x
            pumpClick(descIs("Previous song"))
            val startLeft = nowPlayingCover(first.title).positionInRoot.x
            assertTrue("The cover should start left of its resting place, but moved ${startLeft - restLeft} px", restLeft - startLeft > minShift)
            pump(4)
            val midLeft = nowPlayingCover(first.title).positionInRoot.x
            pump(SLIDE_FRAMES) // the entrance slide takes 260 ms
            val endLeft = nowPlayingCover(first.title).positionInRoot.x
            assertTrue("The cover should move right in steps ($startLeft, $midLeft, $endLeft)", midLeft >= startLeft && midLeft <= endLeft)
            assertEquals("The cover should land at the resting place", restLeft, endLeft, 0.5f)
            assertNowPlayingSong(first, second)

            // The pill has no Previous button: a change to the previous song while the pill
            // shows comes from the notification or the headphones. Move to the second song
            // from the pill, send that Previous key, and sample the pill title.
            pumpCloseThePlayer()
            assertPillShows(first, second)
            pumpClick(descIs("Next song"))
            pumpWaitForPillSong(second)
            pump(SLIDE_FRAMES)
            assertPillShows(second, first)
            val pillRestLeft = pillTitle(second.title).positionInRoot.x
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            val pillStartLeft = pumpWaitForPillTitle(first.title)
            assertTrue("The pill title should start left of its resting place, but moved ${pillStartLeft - pillRestLeft} px", pillRestLeft - pillStartLeft > minShift)
            pump(4)
            val pillMidLeft = pillTitle(first.title).positionInRoot.x
            pump(SLIDE_FRAMES)
            val pillEndLeft = pillTitle(first.title).positionInRoot.x
            assertTrue("The pill title should move right in steps ($pillStartLeft, $pillMidLeft, $pillEndLeft)", pillMidLeft >= pillStartLeft && pillMidLeft <= pillEndLeft)
            assertEquals("The pill title should land at the resting place", pillRestLeft, pillEndLeft, 0.5f)
            assertPillShows(first, second)

            // Put the toggles back through the open player, then pause from the pill.
            pumpOpenThePlayer()
            pumpSetTransport(savedShuffle, savedRepeat)
            pumpCloseThePlayer()
            pumpPauseFromThePill()
        } finally {
            AppSettings.setPreviousButtonMode(context, savedPreviousMode)
        }
    }

    @Test
    fun queuePickSlidesTheSongInFromTheSideItComesFrom() {
        // Playing music keeps the progress loop running, which keeps Compose busy
        // under the automatic test clock. Drive the frames by hand in this test.
        rule.mainClock.autoAdvance = false
        val (first, second, third) = firstSongs(3)
        val minShift = with(rule.density) { MIN_SLIDE_SHIFT.toPx() }

        // Play the whole library from Library > Songs and open the player from the pill.
        pumpPlayLibrarySongs()
        pumpOpenThePlayer()
        val savedShuffle = transportToggle(shuffleToggle)
        val savedRepeat = transportToggle(repeatToggle)
        pumpSetTransport(SHUFFLE_OFF, REPEAT_OFF)
        assertNowPlayingSong(first, second)

        // The Queue page covers the player. A pick further down the queue (the third song,
        // below the first) returns to the player and slides the cover in from the right:
        // the cover starts a cover window right of its resting place, moves left frame by
        // frame, and lands where the first cover was.
        val restLeft = nowPlayingCover(first.title).positionInRoot.x
        pumpOpenTheQueue()
        pumpPickInQueue(third)
        pumpWaitForPlayerPage()
        val startLeft = pumpWaitForCoverShift(third.title, restLeft, minShift)
        assertTrue("The cover should start right of its resting place, but moved ${startLeft - restLeft} px", startLeft - restLeft > minShift)
        pump(4)
        val midLeft = nowPlayingCover(third.title).positionInRoot.x
        pump(SLIDE_FRAMES) // the entrance slide takes 260 ms
        val endLeft = nowPlayingCover(third.title).positionInRoot.x
        assertTrue("The cover should move left in steps ($startLeft, $midLeft, $endLeft)", midLeft <= startLeft && midLeft >= endLeft)
        // The playing cover's scale can settle by a fraction of a pixel while the queue is open.
        assertEquals("The cover should land at the resting place", restLeft, endLeft, 2f)
        assertNowPlayingSong(third, first)

        // The pill is built fresh when the player closes: the song inside it slides in
        // from the right too, while the pill itself only rises with the chrome.
        pump()
        rule.onNode(descIs("Close player")).performClick()
        val pillStartLeft = pumpWaitForPillTitle(third.title)
        pump(4)
        val pillMidLeft = pillTitle(third.title).positionInRoot.x
        pump(SLIDE_FRAMES)
        val pillRestLeft = pillTitle(third.title).positionInRoot.x
        assertTrue("The pill title should start right of its resting place, but moved ${pillStartLeft - pillRestLeft} px", pillStartLeft - pillRestLeft > minShift)
        assertTrue("The pill title should move left in steps ($pillStartLeft, $pillMidLeft, $pillRestLeft)", pillMidLeft <= pillStartLeft && pillMidLeft >= pillRestLeft)
        assertPillShows(third, first)

        // Opening the player again shows the picked song at rest: the slide plays once, on
        // the way back from the queue. Then pick the first song, which sits above the third
        // in the queue: the player returns and slides its cover in from the left.
        pump()
        rule.onNode(opensThePlayer).performClick()
        val reopenLeft = pumpWaitForNowPlayingCover(third.title)
        assertEquals("A reopened player page should show the picked song at rest", endLeft, reopenLeft, 2f)
        pump(40) // let the sheet rise finish
        pumpOpenTheQueue()
        pumpPickInQueue(first)
        pumpWaitForPlayerPage()
        val leftStart = pumpWaitForCoverShift(first.title, restLeft, minShift)
        assertTrue("The cover should start left of its resting place, but moved ${restLeft - leftStart} px", restLeft - leftStart > minShift)
        pump(4)
        val leftMid = nowPlayingCover(first.title).positionInRoot.x
        pump(SLIDE_FRAMES)
        val leftEnd = nowPlayingCover(first.title).positionInRoot.x
        assertTrue("The cover should move right in steps ($leftStart, $leftMid, $leftEnd)", leftMid >= leftStart && leftMid <= leftEnd)
        assertEquals("The cover should land at the resting place", restLeft, leftEnd, 2f)
        assertNowPlayingSong(first, third)

        // The pill slides the earlier song in from the left as well.
        pump()
        rule.onNode(descIs("Close player")).performClick()
        val pillLeftStart = pumpWaitForPillTitle(first.title)
        pump(4)
        val pillLeftMid = pillTitle(first.title).positionInRoot.x
        pump(SLIDE_FRAMES)
        val pillLeftEnd = pillTitle(first.title).positionInRoot.x
        assertTrue("The pill title should start left of its resting place, but moved ${pillRestLeft - pillLeftStart} px", pillRestLeft - pillLeftStart > minShift)
        assertTrue("The pill title should move right in steps ($pillLeftStart, $pillLeftMid, $pillLeftEnd)", pillLeftMid >= pillLeftStart && pillLeftMid <= pillLeftEnd)
        assertEquals("The pill title should land at the resting place", pillRestLeft, pillLeftEnd, 0.5f)
        assertPillShows(first, third)

        // Put the toggles back through the open player, then pause from the pill.
        pumpOpenThePlayer()
        pumpSetTransport(savedShuffle, savedRepeat)
        pumpCloseThePlayer()
        pumpPauseFromThePill()
    }

    @Test
    fun swipeThenButtonsSlideTheSongInFromTheSideItComesFrom() {
        // Playing music keeps the progress loop running, which keeps Compose busy
        // under the automatic test clock. Drive the frames by hand in this test.
        rule.mainClock.autoAdvance = false
        val (first, second, third) = firstSongs(3)
        val minShift = with(rule.density) { MIN_SLIDE_SHIFT.toPx() }

        // Previous goes back at once in Previous track mode; put the saved mode back at the end.
        val savedPreviousMode = AppSettings.previousButtonMode(context)
        AppSettings.setPreviousButtonMode(context, PreviousButtonMode.PreviousTrack)
        try {
            // Play the whole library from Library > Songs and open the player from the pill.
            pumpPlayLibrarySongs()
            pumpOpenThePlayer()
            val savedShuffle = transportToggle(shuffleToggle)
            val savedRepeat = transportToggle(repeatToggle)
            pumpSetTransport(SHUFFLE_OFF, REPEAT_OFF)
            assertNowPlayingSong(first, second)

            // Swipe left: the swipe carries the second song in and changes the song at once.
            dragCover(from = 0.72f, to = 0.24f, durationMillis = 700)
            pumpWaitForSong(second)
            pump(SLIDE_FRAMES) // let the carry of the swipe settle
            assertNowPlayingSong(second, first)

            // Next moves to the third song, then Previous goes back to the second: the second
            // song's cover slides in from the left, although a swipe brought it in before.
            val restLeft = nowPlayingCover(second.title).positionInRoot.x
            pumpClick(descIs("Next song"))
            pumpWaitForSong(third)
            pump(SLIDE_FRAMES)
            assertNowPlayingSong(third, second)
            pumpClick(descIs("Previous song"))
            val startLeft = nowPlayingCover(second.title).positionInRoot.x
            assertTrue("The cover should start left of its resting place, but moved ${restLeft - startLeft} px", restLeft - startLeft > minShift)
            pump(4)
            val midLeft = nowPlayingCover(second.title).positionInRoot.x
            pump(SLIDE_FRAMES) // the entrance slide takes 260 ms
            val endLeft = nowPlayingCover(second.title).positionInRoot.x
            assertTrue("The cover should move right in steps ($startLeft, $midLeft, $endLeft)", midLeft >= startLeft && midLeft <= endLeft)
            assertEquals("The cover should land at the resting place", restLeft, endLeft, 0.5f)
            assertNowPlayingSong(second, third)

            // The same on the pill: swipe right to the first song, tap Next, then send the
            // Previous key: the first song still slides in from the left.
            pumpCloseThePlayer()
            assertPillShows(second, third)
            dragPill(from = 0.16f, to = 0.62f, durationMillis = 700)
            pumpWaitForPillSong(first)
            pump(SLIDE_FRAMES)
            assertPillShows(first, second)
            pumpClick(descIs("Next song"))
            pumpWaitForPillSong(second)
            pump(SLIDE_FRAMES)
            assertPillShows(second, first)
            val pillRestLeft = pillTitle(second.title).positionInRoot.x
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            val pillStartLeft = pumpWaitForPillTitle(first.title)
            assertTrue("The pill title should start left of its resting place, but moved ${pillRestLeft - pillStartLeft} px", pillRestLeft - pillStartLeft > minShift)
            pump(4)
            val pillMidLeft = pillTitle(first.title).positionInRoot.x
            pump(SLIDE_FRAMES)
            val pillEndLeft = pillTitle(first.title).positionInRoot.x
            assertTrue("The pill title should move right in steps ($pillStartLeft, $pillMidLeft, $pillEndLeft)", pillMidLeft >= pillStartLeft && pillMidLeft <= pillEndLeft)
            assertEquals("The pill title should land at the resting place", pillRestLeft, pillEndLeft, 0.5f)
            assertPillShows(first, second)

            // Put the toggles back through the open player, then pause from the pill.
            pumpOpenThePlayer()
            pumpSetTransport(savedShuffle, savedRepeat)
            pumpCloseThePlayer()
            pumpPauseFromThePill()
        } finally {
            AppSettings.setPreviousButtonMode(context, savedPreviousMode)
        }
    }

    @Test
    fun repeatAllSlidesWrappedSongsInFromTheSideItComesFrom() {
        // Playing music keeps the progress loop running, which keeps Compose busy
        // under the automatic test clock. Drive the frames by hand in this test.
        rule.mainClock.autoAdvance = false
        val (first, second) = firstSongs(3)
        val last = sortTracks(LibraryCache.tracks, SortOrder.Title).last()
        assertTrue("This test needs the last song to differ from the first two", last.title != first.title && last.title != second.title)
        val minShift = with(rule.density) { MIN_SLIDE_SHIFT.toPx() }

        val savedPreviousMode = AppSettings.previousButtonMode(context)
        AppSettings.setPreviousButtonMode(context, PreviousButtonMode.PreviousTrack)
        try {
            pumpPlayLibrarySongs()
            pumpOpenThePlayer()
            val savedShuffle = transportToggle(shuffleToggle)
            val savedRepeat = transportToggle(repeatToggle)
            pumpSetTransport(SHUFFLE_OFF, REPEAT_ALL)
            assertNowPlayingSong(first, second)
            val restLeft = nowPlayingCover(first.title).positionInRoot.x

            // With Repeat All on, Previous on the first song wraps to the last song: it waits
            // on the left of the first song, so its cover slides in from the left.
            pumpClick(descIs("Previous song"))
            val prevStart = nowPlayingCover(last.title).positionInRoot.x
            assertTrue("The wrapped cover should start left of its resting place, but moved ${restLeft - prevStart} px", restLeft - prevStart > minShift)
            pump(4)
            val prevMid = nowPlayingCover(last.title).positionInRoot.x
            pump(SLIDE_FRAMES)
            val prevEnd = nowPlayingCover(last.title).positionInRoot.x
            assertTrue("The cover should move right in steps ($prevStart, $prevMid, $prevEnd)", prevMid >= prevStart && prevMid <= prevEnd)
            assertEquals("The cover should land at the resting place", restLeft, prevEnd, 0.5f)
            assertNowPlayingSong(last, first)

            // Next on the last song wraps to the first song: it waits on the right, so its
            // cover slides in from the right.
            pumpClick(descIs("Next song"))
            val nextStart = nowPlayingCover(first.title).positionInRoot.x
            assertTrue("The wrapped cover should start right of its resting place, but moved ${nextStart - restLeft} px", nextStart - restLeft > minShift)
            pump(4)
            val nextMid = nowPlayingCover(first.title).positionInRoot.x
            pump(SLIDE_FRAMES)
            val nextEnd = nowPlayingCover(first.title).positionInRoot.x
            assertTrue("The cover should move left in steps ($nextStart, $nextMid, $nextEnd)", nextMid <= nextStart && nextMid >= nextEnd)
            assertEquals("The cover should land at the resting place", restLeft, nextEnd, 0.5f)
            assertNowPlayingSong(first, second)

            // Put the toggles back, close the player, and pause from the mini player.
            pumpSetTransport(savedShuffle, savedRepeat)
            pumpCloseThePlayer()
            pumpPauseFromThePill()
        } finally {
            AppSettings.setPreviousButtonMode(context, savedPreviousMode)
        }
    }

    @Test
    fun swipeChangesTheSongAtOnceSoACloseRightAfterKeepsIt() {
        // Playing music keeps the progress loop running, which keeps Compose busy
        // under the automatic test clock. Drive the frames by hand in this test.
        rule.mainClock.autoAdvance = false
        val (first, second) = firstSongs(2)

        pumpPlayLibrarySongs()
        pumpOpenThePlayer()
        val savedShuffle = transportToggle(shuffleToggle)
        val savedRepeat = transportToggle(repeatToggle)
        pumpSetTransport(SHUFFLE_OFF, REPEAT_OFF)
        assertNowPlayingSong(first, second)

        // Swipe left, then tap Close at once, before the carry of the swipe settles: the song
        // has already changed, so the pill shows the second song.
        dragCover(from = 0.72f, to = 0.24f, durationMillis = 700)
        pump()
        rule.onNode(descIs("Close player")).performClick()
        pumpWaitFor(opensThePlayer)
        pump(45)
        assertPillShows(second, first)

        // Put the toggles back through the open player, then pause from the pill.
        pumpOpenThePlayer()
        pumpSetTransport(savedShuffle, savedRepeat)
        pumpCloseThePlayer()
        pumpPauseFromThePill()
    }

    @Test
    fun queueRowsCanBeDraggedIntoANewOrder() {
        // Playing music keeps the progress loop running, which keeps Compose busy
        // under the automatic test clock. Drive the frames by hand in this test.
        rule.mainClock.autoAdvance = false
        val (first, second, third) = firstSongs(3)

        pumpPlayLibrarySongs()
        pumpOpenThePlayer()
        val savedShuffle = transportToggle(shuffleToggle)
        val savedRepeat = transportToggle(repeatToggle)
        pumpSetTransport(SHUFFLE_OFF, REPEAT_OFF)
        assertNowPlayingSong(first, second)
        pumpOpenTheQueue()

        // The queue starts in play order: the three songs down from the top.
        assertTrue(
            "The queue should start in play order",
            queueRowTop(first.title) < queueRowTop(second.title) && queueRowTop(second.title) < queueRowTop(third.title),
        )

        // Drag the third row's handle up past the first two rows: the row lands at the top and
        // the playing song stays the same.
        val rowHeight = queueRowTop(second.title) - queueRowTop(first.title)
        rule.onNode(descIs("Reorder ${third.title}")).performTouchInput {
            swipe(start = center, end = Offset(center.x, center.y - rowHeight * 2.8f), durationMillis = 600)
        }
        pump(45)
        assertTrue(
            "The dragged row should now be the first row",
            queueRowTop(third.title) < queueRowTop(first.title) && queueRowTop(first.title) < queueRowTop(second.title),
        )

        // Tap the row that moved: the player really took the new order at the drop, so the queue
        // entry at the top is now the third song. Picking a queue row brings the player back.
        pumpPickInQueue(third)
        pumpWaitForPlayerPage()
        pump(4)
        assertNowPlayingSong(third, first)

        // Back on the queue page the player's order shows: the third song is now the first row.
        pumpOpenTheQueue()
        assertTrue(
            "The queue should keep the new order",
            queueRowTop(third.title) < queueRowTop(first.title) && queueRowTop(first.title) < queueRowTop(second.title),
        )

        // A screen reader moves a row with the row's actions: move the playing row down one place.
        // Accessibility services run the action on the main thread, like a tap.
        val handleNode = rule.onNode(descIs("Reorder ${third.title}")).fetchSemanticsNode()
        val moveDown = handleNode.config.getOrNull(SemanticsActions.CustomActions)?.firstOrNull { it.label == "Move down" }
        assertTrue("The row handle should offer Move down", moveDown != null)
        rule.runOnUiThread { moveDown!!.action() }
        pump(45)
        assertTrue(
            "Move down should put the playing row second",
            queueRowTop(first.title) < queueRowTop(third.title) && queueRowTop(third.title) < queueRowTop(second.title),
        )

        // Drag the first row down two places, at the top of the queue where a downward swipe
        // would otherwise pull the page: the drag belongs to the row.
        rule.onNode(descIs("Reorder ${first.title}")).performTouchInput {
            swipe(start = center, end = Offset(center.x, center.y + rowHeight * 2.2f), durationMillis = 600)
        }
        pump(45)
        assertTrue(
            "The first row should now be the third row",
            queueRowTop(third.title) < queueRowTop(second.title) && queueRowTop(second.title) < queueRowTop(first.title),
        )
        assertEquals("The queue page should stay open", 1, count(textIs("NOW PLAYING")))

        // The playing song is still the third song: close the queue, the player and pause.
        pressBack()
        pumpWaitForPlayerPage()
        pumpWaitForSong(third)
        assertNowPlayingSong(third, first)
        pumpSetTransport(savedShuffle, savedRepeat)
        pumpCloseThePlayer()
        pumpPauseFromThePill()
    }

    @Test
    fun playlistRowsCanBeDraggedIntoANewOrder() {
        // Playing music keeps the progress loop running, which keeps Compose busy
        // under the automatic test clock. Drive the frames by hand in this test.
        rule.mainClock.autoAdvance = false
        val (first, second, third) = firstSongs(3)
        val name = "Order Test ${System.currentTimeMillis() % 100000}"
        val created = PlaylistStore.create(context, name, listOf(first.id, second.id, third.id))
        try {
            // Open the playlist from the Library page.
            pumpClick(textIs("Library") and hasClickAction())
            pumpWaitFor(onLibraryPage)
            pump(30) // let the page transition finish
            // Scrolling a node into view needs the automatic clock: let the scroll settle,
            // then drive the frames by hand again.
            rule.mainClock.autoAdvance = true
            rule.onNode(textIs(name) and hasClickAction()).performScrollTo()
            rule.mainClock.autoAdvance = false
            pump(10)
            // The mini player and tabs sit over the bottom of the page: move the card up first.
            scrollPageUpPastChrome()
            pump(20)
            pumpClick(textIs(name) and hasClickAction())
            pumpWaitFor(descIs("Reorder ${first.title}"))
            pump(30) // let the page transition finish

            // Scroll the page so the song rows sit above the tab bar.
            rule.onRoot().performTouchInput {
                swipe(start = Offset(width * 0.5f, height * 0.5f), end = Offset(width * 0.5f, height * 0.5f - 300f), durationMillis = 600)
            }
            pump(20)

            // The playlist keeps its saved order: the three songs down from the top.
            assertTrue(
                "The playlist should start in its saved order",
                playlistRowTop(first.title) < playlistRowTop(second.title) && playlistRowTop(second.title) < playlistRowTop(third.title),
            )

            // Drag the third row's handle up past the first two rows: the row lands at the top
            // and the saved playlist takes the new order at the drop.
            val rowHeight = playlistRowTop(second.title) - playlistRowTop(first.title)
            rule.onNode(descIs("Reorder ${third.title}")).performTouchInput {
                swipe(start = center, end = Offset(center.x, center.y - rowHeight * 2.8f), durationMillis = 600)
            }
            pump(45)
            assertTrue(
                "The dragged row should now be the first row",
                playlistRowTop(third.title) < playlistRowTop(first.title) && playlistRowTop(first.title) < playlistRowTop(second.title),
            )
            assertEquals("The drop should save the new order", listOf(third.id, first.id, second.id), orderInStore(created.id))

            // A screen reader moves a row with the row's actions: move the first row down one place.
            // Accessibility services run the action on the main thread, like a tap.
            val handleNode = rule.onNode(descIs("Reorder ${third.title}")).fetchSemanticsNode()
            val moveDown = handleNode.config.getOrNull(SemanticsActions.CustomActions)?.firstOrNull { it.label == "Move down" }
            assertTrue("The row handle should offer Move down", moveDown != null)
            rule.runOnUiThread { moveDown!!.action() }
            pump(45)
            assertTrue(
                "Move down should put the first row second",
                playlistRowTop(first.title) < playlistRowTop(third.title) && playlistRowTop(third.title) < playlistRowTop(second.title),
            )
            assertEquals("Move down should save the new order", listOf(first.id, third.id, second.id), orderInStore(created.id))

            // Drag the first row down two places, at the top of the page: the drag belongs to the row.
            rule.onNode(descIs("Reorder ${first.title}")).performTouchInput {
                swipe(start = center, end = Offset(center.x, center.y + rowHeight * 2.2f), durationMillis = 600)
            }
            pump(45)
            assertTrue(
                "The first row should now be the third row",
                playlistRowTop(third.title) < playlistRowTop(second.title) && playlistRowTop(second.title) < playlistRowTop(first.title),
            )
            assertEquals("The downward drag should save the new order", listOf(third.id, second.id, first.id), orderInStore(created.id))
            assertEquals("The playlist page should stay open", 1, count(textIs("Created by you")))

            // Tap the row that moved to the top: it plays its own song, from the saved order.
            pumpClick(playlistRow(third.title))
            pumpWaitFor(opensThePlayer)
            pump(45) // the mini player slides in
            pumpWaitForPillSong(third)
            pumpPauseFromThePill()
        } finally {
            val saved = PlaylistStore.playlists.firstOrNull { it.id == created.id }
            if (saved != null) PlaylistStore.delete(context, created.id)
            rule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun playlistDragScrollsThroughLongListsByItself() {
        rule.waitUntil(WAIT) { LibraryCache.tracks.size >= 8 }
        val songs = sortTracks(LibraryCache.tracks, SortOrder.Title)
        val name = "Long Test ${System.currentTimeMillis() % 100000}"
        val created = PlaylistStore.create(context, name, songs.map { it.id })
        try {
            // Open the playlist from the Library page (automatic clock: no music plays yet).
            rule.onNode(textIs("Library") and hasClickAction()).performClick()
            waitFor(onLibraryPage)
            rule.waitForIdle()
            rule.onNode(textIs(name) and hasClickAction()).performScrollTo()
            rule.waitForIdle()
            // The mini player and tabs sit over the bottom of the page: move the card up first.
            scrollPageUpPastChrome()
            rule.waitForIdle()
            rule.onNode(textIs(name) and hasClickAction()).performClick()
            waitFor(descIs("Reorder ${songs.first().title}"))
            rule.waitForIdle()
            // Drive the drag frames by hand: the edge auto-scroll runs once per frame while the
            // finger rests at the edge, and only a hand-driven clock can run frames mid-drag.
            rule.mainClock.autoAdvance = false
            pump(10)
            val height = rule.onRoot().fetchSemanticsNode().size.height.toFloat()

            // Hold the first row's handle and drag it to the bottom edge: while the finger rests
            // there the list scrolls by itself, through the songs below the screen.
            val firstHandle = rule.onNode(descIs("Reorder ${songs.first().title}")).fetchSemanticsNode()
            val start = firstHandle.boundsInRoot.center
            rule.onRoot().performTouchInput { down(start) }
            pump(2)
            rule.onRoot().performTouchInput { moveTo(Offset(start.x, start.y + 30f)) }
            pump(2)
            rule.onRoot().performTouchInput { moveTo(Offset(start.x, height - 24f)) }
            pump(110)
            rule.onRoot().performTouchInput { moveTo(Offset(start.x, height - 16f)) }
            pump(30)
            rule.onRoot().performTouchInput { up() }
            pump(45)

            // The first song passed every song below it and is now the last song.
            assertEquals(
                "Dragging to the bottom edge should move the first song to the end of the playlist",
                songs.drop(1).map { it.id } + songs.first().id,
                orderInStore(created.id),
            )

            // Hold the last row's handle and drag it to the top edge: the list scrolls back up
            // by itself, through the songs above the screen, and the row lands first again.
            val lastHandle = rule.onNode(descIs("Reorder ${songs.first().title}")).fetchSemanticsNode()
            val startUp = lastHandle.boundsInRoot.center
            rule.onRoot().performTouchInput { down(startUp) }
            pump(2)
            rule.onRoot().performTouchInput { moveTo(Offset(startUp.x, startUp.y - 30f)) }
            pump(2)
            rule.onRoot().performTouchInput { moveTo(Offset(startUp.x, 12f)) }
            pump(110)
            rule.onRoot().performTouchInput { moveTo(Offset(startUp.x, 8f)) }
            pump(30)
            rule.onRoot().performTouchInput { up() }
            pump(45)

            assertEquals(
                "Dragging to the top edge should bring the song back to the front",
                songs.map { it.id },
                orderInStore(created.id),
            )
        } finally {
            val saved = PlaylistStore.playlists.firstOrNull { it.id == created.id }
            if (saved != null) PlaylistStore.delete(context, created.id)
        }
    }

    @Test
    fun artistPageBackdropFollowsTheNewPhoto() {
        val track = firstSongs(1).single()
        val artistName = trackArtistLinks(track).first()
        val photoFile = File(context.cacheDir, "artist_photo_test.png")
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.rgb(235, 32, 32)) }
            .also { photo -> FileOutputStream(photoFile).use { photo.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            .recycle()
        // A point on the page backdrop, left of the portrait circle, at both test and full display sizes.
        val point = Offset(12f, 150f)

        // Open the artist page from Library > Artists.
        rule.onNode(textIs("Library") and hasClickAction()).performClick()
        waitFor(onLibraryPage)
        rule.waitForIdle()
        // The floating chrome covers the bottom edge of the list, so open the header through its
        // click action: a tap at its scrolled position would land under the tab bar.
        rule.onNode(textIs("Artists") and hasClickAction()).performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        waitFor(descIs("Back"))
        rule.waitForIdle()
        // The artist row carries the song count under the name; the pill may also show the artist name.
        rule.onNode(textIs(artistName) and hasClickAction() and hasText("song", substring = true)).performScrollTo().performClick()
        waitFor(descIs("Change photo"))
        rule.waitForIdle()
        val before = settledBackdropColour(point)
        try {
            // A solid red photo replaces the artist picture: the backdrop takes the new colours.
            runBlocking { assertTrue("The test photo should be saved", ArtistPhotoStore.save(context, artistName, Uri.fromFile(photoFile))) }
            val after = waitForBackdropColour(point) { it != before }
            assertTrue("The backdrop should take the new photo's colours, but stayed $before", after != before)

            // Removing the photo brings the colours of the default picture back.
            ArtistPhotoStore.remove(context, artistName)
            val back = waitForBackdropColour(point) { it == before }
            assertEquals("Removing the photo should bring the old colours back", before, back)
        } finally {
            ArtistPhotoStore.remove(context, artistName)
            photoFile.delete()
        }
    }

    @Test
    fun aPlaylistCanBeCreatedAndDeleted() {
        val name = "UI Test ${System.currentTimeMillis() % 100000}"
        try {
            rule.onNode(textIs("Library") and hasClickAction()).performClick()
            rule.waitUntil(WAIT) { count(onLibraryPage) == 1 }

            rule.onNodeWithContentDescription("New playlist").performScrollTo().performClick()
            waitFor(textIs("Create"))
            rule.onNode(hasSetTextAction()).performTextInput(name)
            rule.onNodeWithText("Create").performClick()

            // Creating opens the new, empty playlist page under its name.
            waitFor(textIs(name))
            rule.onNodeWithText(name).assertIsDisplayed()

            rule.onNodeWithContentDescription("More options").performClick()
            waitFor(textIs("Delete playlist"))
            rule.onNodeWithText("Delete playlist").performClick()
            waitUntilGone(textIs(name))
        } finally {
            val created = PlaylistStore.playlists.firstOrNull { it.name == name }
            if (created != null) PlaylistStore.delete(context, created.id)
        }
    }

    @Test
    fun themeSwitchSavesThePickedMode() {
        val saved = savedThemeMode()
        try {
            rule.onNode(textIs("Library") and hasClickAction()).performClick()
            rule.waitUntil(WAIT) { count(onLibraryPage) == 1 }
            rule.onNodeWithContentDescription("Settings").performClick()
            waitFor(textIs("Theme"))

            rule.onNodeWithText("Dark").performClick()
            waitFor { savedThemeMode() == CodaThemeMode.Dark }

            rule.onNodeWithText("System").performClick()
            waitFor { savedThemeMode() == CodaThemeMode.System }
            assertEquals(CodaThemeMode.System, savedThemeMode())
        } finally {
            // Put back whatever mode the device had before the test.
            AppSettings.setThemeMode(context, saved)
        }
    }

    @Test
    fun textFieldsCarrySpokenLabels() {
        // The playlist name field in the New playlist sheet.
        rule.onNode(textIs("Library") and hasClickAction()).performClick()
        rule.waitUntil(WAIT) { count(onLibraryPage) == 1 }
        rule.onNodeWithContentDescription("New playlist").performScrollTo().performClick()
        val playlistName = hintIs("Playlist name") and hasSetTextAction()
        waitFor(playlistName)
        rule.onNode(playlistName).assertIsDisplayed()
        pressBack()
        waitUntilGone(playlistName)

        // The Explore search field names its action "Search", and the field on the search
        // page it opens is named "Search" too.
        rule.onNode(textIs("Explore") and hasClickAction()).performClick()
        waitFor(opensSearch)
        rule.onNode(opensSearch).performClick()
        val search = hintIs("Search") and hasSetTextAction()
        waitFor(search)
        rule.onNode(search).assertIsDisplayed()
        pressBack()
        waitUntilGone(search)

        // The passphrase field in the Backup and restore sheet.
        rule.onNode(textIs("Library") and hasClickAction()).performClick()
        rule.waitUntil(WAIT) { count(onLibraryPage) == 1 }
        rule.onNodeWithContentDescription("Settings").performClick()
        waitFor(textIs("Theme"))
        rule.onNodeWithText("Backup and restore").performScrollTo().performClick()
        val passphrase = hintIs("Backup passphrase") and hasSetTextAction()
        waitFor(passphrase)
        rule.onNode(passphrase).assertIsDisplayed()
    }

    @Test
    fun homeRecommendedRowShowsHabitPicksAndPlaysThem() {
        rule.waitUntil(WAIT) { LibraryCache.tracks.size >= 8 }
        val songs = LibraryCache.tracks.distinctBy { it.id }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            .take(3)
        val nowSec = System.currentTimeMillis() / 1000L
        val day = 86_400L
        var seeded = ListeningStats()
        fun complete(track: Track, atSec: Long) {
            val length = track.durationMs.coerceAtLeast(180_000L)
            seeded = recordListen(seeded, track.id, atSec, length, length, auto = true)
        }
        // Oldie: finished twice 45 days ago -> back in rotation.
        complete(songs[0], nowSec - 46 * day)
        complete(songs[0], nowSec - 45 * day)
        // Repeat: finished four times in the last four days -> on repeat.
        for (i in 0 until 4) complete(songs[1], nowSec - (i + 1) * day + i * 60)
        // Beloved: finished twice a few days ago -> one you love.
        complete(songs[2], nowSec - 5 * day)
        complete(songs[2], nowSec - 3 * day)
        val before = StatsStore.stats
        // Mix picks are kept for the day (MixStore), so the saved picks are dropped BEFORE the
        // seeded history is stored: storing it recomposes Home, which then builds the
        // Recommended row and its mix fresh from the seeded history. Clearing them after the
        // seed left the picks from earlier tests on screen.
        fun clearSavedMixes() {
            context.getSharedPreferences("phonokeep_mixes", Context.MODE_PRIVATE).edit().clear().commit()
        }
        clearSavedMixes()
        StatsStore.replaceAll(context, seeded)
        try {
            rule.mainClock.autoAdvance = false
            pump(10)
            // The new row sits under Top Picks and every card says why it was picked.
            pumpWaitFor(textIs("Recommended for You"))
            pumpWaitFor(textIs("Back in your rotation"))
            pumpWaitFor(textIs("On repeat lately"))
            // A shelf keeps its place by card when the picks change, so the rebuilt row can
            // still be scrolled to a card from its old order. Bring it back to the first
            // card before reading the order.
            val shelf = SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange) and
                hasAnyDescendant(textIs("Back in your rotation"))
            rule.onNode(shelf).performScrollToIndex(0)
            pump(10)
            val labels = setOf("Back in your rotation", "On repeat lately", "One you love", "Fresh pick for you")
            val row = rule.onAllNodes(SemanticsMatcher("Recommended card") { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text in labels } == true
            }).fetchSemanticsNodes().joinToString(" | ") { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.joinToString("/") { it.text } + " x=" + node.positionInRoot.x
            }
            val backX = rule.onNode(textIs("Back in your rotation")).fetchSemanticsNode().positionInRoot.x
            val repeatX = rule.onNode(textIs("On repeat lately")).fetchSemanticsNode().positionInRoot.x
            assertTrue("A song back in rotation should come before an on-repeat song (backX=$backX repeatX=$repeatX; row: $row)", backX < repeatX)

            // The header opens the full mix, built from the same picks.
            pumpClick(textIs("Recommended for You") and hasClickAction())
            pumpWaitFor(textIs("Picked from your listening habits"))
            pump(30)
            pumpWaitFor(textIs(songs[1].title))
            pumpWaitFor(textIs("Play"))
            pressBack()
            pump(30)
            pumpWaitFor(textIs("Back in your rotation"))

            // Tapping the first card plays its song: the one back in rotation.
            pumpClick(textIs("Back in your rotation"))
            pumpWaitFor(opensThePlayer)
            pump(45) // the mini player slides in
            pumpWaitForPillSong(songs[0])
            pumpPauseFromThePill()
        } finally {
            StatsStore.replaceAll(context, before)
            // Leave no picks built from the seeded history for the tests that follow.
            clearSavedMixes()
        }
    }

    @Test
    fun statsPageShowsListeningHabitsAndSwitchesTheRange() {
        rule.waitUntil(WAIT) { LibraryCache.tracks.size >= 8 }
        val songs = LibraryCache.tracks.distinctBy { it.id }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            .take(3)
        val nowSec = System.currentTimeMillis() / 1000L
        var seeded = ListeningStats()
        fun complete(track: Track, atSec: Long) {
            val length = track.durationMs.coerceAtLeast(180_000L)
            seeded = recordListen(seeded, track.id, atSec, length, length, auto = true)
        }
        complete(songs[0], nowSec - 7200)
        complete(songs[1], nowSec - 5400)
        complete(songs[0], nowSec - 3600)
        complete(songs[0], nowSec - 1800)
        // A quick skip does not count as a play.
        seeded = recordListen(seeded, songs[2].id, nowSec - 900, 5_000, 200_000, auto = false)
        val before = StatsStore.stats
        StatsStore.replaceAll(context, seeded)
        try {
            rule.onNode(textIs("Library") and hasClickAction()).performClick()
            waitFor(onLibraryPage)
            rule.onNode(descIs("Listening stats")).performClick()
            waitFor(textIs("LISTENING TIME · 4 WEEKS"))
            // Range chips and the sections of the page.
            rule.onNode(textIs("6 months") and hasClickAction()).assertExists()
            rule.onNode(textIs("All time") and hasClickAction()).assertExists()
            rule.onNode(textIs("Listening by day")).assertExists()
            rule.onNode(textIs("When you listen")).assertExists()
            rule.onNode(textIs("Top songs")).assertExists()
            assertTrue("The most played song should be listed", count(textIs(songs[0].title) and hasClickAction()) >= 1)
            rule.onNode(textIs("Top artists")).assertExists()
            rule.onNode(textIs("Top genres")).assertExists()
            rule.onNode(textIs("Your habits")).assertExists()
            rule.onNode(textIs("Most repeated")).assertExists()

            // The range switch rebuilds the page for the longer window.
            rule.onNode(textIs("All time") and hasClickAction()).performClick()
            waitFor(textIs("LISTENING TIME · ALL TIME"))
            rule.onNode(textIs("6 months") and hasClickAction()).performClick()
            waitFor(textIs("LISTENING TIME · 6 MONTHS"))

            // Back returns to the Library page.
            pressBack()
            waitFor(onLibraryPage)
        } finally {
            StatsStore.replaceAll(context, before)
        }
    }

    @Test
    fun yearReportShowsTheYearTotalsAndSavesAPlaylist() {
        rule.waitUntil(WAIT) { LibraryCache.tracks.size >= 8 }
        val songs = LibraryCache.tracks.distinctBy { it.id }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            .take(3)
        val zone = ZoneId.systemDefault()
        val year = LocalDate.now(zone).year
        val lastYear = year - 1
        fun at(y: Int, month: Int, day: Int, hour: Int): Long =
            LocalDate.of(y, month, day).atTime(hour, 0).atZone(zone).toEpochSecond()
        var seeded = ListeningStats()
        fun complete(track: Track, atSec: Long) {
            val length = track.durationMs.coerceAtLeast(180_000L)
            seeded = recordListen(seeded, track.id, atSec, length, length, auto = true)
        }
        // This year: songs[0] is the top song with three plays across two days of March;
        // songs[1] is heard once in February, so it is the first song of the year.
        complete(songs[0], at(year, 3, 10, 10))
        complete(songs[0], at(year, 3, 10, 11))
        complete(songs[0], at(year, 3, 12, 14))
        complete(songs[1], at(year, 2, 3, 12))
        // Last year: one play of songs[2] in July.
        complete(songs[2], at(lastYear, 7, 15, 12))
        val length0 = songs[0].durationMs.coerceAtLeast(180_000L)
        val length1 = songs[1].durationMs.coerceAtLeast(180_000L)
        val bestMonthNumber = if (3 * length0 >= length1) 3 else 2
        val bestMonthTime = if (bestMonthNumber == 3) 3 * length0 else length1
        val bestMonthText = DateTimeFormatter.ofPattern("MMMM", Locale.getDefault()).format(LocalDate.of(year, bestMonthNumber, 1)) +
            " · " + formatListenTime(bestMonthTime)
        // The best day is March 10 (two plays) unless the single February song is longer than both.
        val bestDay = if (2 * length0 >= length1) LocalDate.of(year, 3, 10) else LocalDate.of(year, 2, 3)
        val bestDayText = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()).format(bestDay) +
            " · " + formatListenTime(if (bestDay.monthValue == 3) 2 * length0 else length1)
        val before = StatsStore.stats
        val playlistsBefore = PlaylistStore.playlists.map { it.id }.toSet()
        StatsStore.replaceAll(context, seeded)
        try {
            rule.onNode(textIs("Library") and hasClickAction()).performClick()
            waitFor(onLibraryPage)
            rule.onNode(descIs("Listening stats")).performClick()
            waitFor(textIs("LISTENING TIME · 4 WEEKS"))

            // The Year report card on the stats page opens the report for the current year.
            waitFor(textIs("Year report"))
            rule.onNode(textIs("Your year in music") and hasClickAction()).performClick()
            waitFor(textIs("LISTENING TIME · $year"))
            // Totals: three active days, four plays, two songs.
            rule.onNode(textIs("Active days")).assertExists()
            rule.onNode(textIs("3 days")).assertExists()
            rule.onNode(textIs("Plays")).assertExists()
            rule.onNode(textIs("4")).assertExists()
            // Top of the year and the first song heard.
            waitFor(textIs("Top songs"))
            assertTrue("The top song of the year should be listed", count(textIs(songs[0].title)) >= 1)
            waitFor(textIs("Top artists"))
            waitFor(textIs("Top genres"))
            waitFor(textIs("Top albums"))
            waitFor(textIs("First song of the year"))
            assertTrue("The first song of the year should be listed", count(textIs(songs[1].title)) >= 1)
            // Plays by month, best month and best day.
            waitFor(textIs("Plays by month"))
            waitFor(textIs("Best month"))
            waitFor(textIs(bestMonthText))
            waitFor(textIs("Best day"))
            waitFor(textIs(bestDayText))

            // The year picker switches to last year, with its own totals and top song.
            rule.onNode(textIs("$lastYear") and hasClickAction()).performClick()
            waitFor(textIs("LISTENING TIME · $lastYear"))
            rule.onNode(textIs("1 day")).assertExists()
            assertTrue("Last year's top song should be listed", count(textIs(songs[2].title)) >= 1)
            rule.onNode(textIs("$year") and hasClickAction()).performClick()
            waitFor(textIs("LISTENING TIME · $year"))

            // Save the year as a playlist: it holds this year's played songs, best first.
            val saveButton = textIs("Save as playlist") and hasClickAction()
            rule.onNode(saveButton).performScrollTo()
            rule.waitForIdle()
            // Move the button clear of the mini player and the tab bar before tapping it.
            scrollPageUpPastChrome()
            rule.waitForIdle()
            rule.onNode(saveButton).performClick()
            waitFor(textIs("Saved as playlist · $year"))
            val saved = PlaylistStore.playlists.firstOrNull { it.name == "$year" }
            assertTrue("The year playlist should be saved", saved != null)
            assertEquals(listOf(songs[0].id, songs[1].id), saved!!.trackIds)
        } finally {
            StatsStore.replaceAll(context, before)
            PlaylistStore.playlists.filter { it.id !in playlistsBefore }.forEach { PlaylistStore.delete(context, it.id) }
        }
    }

    @Test
    fun sleepTimerBarShowsCountdownWithPauseAddTimeFadeAndTurnOff() {
        // Music plays and the countdown ticks, so the test clock runs by hand.
        rule.mainClock.autoAdvance = false
        // The bar's countdown reads "MM:SS". Song time is "00:SS" in this test and the
        // song's time left has a minus sign, so only the bar title matches these.
        fun timerText(pattern: String) = SemanticsMatcher("sleep timer countdown") { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { Regex(pattern).matches(it.text) } == true
        }
        val shortTimer = timerText("^(0[1-9]|10):\\d\\d$")
        val longTimer = timerText("^(30|31):\\d\\d$")
        fun countdownMs(matcher: SemanticsMatcher): Long? = rule.onAllNodes(matcher).fetchSemanticsNodes().firstOrNull()?.let { node ->
            val parts = node.config.getOrNull(SemanticsProperties.Text)!!.first().text.split(":")
            (parts[0].toLong() * 60 + parts[1].toLong()) * 1000
        }
        fun waitForCountdown(matcher: SemanticsMatcher, timeoutMs: Long, accept: (Long) -> Boolean): Long {
            var found = -1L
            pumpUntil(timeoutMs) {
                val ms = countdownMs(matcher)
                if (ms != null && accept(ms)) {
                    found = ms
                    true
                } else {
                    false
                }
            }
            return found
        }
        // Opens the sleep timer sheet from the player menu.
        fun pumpOpenSleepSheet() {
            pumpOpenThePlayerMenu()
            pumpClick(textIs("Sleep timer") and hasClickAction())
            pumpWaitFor(textIs("Start timer") and hasClickAction())
            pumpWaitFor(textIs("Extend to the end of the song"))
            pump(20)
        }
        val extendToggle = textIs("Extend to the end of the song") and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)
        fun extendChoice(): ToggleableState? = rule.onAllNodes(extendToggle).fetchSemanticsNodes().firstOrNull()
            ?.config?.getOrNull(SemanticsProperties.ToggleableState)
        // The switch sits at the right end of its row; a tap on the row's middle would miss it.
        fun pumpTapExtendSwitch() {
            pump()
            rule.onNode(extendToggle).performTouchInput { click(Offset(right - 54.dp.toPx(), centerY)) }
            pump(4)
        }
        try {
            // Start from the default: the extend switch off.
            AppSettings.setSleepExtendToEnd(context, false)
            pumpPlayLibrarySongs()
            pumpOpenThePlayer()

            // More options > Sleep timer opens the sheet on 30 minutes. A quick chip picks
            // 5 minutes (the wheel glides to it) and Start timer puts the bar in the player.
            pumpOpenSleepSheet()
            assertEquals(ToggleableState.Off, extendChoice())
            pumpClick(textIs("5 min") and hasClickAction())
            // Chip, readout and the wheel row all read "5 min" once the wheel rests on 5.
            pumpUntil(5_000) { count(textIs("5 min")) >= 3 }
            pump(10)
            pumpClick(textIs("Start timer") and hasClickAction())
            pumpWaitUntilGone(textIs("Start timer") and hasClickAction())
            pump(20)
            pumpWaitFor(descIs("Pause sleep timer"))
            pumpWaitFor(textIs("Sleep timer"))

            // The bar shows the countdown and it runs down.
            val startedMs = waitForCountdown(shortTimer, 3_000) { it in 280_000L..300_000L }
            val tickedMs = waitForCountdown(shortTimer, 5_000) { it < startedMs }
            assertTrue("The countdown should run down ($startedMs -> $tickedMs)", tickedMs < startedMs)

            // Pause freezes the countdown and the button turns into Resume.
            pumpClick(descIs("Pause sleep timer"))
            pumpWaitFor(textIs("Sleep timer · Paused"))
            pumpWaitFor(descIs("Resume sleep timer"))
            val pausedMs = waitForCountdown(shortTimer, 2_000) { true }
            Thread.sleep(1_000)
            pump(4)
            assertEquals("A paused countdown must not move", pausedMs, countdownMs(shortTimer))

            // Resume runs the countdown again; +5 min adds five minutes.
            pumpClick(descIs("Resume sleep timer"))
            pumpWaitUntilGone(textIs("Sleep timer · Paused"))
            pumpWaitFor(descIs("Pause sleep timer"))
            waitForCountdown(shortTimer, 4_000) { it < pausedMs }
            val beforeAddMs = waitForCountdown(shortTimer, 2_000) { true }
            pumpClick(textIs("+5 min"))
            waitForCountdown(shortTimer, 3_000) { it > beforeAddMs + 290_000L }

            // Turn off removes the bar.
            pumpClick(descIs("Turn off timer"))
            pumpWaitUntilGone(textIs("Sleep timer"))
            pump(10)
            assertEquals(0, count(descIs("Pause sleep timer")))

            // The wheel picks any minute and the extend switch is saved with the tap:
            // tap 31 min (the row below 30), turn the switch on and start. The bar shows
            // the 31 minute countdown.
            pumpOpenSleepSheet()
            assertEquals(ToggleableState.Off, extendChoice())
            pumpTapExtendSwitch()
            assertEquals(ToggleableState.On, extendChoice())
            pumpClick(textIs("31 min") and hasClickAction())
            pump(20)
            pumpClick(textIs("Start timer") and hasClickAction())
            pumpWaitUntilGone(textIs("Start timer") and hasClickAction())
            pump(20)
            pumpWaitFor(descIs("Pause sleep timer"))
            val customMs = waitForCountdown(longTimer, 3_000) { it in 30 * 60_000L..31 * 60_000L }
            assertTrue("A 31 minute timer should show about 31 minutes ($customMs)", customMs >= 30 * 60_000L)
            pumpClick(descIs("Turn off timer"))
            pumpWaitUntilGone(descIs("Pause sleep timer"))
            pumpWaitUntilGone(textIs("Sleep timer"))
            pump(10)

            // The sheet remembers the extend switch. Switched back off, End of current song
            // sets the bar to name the stop and offer only Turn off.
            pumpOpenSleepSheet()
            assertEquals(ToggleableState.On, extendChoice())
            pumpTapExtendSwitch()
            assertEquals(ToggleableState.Off, extendChoice())
            pumpClick(textIs("End of current song") and hasClickAction())
            pumpWaitUntilGone(textIs("Start timer") and hasClickAction())
            pumpWaitFor(textIs("End of current song"))
            pumpWaitFor(textIs("Sleep timer"))
            pumpWaitFor(descIs("Turn off timer"))
            assertEquals(0, count(descIs("Pause sleep timer")))
            assertEquals(0, count(textIs("+5 min")))
            // Turn off cancels the end-of-song timer in the service, which publishes Off.
            pumpClick(descIs("Turn off timer"))
            pumpWaitUntilGone(textIs("End of current song"))
            pumpWaitUntilGone(textIs("Sleep timer"))
            pump(10)

            // Fade-out: the bar shows the seconds left of the fade and only Turn off.
            // The service starts a fade when a countdown ends; the test puts the same
            // state on the session, so the fade look is checked without a five minute wait.
            SleepTimerSession.publish(SleepTimerState.Fading(SystemClock.elapsedRealtime() + 90_000L), fadeOut = true)
            pump(4)
            pumpWaitFor(textIs("Sleep timer · Fading out"))
            waitForCountdown(shortTimer, 2_000) { it in 80_000L..90_000L }
            assertEquals(0, count(descIs("Pause sleep timer")))
            assertEquals(0, count(textIs("+5 min")))
            // Turn off sends the cancel command to the service, which publishes Off.
            pumpClick(descIs("Turn off timer"))
            pumpWaitUntilGone(textIs("Sleep timer · Fading out"))
            pumpWaitUntilGone(textIs("Sleep timer"))
            pump(20)

            pumpCloseThePlayer()
            // The end-of-song timer may have paused the music when the song ended.
            if (count(descIs("Pause")) > 0) pumpPauseFromThePill()
        } finally {
            SleepTimerSession.reset()
            // The test leaves the extend switch off, as it found it.
            AppSettings.setSleepExtendToEnd(context, false)
            rule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun tagEditorDenySaysTheTagsWereNotChangedAndKeepsTheFile() {
        rule.waitUntil(WAIT) { LibraryCache.tracks.size >= 8 }
        val track = sortTracks(LibraryCache.tracks, SortOrder.Title).first()
        val uri = Uri.parse(track.uri)
        fun songBytes(): ByteArray =
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("The song file should be readable")
        // The editor saves through MediaStore; remember the song file as it is now.
        val before = songBytes()

        // Open the song's menu under Library > Songs and choose Edit tags.
        rule.onNode(textIs("Library") and hasClickAction()).performClick()
        waitFor(onLibraryPage)
        rule.onNode(descIs("Songs")).performClick()
        waitFor(textIs("Play"))
        rule.waitForIdle()
        rule.onAllNodes(descIs("More options")).onFirst().performClick()
        waitFor(textIs("Edit tags") and hasClickAction())
        rule.onNode(textIs("Edit tags") and hasClickAction()).performClick()

        // The editor reads the tags of the song in the first row; change the title so a
        // save would really rewrite the song.
        val titleField = hintIs("Title") and hasSetTextAction()
        waitFor(titleField and hasText(track.title))
        rule.onNode(titleField).performTextReplacement("${track.title} Denied")
        rule.onNode(textIs("Save") and hasClickAction()).performScrollTo().performClick()

        // Android asks whether Phonokeep may change another app's audio file: tap Deny.
        tapSystemDialogButton("Deny")

        // The editor says the tags were not changed, and the file is byte for byte the same.
        val notChanged = textIs("The tags were not changed.")
        waitFor(notChanged)
        rule.onNode(notChanged).performScrollTo().assertIsDisplayed()
        assertTrue("The song file must stay unchanged after Deny", before.contentEquals(songBytes()))
    }

    /**
     * Finds a button named [label] in a system dialog (such as the media write request's
     * Deny) and clicks it. Compose tests cannot see system dialogs, so the dialog is read
     * and clicked through UiAutomation's accessibility tree instead.
     */
    private fun tapSystemDialogButton(label: String) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        // Let UiAutomation see every window, so the dialog is found whichever window is active.
        runCatching {
            val info = automation.serviceInfo
            info.flags = info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            automation.serviceInfo = info
        }
        val deadline = SystemClock.uptimeMillis() + WAIT
        var seen = emptyList<String>()
        while (SystemClock.uptimeMillis() < deadline) {
            val roots = ArrayList<AccessibilityNodeInfo>()
            runCatching { automation.windows }.getOrNull()?.forEach { window -> window.root?.let { roots.add(it) } }
            automation.rootInActiveWindow?.let { root -> if (roots.none { it == root }) roots.add(root) }
            // Keep the screen texts, so a changed dialog wording can be read from a failed run.
            seen = roots.flatMap { nodeTexts(it) }.distinct().take(40)
            for (root in roots) {
                val button = findSystemButton(root, label)
                if (button != null && button.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
            }
            Thread.sleep(100)
        }
        throw AssertionError("The system dialog button \"$label\" did not appear; screen texts: $seen")
    }

    /** The texts and labels in the accessibility tree under [node]. */
    private fun nodeTexts(node: AccessibilityNodeInfo): List<String> {
        val texts = listOfNotNull(node.text?.toString(), node.contentDescription?.toString())
            .filter { it.isNotBlank() }
            .toMutableList()
        for (index in 0 until node.childCount) {
            node.getChild(index)?.let { child -> texts.addAll(nodeTexts(child)) }
        }
        return texts
    }

    /** The clickable node named [label] in the accessibility tree under [node], if there is one. */
    private fun findSystemButton(node: AccessibilityNodeInfo, label: String): AccessibilityNodeInfo? {
        val texts = listOfNotNull(node.text?.toString(), node.contentDescription?.toString())
        if (texts.any { it.equals(label, ignoreCase = true) }) {
            var target: AccessibilityNodeInfo? = node
            while (target != null && !target.isClickable) target = target.parent
            if (target != null) return target
        }
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            findSystemButton(child, label)?.let { return it }
        }
        return null
    }

    private fun pressBack() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
    }

    private val opensSearch = SemanticsMatcher("opens search") { node ->
        node.config.getOrNull(SemanticsActions.OnClick)?.label == "Search"
    }

    private fun hintIs(text: String): SemanticsMatcher =
        SemanticsMatcher.expectValue(SemanticsProperties.HintText, text)

    private val opensThePlayer = SemanticsMatcher("opens the player") { node ->
        node.config.getOrNull(SemanticsActions.OnClick)?.label == "Open player"
    }

    // The Library page is the only page with the Settings gear in its header, so
    // the page can be found whatever name is saved in the profile. (The Home
    // avatar and the Library profile row both open Edit profile.)
    private val onLibraryPage = descIs("Settings")

    private fun textIs(text: String): SemanticsMatcher = hasText(text, substring = false)

    private fun descIs(text: String): SemanticsMatcher =
        SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf(text))

    private fun count(text: String): Int = rule.onAllNodesWithText(text).fetchSemanticsNodes().size

    private fun count(matcher: SemanticsMatcher): Int = rule.onAllNodes(matcher).fetchSemanticsNodes().size

    private fun savedThemeMode(): CodaThemeMode = CodaThemeMode.fromName(
        context.getSharedPreferences("phonokeep_settings", Context.MODE_PRIVATE).getString("theme_mode", null),
    )

    // --- Helpers for the automatic clock (the default) ---------------------------

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil(WAIT) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitFor(condition: () -> Boolean) {
        rule.waitUntil(WAIT) { condition() }
    }

    private fun waitUntilGone(matcher: SemanticsMatcher) {
        rule.waitUntil(WAIT) { rule.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    // --- Helpers for the manual clock (mainClock.autoAdvance = false) -------------

    /** Runs [frames] frames of the test clock and waits until layout has settled. */
    private fun pump(frames: Int = 1) {
        repeat(frames) { rule.mainClock.advanceTimeByFrame() }
        rule.waitForIdle()
    }

    private fun pumpClick(matcher: SemanticsMatcher) {
        pump()
        rule.onNode(matcher).performClick()
        pump(2)
    }

    private fun pumpWaitFor(matcher: SemanticsMatcher, timeoutMs: Long = WAIT) {
        pumpUntil(timeoutMs) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun pumpWaitUntilGone(matcher: SemanticsMatcher, timeoutMs: Long = WAIT) {
        pumpUntil(timeoutMs) { rule.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun pumpUntil(timeoutMs: Long, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (true) {
            pump()
            if (condition()) return
            if (SystemClock.uptimeMillis() > deadline) {
                val tree = runCatching { rule.onRoot().printToString(maxDepth = 12) }.getOrElse { "(no tree: $it)" }
                throw AssertionError("Timed out after $timeoutMs ms; screen:\n$tree")
            }
            Thread.sleep(40)
        }
    }

    // --- Helpers for the song swipe tests (manual clock) --------------------------

    /**
     * The first [count] songs of the Library > Songs order (by title). They need different
     * titles, so the title checks can tell them apart.
     */
    private fun firstSongs(count: Int): List<Track> {
        // The app shell loads the library again for each new activity: wait until it is in.
        pumpUntil(WAIT) { LibraryCache.tracks.size >= count }
        val songs = sortTracks(LibraryCache.tracks, SortOrder.Title).take(count)
        assertTrue("This test needs $count songs with different titles", songs.size == count && songs.map { it.title }.distinct().size == count)
        return songs
    }

    /** Opens Library > Songs, plays the whole list, and waits for the mini player pill to rest. */
    private fun pumpPlayLibrarySongs() {
        pumpClick(textIs("Library") and hasClickAction())
        pumpWaitFor(onLibraryPage)
        pump(30) // let the page transition finish
        pumpClick(descIs("Songs"))
        pumpWaitFor(textIs("Play"))
        pump(30)
        pumpClick(textIs("Play"))
        pumpWaitFor(opensThePlayer)
        pump(45) // the mini player slides in; tap it only when it rests
    }

    /** Like pumpPlayLibrarySongs, but pauses at once from the pill so no song plays to its end. */
    private fun pumpPlayLibrarySongsPaused() {
        pumpClick(textIs("Library") and hasClickAction())
        pumpWaitFor(onLibraryPage)
        pump(30) // let the page transition finish
        pumpClick(descIs("Songs"))
        pumpWaitFor(textIs("Play"))
        pump(30)
        pumpClick(textIs("Play"))
        pumpWaitFor(descIs("Pause"))
        pump(4)
        pumpClick(descIs("Pause"))
        pumpWaitFor(descIs("Play"))
        pump(10)
    }

    /** Taps the pill and waits for Now Playing to slide in. */
    private fun pumpOpenThePlayer() {
        pumpClick(opensThePlayer)
        pumpWaitFor(descIs("Queue"))
        pump(40) // let the slide-in finish
    }

    /** Taps Close player and waits for the mini player pill to slide back in. */
    private fun pumpCloseThePlayer() {
        pumpClick(descIs("Close player"))
        pump(4)
        pumpWaitUntilGone(descIs("Queue"))
        pumpWaitFor(opensThePlayer)
        pump(45) // the mini player slides in; swipe it only when it rests
    }

    /** Pauses the music from the mini player, so the test leaves no music playing. */
    private fun pumpPauseFromThePill() {
        pumpWaitFor(descIs("Pause"))
        pumpClick(descIs("Pause"))
        pumpWaitFor(descIs("Play"))
    }

    /** The player page's chevron button: its "More options" sits next to the Like button. */
    private val playerMore = descIs("More options") and
        (hasAnySibling(descIs("Add to Liked Songs")) or hasAnySibling(descIs("Remove from Liked Songs")))

    private val shuffleToggle = descIs("Shuffle") and SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)

    private val repeatToggle = (descIs("Repeat") or descIs("Repeat one")) and
        SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)

    /** Opens the player page's expand menu (Shuffle, Repeat, Sleep timer, Device output, More options). */
    private fun pumpOpenThePlayerMenu() {
        if (count(shuffleToggle) > 0) return
        repeat(4) {
            pumpClick(playerMore)
            pump(30)
            if (count(shuffleToggle) > 0) return
        }
        pumpWaitFor(shuffleToggle)
    }

    /** Taps the dimmed rest of the player to close the expand menu again. */
    private fun pumpCloseThePlayerMenu() {
        if (count(shuffleToggle) == 0) return
        pump()
        rule.onRoot().performTouchInput { click(Offset(width * 0.14f, height * 0.5f)) }
        pump(20)
        pumpWaitUntilGone(shuffleToggle)
        pump(4)
    }

    /** The spoken label and the on/off state of a toggle in the player's expand menu. */
    private fun transportToggle(matcher: SemanticsMatcher): Pair<String, ToggleableState> {
        pumpOpenThePlayerMenu()
        val node = rule.onNode(matcher).fetchSemanticsNode()
        val label = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString()
        val state = node.config.getOrNull(SemanticsProperties.ToggleableState) ?: ToggleableState.Indeterminate
        return label to state
    }

    /** Opens the expand menu and taps Shuffle and Repeat until they show the wanted choices, then closes it. */
    private fun pumpSetTransport(shuffleChoice: Pair<String, ToggleableState>, repeatChoice: Pair<String, ToggleableState>) {
        pumpOpenThePlayerMenu()
        pumpToggle(shuffleToggle, "Shuffle", shuffleChoice)
        pumpToggle(repeatToggle, "Repeat", repeatChoice)
        pumpCloseThePlayerMenu()
    }

    /** Taps a menu toggle until it shows the wanted choice (repeat cycles Off, All, One). */
    private fun pumpToggle(matcher: SemanticsMatcher, name: String, wanted: Pair<String, ToggleableState>) {
        repeat(3) {
            if (transportToggle(matcher) == wanted) return
            pumpClick(matcher)
            pump(4)
        }
        val shows = transportToggle(matcher)
        assertTrue("$name should show $wanted, but shows $shows", shows == wanted)
    }

    /** The texts the mini player pill shows: the song title and the artist. */
    private fun pillTexts(): List<String> =
        rule.onNode(opensThePlayer).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

    /** A text on its own (the title on Now Playing), not the text of a clickable row such as a song list entry. */
    private val notClickable = SemanticsMatcher("not clickable") { node ->
        node.config.getOrNull(SemanticsActions.OnClick) == null
    }

    /** Asserts that Now Playing shows [track]'s title and not [other]'s; the song list behind the player stays composed. */
    private fun assertNowPlayingSong(track: Track, other: Track) {
        assertEquals("The player should show \"${track.title}\"", 1, count(textIs(track.title) and notClickable))
        assertEquals("The player should not show \"${other.title}\"", 0, count(textIs(other.title) and notClickable))
    }

    /** Asserts that the mini player pill shows [track]'s title and not [other]'s. */
    private fun assertPillShows(track: Track, other: Track) {
        val texts = pillTexts()
        assertTrue("The mini player should show \"${track.title}\", but shows $texts", track.title in texts)
        assertFalse("The mini player should not show \"${other.title}\", but shows $texts", other.title in texts)
    }

    /** The cover on Now Playing. [SemanticsNode.positionInRoot] follows the slide; the bounds are clipped by its window. */
    private fun nowPlayingCover(title: String): SemanticsNode =
        rule.onNode(descIs("Cover art for $title")).fetchSemanticsNode()

    /** The title inside the mini player pill: the pill stays still and the song inside it slides. */
    private fun pillTitle(title: String): SemanticsNode =
        rule.onNode(textIs(title) and hasAnyAncestor(opensThePlayer), useUnmergedTree = true).fetchSemanticsNode()

    /** Pumps frames until Now Playing shows [track]'s title. */
    private fun pumpWaitForSong(track: Track) {
        pumpUntil(WAIT) { count(textIs(track.title) and notClickable) == 1 }
    }

    /** Pumps frames until the mini player pill shows [track]'s title. */
    private fun pumpWaitForPillSong(track: Track) {
        pumpUntil(WAIT) { pillTexts().contains(track.title) }
    }

    /** Pumps frames until the pill shows [title], and returns where the title sits on that first frame. */
    private fun pumpWaitForPillTitle(title: String): Float {
        // The chrome stays in the unmerged tree under the player, so wait for it in the merged tree first.
        pumpUntil(WAIT) { count(opensThePlayer) == 1 }
        pump() // the pending slide starts when the player fully closes
        var x = Float.NaN
        pumpUntil(WAIT) {
            val nodes = rule.onAllNodes(textIs(title) and hasAnyAncestor(opensThePlayer), useUnmergedTree = true).fetchSemanticsNodes()
            if (nodes.size == 1) x = nodes.single().positionInRoot.x
            nodes.size == 1
        }
        return x
    }

    /** Pumps frames until Now Playing shows the cover of [title], and returns where it sits on that first frame. */
    private fun pumpWaitForNowPlayingCover(title: String): Float {
        var x = Float.NaN
        pumpUntil(WAIT) {
            val nodes = rule.onAllNodes(descIs("Cover art for $title")).fetchSemanticsNodes()
            if (nodes.size == 1) x = nodes.single().positionInRoot.x
            nodes.size == 1
        }
        return x
    }

    /** Pumps frames until the Queue page has closed and the player page is back. */
    private fun pumpWaitForPlayerPage() {
        pumpUntil(WAIT) { count(textIs("NOW PLAYING")) == 0 && count(descIs("Lyrics") and hasClickAction()) == 1 }
    }

    /** Pumps frames until the cover of [title] has slid at least [minShift] px away from [restLeft], and returns where it is. */
    private fun pumpWaitForCoverShift(title: String, restLeft: Float, minShift: Float): Float {
        var x = Float.NaN
        pumpUntil(WAIT) {
            val nodes = rule.onAllNodes(descIs("Cover art for $title")).fetchSemanticsNodes()
            if (nodes.size == 1) x = nodes.single().positionInRoot.x
            nodes.size == 1 && kotlin.math.abs(x - restLeft) > minShift
        }
        return x
    }

    /** Opens the Queue page from the deck card on Now Playing, where the Queue card can sit behind the Lyrics card. */
    private fun pumpOpenTheQueue() {
        pump()
        pumpWaitFor(descIs("Queue") and hasClickAction())
        rule.onNode(descIs("Queue")).performSemanticsAction(SemanticsActions.OnClick)
        pumpWaitFor(textIs("NOW PLAYING"))
        pump(30) // let the page open finish
    }

    /**
     * Taps the row of [track] on the Queue page. The song list behind the player stays
     * composed and its rows match the same title, so the queue row is the last match:
     * the Now Playing layer is composed after the page behind it.
     */
    private fun pumpPickInQueue(track: Track) {
        pump()
        rule.onAllNodes(textIs(track.title) and hasClickAction()).onLast().performClick()
        pump(2)
    }

    /** The top of [title]'s row on the Queue page, in screen px. The queue row is the last clickable node with the title. */
    private fun queueRowTop(title: String): Float =
        rule.onAllNodes(textIs(title) and hasClickAction()).fetchSemanticsNodes().last().positionInRoot.y

    /** A song row on the playlist page. The mini player pill may show the same title, so the pill is left out. */
    private val notThePill = SemanticsMatcher("not the player pill") { node ->
        node.config.getOrNull(SemanticsActions.OnClick)?.label != "Open player"
    }

    private fun playlistRow(title: String): SemanticsMatcher = textIs(title) and hasClickAction() and notThePill

    /** The top of [title]'s row on the playlist page, in screen px. */
    private fun playlistRowTop(title: String): Float =
        rule.onNode(playlistRow(title)).fetchSemanticsNode().positionInRoot.y

    /** The saved song ids of the playlist with [id], in order. */
    private fun orderInStore(id: String): List<Long> =
        PlaylistStore.playlists.firstOrNull { it.id == id }?.trackIds.orEmpty()

    /** The colour of the screen at [point] px, read from a screen capture. */
    private fun backdropColour(point: Offset): Color {
        val screen = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            ?: error("The screen should be captured")
        val pixel = screen.getPixel(point.x.toInt(), point.y.toInt())
        screen.recycle()
        return Color(pixel)
    }

    /** Waits until the colour at [point] holds still for a moment, and returns it. */
    private fun settledBackdropColour(point: Offset): Color {
        var last = backdropColour(point)
        var same = 0
        val deadline = SystemClock.uptimeMillis() + WAIT
        while (SystemClock.uptimeMillis() < deadline && same < 3) {
            Thread.sleep(150)
            rule.waitForIdle()
            val next = backdropColour(point)
            same = if (next == last) same + 1 else 0
            last = next
        }
        return last
    }

    /** Waits until the colour at [point] meets [wanted], and returns the last colour seen. */
    private fun waitForBackdropColour(point: Offset, wanted: (Color) -> Boolean): Color {
        var colour = backdropColour(point)
        val deadline = SystemClock.uptimeMillis() + WAIT
        while (SystemClock.uptimeMillis() < deadline && !wanted(colour)) {
            Thread.sleep(150)
            rule.waitForIdle()
            colour = backdropColour(point)
        }
        return colour
    }

    /** Drags the Now Playing cover from one fraction of the screen width to another. */
    private fun dragCover(from: Float, to: Float, durationMillis: Long) {
        rule.onRoot().performTouchInput {
            // In the tall layout the cover is centered on the screen, a third of the way down.
            val y = height * 0.33f
            swipe(start = Offset(width * from, y), end = Offset(width * to, y), durationMillis = durationMillis)
        }
    }

    /** Drags the mini player pill from one fraction of its width to another, along its middle. */
    private fun dragPill(from: Float, to: Float, durationMillis: Long) {
        rule.onNode(opensThePlayer).performTouchInput {
            val y = height / 2f
            swipe(start = Offset(width * from, y), end = Offset(width * to, y), durationMillis = durationMillis)
        }
    }

    /** Drags the mini player pill straight up by [by] dp along its middle. */
    private fun liftPill(by: Dp, durationMillis: Long) {
        val distance = with(rule.density) { by.toPx() }
        rule.onNode(opensThePlayer).performTouchInput {
            swipe(start = center, end = Offset(center.x, center.y - distance), durationMillis = durationMillis)
        }
    }

    /**
     * Scrolls the open page up by a quarter of its height, with no fling, so a card near
     * the bottom of the page moves clear of the mini player and the tabs.
     */
    private fun scrollPageUpPastChrome() {
        rule.onRoot().performTouchInput {
            val x = width * 0.5f
            val from = height * 0.62f
            swipeWithVelocity(
                start = Offset(x, from),
                end = Offset(x, from - height * 0.25f),
                endVelocity = 0f,
                durationMillis = 400,
            )
        }
    }

    /** Pulls the open page down by [by] dp from near its top, along the middle of the screen. */
    private fun pullPageDown(by: Dp, durationMillis: Long) {
        val distance = with(rule.density) { by.toPx() }
        rule.onRoot().performTouchInput {
            val x = width * 0.5f
            val y = height * 0.24f
            swipe(start = Offset(x, y), end = Offset(x, y + distance), durationMillis = durationMillis)
        }
    }

    companion object {
        /** Test playlists that a killed run can leave behind, by name prefix. */
        private val TEST_PLAYLIST_PREFIXES = listOf("Order Test ", "Long Test ", "UI Test ")

        /**
         * Runs before the activity rule launches the app, so the app comes up past the
         * first-launch welcome tour. Test playlists left by a killed run are removed, so
         * the playlists page starts the same on every run.
         */
        @JvmStatic
        @BeforeClass
        fun prepareTheApp() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            AppSettings.setOnboardingComplete(context, true)
            PlaylistStore.load(context)
            PlaylistStore.playlists
                .filter { playlist -> TEST_PLAYLIST_PREFIXES.any { playlist.name.startsWith(it) } }
                .forEach { playlist -> PlaylistStore.delete(context, playlist.id) }
        }

        const val WAIT = 20_000L

        /** Frames to pump after a short or an empty-side drag: 480 ms, enough to settle the spring back. */
        const val SETTLED = 30

        /** Frames to pump for the 260 ms entrance slide to finish: 384 ms. */
        const val SLIDE_FRAMES = 24

        /** How far a sliding song must start beside its resting place, at least, to count as slid in from the side. */
        val MIN_SLIDE_SHIFT = 24.dp

        /** Shuffle and repeat off: the first song of the queue has no song before it. */
        val SHUFFLE_OFF = "Shuffle" to ToggleableState.Off
        val REPEAT_OFF = "Repeat" to ToggleableState.Off

        /** Repeat All on: Next on the last song wraps to the first and Previous on the first wraps to the last. */
        val REPEAT_ALL = "Repeat" to ToggleableState.On
    }
}
