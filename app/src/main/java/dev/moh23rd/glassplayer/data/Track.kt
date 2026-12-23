package dev.moh23rd.glassplayer.data

/**
 * One local audio file, read from MediaStore. Plain data so the queue and
 * library logic can be unit tested on the JVM.
 *
 * [bpm] is the tempo read from the file's tags (0.0 when the file has no
 * usable BPM tag). It is stored with the track and carried in its media item,
 * so the smart crossfade can use it without reading the file again.
 *
 * [rgTrackGainDb], [rgAlbumGainDb], [rgTrackPeak] and [rgAlbumPeak] are the
 * ReplayGain values read from the file's tags (null when the tag is missing),
 * carried in the media item too so the player can set each song's volume
 * without reading the file again. [sizeBytes] and [fileModifiedSec] are the
 * file's size and change time from MediaStore; the local loudness analysis
 * uses them to notice when a file changed and must be analysed again.
 */
data class Track(
    val id: Long,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val dateAddedSec: Long,
    val bpm: Double = 0.0,
    val sizeBytes: Long = 0L,
    val fileModifiedSec: Long = 0L,
    val rgTrackGainDb: Double? = null,
    val rgAlbumGainDb: Double? = null,
    val rgTrackPeak: Double? = null,
    val rgAlbumPeak: Double? = null,
)
