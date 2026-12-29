package app.phonokeep.player.settings

import android.content.Context
import app.phonokeep.player.data.Track
import app.phonokeep.player.playback.AnalysedLoudness
import app.phonokeep.player.playback.decodeAnalysedLoudness
import app.phonokeep.player.playback.encodeAnalysedLoudness
import app.phonokeep.player.playback.isAnalysisCurrent

/**
 * The local loudness analysis results, one per song. They are saved in the
 * app settings as text, so a result is reused after a restart, and the file's
 * size and change time are saved with it, so a changed file is analysed again
 * instead of reusing an old result.
 *
 * The analysis runs off the main thread ([app.phonokeep.player.playback.LoudnessAnalysis])
 * and the player reads [get] on the main thread, so the map is volatile.
 */
object LoudnessStore {
    @Volatile
    private var results: Map<Long, AnalysedLoudness> = emptyMap()

    @Volatile
    private var loaded = false

    /** Reads the saved results. Call when the app or the playback service starts. */
    fun load(context: Context) {
        results = decodeAnalysedLoudness(AppSettings.analysedLoudness(context))
        loaded = true
    }

    /** Reads the saved results only if they are not loaded yet. */
    fun ensureLoaded(context: Context) {
        if (!loaded) load(context)
    }

    /** The saved analysis for [track], or null when there is none or the file changed since it was made. */
    fun get(track: Track): AnalysedLoudness? {
        val analysed = results[track.id] ?: return null
        return if (isAnalysisCurrent(track, analysed)) analysed else null
    }

    /** Saves a new analysis result for [track] with the file's size and change time. */
    fun put(context: Context, track: Track, lufs: Double, peak: Double) {
        val analysed = AnalysedLoudness(
            lufs = lufs,
            peak = peak,
            sizeBytes = track.sizeBytes,
            modifiedSec = track.fileModifiedSec,
        )
        val updated = results + (track.id to analysed)
        results = updated
        AppSettings.setAnalysedLoudness(context, encodeAnalysedLoudness(updated))
    }

    /** Forgets every saved analysis result. */
    fun clear(context: Context) {
        results = emptyMap()
        AppSettings.setAnalysedLoudness(context, "")
    }
}
