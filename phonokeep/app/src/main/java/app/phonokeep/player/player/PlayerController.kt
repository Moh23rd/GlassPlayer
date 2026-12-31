package app.phonokeep.player.player

import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.LibraryCache
import app.phonokeep.player.library.withLibraryFacts
import app.phonokeep.player.mixes.RADIO_TRIGGER
import app.phonokeep.player.mixes.RadioSeed
import app.phonokeep.player.mixes.keepPlayingAdditions
import app.phonokeep.player.mixes.nextRadioBatch
import app.phonokeep.player.mixes.radioQueue
import app.phonokeep.player.mixes.tasteProfile
import app.phonokeep.player.playlist.Playlist
import app.phonokeep.player.playback.EqualizerCommands
import app.phonokeep.player.playback.encodeEqBands
import app.phonokeep.player.playback.PlaybackToolsCommands
import app.phonokeep.player.playback.PreviousAction
import app.phonokeep.player.playback.addToHistory
import app.phonokeep.player.playback.previousAction
import app.phonokeep.player.playback.removeFromHistory
import app.phonokeep.player.playback.shouldPlayAfterSkip
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.settings.LikedStore
import app.phonokeep.player.sleep.SleepTimerCommands
import app.phonokeep.player.stats.MIN_LISTENED_MS
import app.phonokeep.player.stats.StatsStore
import app.phonokeep.player.system.SystemCommands
import kotlin.random.Random

/**
 * The UI's link to playback: a media3 [Player] (a MediaController in the app)
 * plus the [QueueState] that mirrors its playlist.
 *
 * The ExoPlayer and the MediaSession live in PlaybackService, so music keeps
 * playing when the app goes to the background. The controller attaches to the
 * session in [init] and rebuilds the queue from what is already playing, so
 * reopening the app shows the right track. Every call (play, pause, next,
 * seek) goes through the session, so the notification and the lock screen
 * always match these controls.
 *
 * Shuffle follows the saved scope and rules. With Persistent shuffle on, the
 * shuffle switch and the original queue order are saved, so a reconnected app
 * keeps shuffle on and turning it off puts the original order back.
 *
 * The equaliser controls send custom session commands to PlaybackService's
 * EqualizerController; EqualizerSession carries its state back to the UI.
 */
class PlayerController(private val player: MediaController, context: Context) {
    private val appContext = context.applicationContext
    var queue by mutableStateOf(QueueState())
        private set

    /**
     * The current song as it last changed: the side of the queue it came from,
     * for the views that slide songs in, or a side of null for a new queue. Null
     * while nothing is queued. A new object is made for every change.
     */
    var arrival by mutableStateOf<SongArrival?>(null)
        private set

    /** Notes the current song as a new arrival from [side], or none when the queue is empty. */
    private fun arrive(side: SongSide?) {
        val track = queue.current
        arrival = if (track == null) null else SongArrival(track.id, side)
    }

    /** The repeat choice shown on the repeat button. */
    var repeatMode by mutableStateOf(RepeatMode.Off)
        private set

    /** Whether the queue wraps from the last song back to the first with repeat off. */
    var circularQueue by mutableStateOf(false)
        private set

    /** Whether shuffle on/off and the original queue order survive an app or service restart. */
    var shufflePersistent by mutableStateOf(AppSettings.shufflePersistent(appContext))
        private set

    /** Whether the queue sheet shows the songs played before the current one. */
    var historyEnabled by mutableStateOf(false)
        private set

    /** Songs played before the current one, oldest first. */
    var history by mutableStateOf<List<Track>>(emptyList())
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set

    /**
     * True after a restored queue was given to the player without preparing it: the
     * saved song may be gone or listed under a new MediaStore id, so nothing is loaded
     * until the library load has checked the queue with [reconcileWithLibrary].
     */
    private var awaitingLibrary = false

    /** True when Play was pressed while the restored queue waited for the library check. */
    private var playWhenLibraryReady = false

    val currentTrack: Track? get() = queue.current

    /**
     * What started radio: the song, artist or genre its endless stream is
     * built around, or null when radio is off. Compose state, so the UI can
     * show the radio name.
     */
    var radioSeed by mutableStateOf<RadioSeed?>(null)
        private set

    /** The songs radio draws from (the library when radio started). */
    private var radioPool: List<Track> = emptyList()

    /** Guards [extendQueueIfNeeded] while it adds songs to the player. */
    private var extending = false

    /** The playlist whose own equaliser is active for this playback session, or null. */
    private var activePlaylistId: String? = null

    // --- Listening stats ----------------------------------------------------------
    // The time heard on the current song in this stay (wall clock while playing),
    // sent to StatsStore when playback leaves the song.

    /** Milliseconds heard of the current song in this stay; paused time is not counted. */
    private var listenedMs = 0L

