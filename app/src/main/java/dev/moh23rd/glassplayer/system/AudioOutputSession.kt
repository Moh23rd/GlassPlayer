package dev.moh23rd.glassplayer.system

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One audio output as the picker shows it. */
data class AudioOutputOption(
    val id: Int,
    val name: String,
    val kind: AudioOutputKind,
    val isActive: Boolean,
)

/** What the output picker shows: the connected outputs and which one the app uses. */
data class AudioOutputSnapshot(
    val ready: Boolean = false,
    val outputs: List<AudioOutputOption> = emptyList(),
    val preferredId: Int? = null,
) {
    /** The output the app treats as active right now. */
    val active: AudioOutputOption? get() = outputs.firstOrNull { it.isActive }

    /** True while the app follows the phone's own audio routing. */
    val followsSystem: Boolean get() = preferredId == null
}

/**
 * In-process holder for the audio output list.
 *
 * [SystemIntegrationController] in PlaybackService is the only writer. The UI
 * reads [state] while the output sheet is open, so the list follows devices
 * as they connect and disconnect.
 */
object AudioOutputSession {
    private val _state = MutableStateFlow(AudioOutputSnapshot())
    val state: StateFlow<AudioOutputSnapshot> = _state.asStateFlow()

    fun publish(snapshot: AudioOutputSnapshot) {
        _state.value = snapshot
    }

    fun reset() {
        _state.value = AudioOutputSnapshot()
    }
}
