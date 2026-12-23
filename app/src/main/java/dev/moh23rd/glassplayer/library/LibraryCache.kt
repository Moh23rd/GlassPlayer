package dev.moh23rd.glassplayer.library

import dev.moh23rd.glassplayer.data.Track

/**
 * The last list of songs loaded from MediaStore. Features outside the Library
 * screen that need the whole library (the Whole library shuffle scope) read
 * it from here. The Library screen fills it every time it loads the songs.
 */
object LibraryCache {
    @Volatile
    var tracks: List<Track> = emptyList()
}
