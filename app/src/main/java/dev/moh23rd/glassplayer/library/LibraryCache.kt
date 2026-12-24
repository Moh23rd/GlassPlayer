package dev.moh23rd.glassplayer.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.moh23rd.glassplayer.data.Track

/**
 * The last list of songs loaded from MediaStore. Features outside the Library
 * screen that need the whole library (the Whole library shuffle scope, the
 * Library settings cards) read it from here. The app shell fills it every
 * time it loads the songs. Compose state, so the settings cards follow a
 * reload.
 */
object LibraryCache {
    var tracks by mutableStateOf<List<Track>>(emptyList())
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
