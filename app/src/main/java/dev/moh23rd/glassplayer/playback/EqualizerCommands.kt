package dev.moh23rd.glassplayer.playback

import android.os.Bundle
import androidx.media3.session.SessionCommand

/**
 * The custom MediaSession commands that drive the equaliser: on/off, preset
 * choice, a band level and reset.
 *
 * The app's UI sends them through its MediaController. PlaybackService
 * advertises them to controllers and passes them to [EqualizerController], so
 * the audio effect lives in the service next to the players it attaches to.
 */
object EqualizerCommands {
    private const val PREFIX = "dev.moh23rd.glassplayer.action.EQUALIZER_"

    const val ACTION_SET_ENABLED = PREFIX + "SET_ENABLED"
    const val ACTION_SELECT_PRESET = PREFIX + "SELECT_PRESET"
    const val ACTION_SET_BAND = PREFIX + "SET_BAND"
    const val ACTION_RESET = PREFIX + "RESET"
    const val ACTION_SET_OVERRIDE = PREFIX + "SET_OVERRIDE"

    const val EXTRA_ENABLED = "dev.moh23rd.glassplayer.extra.EQUALIZER_ENABLED"
    const val EXTRA_PRESET = "dev.moh23rd.glassplayer.extra.EQUALIZER_PRESET"
    const val EXTRA_BAND = "dev.moh23rd.glassplayer.extra.EQUALIZER_BAND"
    const val EXTRA_LEVEL_MB = "dev.moh23rd.glassplayer.extra.EQUALIZER_LEVEL_MB"

    /** True when a playlist equaliser is sent with [setOverride]; false returns to the app equaliser. */
    const val EXTRA_OVERRIDE_PRESENT = "dev.moh23rd.glassplayer.extra.EQUALIZER_OVERRIDE_PRESENT"
    const val EXTRA_OVERRIDE_NAME = "dev.moh23rd.glassplayer.extra.EQUALIZER_OVERRIDE_NAME"
    const val EXTRA_OVERRIDE_BANDS = "dev.moh23rd.glassplayer.extra.EQUALIZER_OVERRIDE_BANDS"

    val setEnabled = SessionCommand(ACTION_SET_ENABLED, Bundle.EMPTY)
    val selectPreset = SessionCommand(ACTION_SELECT_PRESET, Bundle.EMPTY)
    val setBand = SessionCommand(ACTION_SET_BAND, Bundle.EMPTY)
    val reset = SessionCommand(ACTION_RESET, Bundle.EMPTY)

    /** Uses a playlist's own equaliser (when present) instead of the app equaliser, or clears it. */
    val setOverride = SessionCommand(ACTION_SET_OVERRIDE, Bundle.EMPTY)

    val all: List<SessionCommand> = listOf(setEnabled, selectPreset, setBand, reset, setOverride)

    fun isEqualizerCommand(command: SessionCommand): Boolean =
        all.any { it.customAction == command.customAction }
}
