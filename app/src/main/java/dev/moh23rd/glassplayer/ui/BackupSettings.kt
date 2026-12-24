package dev.moh23rd.glassplayer.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.backup.BackupAnalysis
import dev.moh23rd.glassplayer.backup.BackupException
import dev.moh23rd.glassplayer.backup.BackupStore
import dev.moh23rd.glassplayer.backup.RestoreHistoryEntry
import dev.moh23rd.glassplayer.backup.backupErrorMessage
import dev.moh23rd.glassplayer.backup.backupWarningText
import dev.moh23rd.glassplayer.backup.groupedWarnings
import dev.moh23rd.glassplayer.backup.restoreCountsSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The Backup and restore card in Settings → About. Export and import use the
 * system file picker, so the listener chooses where the backup lives and no
 * network is used. The optional passphrase encrypts the file with AES-256-GCM;
 * with no passphrase the backup is plain readable JSON. Import first shows a
 * preview of what will be restored and grouped warnings (missing songs,
 * skipped records), then restores and adds the restore history entry.
 *
 * Plain Material; no glass. Text is English like the other older Settings cards.
 */
@Composable
fun BackupSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var passphrase by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<BackupAnalysis?>(null) }
    var pendingSource by remember { mutableStateOf("") }
    var history by remember { mutableStateOf(BackupStore.history(context)) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val pass = passphrase
        scope.launch {
            busy = true
            error = ""
            status = ""
            try {
                withContext(Dispatchers.IO) {
                    val backup = BackupStore.buildBackupText(context, pass)
                    BackupStore.writeText(context, uri, backup)
                }
                status = if (pass.isEmpty()) {
                    "Plain backup exported."
                } else {
                    "Protected backup exported."
                }
            } catch (e: Exception) {
                error = "The backup could not be exported: " + (e.message ?: "unknown error")
            }
            busy = false
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val pass = passphrase
        scope.launch {
            busy = true
            error = ""
            status = ""
            try {
                val source = BackupStore.displayName(context, uri)
                val text = withContext(Dispatchers.IO) { BackupStore.readText(context, uri) }
                val analysis = withContext(Dispatchers.Default) { BackupStore.prepareImport(text, pass) }
                pendingSource = source
                pending = analysis
            } catch (e: BackupException) {
                error = backupErrorMessage(e.error)
            } catch (e: Exception) {
                error = "The backup could not be read: " + (e.message ?: "unknown error")
            }
            busy = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "Back up your settings and music data to a file you choose. Backups stay on the phone " +
                "or in the location you pick; nothing is sent over the internet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "Includes preferences, playlists, favourites, bookmarks, imported lyrics, custom " +
                "transitions and listening stats. Liked songs are matched by title, artist and album " +
                "when you restore.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = passphrase,
            onValueChange = {
                passphrase = it
                error = ""
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Passphrase (optional)") },
            supportingText = {
                Text(
                    "Leave empty for a plain backup. With a passphrase the file is encrypted with " +
                        "AES-256-GCM; a lost passphrase cannot be recovered.",
                )
            },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            enabled = !busy,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
                onClick = {
                    error = ""
                    status = ""
                    exportLauncher.launch(BackupStore.suggestedFileName())
                },
                enabled = !busy,
                modifier = Modifier.weight(1f),
            ) {
                Text("Export backup")
            }
            OutlinedButton(
                onClick = {
                    error = ""
                    status = ""
                    importLauncher.launch(arrayOf("*/*"))
                },
                enabled = !busy,
                modifier = Modifier.weight(1f),
            ) {
                Text("Import backup")
            }
        }
        if (busy) {
            Text(
                text = "Working…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (error.isNotEmpty()) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (status.isNotEmpty()) {
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = "Restore history",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        if (history.isEmpty()) {
            Text(
                text = "No restores yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            history.forEach { entry -> HistoryRow(entry) }
            OutlinedButton(
                onClick = {
                    BackupStore.clearHistory(context)
                    history = emptyList()
                },
                enabled = !busy,
            ) {
                Text("Clear history")
            }
        }
    }

    val analysis = pending
    if (analysis != null) {
        RestorePreviewDialog(
            analysis = analysis,
            source = pendingSource,
            onDismiss = { pending = null },
            onConfirm = {
                val source = pendingSource
                pending = null
                scope.launch {
                    busy = true
                    error = ""
                    status = ""
                    try {
                        val entry = BackupStore.restore(context, analysis, source)
                        history = BackupStore.history(context)
                        status = "Backup restored. " + restoreCountsSummary(entry.counts)
                    } catch (e: Exception) {
                        error = "The backup could not be restored: " + (e.message ?: "unknown error")
                    }
                    busy = false
                }
            },
        )
    }
}

@Composable
private fun HistoryRow(entry: RestoreHistoryEntry) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = formatHistoryTime(entry.atSec) + " · " + entry.source,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = (if (entry.encrypted) "Protected backup" else "Plain backup") + " · " +
                restoreCountsSummary(entry.counts),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (entry.warningCount > 0) {
            Text(
                text = "Skipped or missing items: ${entry.warningCount}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RestorePreviewDialog(
    analysis: BackupAnalysis,
    source: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val groups = remember(analysis) { groupedWarnings(analysis.warnings) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restore backup?") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "From: " + source + (if (analysis.encrypted) " (protected)" else " (plain)"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "This replaces your saved settings and data with the contents of the backup.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "What will be restored",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = restoreCountsSummary(analysis.counts),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (groups.isNotEmpty()) {
                    Text(
                        text = "Warnings",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    groups.forEach { group ->
                        Text(
                            text = group.category.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        group.warnings.forEach { warning ->
                            Text(
                                text = "• " + backupWarningText(warning.code, warning.count),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Restore")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

private fun formatHistoryTime(atSec: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(atSec * 1000L))
