package dev.moh23rd.glassplayer.system

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What the Rhythm haptics setting shows: whether this phone supports rhythm
 * haptics, and whether it is on.
 */
data class RhythmHapticsSnapshot(
    val available: Boolean = false,
    val enabled: Boolean = false,
)

/**
 * In-process holder for the rhythm haptics state.
 *
 * [SystemIntegrationController] in PlaybackService is the only writer. The
 * Settings switch reads [state], so it shows whether the phone has a haptic
 * generator as soon as the service is connected.
 */
object RhythmHapticsSession {
    private val _state = MutableStateFlow(RhythmHapticsSnapshot())
    val state: StateFlow<RhythmHapticsSnapshot> = _state.asStateFlow()

    fun publish(available: Boolean, enabled: Boolean) {
        _state.value = RhythmHapticsSnapshot(available = available, enabled = enabled)
    }

    fun reset() {
        _state.value = RhythmHapticsSnapshot()
    }
}
