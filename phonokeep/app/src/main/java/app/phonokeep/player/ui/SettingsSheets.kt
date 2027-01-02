package app.phonokeep.player.ui

import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phonokeep.player.backup.BackupCategory
import app.phonokeep.player.backup.BackupFlow
import app.phonokeep.player.backup.BackupPreview
import app.phonokeep.player.backup.BackupState
import app.phonokeep.player.backup.BackupStoreGateway
import app.phonokeep.player.backup.RestoreCounts
import app.phonokeep.player.backup.RestoreHistoryEntry
import app.phonokeep.player.backup.backupParts
import app.phonokeep.player.backup.backupWarningText
import app.phonokeep.player.data.Track
import app.phonokeep.player.i18n.AppLanguage
import app.phonokeep.player.i18n.AppLocaleStore
import app.phonokeep.player.library.folderName
import app.phonokeep.player.library.hiddenFolderRows
import app.phonokeep.player.library.isFolderExcluded
import app.phonokeep.player.library.songCountLabel
import app.phonokeep.player.lyrics.LYRICS_DELAY_MAX_MS
import app.phonokeep.player.lyrics.LyricsDisplaySettings
import app.phonokeep.player.lyrics.lyricsDelayLabel
import app.phonokeep.player.lyrics.lyricsTextFraction
import app.phonokeep.player.lyrics.lyricsTextPercent
import app.phonokeep.player.lyrics.lyricsTextScaleAt
import app.phonokeep.player.lyrics.stepLyricsDelayMs
import app.phonokeep.player.playback.PLAY_PAUSE_FADE_OPTIONS_MS
import app.phonokeep.player.playback.PlaybackToolsSession
import app.phonokeep.player.playback.playPauseFadeLabel
import app.phonokeep.player.playback.playbackSpeedLabel
import app.phonokeep.player.playback.sanitizePlaybackSpeed
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.settings.ProfileStore
import app.phonokeep.player.sleep.SLEEP_DEFAULT_MINUTES
import app.phonokeep.player.sleep.SLEEP_MAX_MINUTES
import app.phonokeep.player.sleep.SLEEP_PRESET_MINUTES
import app.phonokeep.player.sleep.SleepTimerSession
import app.phonokeep.player.sleep.SleepTimerState
import app.phonokeep.player.sleep.currentSleepTimer
import app.phonokeep.player.sleep.sleepDurationLabel
import app.phonokeep.player.system.AudioOutputSession
import app.phonokeep.player.ui.theme.CodaAccent
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

// Simple choices: enough for everyday listening without the full rule editors.
private val CROSSFADE_CHOICES_MS = listOf(3_000, 5_000, 8_000, 12_000)
private val SPEED_CHOICES = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

@Composable
internal fun SheetTitle(text: String) {
    Box(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 6.dp)) {
        CodaText(text, style = CodaType.SectionTitle, maxLines = 1)
    }
}

@Composable
internal fun SheetNote(text: String) {
    CodaText(
        text,
        style = CodaType.Caption,
        color = CodaTheme.colors.textSecondary,
        modifier = Modifier.padding(start = 22.dp, end = 22.dp, bottom = 2.dp),
    )
}

@Composable
internal fun SheetSection(text: String) {
    // Translate first: the map holds the normal-case text, not the upper-case heading.
    CodaText(
        localizedText(text).uppercase(),
        style = CodaType.Caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp),
        color = CodaTheme.colors.textSecondary,
        modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 2.dp),
    )
}

@Composable
internal fun SheetToggle(label: String, detail: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        // One node for screen readers: the label and the switch state read together.
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = 22.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            CodaText(label, style = CodaType.Body)
            if (detail != null) CodaText(detail, style = CodaType.Caption, color = CodaTheme.colors.textSecondary)
        }
        CodaSwitch(checked = checked, onCheckedChange = onChange)
    }
}

/** One row of pill chips; the chosen chip takes the accent tint. */
@Composable
internal fun ChipRow(labels: List<String>, selectedIndex: Int, onPick: (Int) -> Unit) {
    val colors = CodaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { index, label ->
            val on = index == selectedIndex
            CodaText(
                text = label,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (on) colors.accentSoft else colors.surface)
                    .semantics { selected = on }
                    .tap { onPick(index) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                style = CodaType.Secondary.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal),
                color = if (on) colors.accent else colors.text,
                maxLines = 1,
            )
        }
    }
}

