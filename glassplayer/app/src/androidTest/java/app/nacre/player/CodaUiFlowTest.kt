package app.nacre.player

import android.Manifest
import android.content.Context
import android.os.SystemClock
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.swipeDown
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import app.nacre.player.playlist.PlaylistStore
import app.nacre.player.settings.AppSettings
import app.nacre.player.ui.theme.CodaThemeMode
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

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

        // The seek bar and the volume bar are sliders with a spoken label and a value,
        // and the shuffle and repeat toggles report whether they are on. The saved
        // playback state decides whether they start on or off.
        val seek = descIs("Playback position") and SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)
        rule.onNode(seek).assertIsDisplayed()
        rule.onNode(descIs("Volume") and SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).assertExists()
        val isToggle = SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)
        rule.onNode(descIs("Shuffle") and isToggle).assertExists()
        rule.onNode((descIs("Repeat") or descIs("Repeat one")) and isToggle).assertExists()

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
    private val onLibraryPage = SemanticsMatcher.expectValue(
        SemanticsProperties.ContentDescription,
        listOf("Settings"),
    )

    private fun textIs(text: String): SemanticsMatcher = hasText(text, substring = false)

    private fun descIs(text: String): SemanticsMatcher =
        SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf(text))

    private fun count(text: String): Int = rule.onAllNodesWithText(text).fetchSemanticsNodes().size

    private fun count(matcher: SemanticsMatcher): Int = rule.onAllNodes(matcher).fetchSemanticsNodes().size

    private fun savedThemeMode(): CodaThemeMode = CodaThemeMode.fromName(
        context.getSharedPreferences("nacre_settings", Context.MODE_PRIVATE).getString("theme_mode", null),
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

    private companion object {
        const val WAIT = 20_000L
    }
}
