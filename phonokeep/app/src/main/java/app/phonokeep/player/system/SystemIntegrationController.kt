package app.phonokeep.player.system

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import app.phonokeep.player.data.Track
import app.phonokeep.player.diagnostics.DiagnosticSource
import app.phonokeep.player.diagnostics.DiagnosticsLog
import app.phonokeep.player.library.LibraryCache
import app.phonokeep.player.library.MediaStoreSource
import app.phonokeep.player.playback.CrossfadePlayer
import app.phonokeep.player.playback.EqualizerController
import app.phonokeep.player.playlist.Playlist
import app.phonokeep.player.playlist.decodePlaylists
import app.phonokeep.player.playlist.playlistTracks
import app.phonokeep.player.player.CheckedSnapshot
import app.phonokeep.player.player.PlaybackSync
import app.phonokeep.player.player.QueueSnapshot
import app.phonokeep.player.player.QueueState
import app.phonokeep.player.player.TrackMediaItem
import app.phonokeep.player.player.checkSnapshotWithLibrary
import app.phonokeep.player.player.effectiveRepeatMode
import app.phonokeep.player.player.shuffleAllQueue
import app.phonokeep.player.player.startQueue
import app.phonokeep.player.player.toPlayerRepeatMode
import app.phonokeep.player.settings.AppSettings
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

/**
 * Runs the system integration parts inside PlaybackService:
 *
 * - **Audio outputs**: lists the connected outputs (phone speaker, wired, USB,
 *   Bluetooth, hearing aid) and which one the app uses. Picking an output sets
 *   the app's preferred audio device on both decks through ExoPlayer, so only
 *   Phonokeep's own sound moves; picking the phone's own route, or
 *   Automatic, hands routing back to the phone. Android decides the final
 *   route and may ignore a hint for some outputs, so the picker also links to
 *   the system output switcher. The list follows devices as they connect and
 *   disconnect.
 * - **Headset resume**: when playback pauses because a headset went away (the
 *   audio became noisy or the headset output disappeared while playing), a
 *   headset connecting back within five minutes plays again, if the setting is
 *   on. A deliberate play or pause clears this.
 * - **Bluetooth auto-play**: when a Bluetooth audio device connects while
 *   nothing is playing, the saved choice starts playback: the last queue, the
 *   phone's library shuffled with the saved shuffle rules, or a chosen
 *   playlist in its song order (with the playlist's own equaliser when it
 *   has one).
 * - **Quick Settings tile actions**: play/pause, shuffle all and play the
 *   last queue, sent from the tiles as custom session commands.
 *
 * The state the UI needs is published to [AudioOutputSession]. The sleep timer
 * tile talks to the service with the sleep timer commands directly.
 */
