package dev.moh23rd.glassplayer.data

/**
 * One local audio file, read from MediaStore. Plain data so the queue and
 * library logic can be unit tested on the JVM.
 */
data class Track(
    val id: Long,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val dateAddedSec: Long,
)
