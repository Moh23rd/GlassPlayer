package dev.moh23rd.glassplayer.player

import java.util.concurrent.CopyOnWriteArrayList

/**
 * In-process change notices from PlaybackService to a connected
 * [PlayerController]. The playback service and the app share one process, so
 * after a widget changes shuffle or repeat the service calls
 * [notifyChanged] and the app's queue and mode buttons follow at once, even
 * when the media player event itself did not change (for example repeat
 * Off → All while the circular queue is on).
 */
object PlaybackSync {
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    fun addListener(listener: () -> Unit) {
        if (listener !in listeners) listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun notifyChanged() {
        listeners.toList().forEach { listener -> runCatching { listener() } }
    }
}
