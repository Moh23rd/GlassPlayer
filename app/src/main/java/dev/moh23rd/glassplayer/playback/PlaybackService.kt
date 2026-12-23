package dev.moh23rd.glassplayer.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.moh23rd.glassplayer.MainActivity
import dev.moh23rd.glassplayer.player.effectiveRepeatMode
import dev.moh23rd.glassplayer.player.toPlayerRepeatMode
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.sleep.SleepTimerCommands
import dev.moh23rd.glassplayer.sleep.SleepTimerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Holds the one ExoPlayer and its MediaSession, so playback keeps going when
 * the app is in the background or the screen is off.
 *
 * The ExoPlayer handles audio focus itself (`handleAudioFocus = true`): it
 * pauses for calls and other audio, lowers its volume for short sounds, and
 * pauses when headphones are unplugged (`setHandleAudioBecomingNoisy`).
 * MediaSessionService shows the media notification (play/pause, previous,
 * next) and the lock screen controls, and keeps them in sync with the player.
 * The session's [TrackArtworkLoader] gives both the cover from the audio
 * file's embedded picture.
 *
 * The sleep timer runs here too ([SleepTimerController]). The UI changes it
 * through custom session commands, but the countdown and fade-out jobs live
 * in the service, so the timer keeps working when the app is closed and the
 * screen is off.
 *
 * The session talks to [PlayPauseFadePlayer], which wraps the ExoPlayer and
 * ramps the volume on play and pause. Repeat and the circular queue are saved
 * settings; the player gets the effective repeat mode as soon as it is built,
 * so wrapping at the end of the queue also works with the app closed.
 */
class PlaybackService : MediaSessionService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null
    private var artworkLoader: TrackArtworkLoader? = null
    private var sleepTimer: SleepTimerController? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            // Hold a partial wake lock while music plays, so the sleep timer
            // fires on time with the screen off.
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        player.repeatMode = effectiveRepeatMode(
            AppSettings.repeatMode(this),
            AppSettings.circularQueue(this),
        ).toPlayerRepeatMode()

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
            engine = player,
            scope = serviceScope,
            fadeDurationMs = { AppSettings.playPauseFadeMs(this) },
        )
        // The sleep timer fades the same engine volume, so it starts from and
        // returns to the volume the play/pause fader rests at.
        val timer = SleepTimerController(this, player, serviceScope, baseVolume = { fadePlayer.restedVolume() })
        sleepTimer = timer
        mediaSession = MediaSession.Builder(this, fadePlayer)
            .setSessionActivity(sessionActivity)
            .setBitmapLoader(loader)
            .setCallback(SleepTimerSessionCallback(timer))
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        sleepTimer?.release()
        sleepTimer = null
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

/** Advertises the sleep timer commands and passes them to [SleepTimerController]. */
private class SleepTimerSessionCallback(
    private val sleepTimer: SleepTimerController,
) : MediaSession.Callback {
    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): MediaSession.ConnectionResult {
        val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
            .buildUpon()
            .addSessionCommands(SleepTimerCommands.all)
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
        if (!SleepTimerCommands.isSleepCommand(customCommand)) {
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
        }
        sleepTimer.handleCommand(customCommand.customAction, args)
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }
}
