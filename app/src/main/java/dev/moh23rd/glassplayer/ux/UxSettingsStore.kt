package dev.moh23rd.glassplayer.ux

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.moh23rd.glassplayer.player.PlayerController
import dev.supergooey.materialglass.ui.theme.ThemeSettings

/**
 * Saves and loads the Segment 15 look, gesture and layout settings in their
 * own preferences file, so [dev.moh23rd.glassplayer.settings.AppSettings]
 * keeps its existing keys untouched.
 */
object UxSettingsStore {
    private const val PREFS_NAME = "glass_player_ux"
    private const val KEY_SETTINGS = "ux_settings"

    /** The current settings; Compose recomposes when this changes. */
    var settings: UxSettings by mutableStateOf(UxSettings())
        private set

    private var appContext: Context? = null

    /** Loads saved settings and pushes the theme-related values to the theme. */
    fun load(context: Context) {
        val app = context.applicationContext
        appContext = app
        settings = decodeUxSettings(prefs(app).getString(KEY_SETTINGS, null))
        applyTheme()
    }

    /** Saves [updated] and applies it. */
    fun set(context: Context, updated: UxSettings) {
        val clean = sanitizeUxSettings(updated)
        if (clean == settings) return
        settings = clean
        prefs(context.applicationContext).edit().putString(KEY_SETTINGS, encodeUxSettings(clean)).apply()
        applyTheme()
    }

    /** The saved look, gesture and layout settings text for backups, or "" when none are saved. */
    fun backupText(context: Context): String =
        prefs(context.applicationContext).getString(KEY_SETTINGS, null).orEmpty()

    /** Restores the look, gesture and layout settings text from a backup ("" resets to defaults) and applies it. */
    fun restoreBackupText(context: Context, text: String) {
        val app = context.applicationContext
        prefs(app).edit().apply {
            if (text.isEmpty()) remove(KEY_SETTINGS) else putString(KEY_SETTINGS, text)
        }.apply()
        load(app)
    }

    private fun applyTheme() {
        ThemeSettings.interfaceScale = settings.interfaceScale.scale
        ThemeSettings.systemFont = settings.systemFont
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}

/**
 * Holds the active player for UI helpers that cannot take a controller
 * parameter, such as the shared song row. Set from MainActivity and cleared
 * when the activity goes away.
 */
object UxHost {
    var controller: PlayerController? = null
}
