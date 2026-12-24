package dev.moh23rd.glassplayer.artwork

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.supergooey.materialglass.ui.theme.ThemeSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The cover-art theme session for the current song. It keeps the song's
 * palette in Compose state (the Now Playing screen paints its cover-colour
 * background from it), saves each song's palette in the art-theme cache, and
 * updates [ThemeSettings.artSeed] so the app can use cover-art colours.
 */
object ArtThemeSession {
    /** The palette of the current song, or null when its artwork has none. */
    var palette by mutableStateOf<ArtPalette?>(null)
        private set

    /** The id of the song [palette] belongs to, or -1. */
    var paletteTrackId by mutableLongStateOf(-1L)
        private set

    /**
     * Loads the palette for [track] (from the cache, or by reading its cover
     * art), saves it, and applies it. Blocking work runs off the main thread.
     */
    suspend fun load(context: Context, track: Track) {
        val app = context.applicationContext
        val entries = AppSettings.artPaletteEntriesState
        val cached = findArtPalette(entries, track.uri, track.fileModifiedSec)
        val computed = if (cached == null) {
            withContext(Dispatchers.IO) {
                runCatching { ArtworkLoader.loadPalette(app, track, AppSettings.paletteAccuracyState) }.getOrNull()
            }
        } else {
            null
        }
        val palette = cached ?: computed
        if (computed != null) {
            withContext(Dispatchers.Main) {
                AppSettings.setArtPaletteEntries(
                    app,
                    withArtPalette(AppSettings.artPaletteEntriesState, track.uri, track.fileModifiedSec, computed),
                )
            }
        }
        withContext(Dispatchers.Main) {
            this@ArtThemeSession.palette = palette
            paletteTrackId = track.id
            ThemeSettings.artSeed = palette?.let { Color(it.seed) }
        }
    }

    /** Clears the current palette, for example when the queue is empty. */
    suspend fun clear() {
        withContext(Dispatchers.Main) {
            palette = null
            paletteTrackId = -1L
            ThemeSettings.artSeed = null
        }
    }
}
