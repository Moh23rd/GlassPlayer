package app.phonokeep.player.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What the equaliser controls show.
 *
 * [ready] is false until the service has tried to build the audio effect;
 * [available] is false when the device has no system equaliser. [preset] is
 * [EQ_PRESET_CUSTOM] (-1) for the listener's own band levels, or an index
 * into [presetNames]. All levels are in millibels.
 */
data class EqualizerSnapshot(
    val ready: Boolean = false,
    val available: Boolean = false,
    val enabled: Boolean = false,
    val preset: Int = EQ_DEFAULT_PRESET,
    val presetNames: List<String> = emptyList(),
    val bandLevelsMb: List<Short> = emptyList(),
    val minLevelMb: Short = EQ_LEVEL_MIN_MB.toShort(),
    val maxLevelMb: Short = EQ_LEVEL_MAX_MB.toShort(),
    val bandCenterHz: List<Int> = emptyList(),
    val bandRangeHz: List<Pair<Int, Int>> = emptyList(),
    /** The name of the playlist whose own equaliser is active, or null when the app equaliser plays. */
    val overrideName: String? = null,
    /** The device's band levels for each entry in [presetNames], in the same order. */
    val presetBandLevels: List<List<Short>> = emptyList(),
)

/**
 * In-process holder for the equaliser state.
 *
 * [EqualizerController] in PlaybackService is the only writer. The Now
 * Playing sheet and the Settings card read [state], so they show the same
 * bands and preset the service is using.
 */
object EqualizerSession {
    private val _state = MutableStateFlow(EqualizerSnapshot())
    val state: StateFlow<EqualizerSnapshot> = _state.asStateFlow()

    fun publish(snapshot: EqualizerSnapshot) {
        _state.value = snapshot
    }

    fun reset() {
        _state.value = EqualizerSnapshot()
    }
}
