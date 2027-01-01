package app.phonokeep.player.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.hintText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phonokeep.player.R
import app.phonokeep.player.data.Track
import app.phonokeep.player.data.readAtMost
import app.phonokeep.player.library.formatTime
import app.phonokeep.player.lyrics.ExternalLyricsStore
import app.phonokeep.player.lyrics.ImportedLyricsStore
import app.phonokeep.player.lyrics.LYRICS_SYNC_FINE_STEP_MS
import app.phonokeep.player.lyrics.LYRICS_SYNC_STEP_MS
import app.phonokeep.player.lyrics.LyricsFolderScanner
import app.phonokeep.player.lyrics.LyricsParser
import app.phonokeep.player.lyrics.LyricsSource
import app.phonokeep.player.lyrics.lyricsFolderLabel
import app.phonokeep.player.lyrics.lyricsOffsetLabel
import app.phonokeep.player.lyrics.searchLyrics
import app.phonokeep.player.lyrics.shiftLyricsTimes
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The largest lyrics file the Lyrics screen and its editor import, in bytes. */
const val MAX_LYRICS_IMPORT_BYTES = 512 * 1024

/** Copies [text] to the system clipboard as plain lyrics text. True when the copy worked. */
fun copyLyricsText(context: Context, text: String): Boolean {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
    return runCatching { clipboard.setPrimaryClip(ClipData.newPlainText("Lyrics", text)) }.isSuccess
}

/**
 * Reads a lyrics text file (`.lrc`, `.ttml`, `.xml` or `.txt`) chosen with the
 * system file picker. Returns null when the file cannot be read. Nothing
 * leaves the phone.
 */
suspend fun readLyricsDocument(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            String(input.readAtMost(MAX_LYRICS_IMPORT_BYTES), Charsets.UTF_8).trimStart('\uFEFF')
        }
    }.getOrNull()
}

/**
 * Lyrics editor, opened from "Edit lyrics" in the song menus. It shows the
 * song's current lyrics text (imported, tags or the lyrics folder file), lets
 * the listener change it by hand, import a local `.lrc` or `.ttml` file, shift
 * every time with the sync offset buttons, search the lines and tap one to
 * seek to it, copy the text, or reset the imported lyrics. Save keeps the text
 * as this song's lyrics on this phone. Nothing leaves the phone.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LyricsEditorSheet(controller: CodaController, track: Track) {
    val context = controller.context
    val colors = CodaTheme.colors
    val scope = rememberCoroutineScope()
    ImportedLyricsStore.ensureLoaded(context)
    val imported = ImportedLyricsStore.lyrics[track.id]
    var text by remember(track.id) { mutableStateOf("") }
    var offsetMs by remember(track.id) { mutableLongStateOf(0L) }
    var query by remember(track.id) { mutableStateOf("") }
    var loaded by remember(track.id) { mutableStateOf(false) }
    var message by remember(track.id) { mutableStateOf<String?>(null) }
    var messageIsError by remember(track.id) { mutableStateOf(false) }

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
                    message = "No lyrics found in that file"
                    messageIsError = true
                } else {
                    text = raw
                    offsetMs = 0L
                    message = "Lyrics file loaded. Save to keep it."
                    messageIsError = false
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
        val copied = copyLyricsText(context, text)
        message = if (copied) "Copied" else "Could not copy the lyrics"
        messageIsError = !copied
    }

    SheetTitle("Edit lyrics")
    SheetNote("${track.title} · ${track.artist}")
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PillButton(
            text = "Import lyrics file",
            onClick = { importer.launch(arrayOf("*/*")) },
            icon = CodaIcons.UploadSimple,
        )
        PillButton(text = "Copy", onClick = copyToClipboard, enabled = text.isNotBlank())
        PillButton(
            text = "Reset imported lyrics",
            onClick = {
                ImportedLyricsStore.remove(context, track.id)
                message = "Imported lyrics removed"
                messageIsError = false
            },
            enabled = imported != null,
        )
    }
    val note = message
    if (note != null) {
        CodaText(
            note,
            style = CodaType.Secondary,
            color = if (messageIsError) colors.accent else colors.textSecondary,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 2.dp),
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CodaText("Sync offset", style = CodaType.Body, modifier = Modifier.weight(1f))
        CodaText(lyricsOffsetLabel(offsetMs), style = CodaType.Body, color = colors.textSecondary)
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PillButton("−0.5 s", onClick = { shift(-LYRICS_SYNC_STEP_MS) })
        PillButton("−0.1 s", onClick = { shift(-LYRICS_SYNC_FINE_STEP_MS) })
        PillButton("+0.1 s", onClick = { shift(LYRICS_SYNC_FINE_STEP_MS) })
        PillButton("+0.5 s", onClick = { shift(LYRICS_SYNC_STEP_MS) })
    }
    val fieldLabel = localizedText("Lyrics text")
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 8.dp)
            .heightIn(min = 140.dp, max = 220.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (text.isEmpty()) {
            CodaText(
                "Lyrics text",
                style = CodaType.Body,
                color = colors.textSecondary,
                maxLines = 1,
                modifier = Modifier.semantics { hideFromAccessibility() },
            )
        }
        BasicTextField(
            value = text,
            onValueChange = {
                text = it
                offsetMs = 0L
            },
            textStyle = CodaType.Secondary.copy(color = colors.text, fontFamily = FontFamily.Monospace, fontSize = 14.sp),
            cursorBrush = SolidColor(colors.accent),
            modifier = Modifier.fillMaxWidth().semantics { hintText = fieldLabel },
        )
    }
    CodaInput(
        value = query,
        onValueChange = { query = it },
        placeholder = "Search in lyrics",
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp),
    )
    if (query.isNotBlank()) {
        val lines = parsed?.lines.orEmpty()
        if (matches.isEmpty()) {
            SheetNote("No matching lines")
        } else {
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp)) {
                matches.take(6).forEach { index ->
                    val line = lines.getOrNull(index) ?: return@forEach
                    val time = line.timeMs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (time != null) Modifier.tap { controller.player.seekTo(time) } else Modifier)
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (time != null) {
                            CodaText(
                                formatTime(time),
                                style = CodaType.Caption,
                                color = colors.accent,
                                modifier = Modifier.width(52.dp),
                            )
                        }
                        CodaText(line.text, style = CodaType.Secondary, maxLines = 1)
                    }
                }
                if (matches.size > 6) {
                    SheetNote(localizedTemplate(R.string.ui_t_matching_more, (matches.size - 6).toString()))
                }
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PlayPill(
            text = "Save",
            onClick = {
                if (loaded) {
                    val clean = text.trim()
                    if (clean.isEmpty() || LyricsParser.parse(clean) == null) {
                        message = "No lyrics found in this text"
                        messageIsError = true
                    } else {
                        ImportedLyricsStore.save(context, track.id, clean)
                        controller.sheet = null
                    }
                }
            },
            icon = null,
            modifier = Modifier.weight(1f).alpha(if (loaded) 1f else 0.4f),
        )
        PillButton(text = "Cancel", onClick = { controller.sheet = null }, height = 44.dp)
    }
    SheetNote("Edit LRC or TTML times by hand, or shift every line with the offset buttons. Save keeps the lyrics on this phone. Nothing leaves your phone.")
}

