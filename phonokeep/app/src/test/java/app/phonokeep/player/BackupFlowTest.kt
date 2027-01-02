package app.phonokeep.player

import app.phonokeep.player.backup.BACKUP_MSG_READ_FAILED
import app.phonokeep.player.backup.BACKUP_MSG_RESTORED
import app.phonokeep.player.backup.BACKUP_MSG_RESTORE_FAILED
import app.phonokeep.player.backup.BACKUP_MSG_SAVED
import app.phonokeep.player.backup.BACKUP_MSG_SAVED_PROTECTED
import app.phonokeep.player.backup.BACKUP_MSG_SAVE_FAILED
import app.phonokeep.player.backup.BackupAnalysis
import app.phonokeep.player.backup.BackupDocument
import app.phonokeep.player.backup.BackupError
import app.phonokeep.player.backup.BackupException
import app.phonokeep.player.backup.BackupFlow
import app.phonokeep.player.backup.BackupPart
import app.phonokeep.player.backup.BackupPort
import app.phonokeep.player.backup.BackupPreferences
import app.phonokeep.player.backup.BackupState
import app.phonokeep.player.backup.BackupWarning
import app.phonokeep.player.backup.BackupWarningCode
import app.phonokeep.player.backup.PreferenceBuckets
import app.phonokeep.player.backup.RestoreCounts
import app.phonokeep.player.backup.RestoreHistoryEntry
import app.phonokeep.player.backup.analyzeBackupText
import app.phonokeep.player.backup.backupErrorMessage
import app.phonokeep.player.backup.backupParts
import app.phonokeep.player.backup.backupWarningText
import app.phonokeep.player.backup.buildBackupDocument
import app.phonokeep.player.backup.encodeBackupText
import app.phonokeep.player.backup.encodeProtectedBackupText
import app.phonokeep.player.data.Track
import app.phonokeep.player.playlist.Playlist
import app.phonokeep.player.stats.ListeningStats
import app.phonokeep.player.stats.TrackStat
import app.phonokeep.player.ui.uiCountPatterns
import app.phonokeep.player.ui.uiPhrasePatterns
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.io.IOException
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The Backup and restore wiring: [BackupFlow] runs every sheet step over a fake
 * port that calls the real backup logic, and source checks confirm that Settings,
 * the sheet state, the system file pickers and [app.phonokeep.player.backup.BackupStoreGateway]
 * are connected in the app.
 */
class BackupFlowTest {

    // --- Export -------------------------------------------------------------------

    @Test
    fun exportWithEmptyPassphraseWritesAPlainBackupAndReportsSaved() = runBlocking {
        val port = FakePort(sampleLibrary())
        val changes = mutableListOf<BackupState>()
        lateinit var flow: BackupFlow
        flow = BackupFlow(port) { changes += flow.state() }

        assertTrue(flow.exportTo("content://docs/backup.json", ""))
        assertEquals("", port.exportPassphrase)
        assertEquals(listOf("build", "write"), port.calls)
        val written = port.files.getValue("content://docs/backup.json")
        val analysis = analyzeBackupText(written, null, sampleLibrary())
        assertFalse(analysis.encrypted)
        assertEquals(RestoreCounts(preferences = 2, playlists = 1, favourites = 1, stats = 1), analysis.counts)

        val state = flow.state()
        assertEquals(BACKUP_MSG_SAVED, state.message)
        assertFalse(state.messageIsError)
        assertFalse(state.busy)
        assertNull(state.preview)
        assertTrue(changes.any { it.busy })
        assertFalse(changes.last().busy)
        assertEquals(BACKUP_MSG_SAVED, changes.last().message)
    }

    @Test
    fun exportWithPassphraseLocksTheFileAndSaysProtected() = runBlocking {
        val port = FakePort(sampleLibrary())
        val flow = BackupFlow(port)

        assertTrue(flow.exportTo("content://docs/locked.json", "open sesame"))
        assertEquals("open sesame", port.exportPassphrase)
        val written = port.files.getValue("content://docs/locked.json")
        val missing = runCatching { analyzeBackupText(written, null, sampleLibrary()) }.exceptionOrNull()
        assertTrue(missing is BackupException)
        assertEquals(BackupError.PassphraseRequired, (missing as BackupException).error)
        assertTrue(analyzeBackupText(written, "open sesame", sampleLibrary()).encrypted)

        assertEquals(BACKUP_MSG_SAVED_PROTECTED, flow.state().message)
        assertFalse(flow.state().messageIsError)
    }

    @Test
    fun exportFailureShowsTheSaveErrorAndClearsBusy() = runBlocking {
        val port = FakePort(sampleLibrary())
        port.writeError = IOException("disk full")
        val flow = BackupFlow(port)

        assertFalse(flow.exportTo("content://docs/backup.json", ""))
        val state = flow.state()
        assertEquals(BACKUP_MSG_SAVE_FAILED, state.message)
        assertTrue(state.messageIsError)
        assertFalse(state.busy)
        assertTrue(port.files.isEmpty())
    }

    @Test
    fun exportFailureWhileBuildingShowsTheSaveError() = runBlocking {
        val port = FakePort(sampleLibrary())
        port.buildError = IllegalStateException("no data")
        val flow = BackupFlow(port)

        assertFalse(flow.exportTo("content://docs/backup.json", ""))
        assertEquals(listOf("build"), port.calls)
        assertEquals(BACKUP_MSG_SAVE_FAILED, flow.state().message)
        assertTrue(flow.state().messageIsError)
    }

    @Test
    fun exportIsBusyWhileItRunsAndIgnoresASecondCall() = runBlocking {
        val port = FakePort(sampleLibrary())
        lateinit var flow: BackupFlow
        var busyInside = false
        var secondCall = true
        port.onBuild = {
            busyInside = flow.state().busy
            secondCall = flow.exportTo("content://docs/other.json", "")
        }
        flow = BackupFlow(port)

        assertTrue(flow.exportTo("content://docs/backup.json", ""))
        assertTrue(busyInside)
        assertFalse(secondCall)
        assertEquals(setOf("content://docs/backup.json"), port.files.keys)
        assertFalse(flow.state().busy)
    }

    // --- Import and preview -----------------------------------------------------------

