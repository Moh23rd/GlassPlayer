package dev.moh23rd.glassplayer.playback

import android.os.Bundle
import androidx.media3.session.SessionCommand

/**
 * The custom MediaSession commands that drive the playback tools: skip
 * silence, playback speed and A-B repeat.
 *
 * The app's UI sends them through its MediaController. PlaybackService
 * advertises them to controllers and passes them to
 * [PlaybackToolsController], so the tools live in the service and the session
 * stays the one route in.
 */
object PlaybackToolsCommands {
    private const val PREFIX = "dev.moh23rd.glassplayer.action.PLAYBACK_TOOLS_"

    const val ACTION_SET_SKIP_SILENCE = PREFIX + "SET_SKIP_SILENCE"
    const val ACTION_SET_SPEED = PREFIX + "SET_SPEED"
    const val ACTION_AB_SET_A = PREFIX + "AB_SET_A"
    const val ACTION_AB_SET_B = PREFIX + "AB_SET_B"
    const val ACTION_AB_CLEAR = PREFIX + "AB_CLEAR"

    const val EXTRA_ENABLED = "dev.moh23rd.glassplayer.extra.PLAYBACK_TOOLS_ENABLED"
    const val EXTRA_SPEED = "dev.moh23rd.glassplayer.extra.PLAYBACK_TOOLS_SPEED"
    const val EXTRA_THIS_SONG_ONLY = "dev.moh23rd.glassplayer.extra.PLAYBACK_TOOLS_THIS_SONG_ONLY"

    val setSkipSilence = SessionCommand(ACTION_SET_SKIP_SILENCE, Bundle.EMPTY)
    val setSpeed = SessionCommand(ACTION_SET_SPEED, Bundle.EMPTY)
    val abSetA = SessionCommand(ACTION_AB_SET_A, Bundle.EMPTY)
    val abSetB = SessionCommand(ACTION_AB_SET_B, Bundle.EMPTY)
    val abClear = SessionCommand(ACTION_AB_CLEAR, Bundle.EMPTY)

    val all: List<SessionCommand> = listOf(setSkipSilence, setSpeed, abSetA, abSetB, abClear)

    fun isPlaybackToolsCommand(command: SessionCommand): Boolean =
        all.any { it.customAction == command.customAction }
}
