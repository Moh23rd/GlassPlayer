package app.phonokeep.player

import app.phonokeep.player.playlist.Playlist
import app.phonokeep.player.playlist.SmartRules
import app.phonokeep.player.playlist.SmartSort
import app.phonokeep.player.playlist.moveTrackInPlaylist
import app.phonokeep.player.playlist.newSmartPlaylist
import app.phonokeep.player.playlist.removeTrackAt
import app.phonokeep.player.playlist.renamePlaylist
import app.phonokeep.player.playlist.renameSmartPlaylist
import app.phonokeep.player.playlist.sanitizeSmartRules
import app.phonokeep.player.playlist.uniquePlaylistName
import app.phonokeep.player.playlist.updateSmartRules
import app.phonokeep.player.ui.rulesFromEditor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The playlist and smart playlist editor sheets: the rule builder and the
 * library logic the sheets call, plus source checks that every edit control
 * reaches [app.phonokeep.player.playlist.PlaylistStore].
 */
class PlaylistEditingTest {

    // --- Smart rule editor fields ---------------------------------------------------

    @Test
    fun editorFieldsBecomeCleanedRulesWithMinutesInSeconds() {
        val rules = rulesFromEditor(
            artist = "  Rock  ",
            genre = "",
            album = "Late",
            title = "Night",
            likedOnly = true,
            minMinutes = "3",
            maxMinutes = "6",
            addedDays = "30",
            limit = "10",
            sort = SmartSort.Artist,
        )
        assertEquals(
            SmartRules(
                artist = "Rock",
                album = "Late",
                title = "Night",
                likedOnly = true,
                minDurationSec = 180,
                maxDurationSec = 360,
                addedWithinDays = 30,
                limit = 10,
                sort = SmartSort.Artist,
            ),
            sanitizeSmartRules(rules),
        )
    }

    @Test
    fun blankAndBadRuleNumbersMeanAny() {
        val rules = sanitizeSmartRules(
            rulesFromEditor(
                artist = "",
                genre = "",
                album = "",
                title = "",
                likedOnly = false,
                minMinutes = "",
                maxMinutes = "abc",
                addedDays = "-4",
                limit = "  ",
                sort = SmartSort.Title,
            ),
        )
        assertEquals(0, rules.minDurationSec)
        assertEquals(0, rules.maxDurationSec)
        assertEquals(0, rules.addedWithinDays)
        assertEquals(0, rules.limit)
        assertTrue(rules.isEmpty)
    }

    @Test
    fun aLongestLengthBelowTheShortestFollowsTheShortest() {
        val rules = sanitizeSmartRules(
            rulesFromEditor("", "", "", "", false, minMinutes = "6", maxMinutes = "3", "", "", SmartSort.Title),
        )
        assertEquals(360, rules.minDurationSec)
        assertEquals(360, rules.maxDurationSec)
    }

    @Test
    fun hugeRuleNumbersAreCappedBeforeTheyCanOverflow() {
        val rules = rulesFromEditor("", "", "", "", false, "999999999", "999999999", "999999999", "999999999", SmartSort.Title)
        assertEquals(100_000 * 60, rules.minDurationSec)
        assertEquals(100_000 * 60, rules.maxDurationSec)
        assertEquals(100_000, rules.addedWithinDays)
        assertEquals(100_000, rules.limit)
    }

    @Test
    fun theSortChipsFollowTheSmartSortEntries() {
        val sorts = SmartSort.entries
        assertEquals(listOf("Title", "Artist", "Recently added", "Longest"), sorts.map { it.label })
        sorts.forEach { sort ->
            val picked = rulesFromEditor("", "", "", "", false, "", "", "", "", sort).sort
            assertEquals(sorts.indexOf(sort), sorts.indexOf(picked))
        }
    }

    // --- Regular playlist edits the sheet makes -------------------------------------

    @Test
    fun movingASongOneStepSwapsItWithItsNeighbour() {
        val lists = listOf(Playlist(id = "p-1", name = "Road", trackIds = listOf(1L, 2L, 3L)))
        val up = moveTrackInPlaylist(lists, "p-1", 2, 1)
        assertEquals(listOf(1L, 3L, 2L), up.single().trackIds)
        val down = moveTrackInPlaylist(lists, "p-1", 0, 1)
        assertEquals(listOf(2L, 1L, 3L), down.single().trackIds)
    }

    @Test
    fun movesOutsideTheListChangeNothing() {
        val lists = listOf(Playlist(id = "p-1", name = "Road", trackIds = listOf(1L, 2L, 3L)))
        assertSame(lists, moveTrackInPlaylist(lists, "p-1", 0, -1))
        assertSame(lists, moveTrackInPlaylist(lists, "p-1", 2, 3))
    }

    @Test
    fun removingASongTakesOneEntryAtTheTouchedRow() {
        val lists = listOf(Playlist(id = "p-1", name = "Road", trackIds = listOf(1L, 2L, 2L, 3L)))
        val removed = removeTrackAt(lists, "p-1", 1)
        assertEquals(listOf(1L, 2L, 3L), removed.single().trackIds)
        assertSame(lists, removeTrackAt(lists, "p-1", 9))
    }

    @Test
    fun renamingTrimsTheNameAndTheStoreKeepsNamesUnique() {
        val lists = listOf(Playlist(id = "p-1", name = "Road", trackIds = listOf(1L)))
        assertEquals("Night Drive", renamePlaylist(lists, "p-1", "  Night Drive  ").single().name)
        assertEquals("road 2", uniquePlaylistName("road", listOf("ROAD", "Other")))
        assertEquals("Road Trip 2", uniquePlaylistName("Road Trip", listOf("road trip")))
    }

    // --- Smart playlist edits the sheet makes ---------------------------------------

