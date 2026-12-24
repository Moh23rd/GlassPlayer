package dev.moh23rd.glassplayer.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Redraws every Glass Player widget from the saved snapshot and settings.
 * Updates run one at a time, on the main thread, from a small app-wide scope
 * so a widget can also redraw while PlaybackService is shutting down.
 */
object WidgetRefresh {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()

    /** Asks for a redraw without waiting for it. */
    fun request(context: Context) {
        val app = context.applicationContext
        scope.launch {
            runCatching {
                mutex.withLock { updateAllWidgets(app) }
            }
        }
    }

    /** Redraws every widget and waits for it to finish. */
    suspend fun updateAll(context: Context) {
        val app = context.applicationContext
        runCatching {
            mutex.withLock { updateAllWidgets(app) }
        }
    }

    private suspend fun updateAllWidgets(context: Context) {
        BarWidget().updateAll(context)
        ControlsWidget().updateAll(context)
        GridWidget().updateAll(context)
        PillWidget().updateAll(context)
        LyricsWidget().updateAll(context)
    }
}
