package app.phonokeep.player.diagnostics

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.phonokeep.player.settings.AppSettings

/**
 * The local diagnostics log: the last warnings and errors from the library
 * load, tag saves and update installs (see [DiagnosticsLogic]). Settings shows
 * [entries] and has a Copy button for a bug report.
 *
 * The buffer stays on the phone. It lives in the app settings (see
 * [encodeDiagnostics]) and is never sent anywhere. [entries] is Compose state,
 * so an open Settings page shows a new entry at once.
 *
 * Calls come from the main thread and from background work (the library load
 * and tag saves run on IO threads), so every change is synchronized.
 */
object DiagnosticsLog {
    private val lock = Any()

    /** The logged entries, oldest first. */
    var entries: List<DiagnosticEntry> by mutableStateOf(emptyList())
        private set

    private var loaded = false

    /** Reads the saved log. Call once when the app starts. */
    fun load(context: Context) {
        synchronized(lock) {
            entries = decodeDiagnostics(AppSettings.diagnosticsLog(context))
            loaded = true
        }
    }

    /** Adds a warning or error from [source] to the log, with [error] when there is one. */
    fun record(context: Context, source: String, detail: String, error: Throwable? = null) {
        val message = diagnosticMessage(detail, error)
        if (message.isEmpty()) return
        val app = context.applicationContext
        synchronized(lock) {
            if (!loaded) load(app)
            val next = addDiagnostic(entries, DiagnosticEntry(System.currentTimeMillis(), source, message))
            if (next == entries) return
            entries = next
            AppSettings.setDiagnosticsLog(app, encodeDiagnostics(next))
        }
    }
}
