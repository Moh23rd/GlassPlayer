package app.nacre.player.backup

import kotlinx.coroutines.CancellationException

/**
 * The phone-side work of the Backup and restore sheet. [BackupStoreGateway] does
 * it with [BackupStore] and the files the system file picker returns; the unit
 * tests use a fake with the same interface.
 */
interface BackupPort {
    /** The suggested name for a new backup file. */
    fun suggestedFileName(): String

    /** Builds the backup text from the app data; an empty [passphrase] makes a plain file. */
    suspend fun buildBackupText(passphrase: String): String

    /** Writes [text] to the file at [uri], which the user picked. */
    suspend fun writeText(uri: String, text: String)

    /** Reads the backup file at [uri] as UTF-8 text. */
    suspend fun readText(uri: String): String

    /** The display name of the file at [uri]. */
    suspend fun displayName(uri: String): String

    /** Opens, decrypts and checks [text] against the current library. Throws [BackupException]. */
    suspend fun prepareImport(text: String, passphrase: String?): BackupAnalysis

    /** Applies [analysis] and returns the new restore history entry. */
    suspend fun restore(analysis: BackupAnalysis, sourceName: String): RestoreHistoryEntry

    /** The saved restore history, newest first. */
    fun history(): List<RestoreHistoryEntry>

    /** Forgets every restore history entry. */
    fun clearHistory()
}

/** One saved data group of a backup preview and how many items restore puts back. */
data class BackupPart(val label: String, val count: Int)

/** The groups of [counts] that hold at least one item, in display order. */
fun backupParts(counts: RestoreCounts): List<BackupPart> = listOf(
    BackupPart("Preferences", counts.preferences),
    BackupPart("Playlists", counts.playlists),
    BackupPart("Liked Songs", counts.favourites),
    BackupPart("Bookmarks", counts.bookmarks),
    BackupPart("Lyrics", counts.lyrics),
    BackupPart("Transitions", counts.transitions),
    BackupPart("Stats", counts.stats),
).filter { it.count > 0 }

/** A checked backup file, ready to preview and restore. */
data class BackupPreview(
    val sourceName: String,
    val analysis: BackupAnalysis,
) {
    /** The warnings of the file, grouped by category in display order. */
    val warningGroups: List<BackupWarningGroup> get() = groupedWarnings(analysis.warnings)
}

/** An immutable snapshot of the Backup and restore sheet state. */
data class BackupState(
    val history: List<RestoreHistoryEntry> = emptyList(),
    val preview: BackupPreview? = null,
    val message: String? = null,
    val messageIsError: Boolean = false,
    val busy: Boolean = false,
)

/** Result and error texts. They match keys in UiTextMap, so the sheet shows them translated. */
const val BACKUP_MSG_SAVED = "Backup saved."
const val BACKUP_MSG_SAVED_PROTECTED = "Protected backup saved."
const val BACKUP_MSG_RESTORED = "Backup restored."
const val BACKUP_MSG_SAVE_FAILED = "The backup could not be saved."
const val BACKUP_MSG_READ_FAILED = "The backup file could not be read."
const val BACKUP_MSG_RESTORE_FAILED = "The backup could not be restored."

/** The file name shown when the picked file has no name. */
const val BACKUP_DEFAULT_SOURCE = "backup.json"

/**
 * The steps of the Backup and restore sheet: save a backup file, open and check a
 * backup file, confirm a restore, and keep the restore history. It holds no
 * Android, Compose or file-picker types, so JVM tests cover the flow. Each step
 * runs on the caller's coroutine and calls [port]; [onChange] fires after every
 * state change.
 */
class BackupFlow(
    private val port: BackupPort,
    private val onChange: () -> Unit = {},
) {
    private var history: List<RestoreHistoryEntry> = emptyList()
    private var preview: BackupPreview? = null
    private var message: String? = null
    private var messageIsError = false
    private var busy = false

    /** The current state of the sheet. */
    fun state(): BackupState = BackupState(history, preview, message, messageIsError, busy)

    /** The name the system file picker suggests for a new backup file. */
    fun suggestedFileName(): String = port.suggestedFileName()

    /** Loads the saved restore history. */
    fun refreshHistory() {
        history = port.history()
        onChange()
    }

    /** Drops the preview and the message, back to the picker (the Cancel button). */
    fun clearPreview() {
        if (preview == null && message == null) return
        preview = null
        message = null
        messageIsError = false
        onChange()
    }

    /** Forgets every restore history entry. */
    fun clearHistory() {
        port.clearHistory()
        history = emptyList()
        onChange()
    }

    /**
     * Builds a backup of the current app data and writes it to the picked file [uri].
     * An empty [passphrase] writes plain JSON; any other passphrase locks the file.
     * Returns true when the file was written.
     */
    suspend fun exportTo(uri: String, passphrase: String): Boolean {
        if (busy) return false
        busy = true
        message = null
        messageIsError = false
        onChange()
        return try {
            val text = port.buildBackupText(passphrase)
            port.writeText(uri, text)
            preview = null
            message = if (passphrase.isEmpty()) BACKUP_MSG_SAVED else BACKUP_MSG_SAVED_PROTECTED
            messageIsError = false
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message = BACKUP_MSG_SAVE_FAILED
            messageIsError = true
            false
        } finally {
            busy = false
            onChange()
        }
    }

    /**
     * Reads the backup file at [uri], checks it against the library and builds the
     * preview. A protected file needs its [passphrase]. Returns true when the file
     * opened and the preview is ready.
     */
    suspend fun startImport(uri: String, passphrase: String): Boolean {
        if (busy) return false
        busy = true
        preview = null
        message = null
        messageIsError = false
        onChange()
        return try {
            val text = port.readText(uri)
            val name = port.displayName(uri).trim().takeIf { it.isNotEmpty() } ?: BACKUP_DEFAULT_SOURCE
            val analysis = port.prepareImport(text, passphrase.ifEmpty { null })
            preview = BackupPreview(sourceName = name, analysis = analysis)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: BackupException) {
            message = backupErrorMessage(e.error)
            messageIsError = true
            false
        } catch (e: Exception) {
            message = BACKUP_MSG_READ_FAILED
            messageIsError = true
            false
        } finally {
            busy = false
            onChange()
        }
    }

    /**
     * Applies the previewed backup, saves a restore history entry and reloads the
     * history list. Returns true when the restore finished. On failure the preview
     * stays, so the user can try again or cancel.
     */
    suspend fun confirmRestore(): Boolean {
        val pending = preview ?: return false
        if (busy) return false
        busy = true
        message = null
        messageIsError = false
        onChange()
        return try {
            port.restore(pending.analysis, pending.sourceName)
            history = port.history()
            preview = null
            message = BACKUP_MSG_RESTORED
            messageIsError = false
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message = BACKUP_MSG_RESTORE_FAILED
            messageIsError = true
            false
        } finally {
            busy = false
            onChange()
        }
    }
}
