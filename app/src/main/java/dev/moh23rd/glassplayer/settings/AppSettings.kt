package dev.moh23rd.glassplayer.settings

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.materialkolor.PaletteStyle
import dev.supergooey.materialglass.ui.theme.Seeds
import dev.supergooey.materialglass.ui.theme.ThemeSettings

/**
 * Saves the theme choices (dark mode, seed colour, palette style) in
 * SharedPreferences so they survive an app restart. The values themselves
 * live in [ThemeSettings]; this only writes and reads them.
 */
object AppSettings {
    private const val PREFS = "glass_player_settings"
    private const val KEY_DARK = "dark"
    private const val KEY_SEED = "seed_index"
    private const val KEY_STYLE = "palette_style"
    private const val KEY_SLEEP_FADE = "sleep_fade_out"

    /** The palette styles offered in Settings, with plain names. */
    val styles: List<Pair<PaletteStyle, String>> = listOf(
        PaletteStyle.TonalSpot to "Calm",
        PaletteStyle.Expressive to "Expressive",
        PaletteStyle.Vibrant to "Vibrant",
        PaletteStyle.Monochrome to "Mono",
    )

    /** Reads the saved choices into [ThemeSettings]. Missing values keep the defaults. */
    fun load(context: Context) {
        val prefs = prefs(context)
        ThemeSettings.dark = prefs.getBoolean(KEY_DARK, ThemeSettings.dark)
        val seedIndex = prefs.getInt(KEY_SEED, Seeds.indexOf(ThemeSettings.seed))
        Seeds.getOrNull(seedIndex)?.let { ThemeSettings.seed = it }
        val styleName = prefs.getString(KEY_STYLE, null)
        PaletteStyle.entries.firstOrNull { it.name == styleName }?.let { ThemeSettings.style = it }
    }

    fun setDark(context: Context, dark: Boolean) {
        ThemeSettings.dark = dark
        prefs(context).edit().putBoolean(KEY_DARK, dark).apply()
    }

    fun setSeed(context: Context, seed: Color?) {
        ThemeSettings.seed = seed
        prefs(context).edit().putInt(KEY_SEED, Seeds.indexOf(seed)).apply()
    }

    fun setStyle(context: Context, style: PaletteStyle) {
        ThemeSettings.style = style
        prefs(context).edit().putString(KEY_STYLE, style.name).apply()
    }

    /** Whether a countdown sleep timer fades the volume out before pausing. */
    fun sleepFadeOut(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SLEEP_FADE, true)

    fun setSleepFadeOut(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SLEEP_FADE, enabled).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
