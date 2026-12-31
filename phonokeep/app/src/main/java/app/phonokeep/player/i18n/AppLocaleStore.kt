package app.phonokeep.player.i18n

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Saves the in-app language choice and applies it.
 *
 * Android 13 and newer have per-app languages (LocaleManager): the system keeps
 * the choice across restarts and recreates the activity. Android 12 and older
 * have no per-app language, so the app applies the saved language itself: the
 * activity wraps its base context with the chosen locale ([localizedContext])
 * and rebuilds itself when the choice changes ([revision]).
 *
 * The saved tag is the fallback when the system has no app locale set. No
 * network code is used.
 */
object AppLocaleStore {
    private const val PREFS = "phonokeep_locale"
    private const val KEY_TAG = "language_tag"

    /** Counts language changes made in this process on Android 12 and older, so the screen can rebuild. */
    var revision by mutableIntStateOf(0)
        private set

    /** The saved choice, or [AppLanguage.System] when none is saved. */
    fun saved(context: Context): AppLanguage = AppLanguage.fromTag(prefs(context).getString(KEY_TAG, null))

    /** The active language choice: the system's app locale, else the saved tag. */
    fun current(context: Context): AppLanguage {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val active = systemLocaleManager(context)?.applicationLocales?.get(0)?.toLanguageTag()
            if (!active.isNullOrBlank()) {
                val language = AppLanguage.fromTag(active)
                if (language != AppLanguage.System) return language
            }
        }
        return saved(context)
    }

    /** Saves [language] and applies it to the app. */
    fun apply(context: Context, language: AppLanguage) {
        val app = context.applicationContext
        prefs(app).edit().putString(KEY_TAG, language.tag).apply()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manager = systemLocaleManager(app) ?: return
            val locales = if (language == AppLanguage.System) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(language.tag)
            }
            if (manager.applicationLocales != locales) {
                manager.applicationLocales = locales
            }
        } else {
            // Android 12 and older have no per-app language: the screen rebuilds itself with the new one.
            revision++
        }
    }

    /**
     * [base] with its resources in the chosen app language on Android 12 and
     * older, where Android has no per-app language. On Android 13 and newer,
     * and for System default, [base] comes back unchanged.
     */
    fun localizedContext(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val language = saved(base)
        if (language == AppLanguage.System) return base
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList.forLanguageTags(language.tag))
        return base.createConfigurationContext(config)
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun systemLocaleManager(context: Context): LocaleManager? =
        context.applicationContext.getSystemService(LocaleManager::class.java)
}