    @Test
    fun importPlainFileShowsAPreviewWithPartsAndWarnings() = runBlocking {
        val port = FakePort(sampleLibrary())
        port.files["content://docs/my.json"] = encodeBackupText(sampleDocument())
        port.names["content://docs/my.json"] = "my-backup.json"
        val changes = mutableListOf<BackupState>()
        lateinit var flow: BackupFlow
        flow = BackupFlow(port) { changes += flow.state() }

        assertTrue(flow.startImport("content://docs/my.json", ""))
        val state = flow.state()
        val preview = state.preview
        assertNotNull(preview)
        assertEquals("my-backup.json", preview!!.sourceName)
        assertFalse(preview.analysis.encrypted)
        assertEquals(RestoreCounts(preferences = 2, playlists = 1, favourites = 1, stats = 1), preview.analysis.counts)
        assertEquals(
            listOf(
                BackupPart("Preferences", 2),
                BackupPart("Playlists", 1),
                BackupPart("Liked Songs", 1),
                BackupPart("Stats", 1),
            ),
            backupParts(preview.analysis.counts),
        )
        assertEquals(1, preview.analysis.warningCount)
        assertEquals(1, preview.warningGroups.size)
        assertEquals(
            listOf(BackupWarning(BackupWarningCode.PlaylistMissingTracks, 1)),
            preview.warningGroups.single().warnings,
        )
        assertNull(state.message)
        assertFalse(state.messageIsError)
        assertFalse(state.busy)
        assertTrue(changes.any { it.busy })
        assertFalse(changes.last().busy)
    }

    @Test
    fun protectedFileNeedsItsPassphrase() = runBlocking {
        val port = FakePort(sampleLibrary())
        port.files["content://docs/locked.json"] =
            encodeProtectedBackupText(sampleDocument(), "secret", iterations = 10_000)
        port.names["content://docs/locked.json"] = "locked.json"
        val flow = BackupFlow(port)

        assertFalse(flow.startImport("content://docs/locked.json", ""))
        assertEquals("This backup is protected. Enter its passphrase and import it again.", flow.state().message)
        assertTrue(flow.state().messageIsError)
        assertNull(flow.state().preview)
        assertFalse(flow.state().busy)

        assertFalse(flow.startImport("content://docs/locked.json", "wrong"))
        assertEquals("The passphrase is wrong or the backup file is damaged.", flow.state().message)
        assertTrue(flow.state().messageIsError)
        assertNull(flow.state().preview)

        assertTrue(flow.startImport("content://docs/locked.json", "secret"))
        val preview = flow.state().preview
        assertNotNull(preview)
        assertTrue(preview!!.analysis.encrypted)
        assertEquals("locked.json", preview.sourceName)
        assertNull(flow.state().message)
        assertFalse(flow.state().messageIsError)
    }

    @Test
    fun filesThatAreNotBackupsShowTheMatchingError() = runBlocking {
        val port = FakePort(sampleLibrary())
        val flow = BackupFlow(port)

        port.files["content://docs/a.json"] = "just some text"
        assertFalse(flow.startImport("content://docs/a.json", ""))
        assertEquals("This file is not a valid ${Brand.NAME} backup.", flow.state().message)
        assertTrue(flow.state().messageIsError)
        assertNull(flow.state().preview)

        port.files["content://docs/b.json"] = "{\"format\":\"other-app\",\"version\":1}"
        assertFalse(flow.startImport("content://docs/b.json", ""))
        assertEquals("This file is not a ${Brand.NAME} backup.", flow.state().message)

        port.files["content://docs/c.json"] = "{\"format\":\"phonokeep-backup\",\"version\":99}"
        assertFalse(flow.startImport("content://docs/c.json", ""))
        assertEquals("This backup uses a format version this app cannot read.", flow.state().message)
        assertTrue(flow.state().messageIsError)
        assertNull(flow.state().preview)
        assertFalse(flow.state().busy)
    }

    @Test
    fun unreadableFileShowsTheReadError() = runBlocking {
        val port = FakePort(sampleLibrary())
        port.readError = IOException("gone")
        val flow = BackupFlow(port)

        assertFalse(flow.startImport("content://docs/missing.json", ""))
        assertEquals(BACKUP_MSG_READ_FAILED, flow.state().message)
        assertTrue(flow.state().messageIsError)
        assertNull(flow.state().preview)
        assertFalse(flow.state().busy)
    }

    @Test
    fun importFallsBackToADefaultNameWhenTheFileHasNoName() = runBlocking {
        val port = FakePort(sampleLibrary())
        port.files["content://docs/"] = encodeBackupText(sampleDocument())
        val flow = BackupFlow(port)

        assertTrue(flow.startImport("content://docs/", ""))
        assertEquals("backup.json", flow.state().preview!!.sourceName)
    }

    @Test
    fun cancelReturnsToThePickerAndClearsTheMessage() = runBlocking {
        val port = FakePort(sampleLibrary())
        val flow = BackupFlow(port)

        assertFalse(flow.confirmRestore())
        assertTrue(port.calls.isEmpty())

        port.files["content://docs/my.json"] = encodeBackupText(sampleDocument())
        assertFalse(flow.startImport("content://docs/missing.json", ""))
        assertNotNull(flow.state().message)
        flow.clearPreview()
        assertNull(flow.state().message)
        assertFalse(flow.state().messageIsError)

        assertTrue(flow.startImport("content://docs/my.json", ""))
        assertNotNull(flow.state().preview)
        flow.clearPreview()
        assertNull(flow.state().preview)
        assertNull(flow.state().message)
        assertFalse(flow.state().busy)
    }

    // --- Restore and history ------------------------------------------------------------

    @Test
    fun confirmRestoreAppliesThePreviewAndAddsHistory() = runBlocking {
        val port = FakePort(sampleLibrary())
        port.files["content://docs/my.json"] = encodeBackupText(sampleDocument())
        port.names["content://docs/my.json"] = "my-backup.json"
        val flow = BackupFlow(port)
        assertTrue(flow.startImport("content://docs/my.json", ""))
        val preview = flow.state().preview!!

        assertTrue(flow.confirmRestore())
        val state = flow.state()
        assertNull(state.preview)
        assertEquals(BACKUP_MSG_RESTORED, state.message)
        assertFalse(state.messageIsError)
        assertFalse(state.busy)
        assertEquals(preview.analysis to "my-backup.json", port.restored)
        val entry = state.history.single()
        assertEquals("my-backup.json", entry.source)
        assertFalse(entry.encrypted)
        assertEquals(preview.analysis.counts, entry.counts)
        assertEquals(1, entry.warningCount)
        assertTrue(port.calls.indexOf("prepareImport") < port.calls.indexOf("restore"))

        flow.clearHistory()
        assertTrue(flow.state().history.isEmpty())
        assertTrue(port.historyEntries.isEmpty())
        assertEquals("clearHistory", port.calls.last())
    }

    @Test
    fun restoreFailureKeepsThePreviewAndShowsTheRestoreError() = runBlocking {
        val port = FakePort(sampleLibrary())
        port.files["content://docs/my.json"] = encodeBackupText(sampleDocument())
        port.restoreError = IllegalStateException("storage full")
        val flow = BackupFlow(port)
        assertTrue(flow.startImport("content://docs/my.json", ""))

        assertFalse(flow.confirmRestore())
        val state = flow.state()
        assertNotNull(state.preview)
        assertEquals(BACKUP_MSG_RESTORE_FAILED, state.message)
        assertTrue(state.messageIsError)
        assertFalse(state.busy)
        assertTrue(state.history.isEmpty())
    }

