package app.nacre.player.system

import android.os.Bundle
import androidx.media3.session.SessionCommand

/**
 * The custom MediaSession commands for system integration: choosing an audio
 * output, turning rhythm haptics on or off, and the actions of the Quick
 * Settings tiles (play/pause, shuffle all, play the last queue).
 *
 * The app's UI and the tiles send them through a MediaController.
 * PlaybackService advertises them to controllers and passes them to
 * [SystemIntegrationController], so the session stays the one route in.
 */
object SystemCommands {
    private const val PREFIX = "app.nacre.player.action.SYSTEM_"

    const val ACTION_SELECT_OUTPUT = PREFIX + "SELECT_OUTPUT"
    const val ACTION_SET_HAPTICS = PREFIX + "SET_HAPTICS"
    const val ACTION_SET_HEADSET_RESUME = PREFIX + "SET_HEADSET_RESUME"
    const val ACTION_TILE_PLAY_MUSIC = PREFIX + "TILE_PLAY_MUSIC"
    const val ACTION_TILE_SHUFFLE_ALL = PREFIX + "TILE_SHUFFLE_ALL"
    const val ACTION_TILE_LAST_QUEUE = PREFIX + "TILE_LAST_QUEUE"
    const val ACTION_RELOAD_SETTINGS = PREFIX + "RELOAD_SETTINGS"

    const val EXTRA_DEVICE_ID = "app.nacre.player.extra.SYSTEM_DEVICE_ID"
    const val EXTRA_ENABLED = "app.nacre.player.extra.SYSTEM_ENABLED"

    /** A device id that stands for "follow the phone's routing again". */
    const val DEVICE_SYSTEM_DEFAULT = -1

    val selectOutput = SessionCommand(ACTION_SELECT_OUTPUT, Bundle.EMPTY)
    val setHaptics = SessionCommand(ACTION_SET_HAPTICS, Bundle.EMPTY)
    val setHeadsetResume = SessionCommand(ACTION_SET_HEADSET_RESUME, Bundle.EMPTY)
    val tilePlayMusic = SessionCommand(ACTION_TILE_PLAY_MUSIC, Bundle.EMPTY)
    val tileShuffleAll = SessionCommand(ACTION_TILE_SHUFFLE_ALL, Bundle.EMPTY)
    val tileLastQueue = SessionCommand(ACTION_TILE_LAST_QUEUE, Bundle.EMPTY)
    val reloadSettings = SessionCommand(ACTION_RELOAD_SETTINGS, Bundle.EMPTY)

    val all: List<SessionCommand> = listOf(
        selectOutput,
        setHaptics,
        setHeadsetResume,
        tilePlayMusic,
        tileShuffleAll,
        tileLastQueue,
        reloadSettings,
    )

    fun isSystemCommand(command: SessionCommand): Boolean =
        all.any { it.customAction == command.customAction }
}
