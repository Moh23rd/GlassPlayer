package dev.moh23rd.glassplayer.info

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.moh23rd.glassplayer.ux.WaveformStore

/**
 * Saves and loads the Segment 17 experimental settings in their own
 * preferences file. The performance recorder and the waveform store follow
 * the saved choices at once.
 */
object ExperimentalStore {
    private const val PREFS = "glass_player_experimental"
    private const val KEY_SETTINGS = "experimental_settings"

    /** The current settings; Compose recomposes when this changes. */
    var settings: ExperimentalSettings by mutableStateOf(ExperimentalSettings())
        private set

    /** Loads saved settings and applies the recorder switch. */
    fun load(context: Context) {
        val saved = decodeExperimentalSettings(prefs(context).getString(KEY_SETTINGS, null))
        settings = saved
        PerformanceRecorder.setEnabled(saved.performanceRecorder)
    }

    /** Saves [updated] and applies it. */
    fun set(context: Context, updated: ExperimentalSettings) {
        val clean = sanitizeExperimentalSettings(updated)
        if (clean == settings) return
        val previousBars = waveformBarCount(settings)
        settings = clean
        prefs(context).edit().putString(KEY_SETTINGS, encodeExperimentalSettings(clean)).apply()
        PerformanceRecorder.setEnabled(clean.performanceRecorder)
        if (waveformBarCount(clean) != previousBars) WaveformStore.onBarCountChanged()
    }

    /** The saved experimental settings text for backups, or "" when none are saved. */
    fun backupText(context: Context): String =
        prefs(context).getString(KEY_SETTINGS, null).orEmpty()

    /** Restores the experimental settings text from a backup ("" resets to defaults) and applies it. */
    fun restoreBackupText(context: Context, text: String) {
        val app = context.applicationContext
        prefs(app).edit().apply {
            if (text.isEmpty()) remove(KEY_SETTINGS) else putString(KEY_SETTINGS, text)
        }.apply()
        load(app)
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