    @Test
    fun exportedProtectedFileRestoresThroughTheSameFlow() = runBlocking {
        val port = FakePort(sampleLibrary())
        val flow = BackupFlow(port)
        assertTrue(flow.exportTo("content://docs/round.json", "phonokeep pass"))
        port.names["content://docs/round.json"] = "round.json"

        assertFalse(flow.startImport("content://docs/round.json", ""))
        assertEquals("This backup is protected. Enter its passphrase and import it again.", flow.state().message)
        assertTrue(flow.startImport("content://docs/round.json", "phonokeep pass"))
        assertTrue(flow.state().preview!!.analysis.encrypted)
        assertEquals("round.json", flow.state().preview!!.sourceName)

        assertTrue(flow.confirmRestore())
        val entry = flow.state().history.single()
        assertEquals("round.json", entry.source)
        assertTrue(entry.encrypted)
        assertEquals(1, entry.warningCount)
    }

    @Test
    fun refreshHistoryLoadsTheSavedEntries() {
        val port = FakePort(sampleLibrary())
        val entry = RestoreHistoryEntry(
            atSec = 1_700_000_000L,
            source = "old-backup.json",
            encrypted = true,
            counts = RestoreCounts(preferences = 3, playlists = 2),
            warningCount = 0,
        )
        port.historyEntries = listOf(entry)
        var changes = 0
        val flow = BackupFlow(port) { changes++ }

        assertTrue(flow.state().history.isEmpty())
        flow.refreshHistory()
        assertEquals(listOf(entry), flow.state().history)
        assertTrue(changes > 0)
    }

    // --- Wiring in the app source -------------------------------------------------------

    @Test
    fun settingsRowOpensTheBackupSheet() {
        val settings = sourceFile("ui/SettingsScreen.kt").readText()
        assertTrue(
            settings.contains("SettingsRow(\"Backup and restore\", onClick = { controller.sheet = CodaSheetState.Backup })"),
        )
        val app = sourceFile("ui/CodaApp.kt").readText()
        assertTrue(app.contains("data object Backup : CodaSheetState"))
        assertTrue(app.contains("CodaSheetState.Backup -> BackupSheet(controller)"))
    }

    @Test
    fun backupSheetUsesTheSystemFilePickersAndTheGateway() {
        val sheet = sourceFile("ui/SettingsSheets.kt").readText()
        assertTrue(sheet.contains("fun BackupSheet(controller: CodaController)"))
        assertTrue(sheet.contains("private const val BACKUP_MIME = \"application/json\""))
        assertTrue(sheet.contains("ActivityResultContracts.CreateDocument(BACKUP_MIME)"))
        assertTrue(sheet.contains("ActivityResultContracts.OpenDocument()"))
        assertTrue(sheet.contains("BackupStoreGateway(context)"))
        assertTrue(sheet.contains("exportLauncher.launch(flow.suggestedFileName())"))
        assertTrue(sheet.contains("importLauncher.launch(arrayOf(\"*/*\"))"))
        assertTrue(sheet.contains("flow.exportTo(uri.toString(), phrase)"))
        assertTrue(sheet.contains("flow.startImport(uri.toString(), phrase)"))
        assertTrue(sheet.contains("flow.confirmRestore()"))
        assertTrue(sheet.contains("flow.clearPreview()"))
        assertTrue(sheet.contains("flow.clearHistory()"))
        assertTrue(sheet.contains("controller.applyHiddenFolders()"))
        assertTrue(sheet.contains("controller.player.reloadFromSettings()"))
    }

    @Test
    fun gatewayHandsEveryStepToBackupStore() {
        val gateway = sourceFile("backup/BackupStoreGateway.kt").readText()
        assertTrue(gateway.contains("class BackupStoreGateway("))
        assertTrue(gateway.contains(") : BackupPort"))
        listOf(
            "BackupStore.suggestedFileName()",
            "BackupStore.buildBackupText(app, passphrase)",
            "BackupStore.writeText(app, Uri.parse(uri), text)",
            "BackupStore.readText(app, Uri.parse(uri))",
            "BackupStore.displayName(app, Uri.parse(uri))",
            "BackupStore.prepareImport(text, passphrase)",
            "BackupStore.restore(app, analysis, sourceName)",
            "BackupStore.history(app)",
            "BackupStore.clearHistory(app)",
        ).forEach { call -> assertTrue("gateway should call $call", gateway.contains(call)) }
        assertFalse(gateway.contains("http"))
    }

    @Test
    fun backupFlowMessagesAndErrorsAreInTheTextMap() {
        val keys = textMapKeys()
        val texts = listOf(
            BACKUP_MSG_SAVED,
            BACKUP_MSG_SAVED_PROTECTED,
            BACKUP_MSG_RESTORED,
            BACKUP_MSG_SAVE_FAILED,
            BACKUP_MSG_READ_FAILED,
            BACKUP_MSG_RESTORE_FAILED,
        ) + BackupError.entries.map { backupErrorMessage(it) }
        texts.forEach { text -> assertTrue("UiTextMap should hold \"$text\"", text in keys) }
    }

    @Test
    fun backupSheetLabelsAndPartsAreInTheTextMap() {
        val keys = textMapKeys()
        val labels = backupParts(RestoreCounts(1, 1, 1, 1, 1, 1)).map { it.label } + listOf(
            "Backup",
            "Backup and restore",
            "Cancel",
            "Clear history",
            "Leave blank for a plain file. A passphrase locks the backup.",
            "Missing or skipped items",
            "Nothing to restore.",
            "Passphrase (optional)",
            "Protected",
            "Restore",
            "Restore backup",
            "Restore from a file",
            "Restore history",
            "Save backup",
            "Save your library data to a file, or restore it from a backup.",
            "What this backup holds",
            "Working…",
        )
        labels.forEach { text -> assertTrue("UiTextMap should hold \"$text\"", text in keys) }
    }

    @Test
    fun everyUiTextMapIdHasADefaultString() {
        val mapText = sourceFile("ui/UiTextMap.kt").readText()
        val ids = Regex("R\\.string\\.(ui_\\d+)").findAll(mapText).map { it.groupValues[1] }.toSet()
        val res = File("src/main/res/values/strings.xml").let { if (it.isFile) it else File("app/src/main/res/values/strings.xml") }
        val names = Regex("<string name=\"([^\"]+)\"").findAll(res.readText()).map { it.groupValues[1] }.toSet()
        assertTrue(ids.size > 150)
        ids.forEach { id -> assertTrue("values/strings.xml should hold $id", id in names) }
    }