private fun secondsLabel(ms: Int): String = if (ms % 1_000 == 0) "${ms / 1_000} s" else "$ms ms"

/** Accent colour dots; the chosen dot recolours the app at once and the sheet stays open. */
@Composable
fun AccentSheet(controller: CodaController) {
    val context = controller.context
    val colors = CodaTheme.colors
    SheetTitle("Accent colour")
    SheetNote("Highlights, switches and the tab bar")
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CodaAccent.entries.forEach { option ->
            val on = option == AppSettings.accentColorState
            val label = localizedText(option.label)
            val shades = if (colors.dark) option.dark else option.light
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .then(if (on) Modifier.border(2.dp, colors.text, CircleShape) else Modifier)
                    .semantics {
                        contentDescription = label
                        selected = on
                    }
                    .tap { AppSettings.setAccentColor(context, option) },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(shades.accent), contentAlignment = Alignment.Center) {
                    if (on) CodaIcon(CodaIcons.Check, Color.White, size = 15.dp, strokeScale = 1.15f)
                }
            }
        }
    }
}

/** Edit profile: the profile photo (pick or remove) and the name, saved together. */
@Composable
fun ProfileSheet(controller: CodaController) {
    val context = controller.context
    val colors = CodaTheme.colors
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(ProfileStore.name) }
    val version = ProfileStore.version
    val hasPhoto = remember(version) { ProfileStore.hasPhoto(context) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { ProfileStore.savePhoto(context, uri) }
    }
    val pickPhoto: () -> Unit = {
        runCatching { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }
    SheetTitle("Edit profile")
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(96.dp)) {
            ProfileAvatar(96.dp)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PillButton(text = "Change photo", onClick = pickPhoto, icon = CodaIcons.Pencil)
            if (hasPhoto) {
                PillButton(
                    text = "Remove photo",
                    onClick = { ProfileStore.removePhoto(context) },
                    icon = CodaIcons.Trash,
                    background = colors.surface,
                    foreground = colors.text,
                )
            }
        }
    }
    SheetSection("Name")
    CodaInput(
        value = name,
        onValueChange = { name = it.take(40) },
        placeholder = "Your name",
        modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 4.dp),
        label = "Name",
    )
    PlayPill(
        text = "Save",
        onClick = {
            ProfileStore.setName(context, name)
            controller.sheet = null
        },
        icon = CodaIcons.Check,
        modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 6.dp),
    )
}

/** Language list: System default plus the fifteen translated languages. Android applies the choice at once. */
@Composable
fun LanguageSheet(controller: CodaController) {
    val context = controller.context
    val colors = CodaTheme.colors
    val current = AppLocaleStore.current(context)
    SheetTitle("Language")
    SheetNote("Choose the language for the app. System default follows your phone.")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 470.dp)
            .verticalScroll(rememberScrollState())
            .padding(top = 6.dp, bottom = 8.dp),
    ) {
        AppLanguage.entries.forEach { language ->
            val on = language == current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { selected = on }
                    .tap {
                        controller.sheet = null
                        AppLocaleStore.apply(context, language)
                    }
                    .padding(horizontal = 22.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CodaText(language.nativeName, style = CodaType.Body, modifier = Modifier.weight(1f), maxLines = 1)
                if (on) CodaIcon(CodaIcons.Check, colors.accent, size = 18.dp)
            }
        }
    }
}

