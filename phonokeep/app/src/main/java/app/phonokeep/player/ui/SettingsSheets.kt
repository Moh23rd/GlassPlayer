package app.phonokeep.player.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
import app.phonokeep.player.i18n.AppLanguage
import app.phonokeep.player.i18n.AppLocaleStore
import app.phonokeep.player.library.folderName
import app.phonokeep.player.library.hiddenFolderRows
import app.phonokeep.player.library.isFolderExcluded
import app.phonokeep.player.library.songCountLabel
import app.phonokeep.player.playback.PLAY_PAUSE_FADE_OPTIONS_MS
import app.phonokeep.player.playback.PlaybackToolsSession
import app.phonokeep.player.playback.playPauseFadeLabel
import app.phonokeep.player.playback.playbackSpeedLabel
import app.phonokeep.player.playback.sanitizePlaybackSpeed
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.settings.ProfileStore
import app.phonokeep.player.sleep.SleepTimerSession
import app.phonokeep.player.system.AudioOutputSession
import app.phonokeep.player.ui.theme.CodaAccent
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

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
