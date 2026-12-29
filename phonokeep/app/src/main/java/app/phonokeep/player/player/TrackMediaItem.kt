package app.phonokeep.player.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import app.phonokeep.player.data.Track

/**
 * Converts a [Track] to a media3 [MediaItem] and back.
 *
 * The title, artist and artwork URI go in MediaMetadata so the notification,
 * the lock screen and the media session show them. The artwork URI is the
 * audio file itself: the session's artwork loader reads its embedded picture.
 * The remaining fields ride in the
 * metadata's extras, so a UI that connects later can rebuild the full queue
 * from the service's playlist. The ReplayGain values ride there too (only
 * when the file had the tag), so the player can set each song's volume from
 * the item it is playing.
 */
object TrackMediaItem {
    private const val KEY_ID = "phonokeep.track.id"
    private const val KEY_URI = "phonokeep.track.uri"
    private const val KEY_ALBUM = "phonokeep.track.album"
    private const val KEY_DURATION = "phonokeep.track.duration"
    private const val KEY_ADDED = "phonokeep.track.added"
    private const val KEY_BPM = "phonokeep.track.bpm"
    private const val KEY_SIZE = "phonokeep.track.size"
    private const val KEY_MODIFIED = "phonokeep.track.modified"
    private const val KEY_RG_TRACK_GAIN = "phonokeep.track.rg_track_gain"
    private const val KEY_RG_ALBUM_GAIN = "phonokeep.track.rg_album_gain"
    private const val KEY_RG_TRACK_PEAK = "phonokeep.track.rg_track_peak"
    private const val KEY_RG_ALBUM_PEAK = "phonokeep.track.rg_album_peak"
    private const val KEY_GENRE = "phonokeep.track.genre"
    private const val KEY_FOLDER = "phonokeep.track.folder"
    private const val KEY_TRACK_NUMBER = "phonokeep.track.number"
    private const val KEY_DISPLAY_NAME = "phonokeep.track.name"

    fun from(track: Track): MediaItem {
        val extras = Bundle().apply {
            putLong(KEY_ID, track.id)
            putString(KEY_URI, track.uri)
            putString(KEY_ALBUM, track.album)
            putLong(KEY_DURATION, track.durationMs)
            putLong(KEY_ADDED, track.dateAddedSec)
            putDouble(KEY_BPM, track.bpm)
            putLong(KEY_SIZE, track.sizeBytes)
            putLong(KEY_MODIFIED, track.fileModifiedSec)
            track.rgTrackGainDb?.let { putDouble(KEY_RG_TRACK_GAIN, it) }
            track.rgAlbumGainDb?.let { putDouble(KEY_RG_ALBUM_GAIN, it) }
            track.rgTrackPeak?.let { putDouble(KEY_RG_TRACK_PEAK, it) }
            track.rgAlbumPeak?.let { putDouble(KEY_RG_ALBUM_PEAK, it) }
            // The file facts let a queue rebuilt from the player find its file again when
            // MediaStore gives it a new id (deleted and copied back).
            putString(KEY_GENRE, track.genre)
            putString(KEY_FOLDER, track.folder)
            putInt(KEY_TRACK_NUMBER, track.trackNumber)
            putString(KEY_DISPLAY_NAME, track.displayName)
        }
        return MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(track.uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(Uri.parse(track.uri))
                    .setExtras(extras)
                    .build(),
            )
            .build()
    }

    /** The [Track] back from [item], or null when [item] did not come from [from]. */
    fun toTrack(item: MediaItem): Track? {
        val metadata = item.mediaMetadata
        val extras = metadata.extras
        val uri = extras?.getString(KEY_URI) ?: return null
        val id = extras.getLong(KEY_ID, item.mediaId.toLongOrNull() ?: return null)
        return Track(
            id = id,
            uri = uri,
            title = metadata.title?.toString()?.takeIf { it.isNotBlank() } ?: "Unknown title",
            artist = metadata.artist?.toString()?.takeIf { it.isNotBlank() } ?: "Unknown artist",
            album = extras.getString(KEY_ALBUM).orEmpty(),
            durationMs = extras.getLong(KEY_DURATION),
            dateAddedSec = extras.getLong(KEY_ADDED),
            bpm = extras.getDouble(KEY_BPM, 0.0),
            sizeBytes = extras.getLong(KEY_SIZE, 0L),
            fileModifiedSec = extras.getLong(KEY_MODIFIED, 0L),
            rgTrackGainDb = extras.optionalDouble(KEY_RG_TRACK_GAIN),
            rgAlbumGainDb = extras.optionalDouble(KEY_RG_ALBUM_GAIN),
            rgTrackPeak = extras.optionalDouble(KEY_RG_TRACK_PEAK),
            rgAlbumPeak = extras.optionalDouble(KEY_RG_ALBUM_PEAK),
            // Missing in items made before these keys were added.
            genre = extras.getString(KEY_GENRE).orEmpty(),
            folder = extras.getString(KEY_FOLDER).orEmpty(),
            trackNumber = extras.getInt(KEY_TRACK_NUMBER, 0),
            displayName = extras.getString(KEY_DISPLAY_NAME).orEmpty(),
        )
    }

    private fun Bundle.optionalDouble(key: String): Double? =
        if (containsKey(key)) getDouble(key) else null
}
