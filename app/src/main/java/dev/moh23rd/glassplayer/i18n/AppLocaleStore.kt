package dev.moh23rd.glassplayer.i18n

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList

/**
 * Saves the in-app language choice and applies it through Android's per-app
 * locale manager. The system keeps the choice across restarts and recreates
 * the activity so every screen uses the chosen language.
 *
 * The saved tag is the fallback when the system has no app locale set. No
 * network code is used.
 */
object AppLocaleStore {
    private const val PREFS = "glass_player_locale"
    private const val KEY_TAG = "language_tag"

    /** The saved choice, or [AppLanguage.System] when none is saved. */
    fun saved(context: Context): AppLanguage = AppLanguage.fromTag(prefs(context).getString(KEY_TAG, null))

    /** The active language choice: the system's app locale, else the saved tag. */
    fun current(context: Context): AppLanguage {
        val active = localeManager(context)?.applicationLocales?.get(0)?.toLanguageTag()
        if (!active.isNullOrBlank()) {
            val language = AppLanguage.fromTag(active)
            if (language != AppLanguage.System) return language
        }
        return saved(context)
    }

    /** Saves [language] and asks Android to apply it to the app. */
    fun apply(context: Context, language: AppLanguage) {
        val app = context.applicationContext
        prefs(app).edit().putString(KEY_TAG, language.tag).apply()
        val manager = localeManager(app) ?: return
        val locales = if (language == AppLanguage.System) {
            LocaleList.getEmptyLocaleList()
        } else {
            LocaleList.forLanguageTags(language.tag)
        }
        if (manager.applicationLocales != locales) {
            manager.applicationLocales = locales
        }
    }

    private fun localeManager(context: Context): LocaleManager? =
        context.applicationContext.getSystemService(LocaleManager::class.java)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
