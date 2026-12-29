package app.phonokeep.player.lyrics

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The external `.lrc` lyrics found by the last scan of the chosen lyrics
 * folder, kept in memory by song id. Compose state, so the Lyrics screen and
 * the Settings status line agree. A scan fills it again; nothing is saved.
 */
object ExternalLyricsStore {
    /** The `.lrc` text per song id from the last scan. */
    var lyrics by mutableStateOf<Map<Long, String>>(emptyMap())
        private set

    /** How many `.lrc` files the last scan read. */
    var totalFiles by mutableIntStateOf(0)
        private set

    /** How many of those files matched a song. */
    var matchedFiles by mutableIntStateOf(0)
        private set

    /** True once a scan finished (even when it found nothing). */
    var scanned by mutableStateOf(false)
        private set

    /** True while a scan is reading the folder. */
    var scanning by mutableStateOf(false)
        private set

    /** The `.lrc` text for [trackId], or null when no scanned file matched the song. */
    fun lyricsFor(trackId: Long): String? = lyrics[trackId]

    fun beginScan() {
        scanning = true
    }

    fun publish(matches: Map<Long, String>, files: Int, matched: Int) {
        lyrics = matches
        totalFiles = files
        matchedFiles = matched
        scanned = true
        scanning = false
    }

    fun fail() {
        // Drop matches from an earlier scan too: after a failed rescans the UI
        // must not keep showing stale lyrics as if the scan succeeded.
        lyrics = emptyMap()
        totalFiles = 0
        matchedFiles = 0
        scanned = false
        scanning = false
    }

    fun clear() {
        lyrics = emptyMap()
        totalFiles = 0
        matchedFiles = 0
        scanned = false
        scanning = false
    }
}
