package dev.moh23rd.glassplayer.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.formatTime
import dev.moh23rd.glassplayer.lyrics.ImportedLyricsStore
import dev.moh23rd.glassplayer.lyrics.LYRICS_SYNC_FINE_STEP_MS
import dev.moh23rd.glassplayer.lyrics.LYRICS_SYNC_STEP_MS
import dev.moh23rd.glassplayer.lyrics.LyricsParser
import dev.moh23rd.glassplayer.lyrics.LyricsSource
import dev.moh23rd.glassplayer.lyrics.lyricsOffsetLabel
import dev.moh23rd.glassplayer.lyrics.searchLyrics
import dev.moh23rd.glassplayer.lyrics.shiftLyricsTimes
import dev.moh23rd.glassplayer.player.PlayerController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The largest lyrics file the Lyrics screen and its editor import, in bytes. */
const val MAX_LYRICS_IMPORT_BYTES = 512 * 1024

/**
 * Reads a lyrics text file (`.lrc`, `.ttml`, `.xml` or `.txt`) chosen with the
 * system file picker. Returns null when the file cannot be read. Nothing
 * leaves the phone.
 */
suspend fun readLyricsDocument(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            String(input.readNBytes(MAX_LYRICS_IMPORT_BYTES), Charsets.UTF_8).trimStart('\uFEFF')
        }
    }.getOrNull()
}

/**
 * The plain Material bottom sheet that edits the lyrics of [track], opened
 * from the edit button in the Lyrics top bar. It can:
 * - import a local `.lrc` or `.ttml` file into the editor,
 * - edit the lyrics text and its timings by hand,
 * - shift every time with the sync offset buttons (plus and minus, 0.5 s and
 *   0.1 s steps),
 * - search inside the lyrics and tap a matching line to seek to it,
 * - copy the text to the clipboard,
 * - reset the imported lyrics, so the tag or lyrics folder lyrics come back,
 * - save the text as this song's lyrics on this phone (imported lyrics).
 * Glass stays on the Lyrics screen controls; the sheet is plain Material.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LyricsEditorSheet(controller: PlayerController, track: Track, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val notify = rememberNotifier()
    val scope = rememberCoroutineScope()
    ImportedLyricsStore.ensureLoaded(context)
    val imported = ImportedLyricsStore.lyrics[track.id]
    var text by remember(track.id) { mutableStateOf("") }
    var offsetMs by remember(track.id) { mutableLongStateOf(0L) }
    var query by remember(track.id) { mutableStateOf("") }
    var loaded by remember(track.id) { mutableStateOf(false) }

    // Load the lyrics the screen shows now: imported text, else tags or the lyrics folder file.
    LaunchedEffect(track.id, imported) {
        text = LyricsSource.loadRaw(context, track).orEmpty()
        offsetMs = 0L
        loaded = true
    }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = readLyricsDocument(context, uri)?.trim()
                if (raw.isNullOrEmpty() || LyricsParser.parse(raw) == null) {
                    notify("No lyrics found in that file")
                } else {
                    text = raw
                    offsetMs = 0L
                    notify("Lyrics file loaded. Save to keep it.")
                }
            }
        }
    }

    val parsed = remember(text) { LyricsParser.parse(text) }
    val matches = remember(parsed, query) { parsed?.let { searchLyrics(it.lines, query) }.orEmpty() }
    val shift: (Long) -> Unit = { delta ->
        text = shiftLyricsTimes(text, delta)
        offsetMs += delta
    }
    val copyToClipboard: () -> Unit = {
        if (text.isBlank()) {
            notify("Nothing to copy")
        } else {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val copied = runCatching {
                clipboard?.setPrimaryClip(ClipData.newPlainText("Lyrics", text))
            }.isSuccess
            notify(if (copied) "Lyrics copied" else "Could not copy the lyrics")
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Edit lyrics",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${track.title} · ${track.artist}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = { importer.launch(arrayOf("*/*")) }) {
                    Text("Import file")
                }
                OutlinedButton(onClick = copyToClipboard) {
                    Text("Copy")
                }
                OutlinedButton(
                    enabled = imported != null,
                    onClick = {
                        ImportedLyricsStore.remove(context, track.id)
                        notify("Imported lyrics removed")
                    },
                ) {
                    Text("Reset imported lyrics")
                }
            }

            Text(
                text = "Sync offset: ${lyricsOffsetLabel(offsetMs)}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = { shift(-LYRICS_SYNC_STEP_MS) }) { Text("−0.5 s") }
                OutlinedButton(onClick = { shift(-LYRICS_SYNC_FINE_STEP_MS) }) { Text("−0.1 s") }
                OutlinedButton(onClick = { shift(LYRICS_SYNC_FINE_STEP_MS) }) { Text("+0.1 s") }
                OutlinedButton(onClick = { shift(LYRICS_SYNC_STEP_MS) }) { Text("+0.5 s") }
            }

            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    offsetMs = 0L
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 220.dp),
                label = { Text("Lyrics text (LRC, TTML or plain)") },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search in lyrics") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            )
            if (query.isNotBlank()) {
                val count = matches.size
                Text(
                    text = if (count == 0) {
                        "No matching lines"
                    } else {
                        "$count matching ${if (count == 1) "line" else "lines"}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val lines = parsed?.lines.orEmpty()
                matches.take(6).forEach { index ->
                    val line = lines.getOrNull(index) ?: return@forEach
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val time = line.timeMs
                                if (time != null) controller.seekTo(time)
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (line.timeMs != null) {
                            Text(
                                text = formatTime(line.timeMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(52.dp),
                            )
                        }
                        Text(
                            text = line.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (matches.size > 6) {
                    Text(
                        text = "and ${matches.size - 6} more",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    enabled = loaded && parsed != null,
                    onClick = {
                        val clean = text.trim()
                        if (clean.isEmpty() || LyricsParser.parse(clean) == null) {
                            notify("No lyrics found in this text")
                        } else {
                            ImportedLyricsStore.save(context, track.id, clean)
                            notify("Lyrics saved")
                            onDismiss()
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(50),
                ) {
                    Text("Save")
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }

            Text(
                text = "Edit LRC or TTML timings by hand, or shift every time with the offset buttons. " +
                    "Save keeps the text as this song's lyrics on this phone. Reset imported lyrics brings back " +
                    "the tag or lyrics folder text. Nothing leaves your phone.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
