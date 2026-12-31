@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package app.phonokeep.player.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.compose.runtime.snapshotFlow
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import app.phonokeep.player.artwork.ArtworkLoader
import app.phonokeep.player.i18n.AppLocaleStore
import app.phonokeep.player.mixes.MixStore
import app.phonokeep.player.player.PlaybackSync
import app.phonokeep.player.player.TrackMediaItem
import app.phonokeep.player.player.effectiveRepeatMode
import app.phonokeep.player.player.toPlayerRepeatMode
import app.phonokeep.player.playlist.PlaylistStore
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.settings.LikedStore
import app.phonokeep.player.settings.LoudnessStore
import app.phonokeep.player.sleep.SleepTimerCommands
import app.phonokeep.player.sleep.SleepTimerController
import app.phonokeep.player.stats.StatsStore
import app.phonokeep.player.system.LastQueueKeeper
import app.phonokeep.player.system.SystemCommands
import app.phonokeep.player.system.SystemIntegrationController
import app.phonokeep.player.widget.WidgetSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Holds the playback engine and its MediaSession, so playback keeps going
 * when the app is in the background or the screen is off.
 *
 * The session talks to [PlayPauseFadePlayer], which ramps the volume on play
 * and pause. Under it sits [CrossfadePlayer], which owns two ExoPlayer decks
 * behind one logical Player: it crossfades natural song changes, handles
 * audio focus for both decks, and pauses when headphones are unplugged.
 * [CrossfadeConfig] is read from the saved settings for every transition, so
 * changing the crossfade switch, length, curve or a song-pair rule applies
 * without a service restart. Repeat and the circular queue are saved settings
 * too; the player gets the effective repeat mode as soon as it is built, so
 * wrapping at the end of the queue also works with the app closed.
 *
 * MediaSessionService shows the media notification (play/pause, previous,
 * next) and the lock screen controls, and keeps them in sync with the player.
 * The session's [TrackArtworkLoader] gives both the cover from the audio
 * file's embedded picture.
 *
 * The sleep timer runs here too ([SleepTimerController]). The UI changes it
 * through custom session commands, but the countdown and fade-out jobs live
 * in the service, so the timer keeps working when the app is closed and the
 * screen is off. Its end-of-track hold goes through the crossfade player, so
 * no crossfade starts while the hold is armed.
 *
 * The playback tools ([PlaybackToolsController]) also live here: skip
 * silence, playback speed and A-B repeat. The speed and A-B loop keep working
 * with the app closed and the screen off, and the Previous button and
 * auto-play on skip settings are read from the saved settings on every skip,
 * so they apply to the notification, the lock screen and headphones too.
 *
 * The equaliser ([EqualizerController]) also lives here: its audio effects
 * attach to the two decks' audio sessions, so it keeps working across a
 * crossfade and with the app closed. ReplayGain gain is read for each song
 * from the saved settings and the song's tags or saved local loudness result
 * and set in the decks' audio sink.
 *
 * The system integration ([SystemIntegrationController]) lives here too: the
 * audio output picker's preferred output, headset resume, Bluetooth
 * auto-play and the Quick Settings tile actions.
 * [LastQueueKeeper] saves the queue, current song, position and playback
 * modes, so the system media resume card and the headset Play button can
 * bring the last queue back through Media3 playback resumption
 * ([PlaybackSessionCallback.onPlaybackResumption]).
 * [LongTrackKeeper] saves the position of each long track (15 minutes or
 * more), resumes it there the next time it plays, and clears it when the
 * track ends.
 *
 * The service is a [MediaLibraryService]: its session ([CarLibrary]) offers a
 * browse tree (Artists, Albums, Playlists and the personal mixes) to the
 * controllers Media3 trusts, so Android Auto, Android Automotive OS and voice
 * assistants can browse the library, search it and start any song, artist,
 * album, playlist or mix. Other apps keep the transport controls only.
 */
