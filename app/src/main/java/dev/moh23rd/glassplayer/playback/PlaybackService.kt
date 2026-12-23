package dev.moh23rd.glassplayer.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dev.moh23rd.glassplayer.player.QueueController
import dev.moh23rd.glassplayer.player.TrackMediaItem
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.sleep.SleepTimerCommands
import dev.moh23rd.glassplayer.sleep.SleepTimerController
import dev.moh23rd.glassplayer.ui.MainActivity

/**
 * Hosts playback in the background.
 *
 * A [MediaSessionService] keeps the app playing when the screen is off or the
 * app's screens are closed, and exposes the session to the system media
 * controls: the media notification, the lock screen and Bluetooth/headset
 * buttons all talk to this one session. The session's player is the
 * [CrossfadePlayer], which runs two audio decks behind a single Player so
 * crossfades and song-pair transitions work while the service runs in the
 * background (including with the screen off).
 *
 * The play/pause fade wraps the crossfade player: the service body fades the
 * session volume through [PlayPauseFadePlayer], and the crossfade player
 * takes the current volume back out of the fade (`restedVolume`) as its base
 * level. Volume the sleep timer sets is therefore applied on top of the
 * crossfade without either fade overwriting the other.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private lateinit var serviceScope: kotlinx.coroutines.CoroutineScope
    private lateinit var crossfadePlayer: CrossfadePlayer
    private lateinit var fadePlayer: PlayPauseFadePlayer
    private lateinit var queueController: QueueController
    private lateinit var sleepTimer: SleepTimerController
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        serviceScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
        val settings = AppSettings(this)
        // The two-deck player under the session. It reads the crossfade
        // settings and song-pair rules from AppSettings and answers to the
        // same PlayPauseFadePlayer as before.
        crossfadePlayer = CrossfadePlayer(
            context = this,
            scope = serviceScope,
            config = { settings.crossfadeConfig },
        )
        fadePlayer = PlayPauseFadePlayer(
            engine = crossfadePlayer,
            scope = serviceScope,
            baseVolume = { crossfadePlayer.restedVolume() },
            beforeFade = { crossfadePlayer.releaseAudioFocusForFade() },
        )
        queueController = QueueController(
            player = crossfadePlayer,
            scope = serviceScope,
            loadTracks = { TrackMediaItem.loadAll(this) },
        )
        sleepTimer = SleepTimerController(
            context = this,
            player = crossfadePlayer,
            scope = serviceScope,
            baseVolume = { crossfadePlayer.restedVolume() },
            setPauseAtEnd = { hold -> crossfadePlayer.holdAtEndOfMediaItems = hold },
        )
        val session = MediaSession.Builder(this, crossfadePlayer)
            .setId(SESSION_ID)
            .setSessionActivity(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .setCallback(SessionCallback())
            .build()
        mediaSession = session
        addSession(session)
        session.setSessionExtras(SleepTimerCommands.extras())
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        val session = mediaSession ?: return null
        if (controllerInfo.packageName == packageName) return session
        if (session.isMediaNotificationController(controllerInfo)) return session
        if (session.isMediaButtonController(controllerInfo)) return session
        return null
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        sleepTimer.release()
        mediaSession?.run {
            release()
            mediaSession = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    /**
     * Stops the service when the system removes the session. This fires after
     * [onDestroy], when the session is already released.
     */
    override fun onSessionRemoved(session: MediaSession, controller: MediaSession.ControllerInfo) {
        stopSelf()
        super.onSessionRemoved(session, controller)
    }

    /** Handles the app's own sleep-timer commands and queue replacement. */
    private inner class SessionCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            return MediaSession.ConnectionResult.Accept(MEDIA_SESSION_FLAGS_MASK)
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: androidx.media3.session.SessionCommand,
            args: android.os.Bundle,
        ): com.google.common.util.concurrent.ListenableFuture<android.os.Bundle> {
            return when (customCommand.customAction) {
                SleepTimerCommands.ACTION_PREFIX -> {
                    sleepTimer.handleCommand(args.getString(SleepTimerCommands.EXTRA_ACTION).orEmpty(), args)
                    com.google.common.util.concurrent.Futures.immediateFuture(android.os.Bundle())
                }
                QueueCommands.ACTION_SET_QUEUE -> {
                    val items = TrackMediaItem.fromTrackIds(args.getStringArrayList(QueueCommands.EXTRA_TRACK_IDS).orEmpty())
                    queueController.replaceQueue(items, args.getInt(QueueCommands.EXTRA_START_INDEX, 0), args.getLong(QueueCommands.EXTRA_START_POSITION_MS, 0L))
                    com.google.common.util.concurrent.Futures.immediateFuture(android.os.Bundle())
                }
                else -> super.onCustomCommand(session, controller, customCommand, args)
            }
        }
    }

    private companion object {
        const val SESSION_ID = "glass_player"
    }
}