    @Test
    fun everyTranslatedLocaleHasAllUiStringsAndTranslatesTheBackupStrings() {
        val defaultStrings = stringsByKey(File(resDir(), "values/strings.xml"))
        val expected = defaultStrings.keys.filter { it.startsWith("ui_") }.toSet()
        // The Bookmarks entry (ui_0166) was removed with the bookmarks feature.
        val backupIds = (162..194).filter { it != 166 }.map { "ui_%04d".format(it) }
        backupIds.forEach { id -> assertTrue("values/strings.xml should hold $id", id in expected) }
        val locales = resDir().listFiles { file ->
            file.isDirectory && file.name.startsWith("values-") && File(file, "strings.xml").isFile
        }!!.sortedBy { it.name }
        assertEquals(15, locales.size)
        locales.forEach { dir ->
            val strings = stringsByKey(File(dir, "strings.xml"))
            val missing = expected.filter { strings[it].isNullOrBlank() }
            assertTrue("${dir.name} is missing: $missing", missing.isEmpty())
            val sameAsEnglish = backupIds.count { strings[it] == defaultStrings[it] }
            assertTrue("${dir.name} copies $sameAsEnglish backup strings from English", sameAsEnglish <= 1)
        }
    }

    @Test
    fun backupWarningLinesAndHistoryWarningsMatchCountTemplates() {
        assertEquals(23, uiCountPatterns.size)
        BackupWarningCode.entries.forEach { code ->
            val text = backupWarningText(code, 7)
            assertTrue("no count template for \"$text\"", uiCountPatterns.any { (pattern, _) -> pattern.matches(text) })
        }
        assertTrue(uiCountPatterns.any { (pattern, _) -> pattern.matches("Warnings: 7") })
        assertTrue(uiCountPatterns.any { (pattern, _) -> pattern.matches("3 channels") })
    }

    @Test
    fun everyNewFeatureStringIsTranslatedInEveryLocale() {
        val defaultStrings = stringsByKey(File(resDir(), "values/strings.xml"))
        // The unused import error (ui_0251) was removed from the map and the resources.
        val newIds = (195..260).filter { it != 251 }.map { "ui_%04d".format(it) } + "ui_t_channels"
        newIds.forEach { id -> assertTrue("$id missing in default strings", !defaultStrings[id].isNullOrBlank()) }
        assertTrue(defaultStrings.getValue("ui_t_channels").contains("%d"))
        val locales = resDir().listFiles { file ->
            file.isDirectory && file.name.startsWith("values-") && File(file, "strings.xml").isFile
        }!!
        assertEquals(15, locales.size)
        locales.forEach { dir ->
            val strings = stringsByKey(File(dir, "strings.xml"))
            val missing = newIds.filter { strings[it].isNullOrBlank() }
            assertTrue("${dir.name} is missing: $missing", missing.isEmpty())
        }
    }

    @Test
    fun everyWarningTemplateIsTranslatedInEveryLocale() {
        val defaultStrings = stringsByKey(File(resDir(), "values/strings.xml"))
        val templates = defaultStrings.filterKeys { it.startsWith("ui_t_warn_") }
        assertEquals(14, templates.size)
        templates.forEach { (id, text) -> assertTrue("$id should hold %d", text.contains("%d")) }
        val locales = resDir().listFiles { file ->
            file.isDirectory && file.name.startsWith("values-") && File(file, "strings.xml").isFile
        }!!
        locales.forEach { dir ->
            val strings = stringsByKey(File(dir, "strings.xml"))
            templates.forEach { (id, english) ->
                val translated = strings[id]
                assertTrue("${dir.name} should hold $id with %d", !translated.isNullOrBlank() && translated.contains("%d"))
                assertTrue("${dir.name} copies $id from English", translated != english)
            }
        }
    }

    @Test
    fun everySmartRuleSummaryStringIsTranslatedInEveryLocale() {
        val defaultStrings = stringsByKey(File(resDir(), "values/strings.xml"))
        val phraseIds = (261..266).map { "ui_%04d".format(it) }
        val templates = defaultStrings.filterKeys { it.startsWith("ui_t_rule_") }
        assertEquals(9, templates.size)
        templates.forEach { (id, text) -> assertTrue("$id should hold %1\$s", text.contains("%1\$s")) }
        assertTrue(defaultStrings.getValue("ui_t_rule_min_range").contains("%2\$s"))
        val locales = resDir().listFiles { file ->
            file.isDirectory && file.name.startsWith("values-") && File(file, "strings.xml").isFile
        }!!
        assertEquals(15, locales.size)
        locales.forEach { dir ->
            val strings = stringsByKey(File(dir, "strings.xml"))
            phraseIds.forEach { id ->
                val translated = strings[id]
                assertTrue("${dir.name} is missing $id", !translated.isNullOrBlank())
                assertTrue("${dir.name} copies $id from English", translated != defaultStrings[id])
            }
            templates.forEach { (id, _) ->
                val translated = strings[id]
                assertTrue("${dir.name} should hold $id with %1\$s", !translated.isNullOrBlank() && translated.contains("%1\$s"))
            }
            assertTrue("${dir.name} should hold %2\$s in ui_t_rule_min_range", strings.getValue("ui_t_rule_min_range").contains("%2\$s"))
        }
    }

    @Test
    fun everyAccessibilityLabelIsTranslatedInEveryLocale() {
        val defaultStrings = stringsByKey(File(resDir(), "values/strings.xml"))
        val labelIds = (267..277).map { "ui_%04d".format(it) }
        labelIds.forEach { id -> assertTrue("$id missing in default strings", !defaultStrings[id].isNullOrBlank()) }
        val locales = resDir().listFiles { file ->
            file.isDirectory && file.name.startsWith("values-") && File(file, "strings.xml").isFile
        }!!
        assertEquals(15, locales.size)
        locales.forEach { dir ->
            val strings = stringsByKey(File(dir, "strings.xml"))
            val missing = labelIds.filter { strings[it].isNullOrBlank() }
            assertTrue("${dir.name} is missing: $missing", missing.isEmpty())
            // A short word may be spelled as in English (for example "Pause" in German);
            // more than one English copy in a locale would be an untranslated label.
            val sameAsEnglish = labelIds.count { strings[it] == defaultStrings[it] }
            assertTrue("${dir.name} copies $sameAsEnglish accessibility labels from English", sameAsEnglish <= 1)
        }
    }