class PlaybackService : MediaLibraryService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaLibrarySession? = null
    private var carLibrary: CarLibrary? = null
    private var artworkLoader: TrackArtworkLoader? = null
    private var sleepTimer: SleepTimerController? = null
    private var playbackTools: PlaybackToolsController? = null
    private var equalizer: EqualizerController? = null
    private var systemIntegration: SystemIntegrationController? = null
    private var lastQueueKeeper: LastQueueKeeper? = null
    private var longTrackKeeper: LongTrackKeeper? = null
    private var widgetSync: WidgetSync? = null
    private var notificationSync: (() -> Unit)? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val crossfadePlayer = CrossfadePlayer(
            context = this,
            scope = serviceScope,
            config = { AppSettings.crossfadeConfig(this) },
            toolsConfig = {
                PlaybackToolsConfig(
                    previousButtonMode = AppSettings.previousButtonMode(this),
                    autoPlayOnSkip = AppSettings.autoPlayOnSkip(this),
                )
            },
            replayGainFor = { item -> replayGainVolumeFor(item) },
        )
        crossfadePlayer.repeatMode = effectiveRepeatMode(
            AppSettings.repeatMode(this),
            AppSettings.circularQueue(this),
        ).toPlayerRepeatMode()
        val tools = PlaybackToolsController(
            context = this,
            player = crossfadePlayer,
            scope = serviceScope,
        )
        playbackTools = tools
        LoudnessStore.load(this)
        // The notification's Like button reads and changes the same liked songs as the app.
        LikedStore.load(this)
        // The browse tree also serves the car and voice assistants when the service starts
        // without the app screen in front, so it loads the stores it reads itself.
        AppSettings.load(this)
        MixStore.load(this)
        PlaylistStore.load(this)
        StatsStore.load(this)
        // The notification uses the app's own small icon and adds Like and Repeat. On Android 12
        // and older its text follows the saved app language through a localized context.
        setMediaNotificationProvider(PhonokeepNotificationProvider(AppLocaleStore.localizedContext(this)))
        val eq = EqualizerController(
            context = this,
            sessionIdA = crossfadePlayer.deckAAudioSessionId,
            sessionIdB = crossfadePlayer.deckBAudioSessionId,
        )
        equalizer = eq

        // The notification and the lock screen load the cover through this
        // loader, using each item's artworkUri (its audio file).
        val loader = TrackArtworkLoader(this)
        artworkLoader = loader
        val fadePlayer = PlayPauseFadePlayer(
            engine = crossfadePlayer,
            scope = serviceScope,
            fadeDurationMs = { AppSettings.playPauseFadeMs(this) },
        )
        // Crossfade and skip auto-play follow the logical paused state of the
        // fade player while a pause fade still lets the raw deck play.
        crossfadePlayer.isLogicallyPaused = { !fadePlayer.playWhenReady }
        // A skip that starts playback goes through the play/pause fade too.
        crossfadePlayer.startPlaybackAction = { fadePlayer.play() }
        // Outputs, headset resume, Bluetooth auto-play and the Quick Settings tile actions.
        val system = SystemIntegrationController(
            context = this,
            player = fadePlayer,
            engine = crossfadePlayer,
            scope = serviceScope,
            equalizer = eq,
        )
        systemIntegration = system
        // Saves the last queue for the system resume card and the tiles.
        lastQueueKeeper = LastQueueKeeper(this, fadePlayer, serviceScope)
        // Remembers where each long track was left, and resumes it there next time.
        // Resuming through seekInFade keeps a crossfade into the track going.
        longTrackKeeper = LongTrackKeeper(this, fadePlayer, serviceScope, seekTo = crossfadePlayer::seekInFade)
        // Keeps the home screen widget in step with playback, all in this one process.
        // The cover is loaded at the size of the largest placed widget, so it stays sharp.
        widgetSync = WidgetSync(this, fadePlayer, serviceScope) { uri, size ->
            ArtworkLoader.loadBitmapForUri(this, uri, size)
        }
        // The sleep timer fades the same logical volume the play/pause fader
        // rests at, and routes its pause-at-end hold through the crossfade
        // player so both agree on which deck is playing.
        val timer = SleepTimerController(
            context = this,
            player = crossfadePlayer,
            scope = serviceScope,
            baseVolume = { fadePlayer.restedVolume() },
            setPauseAtEnd = { crossfadePlayer.holdAtEndOfMediaItems = it },
        )
        sleepTimer = timer
        val notificationSync: () -> Unit = { refreshNotificationButtons() }
        this.notificationSync = notificationSync
        // The browse tree for Android Auto, Android Automotive OS and voice assistants.
        val library = CarLibrary(this, serviceScope, eq)
        carLibrary = library
        val callback = PlaybackSessionCallback(
            sleepTimer = timer,
            playbackTools = tools,
            equalizer = eq,
            system = system,
            library = library,
            onToggleLike = {
                val id = currentNotificationTrackId()
                if (id != null) {
                    LikedStore.toggle(this, id)
                    refreshNotificationButtons()
                }
            },
            onCycleRepeat = {
                val next = AppSettings.repeatMode(this).next()
                AppSettings.setRepeatMode(this, next)
                val effective = effectiveRepeatMode(next, AppSettings.circularQueue(this)).toPlayerRepeatMode()
                if (fadePlayer.repeatMode != effective) fadePlayer.repeatMode = effective
                // The app's repeat button follows the saved choice even when the
                // player's effective mode did not change (circular queue on).
                PlaybackSync.notifyChanged()
                refreshNotificationButtons()
            },
            onSettingsReloaded = { refreshNotificationButtons() },
        )
        val sessionBuilder = MediaLibrarySession.Builder(this, fadePlayer, callback)
            .setBitmapLoader(loader)
        // The notification and lock screen open the app through its launcher
        // activity when the app has one.
        packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
            sessionBuilder.setSessionActivity(
                PendingIntent.getActivity(
                    this,
                    0,
                    launch.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        }
        mediaSession = sessionBuilder.build()
        // Follow every way the liked state, the playing song or the repeat mode
        // can change, so the notification buttons never show stale icons.
        fadePlayer.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                refreshNotificationButtons()
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                refreshNotificationButtons()
            }
        })
        PlaybackSync.addListener(notificationSync)
        serviceScope.launch {
            snapshotFlow { LikedStore.ids }.collect { refreshNotificationButtons() }
        }
        serviceScope.launch {
            // Android 12 and older have no per-app language: when the language changes while
            // playback is running, rebuild the notification in the new language right away.
            val startedRevision = AppLocaleStore.revision
            snapshotFlow { AppLocaleStore.revision }.collect { revision ->
                if (revision != startedRevision) {
                    setMediaNotificationProvider(PhonokeepNotificationProvider(AppLocaleStore.localizedContext(this@PlaybackService)))
                    refreshNotificationButtons()
                }
            }
        }
        refreshNotificationButtons()
    }

    /** Id of the song now playing, or null when the queue is empty. */
    private fun currentNotificationTrackId(): Long? {
        val item = mediaSession?.player?.currentMediaItem ?: return null
        return runCatching { TrackMediaItem.toTrack(item)?.id }.getOrNull()
    }

    /** Rebuilds the Like and Repeat buttons of the notification for the current state. */
    private fun refreshNotificationButtons() {
        val session = mediaSession ?: return
        session.setMediaButtonPreferences(
            notificationButtons(AppLocaleStore.localizedContext(this), currentNotificationTrackId(), AppSettings.repeatMode(this)),
        )
    }

    /** The ReplayGain volume for [item]'s song, from its tags or its saved local loudness result. */
    private fun replayGainVolumeFor(item: MediaItem?): Float {
        val track = item?.let { TrackMediaItem.toTrack(it) } ?: return 1f
        val settings = AppSettings.replayGainSettings(this)
        if (settings.mode == ReplayGainMode.Off) return 1f
        val analysed = LoudnessStore.get(track)
        val info = LoudnessInfo(
            trackGainDb = track.rgTrackGainDb,
            albumGainDb = track.rgAlbumGainDb,
            trackPeak = track.rgTrackPeak,
            albumPeak = track.rgAlbumPeak,
            analysedLufs = analysed?.lufs,
            analysedPeak = analysed?.peak,
        )
        return replayGainVolume(info, settings)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaSession

    override fun onDestroy() {
        notificationSync?.let { PlaybackSync.removeListener(it) }
        notificationSync = null
        widgetSync?.release()
        widgetSync = null
        lastQueueKeeper?.release()
        lastQueueKeeper = null
        longTrackKeeper?.release()
        longTrackKeeper = null
        systemIntegration?.release()
        systemIntegration = null
        sleepTimer?.release()
        sleepTimer = null
        playbackTools?.release()
        playbackTools = null
        equalizer?.release()
        equalizer = null
        serviceScope.cancel()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        carLibrary = null
        artworkLoader?.release()
        artworkLoader = null
        super.onDestroy()
    }
}

