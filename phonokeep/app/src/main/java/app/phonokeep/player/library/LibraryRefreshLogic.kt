package app.phonokeep.player.library

/**
 * How long to wait after the last MediaStore notice before the library reloads.
 * A scan of many files sends a burst of notices, and the library reloads once.
 */
const val LIBRARY_REFRESH_DELAY_MS = 800L

/**
 * True when a MediaStore change at [uri] can change the song list: a notice on a
 * volume, on an audio collection or on one song. A notice for a picture, a video
 * or a download does not touch the songs. A missing or unfamiliar URI counts as
 * a change, so a song change is never missed.
 */
fun isAudioChange(uri: String?): Boolean {
    if (uri.isNullOrBlank()) return true
    val marker = "://media/"
    val at = uri.indexOf(marker)
    if (at < 0) return true
    val path = uri.substring(at + marker.length).substringBefore('?').trim('/')
    val parts = path.split('/').filter { it.isNotEmpty() }
    // content://media/<volume>: a volume notice; a scan can add or remove songs.
    if (parts.size <= 1) return true
    // content://media/<volume>/<type>/...: only the audio type can change songs.
    return parts[1] == "audio"
}

/**
 * True when a released pull has gone past the arm point [armPx] and refreshes the
 * library. A pull that stops at the mark or short of it springs back.
 */
fun pullRefreshCommits(pullPx: Float, armPx: Float): Boolean = pullPx > armPx