    @Test
    fun playerLabelsAndVersionTemplateAreTranslatedInEveryLocale() {
        val defaultStrings = stringsByKey(File(resDir(), "values/strings.xml"))
        // The Rhythm haptics texts (ui_0278, ui_0279, ui_0280, ui_0437) were removed with the feature.
        val ids = listOf("ui_0281", "ui_0283")
        // "Volume" is spelled the same as English in some languages.
        val sharedWordIds = listOf("ui_0282")
        (ids + sharedWordIds).forEach { id -> assertTrue("$id missing in default strings", !defaultStrings[id].isNullOrBlank()) }
        assertEquals("Version %1\$s", defaultStrings["ui_t_version"])
        val locales = resDir().listFiles { file ->
            file.isDirectory && file.name.startsWith("values-") && File(file, "strings.xml").isFile
        }!!
        assertEquals(15, locales.size)
        locales.forEach { dir ->
            val strings = stringsByKey(File(dir, "strings.xml"))
            ids.forEach { id ->
                val translated = strings[id]
                assertTrue("${dir.name} is missing $id", !translated.isNullOrBlank())
                assertTrue("${dir.name} copies $id from English", translated != defaultStrings[id])
            }
            sharedWordIds.forEach { id -> assertTrue("${dir.name} is missing $id", !strings[id].isNullOrBlank()) }
            val version = strings["ui_t_version"]
            assertTrue("${dir.name} should hold ui_t_version with %1\$s", !version.isNullOrBlank() && version.contains("%1\$s"))
            listOf("ui_t_decrease", "ui_t_increase").forEach { id ->
                val step = strings[id]
                assertTrue("${dir.name} should hold $id with %1\$s", !step.isNullOrBlank() && step.contains("%1\$s"))
            }
        }
        // The equaliser step buttons are named by their spoken action and frequency.
        val sound = sourceFile("ui/SoundSheet.kt").readText()
        assertTrue(sound.contains("localizedTemplate(R.string.ui_t_decrease, label)"))
        assertTrue(sound.contains("localizedTemplate(R.string.ui_t_increase, label)"))
        assertTrue(sound.contains("localizedTemplate(R.string.ui_t_decrease, localizedText(\"Pre-amp\"))"))
        // The version line is filled from its template at the two call sites, not by a
        // phrase pattern: a song called "Version 2" must keep its name.
        assertTrue(uiPhrasePatterns.none { (pattern, _) -> pattern.matches("Version 2") })
        val settings = sourceFile("ui/SettingsScreen.kt").readText()
        assertTrue(settings.contains("localizedTemplate(R.string.ui_t_version, versionName)"))
        assertTrue(settings.contains("localizedTemplate(R.string.ui_t_version, entry.version)"))
    }

    @Test
    fun textFieldLabelsAreTranslatedInEveryLocale() {
        val defaultStrings = stringsByKey(File(resDir(), "values/strings.xml"))
        val ids = listOf("ui_0284", "ui_0285")
        assertEquals("Backup passphrase", defaultStrings["ui_0284"])
        assertEquals("Search", defaultStrings["ui_0285"])
        ids.forEach { id -> assertTrue("$id missing in default strings", !defaultStrings[id].isNullOrBlank()) }
        val locales = resDir().listFiles { file ->
            file.isDirectory && file.name.startsWith("values-") && File(file, "strings.xml").isFile
        }!!
        assertEquals(15, locales.size)
        locales.forEach { dir ->
            val strings = stringsByKey(File(dir, "strings.xml"))
            ids.forEach { id ->
                val translated = strings[id]
                assertTrue("${dir.name} is missing $id", !translated.isNullOrBlank())
                assertTrue("${dir.name} copies $id from English", translated != defaultStrings[id])
            }
            // The playlist name field uses its placeholder ("Playlist name") as the spoken label.
            assertTrue("${dir.name} is missing ui_0111", !strings["ui_0111"].isNullOrBlank())
        }
        // The three fields name themselves: passphrase and search by label, the playlist
        // name field through its placeholder after the existing "Playlist name" key.
        assertTrue(sourceFile("ui/SettingsSheets.kt").readText().contains("label = \"Backup passphrase\""))
        listOf("ui/SearchScreen.kt", "ui/DetailScreens.kt", "ui/ExploreScreen.kt").forEach { file ->
            assertTrue("$file should label the search field", sourceFile(file).readText().contains("label = \"Search\""))
        }
        val ui = sourceFile("ui/CodaUi.kt").readText()
        val codaInput = ui.substringAfter("fun CodaInput(").substringBefore("\n}\n")
        assertTrue("CodaInput should take a spoken label", codaInput.contains("label: String? = null"))
        assertTrue("CodaInput should carry its label as the field hint", codaInput.contains("hintText = spokenLabel"))
        val searchField = ui.substringAfter("fun SearchField(").substringBefore("\n}\n")
        assertTrue("SearchField should take a spoken label", searchField.contains("label: String? = null"))
        assertTrue("SearchField should carry its label as the field hint", searchField.contains("hintText = spokenLabel"))
    }

    @Test
    fun sectionHeadingsAreTranslatedBeforeTheyBecomeUpperCase() {
        val sheet = sourceFile("ui/SettingsSheets.kt").readText()
        assertTrue(sheet.contains("localizedText(text).uppercase()"))
        assertFalse(sheet.contains("text.uppercase(),"))
        val settings = sourceFile("ui/SettingsScreen.kt").readText()
        assertTrue(settings.contains("localizedText(title).uppercase()"))
        assertFalse(settings.contains("title.uppercase(),"))
    }

    @Test
    fun backupHistoryRowShowsEveryGroupLabelInThePickedLanguage() {
        val sheet = sourceFile("ui/SettingsSheets.kt").readText()
        assertTrue(sheet.contains("fun historyCountsText(counts: RestoreCounts)"))
        listOf("Preferences", "Playlists", "Liked Songs", "Lyrics", "Transitions", "Stats").forEach { label ->
            assertTrue("history counts should use the \"$label\" label", sheet.contains("localizedText(\"$label\") to counts."))
        }
        assertFalse(sheet.contains("restoreCountsSummary"))
    }