/** Simple playback tools: crossfade, sleep fade, playback speed and the play/pause fade. */
@Composable
fun PlaybackToolsSheet(controller: CodaController) {
    val context = controller.context
    val player = controller.player
    var crossfade by remember { mutableStateOf(AppSettings.crossfadeEnabled(context)) }
    var crossfadeMs by remember { mutableIntStateOf(AppSettings.crossfadeMs(context)) }
    val sleep by SleepTimerSession.state.collectAsState()
    val tools by PlaybackToolsSession.state.collectAsState()
    var pauseFadeMs by remember { mutableIntStateOf(AppSettings.playPauseFadeMs(context)) }
    SheetTitle("Playback tools")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 500.dp)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 10.dp),
    ) {
        SheetSection("Crossfade")
        SheetToggle(
            label = "Crossfade",
            detail = "Blend the end of one song into the next",
            checked = crossfade,
        ) { value ->
            crossfade = value
            AppSettings.setCrossfadeEnabled(context, value)
        }
        if (crossfade) {
            val choices = remember(crossfadeMs) { (CROSSFADE_CHOICES_MS + crossfadeMs).distinct().sorted() }
            ChipRow(choices.map(::secondsLabel), choices.indexOf(crossfadeMs)) { index ->
                crossfadeMs = choices[index]
                AppSettings.setCrossfadeMs(context, crossfadeMs)
            }
        }
        SheetSection("Sleep timer")
        SheetToggle(
            label = "Sleep fade",
            detail = "Fade the volume out before the timer pauses",
            checked = sleep.fadeOut,
        ) { player.setSleepFadeOut(it) }
        SheetSection("Playback speed")
        val defaultSpeed = sanitizePlaybackSpeed(tools.defaultSpeed)
        val speeds = remember(defaultSpeed) { (SPEED_CHOICES + defaultSpeed).distinct().sorted() }
        ChipRow(speeds.map(::playbackSpeedLabel), speeds.indexOf(defaultSpeed)) { index ->
            player.setPlaybackSpeed(speeds[index], thisSongOnly = false)
        }
        SheetSection("Play and pause fade")
        ChipRow(
            PLAY_PAUSE_FADE_OPTIONS_MS.map(::playPauseFadeLabel),
            PLAY_PAUSE_FADE_OPTIONS_MS.indexOf(pauseFadeMs),
        ) { index ->
            pauseFadeMs = PLAY_PAUSE_FADE_OPTIONS_MS[index]
            AppSettings.setPlayPauseFadeMs(context, pauseFadeMs)
        }
    }
}

/**
 * Folders that hold songs; switch a folder on to hide its songs (and its subfolders)
 * from the library. The list holds every song folder, so a folder hidden by the batch
 * "Hide folder" action shows here too and can be switched back on.
 */
@Composable
fun HiddenFoldersSheet(controller: CodaController) {
    val context = controller.context
    val colors = CodaTheme.colors
    val excluded = AppSettings.excludedFoldersState
    // One row per folder that holds songs, plus any saved hidden folder that holds none now.
    val folders = remember(controller.allTracks, excluded) { hiddenFolderRows(controller.allTracks, excluded) }
    SheetTitle("Hidden folders")
    SheetNote("Songs in a hidden folder do not show in your library.")
    if (folders.isEmpty()) {
        CodaText(
            "No folders in your library yet.",
            style = CodaType.Secondary,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
        )
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 440.dp)
            .verticalScroll(rememberScrollState())
            .padding(top = 6.dp, bottom = 8.dp),
    ) {
        folders.forEach { (path, count) ->
            val hidden = isFolderExcluded(path, excluded)
            Row(
                modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = 22.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    CodaText(folderName(path), style = CodaType.Body, maxLines = 1)
                    val detail = if (count > 0) "$path · ${songCountLabel(count)}" else path
                    CodaText(detail, style = CodaType.Caption, color = colors.textSecondary, maxLines = 1)
                }
                CodaSwitch(checked = hidden, onCheckedChange = { value ->
                    if (value) {
                        AppSettings.excludeFolder(context, path)
                    } else {
                        // A hidden parent hides this folder too: clear every hidden folder that covers it.
                        excluded.filter { isFolderExcluded(path, setOf(it)) }.forEach { AppSettings.includeFolder(context, it) }
                    }
                    controller.applyHiddenFolders()
                })
            }
        }
    }
}

/** Output picker: the connected audio outputs, which one is active, and "follow the phone". */
@Composable
fun AudioOutputSheet(controller: CodaController) {
    val player = controller.player
    val colors = CodaTheme.colors
    val state by AudioOutputSession.state.collectAsState()
    SheetTitle("Audio output")
    SheetNote("Pick where the music plays.")
    if (state.outputs.isEmpty()) {
        CodaText(
            if (state.ready) "No audio outputs found." else "Looking for audio outputs…",
            style = CodaType.Secondary,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
        )
    }
    state.outputs.forEach { option ->
        SheetAction(
            icon = CodaIcons.Device,
            label = option.name,
            detail = if (option.isActive) "Active" else null,
        ) {
            player.selectAudioOutput(option.id)
            controller.sheet = null
        }
    }
    SheetAction(
        icon = CodaIcons.Check,
        label = "Follow the phone",
        detail = if (state.followsSystem) "On" else null,
    ) {
        player.followSystemOutput()
        controller.sheet = null
    }
}

