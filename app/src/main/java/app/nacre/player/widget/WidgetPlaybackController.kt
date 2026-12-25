package app.nacre.player.widget

import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Player
import app.nacre.player.artwork.ArtPalette
import app.nacre.player.artwork.ArtworkLoader
import app.nacre.player.artwork.PaletteAccuracy
import app.nacre.player.data.Track
import app.nacre.player.library.LibraryCache
import app.nacre.player.library.MediaStoreSource
import app.nacre.player.lyrics.Lyrics
import app.nacre.player.lyrics.LyricsParser
import app.nacre.player.lyrics.LyricsSource
import app.nacre.player.player.PlaybackSync
import app.nacre.player.player.QueueState
import app.nacre.player.player.RepeatMode
import app.nacre.player.player.ShuffleScope
import app.nacre.player.player.TrackMediaItem
import app.nacre.player.player.decodeTrackIds
import app.nacre.player.player.effectiveRepeatMode
import app.nacre.player.player.restoreOriginalOrder
import app.nacre.player.player.toPlayerRepeatMode
import app.nacre.player.player.withShuffle
import app.nacre.player.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

/**
 * Runs the widget parts inside PlaybackService:
 *
 * - Watches the player and saves a [WidgetSnapshot] (song, playing state,
 *   progress, queue modes, cover palette and the two live lyric lines) to
 *   [WidgetStore] whenever something changes. It also ticks while music plays
 *   to move the lyric lines and, every ten seconds, the progress bars.
 * - Reads the cover palette from the local cover art and the lyrics through
 *   [LyricsSource] (imported or edited text, tags, then the lyrics folder).
 *   Nothing leaves the phone.
 * - Handles the widget's shuffle and repeat commands ([WidgetCommands]) with
 *   the same rules as the app: shuffle uses the saved scope, rules and
 *   original order, and repeat cycles Off → All → One → Off and is saved.
 * - Keeps widgets on the last song when the service starts empty, so the
 *   widget's play button can restore the saved last queue through
 *   [app.nacre.player.system.SystemCommands.tilePlayMusic].
 *
 * The snapshot is saved before the widgets are redrawn ([WidgetRefresh]), so
 * every widget draws the same state as the notification and the lock screen.
 */
