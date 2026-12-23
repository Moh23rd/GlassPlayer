package dev.moh23rd.glassplayer.data

/**
 * One local audio file, read from MediaStore. Plain data so the queue and
 * library logic can be unit tested on the JVM.
 *
 * [bpm] is the tempo read from the file's tags (0.0 when the file has no
 * usable BPM tag). It is stored with the track and carried in its media item,
 * so the smart crossfade can use it without reading the file again.
 */
data class Track(
    val id: Long,
    val uri: String,
    val title: String,
    val artist: String,
    val titleIgnore: String? = null,
    val album: String,
    val durationMs: Long,
    val dateAddedSec: Long,
    val bpm: Double = 0.0,
)
