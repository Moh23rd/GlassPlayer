package app.nacre.player.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Redraws every Nacre widget from the saved snapshot and settings.
 * Updates run one at a time, on the main thread, from a small app-wide scope
 * so a widget can also redraw while PlaybackService is shutting down.
 */
object WidgetRefresh {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()
    private var queued = false

    /**
     * Asks for a redraw without waiting for it. Requests that arrive while a
     * redraw is running collapse into one more redraw, so the once-a-second
     * progress refresh never builds a queue on a slow phone.
     */
    fun request(context: Context) {
        val app = context.applicationContext
        scope.launch {
            if (queued) return@launch
            queued = true
            runCatching {
                mutex.withLock {
                    queued = false
                    updateAllWidgets(app)
                }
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