    @Test
    fun mixAndStatsStringsAreInTheMapAndTranslatedInEveryLocale() {
        val defaultStrings = stringsByKey(File(resDir(), "values/strings.xml"))
        val staticIds = (292..362).map { "ui_%04d".format(it) }
        val templateIds = listOf(
            "ui_t_days",
            "ui_t_times",
            "ui_t_finished_times",
            "ui_t_skipped_times",
            "ui_t_best_day",
            "ui_t_hours_min",
            "ui_t_percent",
        )
        (staticIds + templateIds).forEach { id -> assertTrue("$id missing in default strings", !defaultStrings[id].isNullOrBlank()) }
        assertEquals("On Repeat", defaultStrings["ui_0294"])
        assertEquals("Recommended for You", defaultStrings["ui_0302"])
        assertEquals("Your listening stats", defaultStrings["ui_0325"])
        assertEquals("LISTENING TIME · 4 WEEKS", defaultStrings["ui_0333"])
        assertEquals("<1 min", defaultStrings["ui_0358"])
        assertEquals("%d days", defaultStrings["ui_t_days"])
        assertEquals("%d times", defaultStrings["ui_t_times"])
        assertEquals("Finished %1\$s times", defaultStrings["ui_t_finished_times"])
        assertEquals("Skipped %1\$s times", defaultStrings["ui_t_skipped_times"])
        assertEquals("Best day: %1\$s", defaultStrings["ui_t_best_day"])
        assertEquals("%1\$s h %2\$s min", defaultStrings["ui_t_hours_min"])
        assertEquals("%1\$s%%", defaultStrings["ui_t_percent"])

        // The text map holds every new phrase and no longer holds the three phrases the new UI replaced.
        val map = textMapKeys()
        listOf(
            "Fresh picks every day, tuned to your taste",
            "On Repeat",
            "The songs you keep playing again",
            "Back in Rotation",
            "Songs you loved and have not heard in a while",
            "Loved for Good",
            "Songs you finish again and again",
            "Fresh Picks",
            "Songs from artists you like that you have not played",
            "Recommended for You",
            "Picked from your listening habits",
            "On repeat lately",
            "Back in your rotation",
            "One you love",
            "Fresh pick for you",
            "Played again and again",
            "Loved, not heard in a while",
            "Finished again and again",
            "New songs from your artists",
            "All your songs, around your taste",
            "Liked songs, around your taste",
            "Nothing on repeat yet",
            "Nothing back in rotation yet",
            "Nothing loved for good yet",
            "No fresh picks yet",
            "No recommendations yet",
            "Play and like songs and your personal picks build up here.",
            "Builds Top Songs, Recently Played and your personal mixes",
            "Your listening stats",
            "Top songs, artists and habits",
            "No listening history yet",
            "Play songs and your stats build up here.",
            "4 weeks",
            "6 months",
            "All time",
            "Nothing played in this range yet. Try a longer range.",
            "LISTENING TIME · 4 WEEKS",
            "LISTENING TIME · 6 MONTHS",
            "LISTENING TIME · ALL TIME",
            "Active days",
            "Longest streak",
            "Current streak",
            "Finished to the end",
            "Skips",
            "Listening by day",
            "Today",
            "When you listen",
            "Morning",
            "Afternoon",
            "Evening",
            "Night",
            "Top songs",
            "Top artists",
            "Top genres",
            "Top albums",
            "Most repeated",
            "Most finished",
            "Most skipped",
            "Stats are kept on this phone. You can turn listening stats off in Settings.",
            "Unknown album",
            "Unknown genre",
            "<1 min",
            "1 day",
            "1 time",
            "Finished 1 time",
            "Skipped 1 time",
        ).forEach { text -> assertTrue("UiTextMap should hold \"$text\"", text in map) }
        listOf("All your songs, shuffled", "Builds Top Songs and Recently Played", "Liked songs, shuffled").forEach { text ->
            assertFalse("UiTextMap should drop \"$text\"", text in map)
        }

        // The stats numbers and counts find their templates: "5 times", "3 h 05 min", "47%", ...
        listOf("5 times", "12 times").forEach { text ->
            assertTrue("no count template for \"$text\"", uiCountPatterns.any { (pattern, _) -> pattern.matches(text) })
        }
        listOf("Finished 3 times", "Skipped 12 times", "Best day: Dec 24", "3 h 05 min", "47%").forEach { text ->
            assertTrue("no phrase template for \"$text\"", uiPhrasePatterns.any { (pattern, _) -> pattern.matches(text) })
        }
        assertFalse("a single time uses its own text", uiPhrasePatterns.any { (pattern, _) -> pattern.matches("Finished 1 time") })

        // Every locale translates the new text and keeps the placeholders.
        val locales = resDir().listFiles { file ->
            file.isDirectory && file.name.startsWith("values-") && File(file, "strings.xml").isFile
        }!!
        assertEquals(15, locales.size)
        locales.forEach { dir ->
            val strings = stringsByKey(File(dir, "strings.xml"))
            val missing = (staticIds + templateIds).filter { strings[it].isNullOrBlank() }
            assertTrue("${dir.name} is missing: $missing", missing.isEmpty())
            // "<1 min" is the same in a few languages; every other static string is translated.
            val copied = staticIds.filter { strings[it] == defaultStrings[it] }
            assertTrue("${dir.name} copies new strings from English: $copied", copied.all { it == "ui_0358" })
            templateIds.forEach { id ->
                if (strings.getValue(id) == defaultStrings.getValue(id)) {
                    assertTrue("${dir.name} copies $id from English", id == "ui_t_percent" || id == "ui_t_hours_min")
                }
            }
            listOf("ui_t_days", "ui_t_times").forEach { id ->
                assertTrue("${dir.name} should hold $id with %d", strings.getValue(id).contains("%d"))
            }
            listOf("ui_t_finished_times", "ui_t_skipped_times", "ui_t_best_day").forEach { id ->
                assertTrue("${dir.name} should hold $id with %1\$s", strings.getValue(id).contains("%1\$s"))
            }
            val hours = strings.getValue("ui_t_hours_min")
            assertTrue("${dir.name} should hold ui_t_hours_min with both args", hours.contains("%1\$s") && hours.contains("%2\$s"))
            val percent = strings.getValue("ui_t_percent")
            assertTrue("${dir.name} should hold ui_t_percent with an escaped percent", percent.contains("%1\$s") && percent.contains("%%"))
            (333..335).map { "ui_%04d".format(it) }.forEach { id ->
                assertTrue("${dir.name} should keep the dot in $id", strings.getValue(id).contains(" · "))
            }
        }
    }

    @Test
    fun sleepTimerBarStringsAreInTheMapAndTranslatedInEveryLocale() {
        val defaultStrings = stringsByKey(File(resDir(), "values/strings.xml"))
        val ids = (363..367).map { "ui_%04d".format(it) }
        ids.forEach { id -> assertTrue("$id missing in default strings", !defaultStrings[id].isNullOrBlank()) }
        assertEquals("Paused", defaultStrings["ui_0363"])
        assertEquals("Fading out", defaultStrings["ui_0364"])
        assertEquals("Pause sleep timer", defaultStrings["ui_0365"])
        assertEquals("Resume sleep timer", defaultStrings["ui_0366"])
        assertEquals("+5 min", defaultStrings["ui_0367"])

        // The player's sleep timer bar reads its text through the map. A state with a dot
        // splits into two phrases, and each one must be in the map.
        val map = textMapKeys()
        listOf("Sleep timer", "Paused", "Fading out", "End of current song", "Pause sleep timer", "Resume sleep timer", "+5 min").forEach { text ->
            assertTrue("UiTextMap should hold \"$text\"", text in map)
        }
        listOf("Sleep timer · Paused", "Sleep timer · Fading out").forEach { line ->
            line.split(" · ").forEach { part -> assertTrue("UiTextMap should hold \"$part\" from \"$line\"", part in map) }
        }

        // Every locale translates the new text; "+5 min" keeps its short form in several languages.
        val locales = resDir().listFiles { file ->
            file.isDirectory && file.name.startsWith("values-") && File(file, "strings.xml").isFile
        }!!
        assertEquals(15, locales.size)
        locales.forEach { dir ->
            val strings = stringsByKey(File(dir, "strings.xml"))
            val missing = ids.filter { strings[it].isNullOrBlank() }
            assertTrue("${dir.name} is missing: $missing", missing.isEmpty())
            val copied = ids.filter { strings[it] == defaultStrings[it] }
            assertTrue("${dir.name} copies new strings from English: $copied", copied.all { it == "ui_0367" })
        }
    }

