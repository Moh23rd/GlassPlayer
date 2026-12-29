package app.phonokeep.player.mixes

import android.content.Context
import android.content.SharedPreferences

/**
 * Saved songs of the personal mixes. Each mix is kept for one rotation (see
 * [mixRotationStart]): its songs are saved together with the rotation they belong to,
 * so the mix stays the same all day instead of changing with every play, skip or like.
 * When the rotation turns over, the saved songs no longer match and the mix is built
 * again from what the algorithm has learned so far.
 */
object MixStore {
    private const val PREFS = "phonokeep_mixes"
    private const val PREFIX = "mix_"
    private var prefs: SharedPreferences? = null

    /** Opens the saved mixes. Call once when the app starts. */
    fun load(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    /** The saved [value] of [key] when it was saved for [period], or null when it is missing or older. */
    fun get(context: Context, key: String, period: Long): String? {
        val store = prefs ?: context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also { prefs = it }
        val raw = store.getString(PREFIX + key, null) ?: return null
        val cut = raw.indexOf('|')
        if (cut <= 0) return null
        val savedPeriod = raw.substring(0, cut).toLongOrNull() ?: return null
        return if (savedPeriod == period) raw.substring(cut + 1) else null
    }

    /** Saves [value] as the songs of [key] for [period]. */
    fun put(context: Context, key: String, period: Long, value: String) {
        val store = prefs ?: context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also { prefs = it }
        store.edit().putString(PREFIX + key, "$period|$value").apply()
    }
}
