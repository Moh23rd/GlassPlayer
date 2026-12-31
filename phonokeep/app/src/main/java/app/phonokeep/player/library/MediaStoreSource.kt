package app.phonokeep.player.library

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import app.phonokeep.player.data.Track

/**
 * Reads local audio files from MediaStore. Needs READ_MEDIA_AUDIO at runtime
 * on Android 13 and newer, and READ_EXTERNAL_STORAGE on Android 12 and older.
 */
object MediaStoreSource {
    /** The storage permission that lets the app read audio files from MediaStore on [sdkInt]. */
    @SuppressLint("InlinedApi") // READ_MEDIA_AUDIO is a string constant, used only on Android 13 and newer.
    fun audioPermissionFor(sdkInt: Int): String =
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    /** The permission this Android version asks for to read audio files from MediaStore. */
    val audioPermission: String
        get() = audioPermissionFor(Build.VERSION.SDK_INT)

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, audioPermission) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Blocking query; call it off the main thread. Returns every audio file with a positive duration.
     *
     * With [readBpm] on (the default) each file's tags are read together in
     * one pass, with one open of the file: the tempo tag ([Track.bpm]) for
     * the smart crossfade and the ReplayGain tags ([Track.rgTrackGainDb],
     * [Track.rgAlbumGainDb], peaks) for loudness. The
     * reads are saved in [TagReadStore] with the file's size and change time,
     * so a file is opened once and later loads reuse the saved values until
     * the file changes. Pass false when only the song names are needed, as in
     * the transition song picker.
     */
    fun load(context: Context, readBpm: Boolean = true): List<Track> {
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.GENRE,
            MediaStore.Audio.Media.RELATIVE_PATH,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.DISPLAY_NAME,
        )
        val selection = "${MediaStore.Audio.Media.DURATION} > 0"
        val tracks = mutableListOf<Track>()
        context.contentResolver.query(collection, projection, selection, null, null)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val addedColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val modifiedColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
            // Optional columns: an older or unusual provider may not have them.
            val genreColumn = cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
            val folderColumn = cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            val trackColumn = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
            val nameColumn = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val title = cursor.getString(titleColumn)?.takeIf { it.isNotBlank() } ?: "Unknown title"
                val artist = cursor.getString(artistColumn)
                    ?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING }
                    ?: "Unknown artist"
                val album = cursor.getString(albumColumn)?.takeIf { it != MediaStore.UNKNOWN_STRING }.orEmpty()
                val genre = if (genreColumn >= 0) {
                    cursor.getString(genreColumn)?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING }.orEmpty()
                } else {
                    ""
                }
                val folder = if (folderColumn >= 0) folderPathOf(cursor.getString(folderColumn)) else ""
                val rawTrack = if (trackColumn >= 0 && !cursor.isNull(trackColumn)) cursor.getInt(trackColumn) else 0
                val trackNumber = if (rawTrack > 0) rawTrack % 1000 else 0
                val displayName = if (nameColumn >= 0) cursor.getString(nameColumn).orEmpty() else ""
                tracks += Track(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id).toString(),
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = cursor.getLong(durationColumn),
                    dateAddedSec = cursor.getLong(addedColumn),
                    sizeBytes = cursor.getLong(sizeColumn),
                    fileModifiedSec = cursor.getLong(modifiedColumn),
                    genre = genre,
                    folder = folder,
                    trackNumber = trackNumber,
                    displayName = displayName,
                )
            }
        }
        // An empty list can come from a query error, so the saved cache is kept as it is.
        if (!readBpm || tracks.isEmpty()) return tracks
        val app = context.applicationContext
        val result = applyCachedTagReads(tracks, TagReadStore.ensureLoaded(app)) { track ->
            readTagReads(app, track)
        }
        TagReadStore.replace(app, result.entries)
        return result.tracks
    }

    /**
     * Reads the tempo and ReplayGain tags of [track] from its file in one
     * pass, or null when the file could not be opened. Blocking.
     */
    private fun readTagReads(context: Context, track: Track): CachedTagReads? {
        val tags = TagFileSource.read(context, Uri.parse(track.uri)) ?: return null
        return tagReadsFor(track, tags.bpm, tags.replayGain)
    }
}
