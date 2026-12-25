package app.nacre.player.backup

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.nacre.player.artwork.AppIcons
import app.nacre.player.bookmarks.BookmarkStore
import app.nacre.player.data.Track
import app.nacre.player.i18n.AppLanguage
import app.nacre.player.i18n.AppLocaleStore
import app.nacre.player.info.ExperimentalStore
import app.nacre.player.library.ArtCache
import app.nacre.player.library.LibraryCache
import app.nacre.player.lyrics.ImportedLyricsStore
import app.nacre.player.onboarding.OnboardingStore
import app.nacre.player.playback.LoudnessAnalysis
import app.nacre.player.playlist.PlaylistStore
import app.nacre.player.settings.AppSettings
import app.nacre.player.settings.LikedStore
import app.nacre.player.stats.StatsStore
import app.nacre.player.ux.UxSettingsStore
import app.nacre.player.widget.WidgetRefresh
import app.nacre.player.widget.WidgetSettingsStore
import java.io.IOException
import java.util.Locale

/**
 * Reads and writes Segment 18 backups on the phone. Export saves the
 * preferences, playlists, favourites (as title, artist and album),
 * bookmarks, imported lyrics, custom transitions and listening stats into a
 * plain or passphrase-protected JSON file chosen with the system file picker.
 * Import checks the file, previews grouped warnings, then replaces the saved
 * data and adds a restore history entry.
 *
 * Everything stays on the phone and in the file the listener picks. No
 * network code is used and nothing is uploaded.
 */
object BackupStore {
    private const val PREFS = "nacre_backup"
    private const val KEY_HISTORY = "restore_history"

    /** The suggested name for a new backup file. */
    fun suggestedFileName(nowMs: Long = System.currentTimeMillis()): String = backupFileName(nowMs)

    /**
     * Builds a backup from the current app data. An empty [passphrase] writes
     * plain JSON; any other passphrase encrypts the backup.
     */
    fun buildBackupText(
        context: Context,
        passphrase: String,
        nowSec: Long = System.currentTimeMillis() / 1000L,
    ): String {
        val app = context.applicationContext
        ImportedLyricsStore.ensureLoaded(app)
        val mainPrefs = app.getSharedPreferences(AppSettings.PREFS_NAME, Context.MODE_PRIVATE)
        val preferences = BackupPreferences(
            settings = preferenceBuckets(mainPrefs.all, AppSettings.backupExcludedKeys),
            ux = UxSettingsStore.backupText(app),
            experimental = ExperimentalStore.backupText(app),
            widgets = WidgetSettingsStore.backupText(app),
            language = AppLocaleStore.saved(app).tag,
        )
        val document = buildBackupDocument(
            nowSec = nowSec,
            appVersion = OnboardingStore.versionName(app),
            preferences = preferences,
            playlists = PlaylistStore.playlists,
            smartPlaylists = PlaylistStore.smartPlaylists,
            likedIds = LikedStore.ids,
            library = LibraryCache.tracks,
            bookmarks = BookmarkStore.bookmarks,
            lyrics = ImportedLyricsStore.lyrics,
            transitions = AppSettings.crossfadeRules(app),
            stats = StatsStore.stats,
        )
        return if (passphrase.isEmpty()) {
            encodeBackupText(document)
        } else {
            encodeProtectedBackupText(document, passphrase)
        }
    }

    /** Opens, decrypts, checks and analyses [text] against the current library. */
    fun prepareImport(text: String, passphrase: String?): BackupAnalysis =
        analyzeBackupText(text, passphrase, LibraryCache.tracks)