/** The file type asked from the system picker when a backup is saved. */
private const val BACKUP_MIME = "application/json"

/**
 * Backup and restore: save the app data to a file the user picks with the system
 * file picker, restore a backup after a preview, and show the restore history.
 * [BackupFlow] runs the steps; the pickers only hand over the file address.
 */
@Composable
fun BackupSheet(controller: CodaController) {
    val context = controller.context
    val colors = CodaTheme.colors
    val scope = rememberCoroutineScope()
    var revision by remember { mutableIntStateOf(0) }
    val flow = remember(controller) { BackupFlow(BackupStoreGateway(context)) { revision++ } }
    val state = remember(revision) { flow.state() }
    var passphrase by remember { mutableStateOf("") }
    LaunchedEffect(flow) { flow.refreshHistory() }

    // The system pickers: one chooses where a new backup file goes, one picks a backup file to restore.
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_MIME)) { uri ->
        if (uri != null) {
            val phrase = passphrase
            scope.launch { flow.exportTo(uri.toString(), phrase) }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val phrase = passphrase
            scope.launch { flow.startImport(uri.toString(), phrase) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 560.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        val pending = state.preview
        if (pending != null) {
            BackupPreviewBody(
                state = state,
                pending = pending,
                onCancel = { flow.clearPreview() },
                onRestore = {
                    if (!state.busy) {
                        scope.launch {
                            if (flow.confirmRestore()) {
                                controller.applyHiddenFolders()
                                controller.player.reloadFromSettings()
                            }
                        }
                    }
                },
            )
        } else {
            SheetTitle("Backup and restore")
            SheetNote("Save your library data to a file, or restore it from a backup.")
            BackupStatusLine(state)
            CodaInput(
                value = passphrase,
                onValueChange = { passphrase = it },
                placeholder = "Passphrase (optional)",
                modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 10.dp),
                visualTransformation = PasswordVisualTransformation(),
                label = "Backup passphrase",
            )
            CodaText(
                "Leave blank for a plain file. A passphrase locks the backup.",
                style = CodaType.Caption,
                color = colors.textSecondary,
                modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 6.dp),
            )
            SheetSection("Backup")
            SheetAction(CodaIcons.DownloadSimple, "Save backup") {
                if (!state.busy) exportLauncher.launch(flow.suggestedFileName())
            }
            SheetSection("Restore")
            SheetAction(CodaIcons.UploadSimple, "Restore from a file") {
                if (!state.busy) importLauncher.launch(arrayOf("*/*"))
            }
            if (state.history.isNotEmpty()) {
                SheetSection("Restore history")
                state.history.forEach { entry -> BackupHistoryRow(entry) }
                SheetAction(CodaIcons.Trash, "Clear history", destructive = true) {
                    if (!state.busy) flow.clearHistory()
                }
            }
        }
    }
}

