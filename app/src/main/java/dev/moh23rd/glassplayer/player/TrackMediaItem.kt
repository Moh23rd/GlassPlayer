package dev.moh23rd.glassplayer.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import dev.moh23rd.glassplayer.data.Track

/**
 * Converts a [Track] to a media3 [MediaItem] and back.
 *
 * The title, artist and artwork URI go in MediaMetadata so the notification,
 * the lock screen and the media session show them. The artwork URI is the
 * audio file itself: the session's artwork loader reads its embedded picture.
 * The remaining fields ride in the
 * metadata's extras, so a UI that connects later can rebuild the full queue
 * from the service's playlist.
 */
object TrackMediaItem {
    private const val KEY_ID = "glassplayer.track.id"
    private const val KEY_URI = "glassplayer.track.uri"
    private const val KEY_ALBUM = "glassplayer.track.album"
    private const val KEY_DURATION = "glassplayer.track.duration"
    private const val KEY_ADDED = "glassplayer.track.added"
    private const val KEY_BPM = "glassplayer.track.bpm"

    fun from(track: Track): MediaItem {
        val extras = Bundle().apply {
            putLong(KEY_ID, track.id)
            putString(KEY_URI, track.uri)
            putString(KEY_ALBUM, track.album)
            putLong(KEY_DURATION, track.durationMs)
            putLong(KEY_ADDED, track.dateAddedSec)
            putDouble(KEY_BPM, track.bpm)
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
        )
    }
}