/**
 * The player commands a controller from another app may use: the transport
 * buttons, every way to seek and skip, and reading the state. Since Media3
 * 1.11 a controller that is not trusted gets only the read-only commands
 * unless the session lists the rest, so a remote app (a watch, a car or a
 * media control app) could not move the song position and its slider sprang
 * back. Queue edits, speed, shuffle and repeat stay with the app.
 */
private val REMOTE_PLAYER_COMMANDS: Player.Commands = Player.Commands.Builder()
    .addAll(
        Player.COMMAND_PLAY_PAUSE,
        Player.COMMAND_PREPARE,
        Player.COMMAND_STOP,
        Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
        Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
        Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
        Player.COMMAND_SEEK_TO_PREVIOUS,
        Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        Player.COMMAND_SEEK_TO_NEXT,
        Player.COMMAND_SEEK_TO_MEDIA_ITEM,
        Player.COMMAND_SEEK_BACK,
        Player.COMMAND_SEEK_FORWARD,
        Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
        Player.COMMAND_GET_TIMELINE,
        Player.COMMAND_GET_METADATA,
        Player.COMMAND_GET_AUDIO_ATTRIBUTES,
        Player.COMMAND_GET_VOLUME,
        Player.COMMAND_GET_DEVICE_VOLUME,
        Player.COMMAND_GET_TEXT,
        Player.COMMAND_GET_TRACKS,
    )
    .build()