    /** Elapsed real time when playback last started, or 0 while paused. */
    private var playingSinceMs = 0L

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
            updateListeningClock(playing)
            refreshProgress()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val index = player.currentMediaItemIndex
            if (index in queue.items.indices && index != queue.currentIndex) {
                // The track changed from outside the app's buttons: a natural
                // auto-advance, a crossfade in the service, or a skip from the
                // notification, the lock screen or headphones. The player has
                // already moved to the new item, so use the last known position
                // of the old song for Continue listening.
                finishListening(
                    auto = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                    positionAtLeaveMs = positionMs,
                )
                recordLeavingCurrent()
                val side = moveSide(queue.currentIndex, index, queue.items.size)
                queue = moveTo(queue, index)
                arrive(side)
                restartListeningClock()
                refreshProgress()
            } else if (index == queue.currentIndex && reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                // Repeat One started the song again from the top.
                finishListening(auto = true, fullDuration = true)
                restartListeningClock()
                refreshProgress()
            }
            extendQueueIfNeeded()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            refreshProgress()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            // The service can cycle repeat for the same session; follow the saved choice.
            val saved = AppSettings.repeatMode(appContext)
            if (this@PlayerController.repeatMode != saved) this@PlayerController.repeatMode = saved
            val circular = AppSettings.circularQueue(appContext)
            if (circularQueue != circular) circularQueue = circular
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) onTrackEnded()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            // The queue can also change from outside the app: a Quick Settings
            // tile, Bluetooth auto-play or playback resumption in the service.
            val count = player.mediaItemCount
            if (count == 0) {
                if (queue.items.isNotEmpty()) {
                    finishListening(auto = false, positionAtLeaveMs = positionMs)
                    repeatMode = AppSettings.repeatMode(appContext)
                    circularQueue = AppSettings.circularQueue(appContext)
                    queue = QueueState()
                    arrival = null
                    history = emptyList()
                    radioSeed = null
                    radioPool = emptyList()
                    // Nothing is waiting to be checked any more: the queue is empty.
                    awaitingLibrary = false
                    playWhenLibraryReady = false
                }
            } else if (queue.items.isNotEmpty() && (count != queue.items.size || playerHasDifferentSongs())) {
                // A new queue replaced the old one from outside the app. Finish
                // the old stay, start a fresh history/radio session, and follow
                // the new queue.
                finishListening(auto = false, positionAtLeaveMs = positionMs)
                repeatMode = AppSettings.repeatMode(appContext)
                circularQueue = AppSettings.circularQueue(appContext)
                history = emptyList()
                radioSeed = null
                radioPool = emptyList()
                syncFromPlayer()
                arrive(null)
                restoreShuffleState()
                restartListeningClock()
                extendQueueIfNeeded()
            } else if (count > 0 && playerOrderDiffers()) {
                // A shuffle from the service reorders the same songs, so the song count stays the same.
                syncFromPlayer()
                restoreShuffleState()
                extendQueueIfNeeded()
            }
        }
    }

    /** Follows shuffle and repeat changes made outside the app. */
    private val serviceSync: () -> Unit = {
        activePlaylistId = PlaybackSync.activePlaylistId()
        repeatMode = AppSettings.repeatMode(appContext)
        circularQueue = AppSettings.circularQueue(appContext)
        if (player.mediaItemCount > 0) {
            syncFromPlayer()
            restoreShuffleState()
            extendQueueIfNeeded()
        }
    }

    init {
        circularQueue = AppSettings.circularQueue(appContext)
        repeatMode = AppSettings.repeatMode(appContext)
        historyEnabled = AppSettings.queueHistoryEnabled(appContext)
        shufflePersistent = AppSettings.shufflePersistent(appContext)
        player.addListener(listener)
        PlaybackSync.addListener(serviceSync)
        syncFromPlayer()
        applyRepeatMode()
        restoreShuffleState()
        sendShuffleState()
        restoreLastQueue()
    }

    /**
     * Resume where you left off: when the service has nothing loaded (fresh
     * start), put the last saved queue back, paused at the saved song and
     * position, so the mini player shows the song the listener left.
     */
    private fun restoreLastQueue() {
        if (player.mediaItemCount > 0) return
        val snapshot = AppSettings.lastQueue(appContext) ?: return
        if (snapshot.items.isEmpty()) return
        repeatMode = snapshot.repeatMode
        circularQueue = snapshot.circularQueue
        // Older saved queues have no file name; take the missing file facts from the library.
        val items = fillFromLibrary(snapshot.items)
        val restored = queueFromSnapshot(
            snapshot.copy(items = items, originalOrder = snapshot.originalOrder?.let(::fillFromLibrary)),
        )
        val shuffled = shufflePersistent && snapshot.shuffled
        queue = if (shuffled) {
            restored.copy(shuffled = true, originalOrder = restored.originalOrder ?: items)
        } else {
            restored.copy(shuffled = false, originalOrder = null)
        }
        applyRepeatMode()
        val mediaItems = items.map(TrackMediaItem::from)
        val index = queue.currentIndex.coerceIn(0, mediaItems.lastIndex)
        val trackDuration = items.getOrNull(index)?.durationMs ?: 0L
        val saved = snapshot.positionMs.coerceAtLeast(0L)
        val startPosition = if (trackDuration > 0L && saved >= trackDuration) 0L else saved
        player.setMediaItems(mediaItems, index, startPosition)
        // The saved current song may be gone or listed under a new MediaStore id. Do not
        // prepare yet: preparing would try to load it. The library load checks the queue
        // with reconcileWithLibrary() and prepares it then.
        awaitingLibrary = true
        playWhenLibraryReady = false
        if (LibraryCache.allTracks.isNotEmpty()) {
            // The library is already in memory from earlier in this process: check now.
            reconcileWithLibrary(LibraryCache.allTracks)
        }
        refreshProgress()
    }

    /**
     * Brings the queue in line with [library], the songs MediaStore has now: a song
     * whose file is gone leaves the queue, and a song whose file came back under a
     * new MediaStore id (deleted and copied back) takes the library copy, so it
     * plays instead of failing with a source error. The player's items follow, so
     * the mini player and the play button only point at songs that exist. When the
     * current song is gone, the next song that is still there takes over from its
     * start; when no song is left, the queue is cleared.
     *
     * A restored queue is not prepared until this has run once after the library
     * load, so it never tries to load a song that may be gone. An empty [library]
     * (no permission, or the load failed) keeps the saved queue as it is. The app
     * shell calls this after every library load.
     */
    fun reconcileWithLibrary(library: List<Track>) {
        if (queue.isEmpty || player.mediaItemCount == 0) return
        val waiting = awaitingLibrary
        val reconciled = if (library.isEmpty()) {
            ReconciledQueue(queue, changed = false, currentDropped = false)
        } else {
            reconcileQueue(queue, library)
        }
        if (!reconciled.changed && !waiting) return
        val updated = reconciled.queue
        val updatedHistory = if (library.isEmpty()) history else reconcileTracksWithLibrary(history, library)
        if (updated.isEmpty) {
            clear()
            return
        }
        val old = queue
        val itemsSame = updated.items == old.items && updated.currentIndex == old.currentIndex
        if (itemsSame && !waiting) {
            // Only the original shuffle order changed; the player's items stay as they are.
            queue = updated
            history = updatedHistory
            persistShuffleState()
            return
        }
        val oldCurrentId = old.current?.id
        if (updated.current?.id != oldCurrentId) {
            if (reconciled.currentDropped) finishListening(auto = false)
            restartListeningClock()
            arrive(null)
        }
        // The same file keeps its position; a new current song starts at 0 ms.
        val position = if (reconciled.currentDropped) 0L else player.currentPosition.coerceAtLeast(0L)
        // While a restored queue waits for the check, play was asked for by the
        // check itself; a play that already started from outside the app (a tile
        // or the widget) stays on.
        val shouldPlay = if (waiting) playWhenLibraryReady || player.playWhenReady else player.playWhenReady
        awaitingLibrary = false
        playWhenLibraryReady = false
        queue = updated
        history = updatedHistory
        persistShuffleState()
        if (!itemsSame) {
            player.setMediaItems(updated.items.map(TrackMediaItem::from), updated.currentIndex, position)
        }
        preparePlayer()
        player.playWhenReady = shouldPlay
        refreshProgress()
    }

    /**
     * The only way the controller prepares the player. While a restored queue
     * still waits for the library check, nothing is prepared: preparing would try
     * to load a saved song that may be gone. [reconcileWithLibrary] clears the wait
     * and prepares the checked queue.
     */
    private fun preparePlayer() {
        if (awaitingLibrary) return
        player.prepare()
    }

    /** Restored tracks that lost their file facts (old snapshots) borrow them from the library. */
    private fun fillFromLibrary(tracks: List<Track>): List<Track> {
        val known = LibraryCache.tracks.associateBy { it.id }
        return tracks.map { it.withLibraryFacts(known::get) }
    }

    /**
     * Reads all playback settings again and asks the playback service to reload
     * its controllers. Called after a backup restore replaces the saved prefs.
     */
    fun reloadFromSettings() {
        circularQueue = AppSettings.circularQueue(appContext)
        repeatMode = AppSettings.repeatMode(appContext)
        historyEnabled = AppSettings.queueHistoryEnabled(appContext)
        shufflePersistent = AppSettings.shufflePersistent(appContext)
        activePlaylistId = null
        applyRepeatMode()
        restoreShuffleState()
        sendShuffleState()
        sendSystemCommand(SystemCommands.reloadSettings)
    }

    /** Rebuilds the queue, repeat mode and playing state from a session that is already active. */
    private fun syncFromPlayer() {
        val items = (0 until player.mediaItemCount).mapNotNull { index ->
            TrackMediaItem.toTrack(player.getMediaItemAt(index))
        }
        if (items.isEmpty()) return
        val index = player.currentMediaItemIndex.coerceIn(0, items.lastIndex)
        queue = QueueState(items = items, currentIndex = index)
        isPlaying = player.isPlaying
        refreshProgress()
    }

    /** True when the player's queue holds a different song order than [queue]. */
    private fun playerOrderDiffers(): Boolean {
        if (player.mediaItemCount != queue.items.size) return true
        for (index in queue.items.indices) {
            val item = TrackMediaItem.toTrack(player.getMediaItemAt(index)) ?: return true
            if (item.id != queue.items[index].id) return true
        }
        return false
    }

    /** True when the player holds a different set of songs than [queue], not just a reorder. */
    private fun playerHasDifferentSongs(): Boolean {
        if (player.mediaItemCount != queue.items.size) return true
        val playerIds = (0 until player.mediaItemCount).mapNotNull { index ->
            TrackMediaItem.toTrack(player.getMediaItemAt(index))?.id
        }
        if (playerIds.size != queue.items.size) return true
        return playerIds.sorted() != queue.items.map { it.id }.sorted()
    }

    /**
     * Brings a persistent shuffle back when the app reconnects to a running
     * session: the shuffle switch stays on, and the saved original queue order
     * is rebuilt from the songs now in the player's playlist.
     */
    private fun restoreShuffleState() {
        val session = PlaybackSync.shuffleState()
        val shuffled: Boolean
        val originalIds: List<Long>
        if (shufflePersistent) {
            shuffled = AppSettings.shuffleEnabled(appContext)
            originalIds = AppSettings.shuffleOriginalOrder(appContext)
        } else if (session != null) {
            // Keep the live session's shuffle in step even when persistence is off.
            shuffled = session.shuffled
            originalIds = session.originalOrderIds
        } else {
            shuffled = false
            originalIds = emptyList()
        }
        if (queue.isEmpty) {
            // Nothing is queued yet (a fresh session). Shuffle stays on for the
            // next queue that starts.
            if (shuffled) queue = QueueState(shuffled = true)
            return
        }
        if (!shuffled) {
            queue = queue.copy(shuffled = false, originalOrder = null)
            return
        }
        val original = restoreOriginalOrder(queue.items, originalIds)
        queue = queue.copy(shuffled = true, originalOrder = original)
    }

    /** Reads the player's position and duration into Compose state. Poll from the UI while visible. */
    fun refreshProgress() {
        positionMs = player.currentPosition.coerceAtLeast(0L)
        val playerDuration = player.duration
        durationMs = if (playerDuration != C.TIME_UNSET && playerDuration > 0L) {
            playerDuration
        } else {
            currentTrack?.durationMs ?: 0L
        }
    }

    /** Plays [tracks] in their current order from the first one, shuffled when shuffle is on. */
    fun playAll(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        start(prepareQueue(tracks, 0))
    }

    /** Plays every track in random order with the shuffle rules, starting with a random one. */
    fun shuffleAll(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        start(
            shuffleAllQueue(
                tracks = tracks,
                scope = shuffleScope(),
                rules = shuffleRules(),
                likedIds = LikedStore.ids,
                library = libraryForShuffle(),
                random = Random.Default,
            ),
        )
    }

    /** Plays [track] and makes [library] the queue after it, shuffled when shuffle is on. */
    fun playTrack(track: Track, library: List<Track> = emptyList()) {
        val source = library.ifEmpty { listOf(track) }
        val index = source.indexOfFirst { it.id == track.id }
        start(
            if (index >= 0) prepareQueue(source, index) else prepareQueue(listOf(track), 0),
        )
    }

    /**
     * Plays [track] with [library] as the queue, starting at [positionMs]
     * (used by Continue listening).
     */
    fun resumeTrack(track: Track, library: List<Track> = emptyList(), positionMs: Long) {
        playTrack(track, library)
        if (positionMs > 0L) seekTo(positionMs)
    }

    /**
     * Plays [tracks] (a playlist's songs) from [startIndex], shuffled when
     * shuffle is on. When the playlist has its own equaliser, the service
     * uses it while this queue plays instead of the app equaliser.
     */
    fun playPlaylist(playlist: Playlist, tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        val index = startIndex.coerceIn(0, tracks.lastIndex)
        start(prepareQueue(tracks, index), playlist)
    }

    /** Plays every song of [playlist] shuffled, with the playlist's equaliser when it has one. */
    fun playPlaylistShuffled(playlist: Playlist, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        start(
            shuffleAllQueue(
                tracks = tracks,
                scope = shuffleScope(),
                rules = shuffleRules(),
                likedIds = LikedStore.ids,
                library = libraryForShuffle(),
                random = Random.Default,
            ),
            playlist,
        )
    }

    /**
     * Applies a changed playlist equaliser when that playlist is playing: the
     * new settings take over at once, and clearing them hands back to the app
     * equaliser. Does nothing when another queue is playing.
     */
    fun updatePlaylistEq(playlist: Playlist) {
        if (activePlaylistId != playlist.id) return
        sendEqualizerOverride(playlist)
    }

    /**
     * The queue for a new list: in order, or shuffled with the saved scope and
     * rules when shuffle is on. The chosen song plays first either way.
     */
    private fun prepareQueue(tracks: List<Track>, startIndex: Int): QueueState {
        if (!queue.shuffled) return startQueue(tracks, startIndex)
        return shuffleStartQueue(
            tracks = tracks,
            startIndex = startIndex,
            scope = shuffleScope(),
            rules = shuffleRules(),
            likedIds = LikedStore.ids,
            library = libraryForShuffle(),
            random = Random.Default,
        )
    }

    /** Jumps to the queue entry at [index] and plays it. */
    fun playAt(index: Int) {
        if (index !in queue.items.indices) return
        val from = queue.currentIndex
        if (index != from) {
            finishListening(auto = false)
            recordLeavingCurrent()
            queue = moveTo(queue, index)
            // A row further down the queue comes in from the right, a row above from the left.
            arrive(if (index > from) SongSide.Right else SongSide.Left)
        }
        player.seekTo(index, startPositionFor(queue.items[index]))
        requestPlay()
        restartListeningClock()
        refreshProgress()
        extendQueueIfNeeded()
    }

    private fun start(state: QueueState, playlist: Playlist? = null) {
        if (state.isEmpty) return
        finishListening(auto = false)
        radioSeed = null
        radioPool = emptyList()
        queue = state
        arrive(null)
        history = emptyList()
        persistShuffleState()
        sendEqualizerOverride(playlist)
        awaitingLibrary = false
        playWhenLibraryReady = false
        val startPosition = state.current?.let(::startPositionFor) ?: 0L
        player.setMediaItems(state.items.map(TrackMediaItem::from), state.currentIndex, startPosition)
        preparePlayer()
        player.play()
        restartListeningClock()
        refreshProgress()
        extendQueueIfNeeded()
    }

    /**
     * Where playback of [track] starts in the app: where the listener left it
     * for a long track (see LongTrackLogic), otherwise the top of the track.
     */
    private fun startPositionFor(track: Track): Long =
        resumePositionFor(AppSettings.longTrackPositions(appContext), track.id, track.durationMs)

    // --- Start radio -------------------------------------------------------------

    /**
     * Starts radio from [track]: the song plays first, then an endless local
     * stream of similar songs from [library] (the loaded library when empty).
     */
    fun startRadioFromTrack(track: Track, library: List<Track> = emptyList()) {
        val source = radioSource(library).ifEmpty { listOf(track) }
        val seed = RadioSeed.Song(track)
        val items = radioQueue(seed, source, StatsStore.stats, LikedStore.ids, Random.Default, taste = tasteProfile(source, StatsStore.stats, LikedStore.ids))
        startRadio(seed, source, items)
    }

    /** Starts radio from [artist]: their songs first, then an endless stream of similar songs. */
    fun startRadioFromArtist(artist: String, library: List<Track> = emptyList()) {
        val source = radioSource(library)
        val seed = RadioSeed.Artist(artist)
        val items = radioQueue(seed, source, StatsStore.stats, LikedStore.ids, Random.Default, taste = tasteProfile(source, StatsStore.stats, LikedStore.ids))
        startRadio(seed, source, items)
    }

    /** Starts radio from [genre]: that genre's songs first, then an endless stream of similar songs. */
    fun startRadioFromGenre(genre: String, library: List<Track> = emptyList()) {
        val source = radioSource(library)
        val seed = RadioSeed.Genre(genre)
        val items = radioQueue(seed, source, StatsStore.stats, LikedStore.ids, Random.Default, taste = tasteProfile(source, StatsStore.stats, LikedStore.ids))
        startRadio(seed, source, items)
    }

    /** Uses the loaded library for radio, or [library] when the library is not loaded. */
    private fun radioSource(library: List<Track>): List<Track> = LibraryCache.tracks.ifEmpty { library }

    private fun startRadio(seed: RadioSeed, pool: List<Track>, items: List<Track>) {
        if (items.isEmpty()) return
        finishListening(auto = false)
        radioSeed = seed
        radioPool = pool
        queue = QueueState(items = items, currentIndex = 0)
        arrive(null)
        history = emptyList()
        persistShuffleState()
        sendEqualizerOverride(null)
        awaitingLibrary = false
        playWhenLibraryReady = false
        player.setMediaItems(items.map(TrackMediaItem::from), 0, 0L)
        preparePlayer()
        player.play()
        restartListeningClock()
        refreshProgress()
        extendQueueIfNeeded()
    }

    /**
     * Adds songs to the end of the queue when it runs low: radio adds the
     * next batch of similar songs, and Keep playing (when it is on) adds a
     * batch of similar songs near the end of any queue. It does nothing
     * while there are enough songs ahead.
     */
    private fun extendQueueIfNeeded() {
        if (extending) return
        if (queue.isEmpty || queue.currentIndex !in queue.items.indices) return
        if (player.mediaItemCount != queue.items.size) return
        extending = true
        try {
            val remaining = queue.items.size - 1 - queue.currentIndex
            val seed = radioSeed
            val additions = if (seed != null) {
                if (remaining > RADIO_TRIGGER || radioPool.isEmpty()) {
                    emptyList()
                } else {
                    nextRadioBatch(
                        seed = seed,
                        // Only songs at or before the current one count as played;
                        // upcoming queue entries are avoided separately.
                        recentIds = queue.items.take(queue.currentIndex + 1).map { it.id },
                        tracks = radioPool,
                        stats = StatsStore.stats,
                        likedIds = LikedStore.ids,
                        random = Random.Default,
                        upcomingIds = queue.items.drop(queue.currentIndex + 1).map { it.id },
                        taste = tasteProfile(radioPool, StatsStore.stats, LikedStore.ids),
                    )
                }
            } else if (AppSettings.keepPlayingEnabledState) {
                val library = libraryForShuffle()
                keepPlayingAdditions(
                    queue = queue.items,
                    currentIndex = queue.currentIndex,
                    library = library,
                    stats = StatsStore.stats,
                    likedIds = LikedStore.ids,
                    exclusions = AppSettings.mixExclusionsState,
                    taste = tasteProfile(library.ifEmpty { queue.items }, StatsStore.stats, LikedStore.ids),
                )
            } else {
                emptyList()
            }
            if (additions.isEmpty()) return
            queue = queue.copy(items = queue.items + additions)
            persistShuffleState()
            additions.forEach { player.addMediaItem(TrackMediaItem.from(it)) }
        } finally {
            extending = false
        }
    }

    fun togglePlayPause() {
        if (queue.isEmpty) return
        when {
            player.playbackState == Player.STATE_ENDED -> {
                player.seekTo(queue.currentIndex.coerceAtLeast(0), 0L)
                requestPlay()
            }
            player.isPlaying -> player.pause()
            else -> requestPlay()
        }
    }

    /**
     * Starts playback. While a restored queue waits for the library check, play is
     * remembered and starts as soon as the checked queue is prepared.
     */
    private fun requestPlay() {
        if (awaitingLibrary) {
            playWhenLibraryReady = true
        } else {
            player.play()
        }
    }

    /** Pauses if playing. */
    fun pause() {
        if (player.isPlaying || player.playWhenReady) player.pause()
    }

    /**
     * The Next button. While paused it starts playback only when auto-play on
     * skip is on; with it off the next song stays paused.
     */
    fun next() {
        val target = nextIndex(queue, repeatMode, auto = false, circular = circularQueue) ?: return
        val shouldPlay = shouldPlayAfterSkip(AppSettings.autoPlayOnSkip(appContext), player.playWhenReady)
        finishListening(auto = false)
        if (target == queue.currentIndex) {
            player.seekTo(0L)
        } else {
            recordLeavingCurrent()
            queue = moveTo(queue, target)
            arrive(SongSide.Right)
            player.seekTo(target, 0L)
        }
        if (shouldPlay) requestPlay()
        restartListeningClock()
        refreshProgress()
        extendQueueIfNeeded()
    }

    /**
     * The Previous button. In Restart track mode a press past the first few
     * seconds restarts the current song, and pressing again goes back. In
     * Previous track mode it always goes back a song. While paused it starts
     * playback only when auto-play on skip is on.
     */
    fun previous() {
        if (queue.isEmpty) return
        val shouldPlay = shouldPlayAfterSkip(AppSettings.autoPlayOnSkip(appContext), player.playWhenReady)
        val mode = AppSettings.previousButtonMode(appContext)
        if (previousAction(mode, player.currentPosition) == PreviousAction.RestartTrack) {
            player.seekTo(0L)
            if (shouldPlay) requestPlay()
            restartListeningClock()
            refreshProgress()
            return
        }
        val target = previousIndex(queue, repeatMode, circular = circularQueue)
        finishListening(auto = false)
        if (target == null || target == queue.currentIndex) {
            player.seekTo(0L)
        } else {
            recordLeavingCurrent()
            queue = moveTo(queue, target)
            arrive(SongSide.Left)
            player.seekTo(target, 0L)
        }
        if (shouldPlay) requestPlay()
        restartListeningClock()
        refreshProgress()
        extendQueueIfNeeded()
    }

    /**
     * Goes straight to the previous song, without the Previous button's
     * restart-first behaviour. Used by the swipe gestures that change songs.
     */
    fun previousTrack() {
        if (queue.isEmpty) return
        val shouldPlay = shouldPlayAfterSkip(AppSettings.autoPlayOnSkip(appContext), player.playWhenReady)
        val target = previousIndex(queue, repeatMode, circular = circularQueue)
        finishListening(auto = false)
        if (target == null || target == queue.currentIndex) {
            player.seekTo(0L)
        } else {
            recordLeavingCurrent()
            queue = moveTo(queue, target)
            arrive(SongSide.Left)
            player.seekTo(target, 0L)
        }
        if (shouldPlay) requestPlay()
        restartListeningClock()
        refreshProgress()
        extendQueueIfNeeded()
    }

    fun seekToFraction(fraction: Float) {
        val duration = durationMs.takeIf { it > 0L } ?: return
        seekTo((fraction.coerceIn(0f, 1f) * duration).toLong())
    }

    fun seekTo(ms: Long) {
        val target = ms.coerceIn(0L, durationMs.coerceAtLeast(0L))
        player.seekTo(target)
        positionMs = target
    }

    /** Inserts [track] right after the current track. Starts it if nothing is queued. */
    fun playNext(track: Track) {
        if (queue.isEmpty) {
            start(QueueState(items = listOf(track), currentIndex = 0))
            return
        }
        val insertAt = (queue.currentIndex + 1).coerceIn(0, queue.items.size)
        queue = playNext(queue, track)
        persistShuffleState()
        player.addMediaItem(insertAt, TrackMediaItem.from(track))
    }

    /** Appends [track] to the end of the queue. Starts it if nothing is queued. */
    fun addToQueue(track: Track) {
        if (queue.isEmpty) {
            start(QueueState(items = listOf(track), currentIndex = 0))
            return
        }
        queue = addToQueue(queue, track)
        persistShuffleState()
        player.addMediaItem(TrackMediaItem.from(track))
    }

    /** Appends [tracks] to the end of the queue in order, in one queue update. Starts the first one if nothing is queued. */
    fun addToQueue(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        if (queue.isEmpty) {
            start(QueueState(items = tracks, currentIndex = 0))
            return
        }
        queue = addToQueue(queue, tracks)
        persistShuffleState()
        player.addMediaItems(tracks.map { TrackMediaItem.from(it) })
    }

    /** Removes the queue entry at [index], stopping playback if nothing is left. */
    fun removeAt(index: Int) {
        if (index !in queue.items.indices) return
        val removed = queue.items[index]
        val wasCurrent = index == queue.currentIndex
        if (wasCurrent) finishListening(auto = false)
        val updated = removeFromQueue(queue, index)
        history = removeFromHistory(history, removed.id)
        if (updated.isEmpty) {
            clear()
            return
        }
        queue = updated
        if (wasCurrent) {
            // The next song moves up into place; the song before takes over when the last row goes.
            arrive(if (updated.currentIndex < index) SongSide.Left else SongSide.Right)
        }
        persistShuffleState()
        player.removeMediaItem(index)
        if (wasCurrent) restartListeningClock()
        refreshProgress()
    }

    /**
     * Moves the queue entry at [from] to [to], by dragging a row on the queue
     * page. The playing song goes on, wherever it lands in the queue: the
     * player's playlist and the saved queue take the new order.
     */
    fun moveQueueItem(from: Int, to: Int) {
        if (from == to || from !in queue.items.indices || to !in queue.items.indices) return
        queue = reorderQueue(queue, from, to)
        persistShuffleState()
        player.moveMediaItem(from, to)
        refreshProgress()
    }

    /** Empties the queue and stops playback. */
    fun clear() {
        finishListening(auto = false)
        queue = QueueState()
        arrival = null
        radioSeed = null
        radioPool = emptyList()
        awaitingLibrary = false
        playWhenLibraryReady = false
        persistShuffleState()
        sendEqualizerOverride(null)
        history = emptyList()
        isPlaying = false
        positionMs = 0L
        durationMs = 0L
        player.clearMediaItems()
        player.stop()
    }

    /**
     * Turns shuffle on or off, keeping the current song playing from where it
     * is. Turning it on mixes the songs after the current one with the saved
     * shuffle scope and rules; turning it off puts the original queue order
     * back. When Persistent shuffle is on, the choice is saved.
     */
    fun setShuffle(enabled: Boolean) {
        if (enabled == queue.shuffled) return
        val updated = if (enabled) {
            withShuffle(
                state = queue,
                enabled = true,
                random = Random.Default,
                scope = shuffleScope(),
                rules = shuffleRules(),
                likedIds = LikedStore.ids,
                library = libraryForShuffle(),
            )
        } else {
            withShuffle(queue, enabled = false)
        }
        if (updated.isEmpty) {
            queue = updated
            persistShuffleState()
            return
        }
        // The current song stays the current song, so its position is kept.
        val position = player.currentPosition.coerceAtLeast(0L)
        val wasPlaying = player.playWhenReady
        queue = updated
        persistShuffleState()
        player.setMediaItems(updated.items.map(TrackMediaItem::from), updated.currentIndex, position)
        if (awaitingLibrary) {
            // The restored queue still waits for the library check: the new order is
            // loaded into the player without preparing it, so the check prepares it.
            if (wasPlaying) playWhenLibraryReady = true
            refreshProgress()
            return
        }
        preparePlayer()
        player.playWhenReady = wasPlaying
        refreshProgress()
    }

    fun setRepeat(mode: RepeatMode) {
        repeatMode = mode
        AppSettings.setRepeatMode(appContext, mode)
        applyRepeatMode()
        // Keeps the service's notification Repeat icon in step even when the
        // player's effective repeat mode did not change (circular queue on).
        PlaybackSync.notifyChanged()
    }

    fun cycleRepeat() {
        setRepeat(repeatMode.next())
    }

    /**
     * Turns the circular queue on or off and saves the choice. When it is on,
     * the player wraps from the last song to the first even with repeat off.
     */
    fun updateCircularQueue(enabled: Boolean) {
        if (enabled == circularQueue) return
        circularQueue = enabled
        AppSettings.setCircularQueue(appContext, enabled)
        applyRepeatMode()
    }

    /**
     * Turns Persistent shuffle on or off and saves the choice. When it is on,
     * the shuffle switch and the original queue order are saved, so shuffle
     * stays as it is across app and service restarts. Turning it off forgets
     * the saved state; the next restart starts with shuffle off.
     */
    fun updateShufflePersistent(enabled: Boolean) {
        if (enabled == shufflePersistent) return
        shufflePersistent = enabled
        AppSettings.setShufflePersistent(appContext, enabled)
        if (enabled) persistShuffleState() else AppSettings.clearShuffleState(appContext)
    }

    /** Saves the shuffle switch and the original queue order when Persistent shuffle is on. */
    private fun persistShuffleState() {
        sendShuffleState()
        if (!shufflePersistent) return
        AppSettings.setShuffleEnabled(appContext, queue.shuffled)
        AppSettings.setShuffleOriginalOrder(appContext, queue.originalOrder?.map { it.id }.orEmpty())
    }

    /** Publishes the queue's shuffle state for the playback service. */
    private fun sendShuffleState() {
        val originalIds = queue.originalOrder?.map { it.id }.orEmpty()
        PlaybackSync.publishShuffleState(queue.shuffled, originalIds)
    }

    private fun shuffleScope(): ShuffleScope = AppSettings.shuffleScope(appContext)

    private fun shuffleRules(): ShuffleRules = AppSettings.shuffleRules(appContext)

    /** The songs loaded from the library, used by the Whole library shuffle scope. */
    private fun libraryForShuffle(): List<Track> = LibraryCache.tracks

    /**
     * Turns the queue history on or off and saves the choice. When it is on,
     * the queue sheet shows the songs played before the current one.
     */
    fun updateHistoryEnabled(enabled: Boolean) {
        if (enabled == historyEnabled) return
        historyEnabled = enabled
        AppSettings.setQueueHistoryEnabled(appContext, enabled)
    }

    /** Empties the played history. The queue keeps playing. */
    fun clearHistory() {
        history = emptyList()
    }

    /** Plays a song from the history again: jumps to it while it is still in the queue. */
    fun playFromHistory(track: Track) {
        val index = queue.items.indexOfFirst { it.id == track.id }
        if (index >= 0) playAt(index) else playTrack(track)
    }

    /** Adds the current song to the played history. */
    private fun recordLeavingCurrent() {
        val current = queue.current ?: return
        history = addToHistory(history, current)
    }

    /**
     * The player repeats on its own, so repeat and circular queue keep working
     * when the app is closed and only the service is playing. With circular
     * queue on, Repeat Off is raised to Repeat All in the player; the repeat
     * button still shows the listener's own choice.
     */
    private fun applyRepeatMode() {
        val effective = effectiveRepeatMode(repeatMode, circularQueue).toPlayerRepeatMode()
        if (player.repeatMode != effective) player.repeatMode = effective
    }

    // --- Sleep timer -----------------------------------------------------------
    // The timer runs in PlaybackService. These methods send custom session
    // commands; SleepTimerSession carries the state back to the UI.

    /**
     * Starts a countdown of [minutes] minutes. With [extendToEndOfSong] on, a
     * countdown that runs out during a song keeps playing to the end of that
     * song, then stops.
     */
    fun startSleepTimer(minutes: Int, extendToEndOfSong: Boolean = false) {
        sendSleepCommand(
            SleepTimerCommands.start,
            Bundle().apply {
                putInt(SleepTimerCommands.EXTRA_MINUTES, minutes)
                putBoolean(SleepTimerCommands.EXTRA_EXTEND_TO_END, extendToEndOfSong)
            },
        )
    }

    /** Stops playback when the current track ends. */
    fun stopAtEndOfTrack() {
        sendSleepCommand(SleepTimerCommands.endOfTrack)
    }

    /** Pauses the countdown. Playback is not touched. */
    fun pauseSleepTimer() {
        sendSleepCommand(SleepTimerCommands.pause)
    }

    /** Resumes a paused countdown from the time it had left. */
    fun resumeSleepTimer() {
        sendSleepCommand(SleepTimerCommands.resume)
    }

    /** Adds five minutes to a running or paused countdown. */
    fun addFiveMinutesToSleepTimer() {
        sendSleepCommand(SleepTimerCommands.addFiveMinutes)
    }

    /** Turns the sleep timer off. During a fade it stops the fade and restores the volume. */
    fun cancelSleepTimer() {
        sendSleepCommand(SleepTimerCommands.cancel)
    }

    /** Turns the optional fade-out on or off. The choice is saved. */
    fun setSleepFadeOut(enabled: Boolean) {
        sendSleepCommand(
            SleepTimerCommands.setFadeOut,
            Bundle().apply { putBoolean(SleepTimerCommands.EXTRA_ENABLED, enabled) },
        )
    }

    private fun sendSleepCommand(command: SessionCommand, extras: Bundle = Bundle.EMPTY) {
        player.sendCustomCommand(command, extras)
    }

    // --- Playback tools ----------------------------------------------------------
    // Skip silence, speed and A-B repeat loop in PlaybackService (see
    // PlaybackToolsController). These methods send custom session commands.

    /** Turns skip silence on or off and saves the choice. */
    fun setSkipSilence(enabled: Boolean) {
        sendToolsCommand(
            PlaybackToolsCommands.setSkipSilence,
            Bundle().apply { putBoolean(PlaybackToolsCommands.EXTRA_ENABLED, enabled) },
        )
    }

    /**
     * Sets the playback speed: for every song by default, or only for the
     * current song when [thisSongOnly] is true. The speed snaps to 0.05x steps
     * in 0.25x..3x.
     */
    fun setPlaybackSpeed(speed: Float, thisSongOnly: Boolean) {
        sendToolsCommand(
            PlaybackToolsCommands.setSpeed,
            Bundle().apply {
                putFloat(PlaybackToolsCommands.EXTRA_SPEED, speed)
                putBoolean(PlaybackToolsCommands.EXTRA_THIS_SONG_ONLY, thisSongOnly)
            },
        )
    }

    /** Marks the current position as A of an A-B repeat. */
    fun setABStart() {
        sendToolsCommand(PlaybackToolsCommands.abSetA)
    }

    /** Marks the current position as B, at least half a second after A. */
    fun setABEnd() {
        sendToolsCommand(PlaybackToolsCommands.abSetB)
    }

    /** Turns A-B repeat off. */
    fun clearABRepeat() {
        sendToolsCommand(PlaybackToolsCommands.abClear)
    }

    // --- Equaliser ----------------------------------------------------------------
    // The system equaliser lives in PlaybackService (see EqualizerController).
    // These methods send custom session commands; EqualizerSession carries the
    // state back to the UI.

    /** Turns the equaliser on or off. */
    fun setEqualizerEnabled(enabled: Boolean) {
        sendEqualizerCommand(
            EqualizerCommands.setEnabled,
            Bundle().apply { putBoolean(EqualizerCommands.EXTRA_ENABLED, enabled) },
        )
    }

    /** Chooses a device preset, or [app.phonokeep.player.playback.EQ_PRESET_CUSTOM] for Custom. */
    fun selectEqualizerPreset(preset: Int) {
        sendEqualizerCommand(
            EqualizerCommands.selectPreset,
            Bundle().apply { putInt(EqualizerCommands.EXTRA_PRESET, preset) },
        )
    }

    /** Sets the level of one equaliser band, in millibels. */
    fun setEqualizerBand(index: Int, levelMb: Int) {
        sendEqualizerCommand(
            EqualizerCommands.setBand,
            Bundle().apply {
                putInt(EqualizerCommands.EXTRA_BAND, index)
                putInt(EqualizerCommands.EXTRA_LEVEL_MB, levelMb)
            },
        )
    }

    /** Puts every equaliser band back to 0 dB. */
    fun resetEqualizer() {
        sendEqualizerCommand(EqualizerCommands.reset)
    }

    private fun sendEqualizerCommand(command: SessionCommand, extras: Bundle = Bundle.EMPTY) {
        player.sendCustomCommand(command, extras)
    }

    /**
     * Tells PlaybackService to use [playlist]'s own equaliser for the queue
     * that is starting, or the app equaliser when it is null or has none.
     */
    private fun sendEqualizerOverride(playlist: Playlist?) {
        activePlaylistId = playlist?.id
        PlaybackSync.publishActivePlaylistId(playlist?.id)
        val eq = playlist?.eq
        val extras = Bundle().apply {
            putBoolean(EqualizerCommands.EXTRA_OVERRIDE_PRESENT, eq != null)
            if (eq != null) {
                putBoolean(EqualizerCommands.EXTRA_ENABLED, eq.enabled)
                putInt(EqualizerCommands.EXTRA_PRESET, eq.preset)
                putString(EqualizerCommands.EXTRA_OVERRIDE_BANDS, encodeEqBands(eq.bandLevelsMb))
                putString(EqualizerCommands.EXTRA_OVERRIDE_NAME, playlist?.name.orEmpty())
            }
        }
        player.sendCustomCommand(EqualizerCommands.setOverride, extras)
    }

    private fun sendToolsCommand(command: SessionCommand, extras: Bundle = Bundle.EMPTY) {
        player.sendCustomCommand(command, extras)
    }

    // --- System integration --------------------------------------------------------
    // Audio outputs and headset resume run in PlaybackService (see
    // SystemIntegrationController). These methods send custom session commands.

    /**
     * Plays on one connected audio output by its id, or lets the phone route
     * audio again with [SystemCommands.DEVICE_SYSTEM_DEFAULT]. Android decides
     * the final route and may ignore the choice for some outputs.
     */
    fun selectAudioOutput(deviceId: Int) {
        sendSystemCommand(
            SystemCommands.selectOutput,
            Bundle().apply { putInt(SystemCommands.EXTRA_DEVICE_ID, deviceId) },
        )
    }

    /** Lets the phone route audio again (for example to headphones that connect later). */
    fun followSystemOutput() {
        selectAudioOutput(SystemCommands.DEVICE_SYSTEM_DEFAULT)
    }

    /** Turns headset resume on or off; the service clears any pending resume when it is turned off. */
    fun setHeadsetResume(enabled: Boolean) {
        sendSystemCommand(
            SystemCommands.setHeadsetResume,
            Bundle().apply { putBoolean(SystemCommands.EXTRA_ENABLED, enabled) },
        )
    }

    private fun sendSystemCommand(command: SessionCommand, extras: Bundle = Bundle.EMPTY) {
        player.sendCustomCommand(command, extras)
    }

    /** Called when ExoPlayer reaches the end of the playlist. */
    private fun onTrackEnded() {
        finishListening(auto = true, fullDuration = true)
        val target = nextIndex(queue, repeatMode, auto = true, circular = circularQueue) ?: return
        if (target != queue.currentIndex) {
            recordLeavingCurrent()
            queue = moveTo(queue, target)
            arrive(SongSide.Right)
        }
        player.seekTo(target, 0L)
        player.play()
        restartListeningClock()
        refreshProgress()
        extendQueueIfNeeded()
    }

    // --- Listening stats ----------------------------------------------------------

    /** Adds the playing time since the clock last started, and stops the clock. */
    private fun accumulateListening() {
        if (playingSinceMs > 0L) {
            listenedMs += (SystemClock.elapsedRealtime() - playingSinceMs).coerceAtLeast(0L)
            playingSinceMs = 0L
        }
    }

    /** Starts or stops the listening clock as playback starts, pauses or stops. */
    private fun updateListeningClock(playing: Boolean) {
        if (playing) {
            if (playingSinceMs == 0L) playingSinceMs = SystemClock.elapsedRealtime()
        } else {
            accumulateListening()
        }
    }

    /** Starts counting a new stay on the current song from zero. */
    private fun restartListeningClock() {
        listenedMs = 0L
        playingSinceMs = if (player.playWhenReady) SystemClock.elapsedRealtime() else 0L
    }

    /**
     * Sends the current stay on the current song to StatsStore and resets the
     * clock. [auto] is true when the song ended by itself; [fullDuration] adds
     * the rest of the song to the time heard, so a natural end is complete.
     */
    private fun finishListening(
        auto: Boolean,
        fullDuration: Boolean = false,
        positionAtLeaveMs: Long? = null,
    ) {
        accumulateListening()
        val current = queue.current
        if (current != null) {
            val heard = if (fullDuration) maxOf(listenedMs, current.durationMs) else listenedMs
            if (auto || heard >= MIN_LISTENED_MS) {
                // Save where the listener really was when they left (after seeks
                // too), not only the time heard in this stay.
                val position = positionAtLeaveMs ?: player.currentPosition.coerceAtLeast(0L)
                StatsStore.record(
                    context = appContext,
                    trackId = current.id,
                    listenedMs = heard,
                    durationMs = current.durationMs,
                    auto = auto,
                    positionMs = position,
                )
            }
        }
        listenedMs = 0L
    }

    /** Disconnects from the session. Playback in the service is not affected. */
    fun release() {
        PlaybackSync.removeListener(serviceSync)
        player.removeListener(listener)
        player.release()
    }
}

/** Maps the app's repeat choice to media3's player constant. */
internal fun RepeatMode.toPlayerRepeatMode(): Int = when (this) {
    RepeatMode.Off -> Player.REPEAT_MODE_OFF
    RepeatMode.All -> Player.REPEAT_MODE_ALL
    RepeatMode.One -> Player.REPEAT_MODE_ONE
}
