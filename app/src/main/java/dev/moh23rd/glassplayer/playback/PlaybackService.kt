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
import dev.moh23rd.glassplayer.MainActivity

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
 */
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var artworkLoader: TrackArtworkLoader? = null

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
            .build()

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
        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .setBitmapLoader(loader)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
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