/**
 * Advertises the sleep timer, playback tools, equaliser, system commands and
 * the notification's Like and Repeat commands, and passes them to
 * [SleepTimerController], [PlaybackToolsController],
 * [EqualizerController], [SystemIntegrationController] and the service.
 * Also answers Media3 playback resumption (the system media resume card and
 * the headset Play button) with the last saved queue.
 *
 * It is also the media library callback: a trusted controller (the app, the
 * system, Android Auto, Android Automotive OS, assistants and controllers with
 * media content control) can browse the tree, search it and play a song or a
 * container; the work runs in [CarLibrary].
 */
private class PlaybackSessionCallback(
    private val sleepTimer: SleepTimerController,
    private val playbackTools: PlaybackToolsController,
    private val equalizer: EqualizerController,
    private val system: SystemIntegrationController,
    private val library: CarLibrary,
    private val onToggleLike: () -> Unit,
    private val onCycleRepeat: () -> Unit,
    private val onSettingsReloaded: () -> Unit,
) : MediaLibrarySession.Callback {
    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): MediaSession.ConnectionResult {
        // Only the app's own controllers (the UI, the notification, the tiles and the
        // widget) get the app's session commands, and only trusted controllers (which
        // include Android Auto, Android Automotive and assistants) get the library
        // commands that browse the tree. Another app gets the standard transport and
        // seek commands only.
        val sessionCommands = if (controller.isTrusted) {
            MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                .buildUpon()
                .apply {
                    addSessionCommands(SleepTimerCommands.all)
                    addSessionCommands(PlaybackToolsCommands.all)
                    addSessionCommands(EqualizerCommands.all)
                    addSessionCommands(SystemCommands.all)
                    addSessionCommands(NotificationCommands.all)
                }
                .build()
        } else {
            MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
        }
        return MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
            .setAvailableSessionCommands(sessionCommands)
            // A controller from another app gets the transport and seek commands too, so a
            // remote app can move the song position and skip like the notification does.
            .setAvailablePlayerCommands(
                if (controller.isTrusted) MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS else REMOTE_PLAYER_COMMANDS,
            )
            .build()
    }

    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle,
    ): ListenableFuture<SessionResult> {
        // The app's own commands change the app's state, so only a trusted controller
        // (this app, or the system) may run them; another app is refused here as well.
        if (!controller.isTrusted) return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
        when {
            customCommand.customAction == SystemCommands.ACTION_RELOAD_SETTINGS -> {
                // A backup restore replaced the saved settings while the service
                // kept running: reload every controller from the new values.
                sleepTimer.reloadFromSettings()
                playbackTools.reloadFromSettings()
                equalizer.reloadFromSettings()
                system.reloadFromSettings()
                onSettingsReloaded()
            }
            NotificationCommands.isNotificationCommand(customCommand) -> when (customCommand.customAction) {
                NotificationCommands.ACTION_TOGGLE_LIKE -> onToggleLike()
                NotificationCommands.ACTION_CYCLE_REPEAT -> onCycleRepeat()
                else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
            SleepTimerCommands.isSleepCommand(customCommand) ->
                sleepTimer.handleCommand(customCommand.customAction, args)
            PlaybackToolsCommands.isPlaybackToolsCommand(customCommand) ->
                playbackTools.handleCommand(customCommand.customAction, args)
            EqualizerCommands.isEqualizerCommand(customCommand) ->
                equalizer.handleCommand(customCommand.customAction, args)
            SystemCommands.isSystemCommand(customCommand) ->
                system.handleCommand(customCommand.customAction, args)
            else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
        }
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    override fun onPlaybackResumption(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        isForPlayback: Boolean,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = system.resumptionRequest()

    // --- Media library: the browse tree, search and playing browsed items ---------------

    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: MediaLibraryService.LibraryParams?,
    ): ListenableFuture<LibraryResult<MediaItem>> = library.future(browser) {
        LibraryResult.ofItem(library.toMediaItem(library.snapshot().root()), params)
    }

    override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: MediaLibraryService.LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = library.future(browser) {
        val children = library.snapshot().children(parentId)
            ?: return@future LibraryResult.ofError(SessionError.ERROR_BAD_VALUE, params)
        LibraryResult.ofItemList(browsePage(children, page, pageSize).map(library::toMediaItem), params)
    }

    override fun onGetItem(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String,
    ): ListenableFuture<LibraryResult<MediaItem>> = library.future(browser) {
        val entry = library.snapshot().item(mediaId)
            ?: return@future LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        LibraryResult.ofItem(library.toMediaItem(entry), null)
    }

    // Subscriptions are left to the Media3 default: it accepts every browsable item from
    // onGetItem and tells Media3 browsers the children changed right after they subscribe.

    override fun onSearch(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        params: MediaLibraryService.LibraryParams?,
    ): ListenableFuture<LibraryResult<Void>> = library.future(browser) {
        val count = library.snapshot().search(query).size
        session.notifySearchResultChanged(browser, query, count, params)
        LibraryResult.ofVoid(params)
    }

    override fun onGetSearchResult(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        page: Int,
        pageSize: Int,
        params: MediaLibraryService.LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = library.future(browser) {
        val results = library.snapshot().search(query)
        LibraryResult.ofItemList(browsePage(results, page, pageSize).map(library::toMediaItem), params)
    }

    override fun onAddMediaItems(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
    ): ListenableFuture<MutableList<MediaItem>> = library.addMediaItems(controller, mediaItems)

    override fun onSetMediaItems(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        // A queue started from the browse tree (car, voice) is a new listening context: it
        // plays in order, without the app's shuffle state or a playlist's equaliser override.
        // The app's own queue items come with their local URI and keep the app's state.
        if (controller.isTrusted && mediaItems.any { it.localConfiguration == null }) {
            library.resetAppState(session.player)
        }
        return library.setMediaItems(mediaItems, startIndex, startPositionMs)
    }
}