class WidgetPlaybackController(
    context: Context,
    private val player: Player,
    private val scope: CoroutineScope,
) {
    private val context = context.applicationContext
    private var released = false
    private var sawQueue = player.mediaItemCount > 0
    private var trackKey = ""
    private var palette: ArtPalette? = null
    private var paletteKey = ""
    private var lyrics: Lyrics? = null
    private var lyricsKey = ""
    private var shuffled = AppSettings.shufflePersistent(this.context) && AppSettings.shuffleEnabled(this.context)
    private var originalOrderIds = if (shuffled) AppSettings.shuffleOriginalOrder(this.context) else emptyList()
    private var loadJob: Job? = null
    private var lastProgressRefreshMs = 0L
    private val paletteMemory = HashMap<String, ArtPalette>()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_REPEAT_MODE_CHANGED,
                    Player.EVENT_POSITION_DISCONTINUITY,
                )
            ) {
                publish()
            }
        }
    }

    private val ticker = scope.launch {
        while (isActive) {
            delay(TICK_MS)
            if (!released) tick()
        }
    }

    init {
        WidgetStore.ensureLoaded(this.context)
        WidgetSettingsStore.ensureLoaded(this.context)
        PlaybackSync.publishShuffleState(shuffled, originalOrderIds)
        player.addListener(listener)
        publish()
    }

    /** Runs a shuffle or repeat command sent from a widget through the MediaSession. */
    fun handleCommand(action: String, args: Bundle) {
        if (released) return
        when (action) {
            WidgetCommands.ACTION_TOGGLE_SHUFFLE -> toggleShuffle()
            WidgetCommands.ACTION_CYCLE_REPEAT -> cycleRepeat()
            WidgetCommands.ACTION_SET_SHUFFLE_STATE -> {
                shuffled = args.getBoolean(WidgetCommands.EXTRA_SHUFFLED, false)
                originalOrderIds = decodeTrackIds(args.getString(WidgetCommands.EXTRA_ORIGINAL_ORDER))
                PlaybackSync.publishShuffleState(shuffled, originalOrderIds)
                publish()
            }
            WidgetCommands.ACTION_SET_REPEAT_STATE -> {
                val mode = args.getString(WidgetCommands.EXTRA_REPEAT_MODE)
                    ?.let { name -> RepeatMode.entries.firstOrNull { it.name == name } }
                    ?: return
                AppSettings.setRepeatMode(context, mode)
                val effective = effectiveRepeatMode(mode, AppSettings.circularQueue(context)).toPlayerRepeatMode()
                if (player.repeatMode != effective) player.repeatMode = effective
                publish()
                PlaybackSync.notifyChanged()
            }
        }
    }

    /** Redraws the widgets after saved settings are replaced by a backup restore. */
    fun reloadFromSettings() {
        publish()
    }

    /** Saves the last position, marks the widgets paused and stops watching when the service ends. */
    fun release() {
        if (released) return
        if (player.mediaItemCount > 0) {
            val current = WidgetStore.snapshot
            if (current.hasTrack) {
                val updated = current.copy(
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    isPlaying = false,
                )
                saveAndRefresh(updated)
            }
        }
        released = true
        loadJob?.cancel()
        loadJob = null
        ticker.cancel()
        player.removeListener(listener)
    }

    // --- Snapshot -----------------------------------------------------------------

    /** Copies the live process-wide shuffle state published by the service or the app. */
    private fun syncSharedShuffle() {
        val shared = PlaybackSync.shuffleState() ?: return
        shuffled = shared.shuffled
        originalOrderIds = shared.originalOrderIds
    }

    /** Builds the snapshot from the player and redraws the widgets when it changed. */
    private fun publish() {
        if (released) return
        syncSharedShuffle()
        val count = player.mediaItemCount
        if (count == 0) {
            if (sawQueue) {
                // The listener cleared the queue: nothing is playing now.
                sawQueue = false
                trackKey = ""
                palette = null
                paletteKey = ""
                lyrics = null
                lyricsKey = ""
                loadJob?.cancel()
                loadJob = null
                saveAndRefresh(WidgetSnapshot())
            } else {
                // A fresh service with no queue: keep the last song so Play can
                // restore the saved last queue from the widget.
                val current = WidgetStore.snapshot
                if (current.hasTrack && current.isPlaying) {
                    saveAndRefresh(current.copy(isPlaying = false))
                }
            }
            return
        }
        sawQueue = true
        val track = player.currentMediaItem?.let { TrackMediaItem.toTrack(it) } ?: return
        val key = trackKeyFor(track)
        if (key != trackKey) {
            trackKey = key
            if (paletteKey != key) {
                palette = null
                paletteKey = ""
            }
            if (lyricsKey != key) {
                lyrics = null
                lyricsKey = ""
            }
            scheduleLoad(track, key)
        }
        saveAndRefresh(snapshotFor(track, key))
    }

    private fun snapshotFor(track: Track, key: String): WidgetSnapshot {
        val position = player.currentPosition.coerceAtLeast(0L)
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: track.durationMs
        val lines = if (lyricsKey == key) {
            lyricWidgetLines(lyrics, position)
        } else {
            WidgetLyricLines()
        }
        return WidgetSnapshot(
            trackId = track.id,
            uri = track.uri,
            title = track.title,
            artist = track.artist,
            album = track.album,
            folder = track.folder,
            fileModifiedSec = track.fileModifiedSec,
            isPlaying = isActive(),
            positionMs = position,
            durationMs = duration.coerceAtLeast(0L),
            repeatMode = AppSettings.repeatMode(context),
            shuffled = shuffled,
            palette = if (paletteKey == key) palette else null,
            lyricCurrent = lines.current,
            lyricNext = lines.next,
            lyricPlaceholder = lines.placeholder,
        )
    }

    private fun isActive(): Boolean =
        player.isPlaying ||
            (player.playWhenReady &&
                player.playbackState != Player.STATE_ENDED &&
                player.playbackState != Player.STATE_IDLE)

    private fun saveAndRefresh(snapshot: WidgetSnapshot) {
        if (snapshot == WidgetStore.snapshot) return
        WidgetStore.save(context, snapshot)
        WidgetRefresh.request(context)
    }

    private fun trackKeyFor(track: Track): String = "${track.id}|${track.uri}|${track.fileModifiedSec}"

    // --- Palette and lyrics loads -------------------------------------------------

    private fun scheduleLoad(track: Track, key: String) {
        loadJob?.cancel()
        val cachedPalette = paletteMemory[key]
        loadJob = scope.launch {
            val loadedPalette = cachedPalette ?: withContext(Dispatchers.IO) {
                runCatching { ArtworkLoader.loadPalette(context, track, PaletteAccuracy.Standard) }.getOrNull()
            }
            val parsedLyrics = withContext(Dispatchers.IO) {
                val raw = runCatching { LyricsSource.loadRaw(context, track) }.getOrNull()
                if (raw == null) null else runCatching { LyricsParser.parse(raw) }.getOrNull()
            }
            if (released || trackKey != key) return@launch
            if (loadedPalette != null && paletteMemory.size > 32) paletteMemory.clear()
            if (loadedPalette != null) paletteMemory[key] = loadedPalette
            palette = loadedPalette
            paletteKey = key
            lyrics = parsedLyrics
            lyricsKey = key
            publish()
        }
    }

    // --- Ticker -------------------------------------------------------------------

    private fun tick() {
        if (released || player.mediaItemCount == 0) return
        val current = WidgetStore.snapshot
        if (!current.hasTrack) return
        val position = player.currentPosition.coerceAtLeast(0L)
        val now = SystemClock.elapsedRealtime()
        val progressDue = isActive() && now - lastProgressRefreshMs >= PROGRESS_REFRESH_MS
        if (lyricsKey == trackKey) {
            val lines = lyricWidgetLines(lyrics, position)
            val lyricChanged = lines.current != current.lyricCurrent ||
                lines.next != current.lyricNext ||
                lines.placeholder != current.lyricPlaceholder
            if (lyricChanged) {
                if (progressDue) lastProgressRefreshMs = now
                saveAndRefresh(
                    current.copy(
                        positionMs = position,
                        isPlaying = isActive(),
                        lyricCurrent = lines.current,
                        lyricNext = lines.next,
                        lyricPlaceholder = lines.placeholder,
                    ),
                )
                return
            }
        }
        if (progressDue) {
            lastProgressRefreshMs = now
            saveAndRefresh(current.copy(positionMs = position, isPlaying = isActive()))
        }
    }

    // --- Shuffle and repeat commands ----------------------------------------------

    private fun cycleRepeat() {
        val next = AppSettings.repeatMode(context).next()
        AppSettings.setRepeatMode(context, next)
        val effective = effectiveRepeatMode(next, AppSettings.circularQueue(context)).toPlayerRepeatMode()
        if (player.repeatMode != effective) player.repeatMode = effective
        publish()
        PlaybackSync.notifyChanged()
    }

    private fun toggleShuffle() {
        if (released || player.mediaItemCount == 0) return
        val shuffleScope = AppSettings.shuffleScope(context)
        scope.launch {
            val library = if (shuffleScope == ShuffleScope.WholeLibrary) loadLibrary() else emptyList()
            if (released || player.mediaItemCount == 0) return@launch
            val items = (0 until player.mediaItemCount).mapNotNull { index ->
                TrackMediaItem.toTrack(player.getMediaItemAt(index))
            }
            if (items.isEmpty()) return@launch
            val index = player.currentMediaItemIndex.coerceIn(0, items.lastIndex)
            val original = restoreOriginalOrder(items, originalOrderIds)
            val state = QueueState(
                items = items,
                currentIndex = index,
                shuffled = shuffled,
                originalOrder = if (shuffled) original else null,
            )
            val updated = withShuffle(
                state = state,
                enabled = !shuffled,
                random = Random.Default,
                scope = shuffleScope,
                rules = AppSettings.shuffleRules(context),
                likedIds = AppSettings.likedTrackIds(context),
                library = library,
            )
            if (updated.isEmpty) return@launch
            val position = player.currentPosition.coerceAtLeast(0L)
            val wasPlaying = isActive()
            shuffled = updated.shuffled
            originalOrderIds = updated.originalOrder?.map { it.id }.orEmpty()
            PlaybackSync.publishShuffleState(shuffled, originalOrderIds)
            if (AppSettings.shufflePersistent(context)) {
                AppSettings.setShuffleEnabled(context, shuffled)
                AppSettings.setShuffleOriginalOrder(context, originalOrderIds)
            }
            player.setMediaItems(updated.items.map(TrackMediaItem::from), updated.currentIndex, position)
            player.prepare()
            player.playWhenReady = wasPlaying
            publish()
            PlaybackSync.notifyChanged()
        }
    }

    /** The library for the Whole library shuffle scope, loaded off the main thread when needed. */
    private suspend fun loadLibrary(): List<Track> {
        val cached = LibraryCache.tracks
        if (cached.isNotEmpty()) return cached
        return withContext(Dispatchers.IO) {
            runCatching { MediaStoreSource.load(context) }.getOrDefault(emptyList())
        }
    }

    private companion object {
        /** How often the lyric line and progress ticker runs. */
        const val TICK_MS = 250L

        /** How often the progress bars redraw while music plays. */
        const val PROGRESS_REFRESH_MS = 10_000L
    }
}
