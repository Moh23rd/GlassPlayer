package app.phonokeep.player

import app.phonokeep.player.data.Track
import app.phonokeep.player.library.allSelected
import app.phonokeep.player.library.batchLikeValue
import app.phonokeep.player.library.foldersToHide
import app.phonokeep.player.library.hiddenFolderRows
import app.phonokeep.player.library.selectedTracks
import app.phonokeep.player.library.toggleSelected
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SelectionLogicTest {
    private fun track(id: Long, folder: String = "Music/Phonokeep/Golden Hour", title: String = "Song $id") = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = "Artist",
        album = "Album",
        durationMs = 180_000L,
        dateAddedSec = 1_700_000_000L,
        folder = folder,
    )

    // --- Picking songs ------------------------------------------------------------

    @Test
    fun toggleSelected_addsAndRemovesInPickOrder() {
        var picked = emptySet<Long>()
        picked = toggleSelected(picked, 5L)
        picked = toggleSelected(picked, 2L)
        picked = toggleSelected(picked, 9L)
        assertEquals(listOf(5L, 2L, 9L), picked.toList())

        picked = toggleSelected(picked, 2L)
        assertEquals(listOf(5L, 9L), picked.toList())

        // Picking the same song again later puts it at the end, so batch order follows the taps.
        picked = toggleSelected(picked, 5L)
        picked = toggleSelected(picked, 5L)
        assertEquals(listOf(9L, 5L), picked.toList())
    }

    @Test
    fun allSelected_requiresEveryVisibleSongAndANonEmptyList() {
        assertFalse(allSelected(emptySet(), emptyList()))
        assertFalse(allSelected(setOf(1L), emptyList()))
        assertTrue(allSelected(setOf(1L, 2L), listOf(1L, 2L)))
        assertFalse(allSelected(setOf(1L), listOf(1L, 2L)))
        // Picks outside the visible list (for example after a search filter) do not hide a missing pick.
        assertTrue(allSelected(setOf(1L, 2L, 99L), listOf(1L, 2L)))
    }

    @Test
    fun selectedTracks_keepPickOrderAndSkipSongsThatLeftTheLibrary() {
        val songs = listOf(track(1L), track(2L), track(3L))
        val picked = linkedSetOf(3L, 1L, 77L)
        assertEquals(listOf(3L, 1L), selectedTracks(songs, picked).map { it.id })
        assertTrue(selectedTracks(songs, emptySet()).isEmpty())
    }

    // --- Batch like ---------------------------------------------------------------

    @Test
    fun batchLikeValue_likesWhenAnyPickedSongIsNotLiked() {
        val songs = listOf(track(1L), track(2L))
        assertTrue("nothing liked yet: the batch likes them", batchLikeValue(songs, emptySet()))
        assertTrue("one liked, one not: the batch likes them all", batchLikeValue(songs, setOf(1L)))
        assertFalse("all liked: the batch takes the like back", batchLikeValue(songs, setOf(1L, 2L)))
        assertFalse("an empty pick has nothing to like", batchLikeValue(emptyList(), emptySet()))
    }

    // --- Batch hide folder ----------------------------------------------------------

    @Test
    fun foldersToHide_returnsEachPickedSongsFolderOnceAndSkipsRootSongs() {
        val songs = listOf(
            track(1L, "Music/Phonokeep/Golden Hour/"),
            track(2L, "Music/Phonokeep/Golden Hour"),
            track(3L, "Music/Phonokeep/Quiet Rooms"),
            track(4L, ""),
            track(5L, "Music/Phonokeep/Quiet Rooms/"),
        )
        assertEquals(
            setOf("Music/Phonokeep/Golden Hour", "Music/Phonokeep/Quiet Rooms"),
            foldersToHide(songs),
        )
        assertTrue(foldersToHide(listOf(track(1L, ""))).isEmpty())
        assertTrue(foldersToHide(emptyList()).isEmpty())
    }

    @Test
    fun hiddenFolderRows_keepsCountsForSongFoldersAndAddsSavedEmptyFolders() {
        val songs = listOf(
            track(1L, "Music/Phonokeep"),
            track(2L, "Music/Phonokeep"),
            track(3L, "Music/Phonokeep/Midnight Drive"),
            track(4L, "Music/Phonokeep/Midnight Drive/"),
            track(5L, "Music/Phonokeep/Midnight Drive"),
            track(6L, "Music/Phonokeep/Quiet Rooms"),
            track(7L, ""),
        )
        val excluded = setOf("Music/Phonokeep/Midnight Drive", "Music/Old Place")
        assertEquals(
            listOf(
                "Music/Old Place" to 0,
                "Music/Phonokeep" to 2,
                "Music/Phonokeep/Midnight Drive" to 3,
                "Music/Phonokeep/Quiet Rooms" to 1,
            ),
            hiddenFolderRows(songs, excluded),
        )
        assertTrue(hiddenFolderRows(emptyList(), emptySet()).isEmpty())
        assertEquals(listOf("Music/Old Place" to 0), hiddenFolderRows(emptyList(), setOf("Music/Old Place")))
    }

    // --- Wiring in the app source ---------------------------------------------------

    @Test
    fun selectionIsWiredIntoTheScreensAndSheets() {
        val app = sourceFile("ui/CodaApp.kt").readText()
        listOf(
            "var selecting by mutableStateOf(false)",
            "var selectedIds by mutableStateOf<Set<Long>>(emptySet())",
            "fun startSelection()",
            "fun stopSelection()",
            "fun toggleSelection(id: Long)",
            "fun setSelection(ids: Collection<Long>)",
            "fun pickedTracks(): List<Track> = selectedTracks(tracks, selectedIds)",
            "fun addSelectionToQueue()",
            "fun likeSelection()",
            "fun addSelectionToPlaylist()",
            "fun hideSelectionFolders()",
            "if (!selecting) return",
            "selectedIds = toggleSelected(selectedIds, id)",
            "val like = batchLikeValue(list, liked)",
            "LikedStore.setLiked(context, list.map { it.id }, like)",
            "if (list.isNotEmpty()) player.addToQueue(list)",
            "val folders = foldersToHide(pickedTracks())",
            "AppSettings.excludeFolders(context, folders)",
            "selecting -> stopSelection()",
            "visible = showChrome && !controller.selecting",
            "visible = showChrome && controller.selecting",
            "SelectionActionBar(controller)",
            "data class AddToPlaylist(val trackIds: List<Long>)",
            "data class NewPlaylist(val firstTrackIds: List<Long>)",
            "controller.addToPlaylist(trackIds, playlist)",
            "PlaylistStore.addTrackIds(context, playlist.id, trackIds)",
        ).forEach { line -> assertTrue("CodaApp.kt should contain $line", app.contains(line)) }

        val chrome = sourceFile("ui/CodaChrome.kt").readText()
        listOf(
            "Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })",
            "if (selecting) {\n            SelectionCheck(selected)\n        } else if (index != null) {",
            "if (onMore != null && !selecting) {",
        ).forEach { line -> assertTrue("CodaChrome.kt should contain $line", chrome.contains(line)) }

        val ui = sourceFile("ui/SelectionUi.kt").readText()
        listOf(
            "fun SelectButton(controller: CodaController, modifier: Modifier = Modifier, show: Boolean = true)",
            "fun SelectionTopRow(controller: CodaController, visibleIds: List<Long>, modifier: Modifier = Modifier)",
            "fun SelectionCheck(selected: Boolean, modifier: Modifier = Modifier)",
            "fun SelectionActionBar(controller: CodaController, modifier: Modifier = Modifier)",
            "localizedTemplate(R.string.ui_t_selected, controller.selectedIds.size.toString())",
            "if (allPicked) \"Deselect all\" else \"Select all\"",
            "SelectionAction(CodaIcons.AddToQueue, \"Add to queue\"",
            "SelectionAction(CodaIcons.Plus, \"Add to playlist\"",
            "\"Unlike\" else \"Add to Liked Songs\"",
            "SelectionAction(CodaIcons.Folder, \"Hide folder\"",
            "controller.addSelectionToQueue()",
            "controller.addSelectionToPlaylist()",
            "controller.likeSelection()",
            "controller.hideSelectionFolders()",
        ).forEach { line -> assertTrue("SelectionUi.kt should contain $line", ui.contains(line)) }

        val details = sourceFile("ui/DetailScreens.kt").readText()
        // Every song list with a Select button: album, artist, playlist, smart playlist, genre, folder, mix, collection.
        assertEquals("song screens should show the Select button", 8, Regex("SelectButton\\(controller").findAll(details).count())
        assertEquals("song screens should show the selection top row", 8, Regex("SelectionTopRow\\(controller").findAll(details).count())
        assertTrue(details.contains("if (selecting) {\n            Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })"))
        assertTrue(details.contains("onClick = songRowClick(controller, track, selecting)"))
    }

    @Test
    fun hiddenFoldersSheetListsEverySongFolderSoBatchHidesCanBeUndone() {
        val sheet = sourceFile("ui/SettingsSheets.kt").readText()
        // The sheet uses the tested row builder, so a hidden folder keeps its song count.
        assertTrue(sheet.contains("remember(controller.allTracks, excluded) { hiddenFolderRows(controller.allTracks, excluded) }"))
        assertTrue(sheet.contains("CodaText(folderName(path), style = CodaType.Body, maxLines = 1)"))
        assertTrue(sheet.contains("AppSettings.excludeFolder(context, path)"))
        assertTrue(sheet.contains("excluded.filter { isFolderExcluded(path, setOf(it)) }.forEach { AppSettings.includeFolder(context, it) }"))
        assertTrue(sheet.contains("controller.applyHiddenFolders()"))
    }

    // --- Texts in the map and in every language --------------------------------------

    @Test
    fun selectionTextsAreMappedAndTranslatedInEveryLocale() {
        val newTexts = mapOf(
            "Select" to "ui_0473",
            "Select all" to "ui_0474",
            "Deselect all" to "ui_0475",
            "Hide folder" to "ui_0476",
            "Unlike" to "ui_0477",
        )
        val map = sourceFile("ui/UiTextMap.kt").readText()
        newTexts.forEach { (text, id) ->
            assertTrue("UiTextMap should map \"$text\" to $id", map.contains("\"$text\" to R.string.$id,"))
        }
        assertTrue(map.contains("fun localizedTemplate("))
        val res = File("src/main/res").let { if (it.isDirectory) it else File("app/src/main/res") }
        val defaultStrings = stringsByKey(File(res, "values/strings.xml"))
        assertEquals("%1\$s selected", defaultStrings["ui_t_selected"])
        val localeDirs = res.listFiles { file ->
            file.isDirectory && file.name.startsWith("values-") && File(file, "strings.xml").isFile
        }!!.sortedBy { it.name }
        assertEquals(15, localeDirs.size)
        val ids = newTexts.values + "ui_t_selected"
        localeDirs.forEach { dir ->
            val strings = stringsByKey(File(dir, "strings.xml"))
            ids.forEach { id ->
                val translated = strings[id]
                assertTrue("${dir.name} is missing $id", !translated.isNullOrBlank())
                assertTrue("${dir.name} copies $id from English", translated != defaultStrings[id])
                if (id == "ui_t_selected") {
                    assertTrue("${dir.name} should hold the count placeholder in ui_t_selected", translated!!.contains("%1\$s"))
                }
            }
        }
    }

    private fun stringsByKey(file: File): Map<String, String> =
        Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>").findAll(file.readText()).associate { match ->
            val text = match.groupValues[2]
                .replace("\\'", "'")
                .replace("\\\"", "\"")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
            match.groupValues[1] to text
        }

    private fun sourceFile(relative: String): File {
        val direct = File("src/main/java/app/phonokeep/player/$relative")
        return if (direct.isFile) direct else File("app/src/main/java/app/phonokeep/player/$relative")
    }
}