/** The preview shown before a restore: what the file holds, what will be skipped, and the two buttons. */
@Composable
private fun BackupPreviewBody(
    state: BackupState,
    pending: BackupPreview,
    onCancel: () -> Unit,
    onRestore: () -> Unit,
) {
    val colors = CodaTheme.colors
    SheetTitle("Restore backup")
    SheetNote(pending.sourceName)
    BackupStatusLine(state)
    val parts = remember(pending) { backupParts(pending.analysis.counts) }
    SheetSection("What this backup holds")
    if (parts.isEmpty()) {
        CodaText(
            "Nothing to restore.",
            style = CodaType.Secondary,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
        )
    }
    parts.forEach { part ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CodaText(part.label, style = CodaType.Body, modifier = Modifier.weight(1f), maxLines = 1)
            CodaText(part.count.toString(), style = CodaType.Body, color = colors.textSecondary)
        }
    }
    val groups = remember(pending) { pending.warningGroups }
    if (groups.isNotEmpty()) {
        SheetSection("Missing or skipped items")
        groups.forEach { group ->
            CodaText(
                if (group.category == BackupCategory.Favourites) "Liked Songs" else group.category.label,
                style = CodaType.Caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp),
                color = colors.textSecondary,
                modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 2.dp),
            )
            group.warnings.forEach { warning ->
                CodaText(
                    backupWarningText(warning.code, warning.count),
                    style = CodaType.Secondary,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 2.dp),
                )
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PlayPill(
            text = "Cancel",
            onClick = { if (!state.busy) onCancel() },
            icon = null,
            background = colors.surface,
            foreground = colors.text,
            modifier = Modifier.weight(1f),
        )
        PlayPill(
            text = "Restore",
            onClick = onRestore,
            icon = CodaIcons.Check,
            modifier = Modifier.weight(1f),
        )
    }
}

/** The result or error line of the last backup step; it shows "Working…" while a step runs. */
@Composable
private fun BackupStatusLine(state: BackupState) {
    val colors = CodaTheme.colors
    val text = when {
        state.message != null -> state.message
        state.busy -> "Working…"
        else -> null
    } ?: return
    CodaText(
        text,
        style = CodaType.Secondary,
        color = if (state.messageIsError) colors.accent else colors.textSecondary,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp),
    )
}

/** One finished restore in the history list: source file, date, and what came back. */
@Composable
private fun BackupHistoryRow(entry: RestoreHistoryEntry) {
    val colors = CodaTheme.colors
    val date = remember(entry.atSec) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(entry.atSec * 1000L))
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CodaText(entry.source, style = CodaType.Body, modifier = Modifier.weight(1f), maxLines = 1)
            if (entry.encrypted) {
                CodaText("Protected", style = CodaType.Caption, color = colors.textSecondary, maxLines = 1)
            }
        }
        CodaText(date, style = CodaType.Caption, color = colors.textSecondary)
        CodaText(historyCountsText(entry.counts), style = CodaType.Caption, color = colors.textSecondary)
        if (entry.warningCount > 0) {
            CodaText("Warnings: ${entry.warningCount}", style = CodaType.Caption, color = colors.accent)
        }
    }
}

/** The items a finished restore put back, with each group label in the picked language. */
@Composable
private fun historyCountsText(counts: RestoreCounts): String {
    val parts = listOf(
        localizedText("Preferences") to counts.preferences,
        localizedText("Playlists") to counts.playlists,
        localizedText("Liked Songs") to counts.favourites,
        localizedText("Lyrics") to counts.lyrics,
        localizedText("Transitions") to counts.transitions,
        localizedText("Stats") to counts.stats,
    )
    return parts.joinToString(" \u00b7 ") { (label, count) -> "$label $count" }
}

// --- Sleep timer ---------------------------------------------------------------

/** The height of one row of the sleep timer's minutes wheel. */
private val SLEEP_WHEEL_ROW = 44.dp

/** The blank rows above 1 minute and below the last minute that let every value sit in the middle slot. */
private const val SLEEP_WHEEL_BLANKS = 2

/** The number of rows the wheel shows at once: the chosen row in the middle, two above and two below. */
private const val SLEEP_WHEEL_ROWS = 5

/**
 * Sleep timer sheet: any countdown length from 1 minute to 24 hours, picked on
 * the minutes wheel or with a quick chip. The large line above the wheel shows
 * the length picked so far. "Extend to the end of the song" keeps the music
 * going when the timer runs out during a song, so playback stops when that
 * song ends instead of at the timer's time. "End of current song" and "Turn
 * off timer" sit below the start action.
 */
