package dev.moh23rd.glassplayer.widget

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Saves and loads the widget look choices from Settings → Appearance →
 * Widgets in their own preferences file. Compose state, so Settings shows a
 * change at once.
 */
object WidgetSettingsStore {
    private const val PREFS_NAME = "glass_player_widgets"
    private const val KEY_SETTINGS = "widget_settings"

    /** The current choices; Compose recomposes when this changes. */
    var settings: WidgetSettings by mutableStateOf(WidgetSettings())
        private set

    private var loaded = false

    /** Loads saved settings, or the defaults when none are saved yet. */
    fun load(context: Context) {
        settings = decodeWidgetSettings(prefs(context).getString(KEY_SETTINGS, null))
        loaded = true
    }

    /** Loads saved settings once per process, for widgets that run before the app starts. */
    fun ensureLoaded(context: Context) {
        if (!loaded) load(context)
    }

    /** Saves [updated]. */
    fun set(context: Context, updated: WidgetSettings) {
        val clean = sanitizeWidgetSettings(updated)
        if (clean == settings) return
        settings = clean
        loaded = true
        prefs(context).edit().putString(KEY_SETTINGS, encodeWidgetSettings(clean)).apply()
    }

    /** The saved widget look settings text for backups, or "" when none are saved. */
    fun backupText(context: Context): String =
        prefs(context).getString(KEY_SETTINGS, null).orEmpty()

    /** Restores the widget look settings text from a backup ("" resets to defaults) and applies it. */
    fun restoreBackupText(context: Context, text: String) {
        val app = context.applicationContext
        prefs(app).edit().apply {
            if (text.isEmpty()) remove(KEY_SETTINGS) else putString(KEY_SETTINGS, text)
        }.apply()
        load(app)
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}

/**
 * The last widget snapshot, saved as text in the widget preferences file.
 * PlaybackService writes it on every song, play/pause, mode and lyric-line
 * change; widgets read it when they are drawn. Saving it means widgets still
 * show the last song after the playback service has stopped, and the play
 * button on the widget can start the saved last queue again.
 */
object WidgetStore {
    private const val PREFS_NAME = "glass_player_widgets"
    private const val KEY_SNAPSHOT = "widget_snapshot"

    /** The current snapshot; widgets and Compose readers see changes at once. */
    var snapshot: WidgetSnapshot by mutableStateOf(WidgetSnapshot())
        private set

    private var loaded = false

    /** Loads the saved snapshot, or an empty one when none is saved yet. */
    fun load(context: Context) {
        snapshot = decodeWidgetSnapshot(prefs(context).getString(KEY_SNAPSHOT, null))
        loaded = true
    }

    /** Loads the saved snapshot once per process, for widgets that run before the service. */
    fun ensureLoaded(context: Context) {
        if (!loaded) load(context)
    }

    /** Saves [updated] as text and updates the in-memory snapshot. */
    fun save(context: Context, updated: WidgetSnapshot) {
        snapshot = updated
        loaded = true
        prefs(context).edit().putString(KEY_SNAPSHOT, encodeWidgetSnapshot(updated)).apply()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
