package app.phonokeep.player.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.phonokeep.player.diagnostics.DiagnosticEntry
import app.phonokeep.player.diagnostics.DiagnosticsLog
import app.phonokeep.player.diagnostics.diagnosticLine
import app.phonokeep.player.diagnostics.formatDiagnostics
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import kotlinx.coroutines.delay

/**
 * The open "Diagnostics" section of Settings: a short note, the Copy button
 * and the logged warnings and errors, newest first. The Copy button sits above
 * the entries and the list has its own scroll box, so the button stays in view
 * when the buffer is full.
 *
 * Copy puts the same lines on the clipboard, one per entry (see
 * [formatDiagnostics]). Nothing is sent anywhere: the text leaves the phone
 * only when the listener pastes it into a bug report.
 */
@Composable
internal fun DiagnosticsPanel() {
    val context = LocalContext.current
    val colors = CodaTheme.colors
    val entries = DiagnosticsLog.entries
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2_000)
            copied = false
        }
    }
    CodaText(
        "The last warnings and errors from the library, tag edits and app updates. They stay on this phone.",
        style = CodaType.Secondary,
        color = colors.textSecondary,
        modifier = Modifier.padding(bottom = 8.dp),
    )
    if (entries.isEmpty()) {
        CodaText(
            "No warnings or errors yet",
            style = CodaType.Secondary,
            color = colors.textSecondary,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        return
    }
    PlayPill(
        text = if (copied) "Copied" else "Copy",
        onClick = { if (copyDiagnostics(context, entries)) copied = true },
        icon = null,
        modifier = Modifier.fillMaxWidth(),
    )
    Box(Modifier.height(10.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 240.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        // Newest first, the same order the Copy button uses.
        entries.asReversed().forEach { entry ->
            CodaText(
                diagnosticLine(entry),
                style = CodaType.Caption,
                color = colors.textSecondary,
                modifier = Modifier.padding(vertical = 3.dp),
            )
        }
    }
}

/** Copies the diagnostics log to the clipboard, newest entry first, one line per entry. Returns true when the text was copied. */
private fun copyDiagnostics(context: Context, entries: List<DiagnosticEntry>): Boolean {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
    return runCatching {
        clipboard.setPrimaryClip(ClipData.newPlainText("diagnostics", formatDiagnostics(entries)))
    }.isSuccess
}