/**
 * Lyrics folder: picks the folder that holds the `.lrc` and `.ttml` files with
 * the system folder picker, keeps the read permission, scans it for the songs
 * in the library and shows what the last scan found. Folder lyrics fill in on
 * the Lyrics screen when a song has no imported lyrics and no lyrics in its
 * tags. Nothing leaves the phone.
 */
@Composable
fun LyricsFolderSheet(controller: CodaController) {
    val context = controller.context
    val colors = CodaTheme.colors
    val scope = rememberCoroutineScope()
    val autoScan = AppSettings.lrcAutoScanState
    val folderUri = AppSettings.lrcFolderUriState
    val scanning = ExternalLyricsStore.scanning
    val scanned = ExternalLyricsStore.scanned
    val matchedSongs = ExternalLyricsStore.lyrics.size
    val tracks = controller.tracks
    var failed by remember { mutableStateOf(false) }

    val scan: (String) -> Unit = { uri ->
        if (uri.isNotBlank() && !ExternalLyricsStore.scanning) {
            scope.launch {
                failed = false
                LyricsFolderScanner.scan(context, uri, controller.tracks)
                failed = !ExternalLyricsStore.scanned
            }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            AppSettings.setLrcFolderUri(context, uri.toString())
            scan(uri.toString())
        }
    }

    SheetTitle("Lyrics folder")
    SheetNote(if (folderUri.isBlank()) "No lyrics folder chosen" else lyricsFolderLabel(folderUri))
    SheetToggle(
        "Scan the lyrics folder automatically",
        detail = "Read the folder for .lrc and .ttml files when the library loads",
        checked = autoScan,
    ) { AppSettings.setLrcAutoScan(context, it) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PillButton(
            text = if (folderUri.isBlank()) "Choose lyrics folder" else "Change folder",
            onClick = { folderPicker.launch(null) },
            icon = CodaIcons.Folder,
        )
        PillButton(
            text = "Scan now",
            onClick = { scan(folderUri) },
            enabled = folderUri.isNotBlank() && !scanning,
        )
    }
    val status = when {
        scanning -> "Searching lyrics folder…"
        folderUri.isBlank() -> "Choose the folder that holds your .lrc and .ttml files, then scan."
        tracks.isEmpty() -> "No songs are loaded yet. Scan again after the Library loads."
        failed -> "Could not read the lyrics folder"
        scanned -> localizedTemplate(R.string.ui_t_lyrics_matched, matchedSongs, tracks.size)
        else -> "Choose the folder that holds your .lrc and .ttml files, then scan."
    }
    CodaText(
        status,
        style = CodaType.Secondary,
        color = colors.textSecondary,
        modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp),
    )
    SheetNote("Android lets the app read .lrc and .ttml files only from a folder you choose. Files match songs by name: Title.lrc or Artist - Title.ttml. Nothing leaves your phone.")
}