@Composable
fun SleepTimerSheet(controller: CodaController) {
    val context = controller.context
    val player = controller.player
    val colors = CodaTheme.colors
    // Open on the length of a countdown that is already set, else on 30 minutes.
    val initialMinutes = remember {
        val countdown = currentSleepTimer(context) as? SleepTimerState.Countdown
        val minutes = countdown?.let { (it.totalMs / 60_000L).toInt() } ?: SLEEP_DEFAULT_MINUTES
        minutes.coerceIn(1, SLEEP_MAX_MINUTES)
    }
    var minutes by remember { mutableIntStateOf(initialMinutes) }
    // Raised by a quick chip: the wheel glides to the new length.
    var wheelJump by remember { mutableIntStateOf(0) }
    var extendToEnd by remember { mutableStateOf(AppSettings.sleepExtendToEnd(context)) }
    SheetTitle("Sleep timer")
    Box(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 2.dp)) {
        CodaText(
            sleepDurationLabel(minutes),
            style = CodaType.PageTitle.sized(32f),
            color = colors.text,
            maxLines = 1,
        )
    }
    ChipRow(
        labels = SLEEP_PRESET_MINUTES.map { "$it min" },
        selectedIndex = SLEEP_PRESET_MINUTES.indexOf(minutes),
    ) { index ->
        minutes = SLEEP_PRESET_MINUTES[index]
        wheelJump++
    }
    SleepDurationWheel(
        minutes = minutes,
        jump = wheelJump,
        onChange = { minutes = it },
    )
    SheetToggle(
        label = "Extend to the end of the song",
        detail = "If the timer runs out during a song, music stops when the song ends.",
        checked = extendToEnd,
    ) { value ->
        extendToEnd = value
        AppSettings.setSleepExtendToEnd(context, value)
    }
    SheetAction(CodaIcons.Play, "Start timer") {
        player.startSleepTimer(minutes, extendToEnd)
        controller.sheet = null
    }
    SheetAction(CodaIcons.Clock, "End of current song") {
        player.stopAtEndOfTrack()
        controller.sheet = null
    }
    SheetAction(CodaIcons.Close, "Turn off timer", destructive = true) {
        player.cancelSleepTimer()
        controller.sheet = null
    }
}

/**
 * The minutes wheel: one row per minute, from 1 to [SLEEP_MAX_MINUTES]. The row
 * in the middle is the chosen length. It turns with the finger, snaps there after
 * a drag or flick with a tick for every row it passes, and a tap on a row above or
 * below glides that row to the middle. Rows scale, fade and tint as they move away
 * from the middle slot, so the wheel reads like a dial. [jump] lets a quick chip
 * glide the wheel to [minutes]: pass a changing value when [minutes] is changed
 * from outside the wheel.
 */
