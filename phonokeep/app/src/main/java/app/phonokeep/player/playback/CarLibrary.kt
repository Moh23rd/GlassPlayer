@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package app.phonokeep.player.playback

import android.content.Context
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import app.phonokeep.player.data.Track
import app.phonokeep.player.diagnostics.DiagnosticSource
import app.phonokeep.player.diagnostics.DiagnosticsLog
import app.phonokeep.player.library.MediaStoreSource
import app.phonokeep.player.library.visibleTracks
import app.phonokeep.player.mixes.personalMixes
import app.phonokeep.player.player.PlaybackSync
import app.phonokeep.player.player.TrackMediaItem
import app.phonokeep.player.playlist.PlaylistStore
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.settings.LikedStore
import app.phonokeep.player.stats.StatsStore
import app.phonokeep.player.ui.localizedLabel
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Feeds the media library session inside [PlaybackService]: it builds the
 * browse snapshot (artists, albums, playlists and the personal mixes) and turns
 * browse entries into media items.
 *
 * The saved library songs come from MediaStore and are kept for a few seconds,
 * so walking down the tree does not read the library again for every level.
 * Playlists, liked songs, stats and settings are read live from the app's
 * stores, which the app and the service share in one process. Nothing is sent
 * anywhere: the tree is local, like the rest of the app.
 *
 * A controller from another app can ask for library items or play a browsed
 * entry only when Media3 trusts it (the app itself, the Android system, a
 * controller with notification access such as Android Auto or the Google app,
 * or one with the media content control permission). Other apps keep the
 * standard playback controls of the session.
 */
