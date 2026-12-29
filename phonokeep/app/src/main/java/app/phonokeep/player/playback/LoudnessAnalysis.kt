package app.phonokeep.player.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.LibraryCache
import app.phonokeep.player.settings.LoudnessStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Runs the local EBU R128 analysis outside the player.
 *
 * - On demand ([startNow]): analyses every song in the loaded library that has
 *   no saved result yet, or whose file changed since it was analysed.
 * - In the background while charging ([setChargingWatch]): listens for power
 *   changes and runs the same pass while the phone is charging. Unplugging
 *   stops the pass; plugging in again picks up where it left off.
 *
 * Progress is published in [state] for Settings. Results go to [LoudnessStore]
 * with the file's size and change time, so they are reused after a restart
 * and recomputed when the file changes.
 */
object LoudnessAnalysis {
    /** Progress of the analysis pass. */
    data class State(
        val running: Boolean = false,
        val chargingRun: Boolean = false,
        val total: Int = 0,
        val done: Int = 0,
        val currentTitle: String = "",
        val currentFraction: Float = 0f,
    ) {
        /** Overall progress from 0 to 1, for the progress bar in Settings. */
        val progress: Float
            get() = if (total <= 0) 0f else ((done + currentFraction) / total).coerceIn(0f, 1f)
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var jobIsCharging = false
    private var receiver: BroadcastReceiver? = null
    private var appContext: Context? = null
    private var watchEnabled = false

    /**
     * Turns the charging watch on or off. With it on, missing analyses run
     * while the phone charges; with it off the watch is removed and a running
     * charging pass stops. An on-demand pass is not affected.
     */
    fun setChargingWatch(context: Context, enabled: Boolean) {
        val app = context.applicationContext
        appContext = app
        watchEnabled = enabled
        if (enabled) {
            if (receiver == null) {
                val listener = object : BroadcastReceiver() {
                    override fun onReceive(c: Context?, intent: Intent?) {
                        onPowerChanged()
                    }
                }
                val filter = IntentFilter().apply {
                    addAction(Intent.ACTION_POWER_CONNECTED)
                    addAction(Intent.ACTION_POWER_DISCONNECTED)
                    addAction(Intent.ACTION_BATTERY_CHANGED)
                    addAction(Intent.ACTION_BATTERY_LOW)
                    addAction(Intent.ACTION_BATTERY_OKAY)
                }
                runCatching { app.registerReceiver(listener, filter) }.onSuccess { receiver = listener }
            }
            onPowerChanged()
        } else {
            receiver?.let { runCatching { app.unregisterReceiver(it) } }
            receiver = null
            if (jobIsCharging) cancel()
        }
    }

    /** Starts an on-demand pass over the loaded library: songs without a current analysis. */
    fun startNow(context: Context) {
        val app = context.applicationContext
        appContext = app
        if (job?.isActive == true) return
        jobIsCharging = false
        launchAnalysis(app, LibraryCache.tracks)
    }

    /**
     * Retries a charging pass when the library finishes loading. A watch that
     * started while the phone was already charging and the library was empty
     * would otherwise wait for another power event.
     */
    fun notifyLibraryLoaded() {
        onPowerChanged()
    }

    /** Stops a running pass (on-demand or charging). */
    fun cancel() {
        job?.cancel()
        job = null
        jobIsCharging = false
        _state.value = State()
    }

    private fun onPowerChanged() {
        val app = appContext ?: return
        if (!watchEnabled) return
        val charging = runCatching {
            app.getSystemService(BatteryManager::class.java)?.isCharging == true
        }.getOrDefault(false)
        if (charging) {
            if (job?.isActive != true) {
                jobIsCharging = true
                launchAnalysis(app, LibraryCache.tracks)
            }
        } else if (jobIsCharging) {
            cancel()
        }
    }

    private fun launchAnalysis(context: Context, tracks: List<Track>) {
        LoudnessStore.ensureLoaded(context)
        val pending = tracks.filter { needsLoudnessAnalysis(it, LoudnessStore.get(it)) }
        if (pending.isEmpty()) {
            jobIsCharging = false
            _state.value = State()
            return
        }
        val charging = jobIsCharging
        _state.value = State(running = true, chargingRun = charging, total = pending.size)
        lateinit var newJob: Job
        newJob = scope.launch(start = CoroutineStart.LAZY) {
            try {
                var done = 0
                for (track in pending) {
                    if (!isActive) break
                    _state.value = State(
                        running = true,
                        chargingRun = charging,
                        total = pending.size,
                        done = done,
                        currentTitle = track.title,
                        currentFraction = 0f,
                    )
                    val result = LoudnessAnalyzer.analyze(
                        context = context,
                        uri = Uri.parse(track.uri),
                        onProgress = { fraction ->
                            _state.value = _state.value.copy(currentFraction = fraction)
                        },
                        isCancelled = { !isActive },
                    )
                    if (!isActive) break
                    if (result != null && result.lufs.isFinite() && result.peak.isFinite()) {
                        LoudnessStore.put(context, track, result.lufs, result.peak)
                    }
                    done++
                }
                if (isActive) {
                    _state.value = State(
                        running = false,
                        chargingRun = charging,
                        total = pending.size,
                        done = done,
                    )
                }
            } finally {
                if (job === newJob) {
                    job = null
                    jobIsCharging = false
                }
            }
        }
        job = newJob
        newJob.start()
    }
}