    /**
     * Applies [analysis]: replaces the saved preferences and data groups,
     * reloads the stores, saves a restore history entry and applies the
     * backup's language. Returns the new history entry.
     */
    fun restore(
        context: Context,
        analysis: BackupAnalysis,
        sourceName: String,
        nowSec: Long = System.currentTimeMillis() / 1000L,
    ): RestoreHistoryEntry {
        val app = context.applicationContext
        val document = analysis.document

        applyMainPreferences(app, document.preferences.settings)
        UxSettingsStore.restoreBackupText(app, document.preferences.ux)
        ExperimentalStore.restoreBackupText(app, document.preferences.experimental)
        WidgetSettingsStore.restoreBackupText(app, document.preferences.widgets)
        AppSettings.load(app)

        LikedStore.replaceAll(app, analysis.matchedLikedIds)
        PlaylistStore.replaceAll(app, document.playlists, document.smartPlaylists)
        BookmarkStore.replaceAll(app, document.bookmarks)
        ImportedLyricsStore.replaceAll(app, document.lyrics)
        StatsStore.load(app)
        StatsStore.replaceAll(app, document.stats)
        AppSettings.setCrossfadeRules(app, document.transitions)

        // Apply the restored settings to the parts of the app that keep their
        // own runtime copies: launcher icon, album-art cache, charging analysis
        // watch and home-screen widgets. The playback service reloads its
        // controllers through the app's PlayerController.
        AppIcons.syncIfNeeded(app)
        ArtCache.configure(app)
        LoudnessAnalysis.setChargingWatch(app, AppSettings.analyzeWhileCharging(app))
        WidgetRefresh.request(app)

        val entry = RestoreHistoryEntry(
            atSec = nowSec.coerceAtLeast(0L),
            source = sourceName.trim().take(MAX_RESTORE_SOURCE_LENGTH).ifEmpty { "backup.json" },
            encrypted = analysis.encrypted,
            counts = analysis.counts,
            warningCount = analysis.warningCount,
        )
        saveHistory(app, addRestoreHistory(history(app), entry))

        // The language goes last: a change asks Android to recreate the
        // activity, after the restored data and history are saved.
        AppLocaleStore.apply(app, AppLanguage.fromTag(document.preferences.language))
        return entry
    }

    /** The saved restore history, newest first. */
    fun history(context: Context): List<RestoreHistoryEntry> =
        decodeRestoreHistory(prefs(context).getString(KEY_HISTORY, null))

    /** Forgets every restore history entry. */
    fun clearHistory(context: Context) {
        prefs(context).edit().remove(KEY_HISTORY).apply()
    }

    /** Reads a backup file the listener picked as UTF-8 text. */
    fun readText(context: Context, uri: Uri): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("The backup file could not be opened")
        return stream.use { input -> input.bufferedReader(Charsets.UTF_8).use { it.readText() } }
    }

    /** Writes [text] as UTF-8 to a backup file the listener picked. */
    fun writeText(context: Context, uri: Uri, text: String) {
        val stream = runCatching { context.contentResolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: context.contentResolver.openOutputStream(uri)
            ?: throw IOException("The backup file could not be opened for writing")
        stream.use { output -> output.write(text.toByteArray(Charsets.UTF_8)) }
    }

    /** The file name shown by the system file picker for [uri]. */
    fun displayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (column >= 0) {
                        val name = cursor.getString(column)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: String.format(Locale.US, "backup-%d.json", System.currentTimeMillis() / 1000L)
    }

    private fun applyMainPreferences(context: Context, buckets: PreferenceBuckets) {
        val excluded = AppSettings.backupExcludedKeys
        val prefs = context.getSharedPreferences(AppSettings.PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        for (key in prefs.all.keys.toList()) {
            if (key !in excluded) editor.remove(key)
        }
        buckets.strings.forEach { (key, value) -> if (key !in excluded) editor.putString(key, value) }
        buckets.ints.forEach { (key, value) -> if (key !in excluded) editor.putInt(key, value) }
        buckets.longs.forEach { (key, value) -> if (key !in excluded) editor.putLong(key, value) }
        buckets.floats.forEach { (key, value) -> if (key !in excluded && value.isFinite()) editor.putFloat(key, value) }
        buckets.booleans.forEach { (key, value) -> if (key !in excluded) editor.putBoolean(key, value) }
        editor.apply()
    }

    private fun saveHistory(context: Context, entries: List<RestoreHistoryEntry>) {
        prefs(context).edit().putString(KEY_HISTORY, encodeRestoreHistory(entries)).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
