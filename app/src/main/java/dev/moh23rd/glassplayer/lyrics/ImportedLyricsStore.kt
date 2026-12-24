package dev.moh23rd.glassplayer.lyrics

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.moh23rd.glassplayer.settings.AppSettings

/**
 * Lyrics imported from a file or edited in the lyrics editor, kept by song id
 * and saved as text in the app settings (see [encodeImportedLyrics]). Compose
 * state, so the Lyrics screen, the editor and the share card sheet agree.
 * Imported lyrics come before the tags and the lyrics folder file; removing
 * them brings the automatic lyrics back. Nothing leaves the phone.
 */
object ImportedLyricsStore {
    /** The imported or edited lyrics text per song id. */
    var lyrics by mutableStateOf<Map<Long, String>>(emptyMap())
        private set

    private var loaded = false

    /** Reads the saved imported lyrics once. */
    fun ensureLoaded(context: Context) {
        if (loaded) return
        lyrics = decodeImportedLyrics(AppSettings.importedLyricsText(context))
        loaded = true
    }

    /** The imported or edited lyrics text of [trackId], or null when there are none. */
    fun textFor(trackId: Long): String? = lyrics[trackId]

    /** Saves [text] as the lyrics of [trackId] and keeps it. Blank text is ignored. */
    fun save(context: Context, trackId: Long, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        loaded = true
        val updated = lyrics + (trackId to clean)
        lyrics = updated
        AppSettings.setImportedLyricsText(context, encodeImportedLyrics(updated))
    }

    /** Removes the imported lyrics of [trackId], so the tags or the lyrics folder file show again. */
    fun remove(context: Context, trackId: Long) {
        loaded = true
        if (trackId !in lyrics) return
        val updated = lyrics - trackId
        lyrics = updated
        AppSettings.setImportedLyricsText(context, encodeImportedLyrics(updated))
    }

    /** Replaces every imported or edited lyric (after a backup restore) and saves the map. */
    fun replaceAll(context: Context, updated: Map<Long, String>) {
        loaded = true
        lyrics = updated
        AppSettings.setImportedLyricsText(context, encodeImportedLyrics(updated))
    }

    /** Forgets every imported lyric and clears the saved text. */
    fun clear(context: Context) {
        loaded = true
        lyrics = emptyMap()
        AppSettings.setImportedLyricsText(context, "")
    }
}
