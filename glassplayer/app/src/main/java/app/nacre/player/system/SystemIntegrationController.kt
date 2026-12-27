@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package app.nacre.player.system

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.media.audiofx.HapticGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import app.nacre.player.library.LibraryCache
import app.nacre.player.library.MediaStoreSource
import app.nacre.player.playback.CrossfadePlayer
import app.nacre.player.playback.EqualizerController
import app.nacre.player.playlist.Playlist
import app.nacre.player.playlist.decodePlaylists
import app.nacre.player.playlist.playlistTracks
import app.nacre.player.player.PlaybackSync
import app.nacre.player.player.QueueSnapshot
import app.nacre.player.player.TrackMediaItem
import app.nacre.player.player.effectiveRepeatMode
import app.nacre.player.player.shuffleAllQueue
import app.nacre.player.player.startQueue
import app.nacre.player.player.toPlayerRepeatMode
import app.nacre.player.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

/**
 * Runs the system integration parts inside PlaybackService:
 *
 * - **Audio outputs**: lists the connected outputs (phone speaker, wired, USB,
 *   Bluetooth, hearing aid) and which one the app uses. Picking an output sets
 *   the app's preferred audio device on both decks through ExoPlayer, so only
 *   Nacre's own sound moves; picking the phone's own route, or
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
 * - **Rhythm haptics**: attaches Android's [HapticGenerator] to both decks'
 *   audio sessions, so the phone's haptic motor follows the music on phones
 *   that support it. The platform effect can stop following the music after
 *   the player builds a new audio track (a new song, playback starting, a
 *   new output), so the generators are attached again a moment after each of
 *   those changes. The switch is unavailable on other phones.
 * - **Quick Settings tile actions**: play/pause, shuffle all and play the
 *   last queue, sent from the tiles as custom session commands.
 *
 * The state the UI needs is published to [AudioOutputSession] and
 * [RhythmHapticsSession]. The sleep timer tile talks to the service with the
 * sleep timer commands directly.
 */