    @Test
    fun lyricsSettingsStringsAreInTheMapAndTranslatedInEveryLocale() {
        val defaultStrings = stringsByKey(File(resDir(), "values/strings.xml"))
        val ids = (487..500).map { "ui_%04d".format(it) }
        ids.forEach { id -> assertTrue("$id missing in default strings", !defaultStrings[id].isNullOrBlank()) }
        assertEquals("Lyrics settings", defaultStrings["ui_0487"])
        assertEquals("Reset delays", defaultStrings["ui_0500"])

        // Every label of the lyrics settings sheet goes through the text map; its section
        // title is the existing Appearance string.
        val expected = listOf(
            "Lyrics settings", "Text size", "Bold lyrics", "Center lyrics", "Blurred backdrop",
            "Show the cover, blurred, behind the lyrics", "Follow the song", "Lyrics delay",
            "Extra delay for this song", "Lyrics earlier", "Lyrics later", "This song earlier",
            "This song later", "Reset delays", "Appearance",
        )
        val map = textMapKeys()
        expected.forEach { text -> assertTrue("UiTextMap should hold \"$text\"", text in map) }

        // Every locale translates the new text.
        val locales = resDir().listFiles { file ->
            file.isDirectory && file.name.startsWith("values-") && File(file, "strings.xml").isFile
        }!!
        assertEquals(15, locales.size)
        locales.forEach { dir ->
            val strings = stringsByKey(File(dir, "strings.xml"))
            val missing = ids.filter { strings[it].isNullOrBlank() }
            assertTrue("${dir.name} is missing: $missing", missing.isEmpty())
            val copied = ids.filter { strings[it] == defaultStrings[it] }
            assertTrue("${dir.name} copies new strings from English: $copied", copied.isEmpty())
        }
    }

    @Test
    fun wordAnimationStringsAreInTheMapAndTranslatedInEveryLocale() {
        val defaultStrings = stringsByKey(File(resDir(), "values/strings.xml"))
        val ids = (501..502).map { "ui_%04d".format(it) }
        ids.forEach { id -> assertTrue("$id missing in default strings", !defaultStrings[id].isNullOrBlank()) }
        assertEquals("Word animation", defaultStrings["ui_0501"])
        assertEquals("Light up each word with a soft float as it is sung", defaultStrings["ui_0502"])

        // The lyrics settings sheet's word animation switch reads its text through the map.
        val map = textMapKeys()
        listOf("Word animation", "Light up each word with a soft float as it is sung").forEach { text ->
            assertTrue("UiTextMap should hold \"$text\"", text in map)
        }

        // Every locale translates the new text.
        val locales = resDir().listFiles { file ->
            file.isDirectory && file.name.startsWith("values-") && File(file, "strings.xml").isFile
        }!!
        assertEquals(15, locales.size)
        locales.forEach { dir ->
            val strings = stringsByKey(File(dir, "strings.xml"))
            val missing = ids.filter { strings[it].isNullOrBlank() }
            assertTrue("${dir.name} is missing: $missing", missing.isEmpty())
            val copied = ids.filter { strings[it] == defaultStrings[it] }
            assertTrue("${dir.name} copies new strings from English: $copied", copied.isEmpty())
        }
    }

    @Test
    fun lyricsEditorAndFolderStringsAreInTheMapAndTranslatedInEveryLocale() {
        val defaultStrings = stringsByKey(File(resDir(), "values/strings.xml"))
        val ids = (503..530).map { "ui_%04d".format(it) }
        val templates = listOf("ui_t_lyrics_matched", "ui_t_matching_more")
        (ids + templates).forEach { id ->
            assertTrue("$id missing in default strings", !defaultStrings[id].isNullOrBlank())
        }
        assertEquals("Edit lyrics", defaultStrings["ui_0503"])
        assertEquals("Lyrics folder", defaultStrings["ui_0520"])
        assertEquals("Songs matched: %1\$d of %2\$d", defaultStrings["ui_t_lyrics_matched"])
        assertEquals("and %1\$s more", defaultStrings["ui_t_matching_more"])

        // The editor, the Lyrics empty state and the folder sheet read their text through the map.
        val map = textMapKeys()
        listOf(
            "Edit lyrics",
            "Import lyrics file",
            "Reset imported lyrics",
            "Sync offset",
            "Lyrics text",
            "Search in lyrics",
            "No matching lines",
            "No lyrics found in that file",
            "Lyrics file loaded. Save to keep it.",
            "Could not copy the lyrics",
            "Imported lyrics removed",
            "No lyrics found in this text",
            "Edit LRC or TTML times by hand, or shift every line with the offset buttons. Save keeps the lyrics on this phone. Nothing leaves your phone.",
            "Search lyrics folder",
            "Searching lyrics folder…",
            "Choose a lyrics folder in Settings, then search it here.",
            "No lyrics file matched a song",
            "Lyrics folder",
            "Scan the lyrics folder automatically",
            "Read the folder for .lrc and .ttml files when the library loads",
            "No lyrics folder chosen",
            "Choose lyrics folder",
            "Change folder",
            "Scan now",
            "No songs are loaded yet. Scan again after the Library loads.",
            "Could not read the lyrics folder",
            "Choose the folder that holds your .lrc and .ttml files, then scan.",
        ).forEach { text -> assertTrue("UiTextMap should hold \"$text\"", text in map) }

        // Every locale translates the new text and keeps the template placeholders.
        val locales = resDir().listFiles { file ->
            file.isDirectory && file.name.startsWith("values-") && File(file, "strings.xml").isFile
        }!!
        assertEquals(15, locales.size)
        locales.forEach { dir ->
            val strings = stringsByKey(File(dir, "strings.xml"))
            val missing = (ids + templates).filter { strings[it].isNullOrBlank() }
            assertTrue("${dir.name} is missing: $missing", missing.isEmpty())
            val copied = ids.filter { strings[it] == defaultStrings[it] }
            assertTrue("${dir.name} copies new strings from English: $copied", copied.isEmpty())
            val matched = strings.getValue("ui_t_lyrics_matched")
            assertTrue("${dir.name} should hold ui_t_lyrics_matched with both counts", matched.contains("%1\$d") && matched.contains("%2\$d"))
            val more = strings.getValue("ui_t_matching_more")
            assertTrue("${dir.name} should hold ui_t_matching_more with %1\$s", more.contains("%1\$s"))
        }

        // The existing edit, import and folder layer is wired into the UI.
        val sheets = sourceFile("ui/LyricsSheets.kt").readText()
        listOf(
            "LyricsFolderScanner.scan(context,",
            "ImportedLyricsStore.save(context, track.id, clean)",
            "ImportedLyricsStore.remove(context, track.id)",
            "shiftLyricsTimes(text, delta)",
            "searchLyrics(it.lines, query)",
            "ActivityResultContracts.OpenDocument()",
            "ActivityResultContracts.OpenDocumentTree()",
            "readLyricsDocument(context, uri)",
        ).forEach { call -> assertTrue("LyricsSheets.kt should hold $call", sheets.contains(call)) }
        val app = sourceFile("ui/CodaApp.kt").readText()
        assertTrue(app.contains("is CodaSheetState.LyricsEditor -> LyricsEditorSheet(controller, state.track)"))
        assertTrue(app.contains("CodaSheetState.LyricsFolder -> LyricsFolderSheet(controller)"))
        assertTrue(app.contains("LyricsFolderScanner.scan(context, scanFolder, tracks)"))
        val settings = sourceFile("ui/SettingsScreen.kt").readText()
        assertTrue(settings.contains("CodaSheetState.LyricsFolder"))
        val nowPlaying = sourceFile("ui/NowPlayingScreen.kt").readText()
        assertTrue(nowPlaying.contains("LyricsFolderScanner.scan(context, folderUri, controller.tracks)"))
        assertTrue(nowPlaying.contains("ImportedLyricsStore.save(context, track.id, raw)"))
    }

