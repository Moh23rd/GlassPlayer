package app.phonokeep.player.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import app.phonokeep.player.data.Track

/**
 * The last list of songs loaded from MediaStore. Features outside the Library
 * screen that need the whole library (the Whole library shuffle scope, the
 * Library settings cards) read it from here. The app shell fills it every
 * time it loads the songs. Compose state, so the settings cards follow a
 * reload.
 */
object LibraryCache {
    // Referential equality: a finished load always publishes its new list, even when
    // the songs are the same, so readers (and tests) can tell a reload happened.
    var tracks by mutableStateOf<List<Track>>(emptyList(), referentialEqualityPolicy())

    /**
     * Every song MediaStore returned at the last load, including songs in hidden
     * folders. The restored queue is checked against this list, so a song in a
     * hidden folder stays in the queue.
     */
    var allTracks by mutableStateOf<List<Track>>(emptyList(), referentialEqualityPolicy())
}

/**
 * [this] track, or the library copy of it when the saved copy lost its file
 * name (songs restored from an old saved queue). [lookup] finds a library
 * track by id.
 */
fun Track.withLibraryFacts(lookup: (Long) -> Track?): Track {
    if (displayName.isNotBlank()) return this
    val live = lookup(id) ?: return this
    return if (live.displayName.isNotBlank()) live else this
}

/**
 * Asks the app shell to load the library again. The metadata editor raises
 * [requestReload] after it saved tags and the duplicates dialog after Android
 * removed files, so the lists and [LibraryCache] show the change at once.
 */
object LibraryEvents {
    /** Goes up by one on every reload request. Compose state, so the shell reacts. */
    var reloadToken by mutableIntStateOf(0)
        private set

    fun requestReload() {
        reloadToken++
    }
}