    @Test
    fun creatingASmartPlaylistCleansItsNameAndRules() {
        val rules = rulesFromEditor("Rock", "", "", "", true, "2", "", "7", "5", SmartSort.Recent)
        val created = newSmartPlaylist("s-1", "  Late Night  ", rules, nowMs = 1_000L)
        assertEquals("s-1", created.id)
        assertEquals("Late Night", created.name)
        assertEquals(120, created.rules.minDurationSec)
        assertEquals(7, created.rules.addedWithinDays)
        assertEquals(5, created.rules.limit)
        assertEquals(SmartSort.Recent, created.rules.sort)
        assertTrue(created.rules.likedOnly)
        assertEquals(1_000L, created.updatedAt)
    }

    @Test
    fun changingTheRulesAndNameOfASavedSmartPlaylistKeepsTheRest() {
        val saved = newSmartPlaylist("s-1", "Old name", SmartRules(artist = "Jazz"), nowMs = 1_000L)
        val list = listOf(saved)
        val renamed = renameSmartPlaylist(list, "s-1", "  New name  ", nowMs = 2_000L)
        assertEquals("New name", renamed.single().name)
        assertEquals(SmartRules(artist = "Jazz"), renamed.single().rules)
        assertEquals("New name", newSmartPlaylist("s-1", renamed.single().name, renamed.single().rules).name)

        val rules = rulesFromEditor("Rock", "", "", "", false, "1", "4", "", "5", SmartSort.Longest)
        val updated = updateSmartRules(renamed, "s-1", rules, nowMs = 3_000L)
        assertEquals("New name", updated.single().name)
        assertEquals(60, updated.single().rules.minDurationSec)
        assertEquals(240, updated.single().rules.maxDurationSec)
        assertEquals(5, updated.single().rules.limit)
        assertEquals(SmartSort.Longest, updated.single().rules.sort)
        assertEquals(3_000L, updated.single().updatedAt)
        assertEquals(1_000L, updated.single().createdAt)
    }

    @Test
    fun anEmptySmartRulesSetMatchesAllSongs() {
        val rules = sanitizeSmartRules(rulesFromEditor("", "", "", "", false, "", "", "", "", SmartSort.Title))
        assertTrue(rules.isEmpty)
        assertFalse(rules.likedOnly)
    }

    // --- Wiring in the sheet source ---------------------------------------------------

    @Test
    fun theSheetsOfferEveryPlaylistEditTheStoreSupports() {
        val sheet = sourceFile("ui/PlaylistEditSheets.kt").readText()
        assertTrue(sheet.contains("fun EditPlaylistSheet(controller: CodaController, playlistId: String)"))
        assertTrue(sheet.contains("fun SmartPlaylistSheet(controller: CodaController, smartId: String?)"))
        listOf(
            "PlaylistStore.rename(context, playlistId, name.trim())",
            "PlaylistStore.moveTrack(context, playlistId, index, index - 1)",
            "PlaylistStore.moveTrack(context, playlistId, index, index + 1)",
            "PlaylistStore.removeAt(context, playlistId, index)",
            "PlaylistStore.createSmart(context, name.trim().ifEmpty { \"New smart playlist\" }, built)",
            "PlaylistStore.renameSmart(context, existing.id, name.trim().ifEmpty { existing.name })",
            "PlaylistStore.updateSmartRules(context, existing.id, built)",
            "PlaylistStore.deleteSmart(context, existing.id)",
            "controller.open(CodaDetail.Smart(created.id))",
        ).forEach { call -> assertTrue("PlaylistEditSheets.kt should call $call", sheet.contains(call)) }
        assertTrue(sheet.contains("SheetTitle(\"Edit playlist\")"))
        assertTrue(sheet.contains("SheetTitle(if (existing == null) \"New smart playlist\" else \"Edit smart playlist\")"))
        assertTrue(sheet.contains("ChipRow(sorts.map { it.label }, sorts.indexOf(sort)) { sort = sorts[it] }"))
        assertTrue(sheet.contains("SheetToggle(\"Liked songs only\", checked = likedOnly) { likedOnly = it }"))
        assertTrue(sheet.contains("SheetAction(CodaIcons.Trash, \"Delete smart playlist\", destructive = true)"))
        assertFalse(sheet.contains("androidx.compose.material"))
    }

    @Test
    fun playlistEditingAndSmartCreationAreWiredIntoTheApp() {
        val app = sourceFile("ui/CodaApp.kt").readText()
        listOf(
            "data class EditPlaylist(val id: String) : CodaSheetState",
            "data class SmartPlaylist(val id: String?) : CodaSheetState",
            "is CodaSheetState.EditPlaylist -> EditPlaylistSheet(controller, state.id)",
            "is CodaSheetState.SmartPlaylist -> SmartPlaylistSheet(controller, state.id)",
            "SheetAction(CodaIcons.Pencil, \"Edit playlist\") { controller.sheet = CodaSheetState.EditPlaylist(playlist.id) }",
        ).forEach { line -> assertTrue("CodaApp.kt should contain $line", app.contains(line)) }
        val detail = sourceFile("ui/DetailScreens.kt").readText()
        assertTrue(detail.contains("CircleButton(CodaIcons.Pencil, onClick = { controller.sheet = CodaSheetState.SmartPlaylist(smart.id) }"))
        val library = sourceFile("ui/LibraryScreen.kt").readText()
        assertTrue(library.contains("onClick = { controller.sheet = CodaSheetState.SmartPlaylist(null) }"))
    }

    private fun sourceFile(relative: String): File {
        val direct = File("src/main/java/app/phonokeep/player/$relative")
        return if (direct.isFile) direct else File("app/src/main/java/app/phonokeep/player/$relative")
    }
}