class SystemIntegrationController(
    context: Context,
    private val player: Player,
    private val engine: CrossfadePlayer,
    private val scope: CoroutineScope,
    private val equalizer: EqualizerController,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    private val context = context.applicationContext
    private val audioManager: AudioManager? = this.context.getSystemService(AudioManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var released = false
    private var watchedOutputs = false
    private var preferredDeviceId: Int? = null
    private var lastOutputs: List<AudioDeviceInfo> = emptyList()
    private var headsetState = HeadsetResumeState()

    /** The running library check and start of the saved queue from a tile or Bluetooth. */
    private var restoreJob: Job? = null

    /** The running start of the chosen playlist or the shuffled library from a tile or Bluetooth. */
    private var playJob: Job? = null

    private val mediaAttributes: android.media.AudioAttributes =
        android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

    private val playerListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            when {
                playWhenReady -> handleHeadsetEvent(HeadsetEvent.UserPlayed)
                reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY ->
                    handleHeadsetEvent(HeadsetEvent.NoisyPause)
                // Any other pause is deliberate (or not caused by a headset), so
                // it clears a pending headset resume.
                else -> handleHeadsetEvent(HeadsetEvent.UserPaused)
            }
        }
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            onOutputsChanged()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            onOutputsChanged()
        }
    }

    init {
        player.addListener(playerListener)
        val manager = audioManager
        if (manager != null) {
            lastOutputs = mediaOutputs(manager)
            runCatching { manager.registerAudioDeviceCallback(deviceCallback, mainHandler) }
            watchedOutputs = true
        }
        refreshOutputs()
    }

    /** Runs a command sent from the UI or a tile through the MediaSession. */
    fun handleCommand(action: String, args: Bundle) {
        if (released) return
        when (action) {
            SystemCommands.ACTION_SELECT_OUTPUT ->
                selectOutput(args.getInt(SystemCommands.EXTRA_DEVICE_ID, SystemCommands.DEVICE_SYSTEM_DEFAULT))
            SystemCommands.ACTION_SET_HEADSET_RESUME ->
                setHeadsetResume(args.getBoolean(SystemCommands.EXTRA_ENABLED, AppSettings.headsetResume(context)))
            SystemCommands.ACTION_TILE_PLAY_MUSIC -> tilePlayMusic()
            SystemCommands.ACTION_TILE_SHUFFLE_ALL -> shuffleLibraryAndPlay()
            SystemCommands.ACTION_TILE_LAST_QUEUE -> tileLastQueue()
        }
    }

    /** Reloads headset resume from the saved settings (after a backup restore). */
    fun reloadFromSettings() {
        if (!AppSettings.headsetResume(context)) handleHeadsetEvent(HeadsetEvent.Disabled)
    }

    /**
     * The last saved queue as Media3 playback resumption wants it (media
     * items and start position), or null when no saved song is left. The saved
     * queue is checked against the library first, like the queue the app
     * restores: a song whose file is gone is left out and a song whose file
     * came back under a new MediaStore id plays from the library copy, so the
     * player never tries to load a missing song. The library is read off the
     * main thread. The repeat, circular queue and shuffle choices saved with
     * the queue are applied first.
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun resumptionRequest(): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        val snapshot = AppSettings.lastQueue(context) ?: return Futures.immediateFuture(null)
        if (snapshot.items.isEmpty()) return Futures.immediateFuture(null)
        val result = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
        // UNDISPATCHED so the body (and its finally) still runs when the scope is already cancelled.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            var request: MediaSession.MediaItemsWithStartPosition? = null
            try {
                val library = libraryForQueueCheck()
                if (!released) request = resumptionFor(snapshot, library)
            } catch (e: Exception) {
                request = null
            } finally {
                // Media3 waits for this future: always complete it, unless it was cancelled.
                if (!result.isCancelled) runCatching { result.set(request) }
            }
        }
        return result
    }

    /** The resumption request for [snapshot] once it is checked against [library]. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun resumptionFor(
        snapshot: QueueSnapshot,
        library: List<Track>,
    ): MediaSession.MediaItemsWithStartPosition? {
        val checked = checkedQueue(snapshot, library)
        val queue = checked.queue
        if (queue.isEmpty) {
            // No saved song is left in the library, so the stale saved queue is dropped.
            AppSettings.clearLastQueue(context)
            return null
        }
        applyPlaybackModes(snapshot, queue)
        val items = queue.items.map(TrackMediaItem::from)
        PlaybackSync.notifyChanged()
        return MediaSession.MediaItemsWithStartPosition(
            items,
            queue.currentIndex,
            checked.positionMs,
        )
    }

    /** Stops watching devices when the service is destroyed. */
    fun release() {
        if (released) return
        released = true
        restoreJob?.cancel()
        restoreJob = null
        playJob?.cancel()
        playJob = null
        player.removeListener(playerListener)
        val manager = audioManager
        if (manager != null && watchedOutputs) {
            runCatching { manager.unregisterAudioDeviceCallback(deviceCallback) }
        }
        watchedOutputs = false
        AudioOutputSession.reset()
    }

    // --- Audio outputs ---------------------------------------------------------

    private fun mediaOutputs(manager: AudioManager): List<AudioDeviceInfo> =
        runCatching { manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { info -> isMediaOutputType(info.type) } }
            .getOrDefault(emptyList())

    private fun toOutputDevice(info: AudioDeviceInfo): OutputDevice = OutputDevice(
        id = info.id,
        type = info.type,
        name = info.productName?.toString().orEmpty(),
        address = info.address.orEmpty(),
        kind = audioOutputKind(info.type),
    )

    /**
     * Where the phone itself routes media, as far as Android can tell us.
     * Android 13 added the question; Android 11 and 12 do not answer it, so
     * the picker falls back to the saved choice and the device priorities.
     */
    private fun systemRoute(manager: AudioManager, infos: List<AudioDeviceInfo>): OutputDevice? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val route = runCatching { manager.getAudioDevicesForAttributes(mediaAttributes).firstOrNull() }.getOrNull() ?: return null
        val match = infos.firstOrNull { info -> info.type == route.type && info.address == route.address }
        return toOutputDevice(match ?: route)
    }

    private fun refreshOutputs() {
        val manager = audioManager
        if (manager == null) {
            AudioOutputSession.publish(AudioOutputSnapshot(ready = true))
            return
        }
        val infos = mediaOutputs(manager)
        val outputs = distinctOutputs(infos.map(::toOutputDevice))
        val active = chooseActiveOutput(outputs, preferredDeviceId, systemRoute(manager, infos))
        val options = outputs
            .sortedWith(
                compareByDescending<OutputDevice> { outputPriority(it.kind) }
                    .thenBy { outputDisplayName(it).lowercase() },
            )
            .map { device ->
                AudioOutputOption(
                    id = device.id,
                    name = outputDisplayName(device),
                    kind = device.kind,
                    isActive = active != null && sameOutputEndpoint(device, active),
                )
            }
        AudioOutputSession.publish(
            AudioOutputSnapshot(ready = true, outputs = options, preferredId = preferredDeviceId),
        )
    }

    private fun selectOutput(deviceId: Int) {
        val manager = audioManager ?: return
        val infos = mediaOutputs(manager)
        if (deviceId == SystemCommands.DEVICE_SYSTEM_DEFAULT) {
            preferredDeviceId = null
            applyPreferredDevice(null)
            refreshOutputs()
            return
        }
        val outputs = distinctOutputs(infos.map(::toOutputDevice))
        val chosen = outputs.firstOrNull { it.id == deviceId } ?: return
        val preferred = preferredOutputAfterChoice(chosen, systemRoute(manager, infos))
        preferredDeviceId = preferred
        applyPreferredDevice(if (preferred == null) null else infos.firstOrNull { it.id == chosen.id })
        refreshOutputs()
    }

    /** Sets the preferred output on both decks; null lets the phone route audio again. */
    private fun applyPreferredDevice(device: AudioDeviceInfo?) {
        runCatching { engine.setPreferredAudioOutput(device) }
    }

    /** Called when audio devices connect or disconnect. */
    private fun onOutputsChanged() {
        if (released) return
        val manager = audioManager ?: return
        val before = lastOutputs
        val after = mediaOutputs(manager)
        lastOutputs = after

        // A chosen output that went away hands playback back to the phone's routing.
        val preferred = preferredDeviceId
        if (preferred != null && after.none { info -> info.id == preferred }) {
            preferredDeviceId = null
            applyPreferredDevice(null)
        }
        refreshOutputs()

        val hadHeadset = hasHeadsetOutput(before.map { it.type })
        val hasHeadset = hasHeadsetOutput(after.map { it.type })
        if (hadHeadset && !hasHeadset) {
            handleHeadsetEvent(HeadsetEvent.Disconnected, wasPlaying = player.playWhenReady)
        } else if (!hadHeadset && hasHeadset) {
            handleHeadsetEvent(HeadsetEvent.Connected)
        }

        val hadBluetooth = hasBluetoothOutput(before.map { it.type })
        val hasBluetooth = hasBluetoothOutput(after.map { it.type })
        if (!hadBluetooth && hasBluetooth) {
            val option = AppSettings.bluetoothAutoPlay(context)
            val hasQueue = player.mediaItemCount > 0 || AppSettings.lastQueue(context) != null
            if (shouldAutoPlayOnBluetoothConnect(
                    option = option,
                    bluetoothConnected = true,
                    playing = player.isPlaying,
                    playWhenReady = player.playWhenReady,
                    hasQueue = hasQueue,
                    hasPlaylist = chosenPlaylist() != null,
                )
            ) {
                autoPlay(option)
            }
        }
    }

    // --- Headset resume ----------------------------------------------------------

    private fun handleHeadsetEvent(event: HeadsetEvent, wasPlaying: Boolean = false) {
        if (released) return
        val decision = headsetResumeDecision(
            state = headsetState,
            event = event,
            resumeEnabled = AppSettings.headsetResume(context),
            wasPlaying = wasPlaying,
            hasQueue = player.mediaItemCount > 0,
            playing = player.isPlaying,
            playWhenReady = player.playWhenReady,
            nowMs = clock(),
        )
        headsetState = decision.state
        if (decision.resume) player.play()
    }

    // --- Bluetooth auto-play and tile actions -------------------------------------

    private fun autoPlay(option: BluetoothAutoPlay) {
        when (option) {
            BluetoothAutoPlay.Off -> Unit
            BluetoothAutoPlay.LastQueue -> tileLastQueue()
            BluetoothAutoPlay.LibraryShuffle -> shuffleLibraryAndPlay()
            BluetoothAutoPlay.Playlist -> playChosenPlaylist()
        }
    }

    /** The playlist chosen for Bluetooth auto-play, when it exists and has songs. */
    private fun chosenPlaylist(): Playlist? {
        // Read preferences directly: the service can start from a tile
        // after process death, before the activity calls AppSettings.load().
        val id = AppSettings.bluetoothPlaylistId(context)
        if (id.isBlank()) return null
        return decodePlaylists(AppSettings.playlistsText(context))
            .firstOrNull { it.id == id && it.trackIds.isNotEmpty() }
    }

    /**
     * What the player's queue looks like now, to tell whether something else
     * replaced it while a start was waiting for the library read.
     */
    private data class QueueToken(val count: Int, val currentId: String?, val index: Int)

    private fun queueToken(): QueueToken =
        QueueToken(player.mediaItemCount, player.currentMediaItem?.mediaId, player.currentMediaItemIndex)

    /**
     * Starts the chosen playlist in its song order, with the playlist's own
     * equaliser when it has one. Loads the library first when the app has not
     * read it yet in this process.
     */
    private fun playChosenPlaylist() {
        val playlist = chosenPlaylist() ?: return
        // A newer start replaces one that is still reading the library.
        restoreJob?.cancel()
        restoreJob = null
        playJob?.cancel()
        val token = queueToken()
        playJob = scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val cached = LibraryCache.tracks
                if (cached.isNotEmpty()) {
                    cached
                } else {
                    runCatching { MediaStoreSource.load(context) }.onFailure { e ->
                        DiagnosticsLog.record(context, DiagnosticSource.LIBRARY, "Library load failed (chosen playlist from headset or Bluetooth)", e)
                    }.getOrDefault(emptyList())
                }
            }
            if (released || queueToken() != token || loaded.isEmpty()) return@launch
            if (LibraryCache.tracks.isEmpty()) LibraryCache.tracks = loaded
            if (LibraryCache.allTracks.isEmpty()) LibraryCache.allTracks = loaded
            val tracks = playlistTracks(playlist, loaded)
            if (tracks.isEmpty()) return@launch
            player.shuffleModeEnabled = false
            val originalIds = tracks.map { it.id }
            PlaybackSync.publishShuffleState(false, emptyList())
            if (AppSettings.shufflePersistent(context)) {
                AppSettings.setShuffleEnabled(context, false)
                AppSettings.setShuffleOriginalOrder(context, originalIds)
            }
            equalizer.setOverride(playlist.eq, if (playlist.eq != null) playlist.name else null)
            PlaybackSync.publishActivePlaylistId(playlist.id)
            val state = startQueue(tracks, 0)
            val items = state.items.map(TrackMediaItem::from)
            player.setMediaItems(items, state.currentIndex, 0L)
            player.prepare()
            player.play()
            PlaybackSync.notifyChanged()
        }
    }

    private fun tilePlayMusic() {
        if (player.mediaItemCount > 0) {
            val ended = player.playbackState == Player.STATE_ENDED
            if (!ended && (player.isPlaying || player.playWhenReady)) {
                player.pause()
            } else {
                if (ended) player.seekTo(player.currentMediaItemIndex.coerceAtLeast(0), 0L)
                player.play()
            }
        } else {
            restoreLastQueueAndPlay()
        }
    }

    private fun tileLastQueue() {
        if (restoreLastQueueAndPlay()) return
        if (player.mediaItemCount > 0) {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(player.currentMediaItemIndex.coerceAtLeast(0), 0L)
            }
            player.play()
        }
    }

    /**
     * Loads the saved last queue into the player and plays it from its saved
     * position, after the library check: a saved song whose file is gone leaves
     * the queue and a song whose file came back under a new MediaStore id takes
     * the library copy, so the player never tries to load a missing song. The
     * library is read off the main thread while the tile's bound controller keeps
     * the service alive. Returns false when there is no saved queue; true when
     * its check and start are under way.
     */
    private fun restoreLastQueueAndPlay(): Boolean {
        val snapshot = AppSettings.lastQueue(context) ?: return false
        if (snapshot.items.isEmpty()) return false
        if (restoreJob?.isActive == true) return true
        // A newer start replaces one that is still reading the library.
        playJob?.cancel()
        playJob = null
        val token = queueToken()
        restoreJob = scope.launch {
            val library = libraryForQueueCheck()
            if (released || queueToken() != token) return@launch
            val checked = checkedQueue(snapshot, library)
            val queue = checked.queue
            if (queue.isEmpty) {
                // No saved song is left in the library, so the stale saved queue is dropped.
                AppSettings.clearLastQueue(context)
                return@launch
            }
            applyPlaybackModes(snapshot, queue)
            val items = queue.items.map(TrackMediaItem::from)
            player.setMediaItems(items, queue.currentIndex, checked.positionMs)
            player.prepare()
            player.play()
            PlaybackSync.notifyChanged()
        }
        return true
    }

    /**
     * [snapshot] checked against [library], with the shuffle rule that applies
     * now: the saved shuffle stays only while Persistent shuffle is on.
     */
    private fun checkedQueue(snapshot: QueueSnapshot, library: List<Track>): CheckedSnapshot =
        checkSnapshotWithLibrary(
            snapshot = snapshot,
            library = library,
            shuffled = AppSettings.shufflePersistent(context) && snapshot.shuffled,
        )

    /**
     * The songs MediaStore has now, for the library check of a saved queue.
     * Blocking work runs off the main thread. A failed read gives an empty
     * list, which keeps the saved queue as it is.
     */
    private suspend fun libraryForQueueCheck(): List<Track> {
        val loaded = withContext(Dispatchers.IO) {
            runCatching { MediaStoreSource.load(context) }.onFailure { e ->
                DiagnosticsLog.record(context, DiagnosticSource.LIBRARY, "Library load failed (last queue check)", e)
            }.getOrDefault(emptyList())
        }
        if (loaded.isNotEmpty()) {
            if (LibraryCache.tracks.isEmpty()) LibraryCache.tracks = loaded
            LibraryCache.allTracks = loaded
        }
        return loaded
    }

    /** Applies the saved modes and the checked queue's shuffle order, and clears the playlist override. */
    private fun applyPlaybackModes(snapshot: QueueSnapshot, queue: QueueState) {
        applySnapshotModes(snapshot, queue.originalOrder?.map { it.id }.orEmpty())
        PlaybackSync.publishActivePlaylistId(null)
        equalizer.setOverride(null, null)
    }

    /** Applies the repeat, circular queue and shuffle choices saved with [snapshot]. */
    private fun applySnapshotModes(
        snapshot: QueueSnapshot,
        originalIds: List<Long> = snapshot.originalOrder?.map { it.id }.orEmpty(),
    ) {
        AppSettings.setRepeatMode(context, snapshot.repeatMode)
        AppSettings.setCircularQueue(context, snapshot.circularQueue)
        player.repeatMode = effectiveRepeatMode(snapshot.repeatMode, snapshot.circularQueue).toPlayerRepeatMode()
        player.shuffleModeEnabled = false
        val persistent = AppSettings.shufflePersistent(context)
        val shuffled = persistent && snapshot.shuffled
        if (persistent) {
            AppSettings.setShuffleEnabled(context, snapshot.shuffled)
            AppSettings.setShuffleOriginalOrder(context, originalIds)
        }
        PlaybackSync.publishShuffleState(shuffled, if (shuffled) originalIds else emptyList())
    }

    /** Shuffles the phone's library with the saved shuffle rules and plays it from the top. */
    private fun shuffleLibraryAndPlay() {
        // A newer start replaces one that is still reading the library.
        restoreJob?.cancel()
        restoreJob = null
        playJob?.cancel()
        val token = queueToken()
        playJob = scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val cached = LibraryCache.tracks
                if (cached.isNotEmpty()) {
                    cached
                } else {
                    runCatching { MediaStoreSource.load(context) }.onFailure { e ->
                        DiagnosticsLog.record(context, DiagnosticSource.LIBRARY, "Library load failed (shuffle all from widget or tiles)", e)
                    }.getOrDefault(emptyList())
                }
            }
            if (released || queueToken() != token || loaded.isEmpty()) return@launch
            if (LibraryCache.tracks.isEmpty()) LibraryCache.tracks = loaded
            if (LibraryCache.allTracks.isEmpty()) LibraryCache.allTracks = loaded
            val queue = shuffleAllQueue(
                tracks = loaded,
                scope = AppSettings.shuffleScope(context),
                rules = AppSettings.shuffleRules(context),
                likedIds = AppSettings.likedTrackIds(context),
                library = loaded,
                random = Random.Default,
            )
            if (queue.isEmpty) return@launch
            val originalIds = queue.originalOrder?.map { it.id }.orEmpty()
            PlaybackSync.publishShuffleState(true, originalIds)
            if (AppSettings.shufflePersistent(context)) {
                AppSettings.setShuffleEnabled(context, true)
                AppSettings.setShuffleOriginalOrder(context, originalIds)
            }
            PlaybackSync.publishActivePlaylistId(null)
            equalizer.setOverride(null, null)
            player.shuffleModeEnabled = false
            val items = queue.items.map(TrackMediaItem::from)
            player.setMediaItems(items, 0, 0L)
            player.prepare()
            player.play()
            PlaybackSync.notifyChanged()
        }
    }

    /** Saves the headset resume setting and clears any pending resume when turned off. */
    private fun setHeadsetResume(enabled: Boolean) {
        AppSettings.setHeadsetResume(context, enabled)
        if (!enabled) handleHeadsetEvent(HeadsetEvent.Disabled)
    }
}
