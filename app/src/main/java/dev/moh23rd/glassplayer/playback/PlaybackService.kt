package dev.moh23rd.glassplayer.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.moh23rd.glassplayer.MainActivity
import dev.moh23rd.glassplayer.player.TrackMediaItem
import dev.moh23rd.glassplayer.player.effectiveRepeatMode
import dev.moh23rd.glassplayer.player.toPlayerRepeatMode
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.settings.LoudnessStore
import dev.moh23rd.glassplayer.sleep.SleepTimerCommands
import dev.moh23rd.glassplayer.sleep.SleepTimerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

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
 */
class PlaybackService : MediaSessionService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null
    private var artworkLoader: TrackArtworkLoader? = null
    private var sleepTimer: SleepTimerController? = null
    private var playbackTools: PlaybackToolsController? = null
    private var equalizer: EqualizerController? = null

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
        val eq = EqualizerController(
            context = this,
            sessionIdA = crossfadePlayer.deckAAudioSessionId,
            sessionIdB = crossfadePlayer.deckBAudioSessionId,
        )
        equalizer = eq

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // The notification and the lock screen load the cover through this
        // loader, using each item's artworkUri (its audio file).
        val loader = TrackArtworkLoader(this)
        artworkLoader = loader
        val fadePlayer = PlayPauseFadePlayer(
            engine = crossfadePlayer,
            scope = serviceScope,
            fadeDurationMs = { AppSettings.playPauseFadeMs(this) },
        )
        // A skip that starts playback goes through the play/pause fade too.
        crossfadePlayer.startPlaybackAction = { fadePlayer.play() }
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
        mediaSession = MediaSession.Builder(this, fadePlayer)
            .setSessionActivity(sessionActivity)
            .setBitmapLoader(loader)
            .setCallback(PlaybackSessionCallback(timer, tools, eq))
            .build()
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

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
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
        artworkLoader?.release()
        artworkLoader = null
        super.onDestroy()
    }
}

/**
 * Advertises the sleep timer, playback tools and equaliser commands and
 * passes them to [SleepTimerController], [PlaybackToolsController] and
 * [EqualizerController].
 */
private class PlaybackSessionCallback(
    private val sleepTimer: SleepTimerController,
    private val playbackTools: PlaybackToolsController,
    private val equalizer: EqualizerController,
) : MediaSession.Callback {
    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): MediaSession.ConnectionResult {
        val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
            .buildUpon()
            .addSessionCommands(SleepTimerCommands.all)
            .addSessionCommands(PlaybackToolsCommands.all)
            .addSessionCommands(EqualizerCommands.all)
            .build()
        return MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
            .setAvailableSessionCommands(sessionCommands)
            .build()
    }

    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle,
    ): ListenableFuture<SessionResult> {
        when {
            SleepTimerCommands.isSleepCommand(customCommand) ->
                sleepTimer.handleCommand(customCommand.customAction, args)
            PlaybackToolsCommands.isPlaybackToolsCommand(customCommand) ->
                playbackTools.handleCommand(customCommand.customAction, args)
            EqualizerCommands.isEqualizerCommand(customCommand) ->
                equalizer.handleCommand(customCommand.customAction, args)
            else -> return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
        }
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }
}