@Composable
private fun SleepDurationWheel(
    minutes: Int,
    jump: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CodaTheme.colors
    val view = LocalView.current
    val density = LocalDensity.current
    val rowHeight = SLEEP_WHEEL_ROW
    val rowPx = with(density) { rowHeight.toPx() }
    // Two blank rows at each end let 1 min and the last minute sit in the middle
    // slot like every other one. The value of a row is its index minus one.
    val state = rememberLazyListState(
        initialFirstVisibleItemIndex = (minutes - 1).coerceIn(0, SLEEP_MAX_MINUTES - 1),
    )
    val scope = rememberCoroutineScope()
    // The row in the middle slot, as the wheel turns.
    var centred by remember { mutableIntStateOf(minutes) }
    // True while a chip or a tap glides the wheel: no row ticks or value echoes for that move.
    var gliding by remember { mutableStateOf(false) }
    val firstValueIndex = SLEEP_WHEEL_BLANKS
    val lastValueIndex = SLEEP_WHEEL_BLANKS + SLEEP_MAX_MINUTES - 1
    LaunchedEffect(state) {
        var lastTickMs = 0L
        snapshotFlow {
            val info = state.layoutInfo
            if (info.visibleItemsInfo.isEmpty()) return@snapshotFlow null
            val middle = (info.viewportStartOffset + info.viewportEndOffset) / 2f
            info.visibleItemsInfo
                .filter { it.index in firstValueIndex..lastValueIndex }
                .minByOrNull { abs((it.offset + it.size / 2f) - middle) }
                ?.index
                ?.minus(SLEEP_WHEEL_BLANKS - 1)
        }.filterNotNull().distinctUntilChanged().collect { value ->
            if (value != centred) {
                centred = value
                if (!gliding) {
                    onChange(value)
                    // One soft tick per row, at most about twenty a second during a fast flick.
                    val now = SystemClock.uptimeMillis()
                    if (now - lastTickMs >= 45L) {
                        lastTickMs = now
                        CodaHaptics.wheelStep(view)
                    }
                }
            }
        }
    }
    // A soft tick when a turn settles on a value.
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (!scrolling && !gliding) CodaHaptics.wheelSettle(view)
            }
    }
    // Glides the wheel to the row for [value] over a fixed short time, however far it travels,
    // so a quick chip moves smoothly and is never slow to land.
    suspend fun glide(value: Int) {
        val target = (value - 1).coerceIn(0, SLEEP_MAX_MINUTES - 1)
        val from = state.firstVisibleItemIndex * rowPx + state.firstVisibleItemScrollOffset
        val distance = target * rowPx - from
        if (abs(distance) > 0.5f) state.animateScrollBy(distance, tween(220, easing = CodaMotion.Ease))
    }
    // Moves the wheel to [value] with no value echo: [minutes] is already set.
    fun glideTo(value: Int) {
        centred = value
        onChange(value)
        gliding = true
        scope.launch {
            try {
                glide(value)
            } finally {
                gliding = false
            }
            CodaHaptics.wheelSettle(view)
        }
    }
    // A quick chip picked a length: glide that row to the middle slot.
    LaunchedEffect(jump) {
        if (jump > 0) {
            centred = minutes
            gliding = true
            try {
                glide(minutes)
            } finally {
                gliding = false
            }
            CodaHaptics.wheelSettle(view)
        }
    }
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 2.dp)
            .height(rowHeight * SLEEP_WHEEL_ROWS)
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.separator.copy(alpha = 0.6f), shape),
        contentAlignment = Alignment.Center,
    ) {
        // The middle slot: a soft accent pill that holds the chosen row.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .height(rowHeight - 6.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.accentSoft)
                .border(1.dp, colors.accent.copy(alpha = 0.22f), RoundedCornerShape(16.dp)),
        )
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxWidth().height(rowHeight * SLEEP_WHEEL_ROWS),
            flingBehavior = rememberSnapFlingBehavior(lazyListState = state),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(count = SLEEP_MAX_MINUTES + SLEEP_WHEEL_BLANKS * 2) { index ->
                if (index < SLEEP_WHEEL_BLANKS || index > lastValueIndex) {
                    // Blank rows above 1 min and below the last minute.
                    Box(Modifier.fillMaxWidth().height(rowHeight))
                } else {
                    val value = index - (SLEEP_WHEEL_BLANKS - 1)
                    val distance = wheelDistance(state, index)
                    val near = (1f - distance).coerceIn(0f, 1f)
                    val alpha = (1f - 0.42f * distance).coerceIn(0.08f, 1f)
                    val scale = 1f - 0.16f * distance.coerceAtMost(2f)
                    val tint = lerp(colors.textSecondary, colors.accent, near)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowHeight)
                            .tap(onClick = { glideTo(value) }, pressedScale = 0.94f)
                            .graphicsLayer {
                                this.alpha = alpha
                                scaleX = scale
                                scaleY = scale
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        CodaText(
                            sleepDurationLabel(value),
                            style = wheelTextStyle,
                            color = tint,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        // Soft fades at the top and bottom edges, so rows dissolve into the wheel.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(rowHeight * 0.8f)
                .background(Brush.verticalGradient(listOf(colors.surface, colors.surface.copy(alpha = 0f)))),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(rowHeight * 0.8f)
                .background(Brush.verticalGradient(listOf(colors.surface.copy(alpha = 0f), colors.surface))),
        )
    }
}

/** One shared style for every wheel row: the chosen row grows with a layer scale, so text never re-lays out. */
private val wheelTextStyle = CodaType.Body.sized(21f, weight = FontWeight.SemiBold)

/** How far row [index] is from the middle slot of the wheel, in row heights. */
private fun wheelDistance(state: LazyListState, index: Int): Float {
    val info = state.layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return 3f
    val middle = (info.viewportStartOffset + info.viewportEndOffset) / 2f
    val row = item.size.coerceAtLeast(1)
    return abs((item.offset + item.size / 2f) - middle) / row
}

// --- Lyrics settings sheet ---------------------------------------------------------

/**
 * Lyrics settings: text size, weight, alignment, blurred backdrop, following the song,
 * the global delay and an extra delay for one song. Every change is saved at once, so
 * the lyrics page behind the sheet redraws as it changes.
 */