@OptIn(UnstableApi::class)
class CarLibrary(
    context: Context,
    private val scope: CoroutineScope,
    private val equalizer: EqualizerController,
) {
    private val appContext = context.applicationContext
    private var cachedTracks: List<Track> = emptyList()
    private var cachedAtMs = 0L

    /** Reads the library and the app stores into one browse snapshot. Runs on the service's main thread. */
    suspend fun snapshot(): BrowseSnapshot {
        val tracks = visibleLibrary()
        val stats = StatsStore.stats
        val liked = LikedStore.ids
        val exclusions = AppSettings.mixExclusionsState
        val parsing = AppSettings.artistParsingState
        val playlists = PlaylistStore.playlists
        val smart = PlaylistStore.smartPlaylists
        val mixes = withContext(Dispatchers.IO) { personalMixes(appContext, tracks, stats, liked, exclusions) }
        return withContext(Dispatchers.Default) {
            buildBrowseSnapshot(tracks, playlists, smart, liked, mixes, parsing, localize = { localizedLabel(appContext, it) })
        }
    }

    /** The visible library songs, read again after a few seconds so new files show up. */
    private suspend fun visibleLibrary(): List<Track> {
        val now = SystemClock.elapsedRealtime()
        if (cachedAtMs != 0L && now - cachedAtMs in 0 until TRACK_CACHE_MS) return cachedTracks
        val fresh = withContext(Dispatchers.IO) {
            runCatching { MediaStoreSource.load(appContext) }.onFailure { e ->
                DiagnosticsLog.record(appContext, DiagnosticSource.LIBRARY, "Library load failed (car and voice browse)", e)
            }.getOrDefault(emptyList())
        }
        val visible = visibleTracks(fresh, AppSettings.excludedFoldersState)
        cachedTracks = visible
        cachedAtMs = now
        return visible
    }

    /** The media item a browser sees for [entry]. Songs are playable; the other nodes open their children. */
    fun toMediaItem(entry: BrowseEntry): MediaItem {
        val track = entry.track
        if (entry.kind == BrowseKind.Track && track != null) {
            val base = TrackMediaItem.from(track)
            return base.buildUpon()
                .setMediaId(entry.id)
                .setMediaMetadata(
                    base.mediaMetadata.buildUpon()
                        .setIsPlayable(true)
                        .setIsBrowsable(false)
                        .build(),
                )
                .build()
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(entry.title)
            .setMediaType(mediaTypeOf(entry.kind))
            .setIsBrowsable(true)
            .setIsPlayable(entry.playable)
        if (entry.artist.isNotEmpty()) metadata.setArtist(entry.artist)
        if (entry.album.isNotEmpty()) metadata.setAlbumTitle(entry.album)
        if (entry.artworkUri.isNotEmpty()) metadata.setArtworkUri(entry.artworkUri.toUri())
        return MediaItem.Builder()
            .setMediaId(entry.id)
            .setMediaMetadata(metadata.build())
            .build()
    }

    private fun mediaTypeOf(kind: BrowseKind): Int = when (kind) {
        BrowseKind.Root, BrowseKind.Mixes -> MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
        BrowseKind.Playlist, BrowseKind.Mix -> MediaMetadata.MEDIA_TYPE_PLAYLIST
        BrowseKind.Artists -> MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS
        BrowseKind.Artist -> MediaMetadata.MEDIA_TYPE_ARTIST
        BrowseKind.Albums -> MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS
        BrowseKind.Album -> MediaMetadata.MEDIA_TYPE_ALBUM
        BrowseKind.Playlists -> MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS
        BrowseKind.Track -> MediaMetadata.MEDIA_TYPE_MUSIC
    }

    /**
     * Answers a library callback for [controller] on the service scope: an
     * untrusted controller gets a permission error, a failing load an I/O
     * error, and a result is always set on the returned future.
     *
     * The future is completed off the main thread: a legacy MediaBrowserCompat
     * browser blocks until the library root arrives, and Media3 documents that
     * completing the root future on the main thread deadlocks in that case.
     */
    fun <T : Any> future(
        controller: MediaSession.ControllerInfo,
        block: suspend () -> LibraryResult<T>,
    ): ListenableFuture<LibraryResult<T>> {
        if (!controller.isTrusted) {
            return Futures.immediateFuture(LibraryResult.ofError<T>(SessionError.ERROR_PERMISSION_DENIED))
        }
        val future = SettableFuture.create<LibraryResult<T>>()
        scope.launch {
            val result = try {
                block()
            } catch (e: CancellationException) {
                future.set(LibraryResult.ofError<T>(SessionError.ERROR_IO))
                throw e
            } catch (e: Exception) {
                LibraryResult.ofError<T>(SessionError.ERROR_IO)
            }
            withContext(Dispatchers.Default) { future.set(result) }
        }
        return future
    }

    /**
     * Clears the app's queue state before a queue started from the browse tree
     * plays: no shuffle, no active playlist and no playlist equaliser override.
     * Runs on the main thread from the session callback.
     */
    fun resetAppState(player: Player) {
        player.shuffleModeEnabled = false
        PlaybackSync.publishShuffleState(false, emptyList())
        PlaybackSync.publishActivePlaylistId(null)
        equalizer.setOverride(null, null)
        if (AppSettings.shufflePersistent(appContext)) {
            AppSettings.setShuffleEnabled(appContext, false)
            AppSettings.setShuffleOriginalOrder(appContext, emptyList())
        }
    }

    /**
     * Resolves items a controller wants to add to the queue. Items that already
     * carry a local URI (the app's own queue) are kept; a browsed song id is
     * turned into its full song item. A container cannot be added as a single
     * queue entry, so it fails the future.
     */
    fun addMediaItems(
        controller: MediaSession.ControllerInfo,
        items: List<MediaItem>,
    ): ListenableFuture<MutableList<MediaItem>> {
        if (!controller.isTrusted && items.any { it.localConfiguration == null }) {
            return Futures.immediateFailedFuture(IllegalArgumentException("Unknown media item"))
        }
        if (items.all { it.localConfiguration != null }) {
            return Futures.immediateFuture(items.toMutableList())
        }
        val future = SettableFuture.create<MutableList<MediaItem>>()
        scope.launch {
            try {
                val snapshot = snapshot()
                val resolved = ArrayList<MediaItem>(items.size)
                for (item in items) {
                    if (item.localConfiguration != null) {
                        resolved += item
                        continue
                    }
                    val tracks = snapshot.tracksFor(item.mediaId)
                    if (tracks == null || tracks.size != 1) {
                        future.setException(IllegalArgumentException("Cannot add ${item.mediaId} to the queue"))
                        return@launch
                    }
                    resolved += TrackMediaItem.from(tracks[0])
                }
                future.set(resolved)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                future.setException(e)
            }
        }
        return future
    }

    /**
     * Resolves what a controller asked to play. Items with a local URI (the
     * app's own queue) are kept; a browsed song becomes its full song item and
     * a browsed artist, album, playlist or mix becomes its songs in order,
     * starting at the first one.
     */
    fun setMediaItems(
        items: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        if (items.all { it.localConfiguration != null }) {
            val index = if (startIndex in items.indices) startIndex else 0
            return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(items, index, startPositionMs))
        }
        val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
        scope.launch {
            try {
                val snapshot = snapshot()
                val resolved = ArrayList<MediaItem>()
                var resolvedStart = -1
                items.forEachIndexed { index, item ->
                    val expanded: List<MediaItem> = if (item.localConfiguration != null) {
                        listOf(item)
                    } else {
                        val tracks = snapshot.tracksFor(item.mediaId)
                        if (tracks != null && tracks.isNotEmpty()) tracks.map(TrackMediaItem::from) else listOf(item)
                    }
                    if (index == startIndex) resolvedStart = resolved.size
                    resolved.addAll(expanded)
                }
                val start = if (resolvedStart in resolved.indices) resolvedStart else 0
                future.set(MediaSession.MediaItemsWithStartPosition(resolved, start, startPositionMs))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                future.setException(e)
            }
        }
        return future
    }

    private companion object {
        /** How long loaded MediaStore songs are reused before the library is read again. */
        const val TRACK_CACHE_MS = 10_000L
    }
}
