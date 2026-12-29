package app.phonokeep.player.stats

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.phonokeep.player.settings.AppSettings

/**
 * The local listening stats, saved in the app settings as text (see
 * [encodeListeningStats]). [stats] and [enabled] are Compose state, so Home,
 * the stats screen, the recaps and Settings update as soon as a listen is
 * recorded or the stats are cleared.
 *
 * [record] is called by PlayerController when playback leaves a song. It runs
 * on the main thread and writes small text updates with `apply()`, so saving
 * never blocks playback.
 */
object StatsStore {
    /** True when Phonokeep records listening stats. */
    var enabled: Boolean by mutableStateOf(true)
        private set

    /** The saved listening stats. */
    var stats: ListeningStats by mutableStateOf(ListeningStats())
        private set

    /** Reads the saved choice and stats. Call once when the app starts. */
    fun load(context: Context) {
        enabled = AppSettings.listeningStatsEnabled(context)
        stats = decodeListeningStats(AppSettings.listeningStatsText(context))
    }

    /**
     * Records one listen that just ended: [listenedMs] heard of a song with
     * length [durationMs], with [auto] true when the song ended by itself.
     */
    fun record(
        context: Context,
        trackId: Long,
        listenedMs: Long,
        durationMs: Long,
        auto: Boolean,
        positionMs: Long? = null,
        atSec: Long = System.currentTimeMillis() / 1000L,
    ) {
        if (!enabled) return
        val updated = recordListen(
            stats = stats,
            trackId = trackId,
            atSec = atSec,
            listenedMs = listenedMs,
            durationMs = durationMs,
            auto = auto,
            positionMs = positionMs ?: listenedMs,
        )
        if (updated == stats) return
        stats = updated
        AppSettings.setListeningStatsText(context, encodeListeningStats(updated))
    }

    /** Turns recording on or off and saves the choice. Saved stats are kept when it is off. */
    fun setEnabled(context: Context, enabled: Boolean) {
        this.enabled = enabled
        AppSettings.setListeningStatsEnabled(context, enabled)
    }

    /** Replaces the saved listening stats (after a backup restore) and keeps the recording switch. */
    fun replaceAll(context: Context, updated: ListeningStats) {
        stats = updated
        AppSettings.setListeningStatsText(context, if (updated.isEmpty) "" else encodeListeningStats(updated))
    }

    /** Forgets every saved listen, song total and recap. */
    fun clear(context: Context) {
        if (stats.isEmpty) return
        stats = ListeningStats()
        AppSettings.setListeningStatsText(context, "")
    }
}