class SystemIntegrationController(
    context: Context,
    private val player: Player,
    private val engine: CrossfadePlayer,
    private val scope: CoroutineScope,
    sessionIdA: Int,
    sessionIdB: Int,
    private val equalizer: EqualizerController,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    private val context = context.applicationContext
    private val audioManager: AudioManager? = this.context.getSystemService(AudioManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sessionIds = listOf(sessionIdA, sessionIdB).filter { it > 0 }.distinct()

    private var released = false
    private var watchedOutputs = false
    private var preferredDeviceId: Int? = null
    private var lastOutputs: List<AudioDeviceInfo> = emptyList()
    private var headsetState = HeadsetResumeState()

    private val hapticsAvailable: Boolean = runCatching { HapticGenerator.isAvailable() }.getOrDefault(false)
    private var hapticsEnabled: Boolean = AppSettings.rhythmHaptics(this.context)
    private val haptics = ArrayList<HapticGenerator>()
    private val rearmHaptics = Runnable {
        if (released || !hapticsEnabled || !hapticsAvailable) return@Runnable
        createHaptics()
        publishHaptics()
    }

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

        // A new audio track can leave the haptic effect behind, so attach the
        // generators again once the new track is playing.
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            rearmHapticsSoon()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) rearmHapticsSoon()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) rearmHapticsSoon()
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
        setupHaptics()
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
            SystemCommands.ACTION_SET_HAPTICS ->
                setHaptics(args.getBoolean(SystemCommands.EXTRA_ENABLED, hapticsEnabled))
            SystemCommands.ACTION_SET_HEADSET_RESUME ->
                setHeadsetResume(args.getBoolean(SystemCommands.EXTRA_ENABLED, AppSettings.headsetResume(context)))
            SystemCommands.ACTION_TILE_PLAY_MUSIC -> tilePlayMusic()
            SystemCommands.ACTION_TILE_SHUFFLE_ALL -> shuffleLibraryAndPlay()
            SystemCommands.ACTION_TILE_LAST_QUEUE -> tileLastQueue()
        }
    }

    /** Reloads rhythm haptics and headset resume from the saved settings (after a backup restore). */
    fun reloadFromSettings() {
        val wanted = hapticsAvailable && AppSettings.rhythmHaptics(context)
        hapticsEnabled = wanted
        if (wanted) createHaptics() else releaseHaptics()
        if (wanted && haptics.isEmpty()) hapticsEnabled = false
        publishHaptics()
        if (!AppSettings.headsetResume(context)) handleHeadsetEvent(HeadsetEvent.Disabled)
    }

    /**
     * The last saved queue as Media3 playback resumption wants it (media
     * items and start position), or null when there is none. The repeat,
     * circular queue and shuffle choices saved with it are applied first.
     */
    fun resumptionRequest(): MediaSession.MediaItemsWithStartPosition? {
        val snapshot = AppSettings.lastQueue(context) ?: return null
        if (snapshot.items.isEmpty()) return null
        applySnapshotModes(snapshot)
        PlaybackSync.publishActivePlaylistId(null)
        equalizer.setOverride(null, null)
        val items = snapshot.items.map(TrackMediaItem::from)
        val index = snapshot.currentIndex.coerceIn(0, items.lastIndex)
        val trackDuration = snapshot.items.getOrNull(index)?.durationMs ?: 0L
        val savedPosition = snapshot.positionMs.coerceAtLeast(0L)
        val startPosition = if (trackDuration > 0L && savedPosition >= trackDuration) 0L else savedPosition
        PlaybackSync.notifyChanged()
        return MediaSession.MediaItemsWithStartPosition(
            items,
            index,
            startPosition,
        )
    }

    /** Stops watching devices and releases the haptic generators when the service is destroyed. */
    fun release() {
        if (released) return
        released = true
        player.removeListener(playerListener)
        val manager = audioManager
        if (manager != null && watchedOutputs) {
            runCatching { manager.unregisterAudioDeviceCallback(deviceCallback) }
        }
        watchedOutputs = false
        mainHandler.removeCallbacks(rearmHaptics)
        releaseHaptics()
        AudioOutputSession.reset()
        RhythmHapticsSession.reset()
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

    /** Where the phone itself routes media, as far as Android can tell us. */
    private fun systemRoute(manager: AudioManager, infos: List<AudioDeviceInfo>): OutputDevice? {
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
        // The decks build new audio tracks for the new output: attach the haptics again.
        rearmHapticsSoon()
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
     * Starts the chosen playlist in its song order, with the playlist's own
     * equaliser when it has one. Loads the library first when the app has not
     * read it yet in this process.
     */
    private fun playChosenPlaylist() {
        val playlist = chosenPlaylist() ?: return
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val cached = LibraryCache.tracks
                if (cached.isNotEmpty()) {
                    cached
                } else {
                    runCatching { MediaStoreSource.load(context) }.getOrDefault(emptyList())
                }
            }
            if (released || loaded.isEmpty()) return@launch
            if (LibraryCache.tracks.isEmpty()) LibraryCache.tracks = loaded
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

    /** Loads the saved last queue into the player and plays it from its saved position. */
    private fun restoreLastQueueAndPlay(): Boolean {
        val snapshot = AppSettings.lastQueue(context) ?: return false
        if (snapshot.items.isEmpty()) return false
        applySnapshotModes(snapshot)
        PlaybackSync.publishActivePlaylistId(null)
        equalizer.setOverride(null, null)
        val items = snapshot.items.map(TrackMediaItem::from)
        val index = snapshot.currentIndex.coerceIn(0, items.lastIndex)
        val savedPosition = snapshot.positionMs.coerceAtLeast(0L)
        val trackDuration = snapshot.items.getOrNull(index)?.durationMs ?: 0L
        val startPosition = if (trackDuration > 0L && savedPosition >= trackDuration) 0L else savedPosition
        player.setMediaItems(items, index, startPosition)
        player.prepare()
        player.play()
        PlaybackSync.notifyChanged()
        return true
    }

    /** Applies the repeat, circular queue and shuffle choices saved with [snapshot]. */
    private fun applySnapshotModes(snapshot: QueueSnapshot) {
        AppSettings.setRepeatMode(context, snapshot.repeatMode)
        AppSettings.setCircularQueue(context, snapshot.circularQueue)
        player.repeatMode = effectiveRepeatMode(snapshot.repeatMode, snapshot.circularQueue).toPlayerRepeatMode()
        player.shuffleModeEnabled = false
        val persistent = AppSettings.shufflePersistent(context)
        val shuffled = persistent && snapshot.shuffled
        val originalIds = snapshot.originalOrder?.map { it.id }.orEmpty()
        if (persistent) {
            AppSettings.setShuffleEnabled(context, snapshot.shuffled)
            AppSettings.setShuffleOriginalOrder(context, originalIds)
        }
        PlaybackSync.publishShuffleState(shuffled, if (shuffled) originalIds else emptyList())
    }

    /** Shuffles the phone's library with the saved shuffle rules and plays it from the top. */
    private fun shuffleLibraryAndPlay() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val cached = LibraryCache.tracks
                if (cached.isNotEmpty()) {
                    cached
                } else {
                    runCatching { MediaStoreSource.load(context) }.getOrDefault(emptyList())
                }
            }
            if (released || loaded.isEmpty()) return@launch
            if (LibraryCache.tracks.isEmpty()) LibraryCache.tracks = loaded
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

    // --- Rhythm haptics ------------------------------------------------------------

    private fun setupHaptics() {
        if (hapticsAvailable && hapticsEnabled) createHaptics()
        publishHaptics()
    }

    private fun setHaptics(enabled: Boolean) {
        if (!hapticsAvailable) {
            publishHaptics()
            return
        }
        hapticsEnabled = enabled
        if (enabled) createHaptics() else releaseHaptics()
        if (enabled && haptics.isEmpty()) {
            // The phone reported support but gave no generator: do not pretend it is on.
            hapticsEnabled = false
        }
        AppSettings.setRhythmHaptics(context, hapticsEnabled)
        publishHaptics()
    }

    private fun createHaptics() {
        releaseHaptics()
        for (id in sessionIds) {
            val generator = runCatching { HapticGenerator.create(id) }.getOrNull() ?: continue
            val result = runCatching { generator.setEnabled(true) }.getOrDefault(AudioEffect.ERROR)
            if (result == AudioEffect.SUCCESS) {
                haptics.add(generator)
            } else {
                runCatching { generator.release() }
            }
        }
    }

    /**
     * Attaches the generators again a moment after a change that gives the
     * player a new audio track. The short wait lets the new track start first.
     */
    private fun rearmHapticsSoon() {
        if (released || !hapticsEnabled || !hapticsAvailable) return
        mainHandler.removeCallbacks(rearmHaptics)
        mainHandler.postDelayed(rearmHaptics, HAPTICS_REARM_DELAY_MS)
    }

    private fun releaseHaptics() {
        mainHandler.removeCallbacks(rearmHaptics)
        haptics.forEach { generator ->
            runCatching {
                generator.setEnabled(false)
                generator.release()
            }
        }
        haptics.clear()
    }

    private fun publishHaptics() {
        RhythmHapticsSession.publish(
            available = hapticsAvailable,
            enabled = hapticsAvailable && hapticsEnabled && haptics.isNotEmpty(),
        )
    }

    private companion object {
        /** How long after a new track or output the generators are attached again. */
        const val HAPTICS_REARM_DELAY_MS = 250L
    }
}