@Composable
fun LyricsSettingsSheet(controller: CodaController, track: Track) {
    val context = controller.context
    val colors = CodaTheme.colors
    val display = AppSettings.lyricsDisplayState
    val songDelay = AppSettings.lyricsSongDelay(track.id)
    val update: (LyricsDisplaySettings) -> Unit = { next -> AppSettings.setLyricsDisplay(context, next) }
    val percent = "${lyricsTextPercent(display.textScale)}%"
    SheetTitle("Lyrics settings")
    SheetSection("Appearance")
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CodaText("Text size", style = CodaType.Body, modifier = Modifier.weight(1f))
        CodaText(percent, style = CodaType.Body, color = colors.textSecondary)
    }
    CodaSlider(
        value = lyricsTextFraction(display.textScale),
        onValueChange = { fraction -> update(display.copy(textScale = lyricsTextScaleAt(fraction))) },
        modifier = Modifier.padding(horizontal = 22.dp).padding(top = 2.dp, bottom = 4.dp),
        activeColor = colors.accent,
        inactiveColor = colors.surface,
        thumbRadius = 8.dp,
        label = "Text size",
        valueText = percent,
    )
    SheetToggle("Bold lyrics", checked = display.bold) { value -> update(display.copy(bold = value)) }
    SheetToggle("Center lyrics", checked = display.centered) { value -> update(display.copy(centered = value)) }
    SheetToggle(
        "Blurred backdrop",
        detail = "Show the cover, blurred, behind the lyrics",
        checked = display.backdropBlur,
    ) { value -> update(display.copy(backdropBlur = value)) }
    SheetToggle("Follow the song", checked = display.follow) { value -> update(display.copy(follow = value)) }
    SheetToggle(
        "Word animation",
        detail = "Light up each word with a soft float as it is sung",
        checked = display.wordAnimation,
    ) { value -> update(display.copy(wordAnimation = value)) }
    SheetSection("Lyrics delay")
    LyricsDelayRow(
        label = "Lyrics delay",
        delayMs = display.delayMs,
        earlierLabel = "Lyrics earlier",
        laterLabel = "Lyrics later",
    ) { direction -> update(display.copy(delayMs = stepLyricsDelayMs(display.delayMs, direction))) }
    LyricsDelayRow(
        label = "Extra delay for this song",
        delayMs = songDelay,
        earlierLabel = "This song earlier",
        laterLabel = "This song later",
    ) { direction -> AppSettings.setLyricsSongDelay(context, track.id, stepLyricsDelayMs(songDelay, direction)) }
    // The reset row keeps its place even with no delay, so the sheet height holds still
    // while the delay buttons above it are tapped.
    Box(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp).height(32.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (display.delayMs != 0 || songDelay != 0) {
            PillButton(text = "Reset delays", onClick = {
                update(display.copy(delayMs = 0))
                AppSettings.setLyricsSongDelay(context, track.id, 0)
            })
        }
    }
}

/** One delay row: a label, an earlier button, the value in seconds and a later button. */
@Composable
private fun LyricsDelayRow(
    label: String,
    delayMs: Int,
    earlierLabel: String,
    laterLabel: String,
    onStep: (Int) -> Unit,
) {
    val colors = CodaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CodaText(label, style = CodaType.Body, modifier = Modifier.weight(1f))
        StepButton(CodaIcons.Minus, earlierLabel, enabled = delayMs > -LYRICS_DELAY_MAX_MS) { onStep(-1) }
        CodaText(
            lyricsDelayLabel(delayMs),
            style = CodaType.Body,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 50.dp),
        )
        StepButton(CodaIcons.Plus, laterLabel, enabled = delayMs < LYRICS_DELAY_MAX_MS) { onStep(1) }
    }
}

/** A round -/+ button of the delay rows; it dims and stops answering at the delay limit. */
@Composable
private fun StepButton(icon: ImageVector, contentDescription: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = CodaTheme.colors
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(colors.surface)
            .alpha(if (enabled) 1f else 0.35f)
            .then(if (enabled) Modifier.tap(onClick, pressedScale = 0.9f) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        CodaIcon(icon, tint = colors.text, size = 15.dp, contentDescription = contentDescription)
    }
}