    // --- Helpers ------------------------------------------------------------------------

    private fun resDir(): File {
        val direct = File("src/main/res")
        return if (direct.isDirectory) direct else File("app/src/main/res")
    }

    private fun stringsByKey(file: File): Map<String, String> {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        val nodes = root.getElementsByTagName("string")
        return (0 until nodes.length).associate { index ->
            val element = nodes.item(index) as Element
            element.getAttribute("name") to element.textContent
        }
    }

    /** The English keys of UiTextMap.kt as the app sees them, with the app name filled in. */
    private fun textMapKeys(): Set<String> {
        val mapText = sourceFile("ui/UiTextMap.kt").readText()
        return Regex("^\\s*\"((?:[^\"\\\\]|\\\\.)*)\" to R\\.string\\.ui_\\d+,$", RegexOption.MULTILINE)
            .findAll(mapText)
            .map { it.groupValues[1].replace("\\\"", "\"").replace("\${Brand.NAME}", Brand.NAME) }
            .toSet()
    }

    private fun sourceFile(relative: String): File {
        val direct = File("src/main/java/app/phonokeep/player/$relative")
        return if (direct.isFile) direct else File("app/src/main/java/app/phonokeep/player/$relative")
    }

    /** A fake phone: keeps files in a map and runs the real backup logic for export and import. */
    private class FakePort(
        private val library: List<Track>,
        private val document: BackupDocument = sampleDocument(),
    ) : BackupPort {
        val calls = mutableListOf<String>()
        val files = mutableMapOf<String, String>()
        val names = mutableMapOf<String, String>()
        var suggested = "phonokeep-backup-20261227-120000.json"
        var buildError: Exception? = null
        var writeError: Exception? = null
        var readError: Exception? = null
        var restoreError: Exception? = null
        var exportPassphrase: String? = null
        var restored: Pair<BackupAnalysis, String>? = null
        var historyEntries: List<RestoreHistoryEntry> = emptyList()
        var onBuild: (suspend () -> Unit)? = null

        override fun suggestedFileName(): String = suggested

        override suspend fun buildBackupText(passphrase: String): String {
            calls += "build"
            onBuild?.invoke()
            buildError?.let { throw it }
            exportPassphrase = passphrase
            return if (passphrase.isEmpty()) {
                encodeBackupText(document)
            } else {
                encodeProtectedBackupText(document, passphrase, iterations = 10_000)
            }
        }

        override suspend fun writeText(uri: String, text: String) {
            calls += "write"
            writeError?.let { throw it }
            files[uri] = text
        }

        override suspend fun readText(uri: String): String {
            calls += "read"
            readError?.let { throw it }
            return files[uri] ?: throw IOException("No such file: $uri")
        }

        override suspend fun displayName(uri: String): String {
            calls += "displayName"
            return names[uri] ?: uri.substringAfterLast('/')
        }

        override suspend fun prepareImport(text: String, passphrase: String?): BackupAnalysis {
            calls += "prepareImport"
            return analyzeBackupText(text, passphrase, library)
        }

        override suspend fun restore(analysis: BackupAnalysis, sourceName: String): RestoreHistoryEntry {
            calls += "restore"
            restoreError?.let { throw it }
            restored = analysis to sourceName
            val entry = RestoreHistoryEntry(
                atSec = NOW_SEC,
                source = sourceName,
                encrypted = analysis.encrypted,
                counts = analysis.counts,
                warningCount = analysis.warningCount,
            )
            historyEntries = listOf(entry) + historyEntries
            return entry
        }

        override fun history(): List<RestoreHistoryEntry> {
            calls += "history"
            return historyEntries
        }

        override fun clearHistory() {
            calls += "clearHistory"
            historyEntries = emptyList()
        }
    }

    companion object {
        private const val NOW_SEC = 1_700_000_000L

        private fun track(id: Long, title: String, artist: String = "Artist", album: String = "Album") = Track(
            id = id,
            uri = "content://media/external/audio/media/$id",
            title = title,
            artist = artist,
            album = album,
            durationMs = 200_000L,
            dateAddedSec = 1_000L,
        )

        private fun sampleLibrary(): List<Track> = listOf(
            track(1L, title = "Night Drive", artist = "Neon", album = "Late"),
            track(2L, title = "Slow Motion Sunday", artist = "Echo", album = "Weekend"),
        )

        /** A backup with settings, a language, one playlist that misses a song, one like and one stat. */
        private fun sampleDocument(): BackupDocument = buildBackupDocument(
            nowSec = NOW_SEC,
            appVersion = "1.1",
            preferences = BackupPreferences(
                settings = PreferenceBuckets(strings = mapOf("theme_mode" to "Dark")),
                language = "en",
            ),
            playlists = listOf(Playlist(id = "p-1", name = "Road trip", trackIds = listOf(1L, 2L, 99L))),
            smartPlaylists = emptyList(),
            likedIds = setOf(1L),
            library = sampleLibrary(),
            lyrics = emptyMap(),
            transitions = emptyList(),
            stats = ListeningStats(tracks = mapOf(1L to TrackStat(trackId = 1L, plays = 3))),
        )
    }
}
