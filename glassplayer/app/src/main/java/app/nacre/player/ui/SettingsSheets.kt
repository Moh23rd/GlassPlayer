package app.nacre.player.ui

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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nacre.player.i18n.AppLanguage
import app.nacre.player.i18n.AppLocaleStore
import app.nacre.player.library.folderPathOf
import app.nacre.player.library.isFolderExcluded
import app.nacre.player.library.songCountLabel
import app.nacre.player.playback.PLAY_PAUSE_FADE_OPTIONS_MS
import app.nacre.player.playback.PlaybackToolsSession
import app.nacre.player.playback.playPauseFadeLabel
import app.nacre.player.playback.playbackSpeedLabel
import app.nacre.player.playback.sanitizePlaybackSpeed
import app.nacre.player.settings.AppSettings
import app.nacre.player.sleep.SleepTimerSession
import app.nacre.player.system.AudioOutputSession
import app.nacre.player.ui.theme.CodaAccent
import app.nacre.player.ui.theme.CodaTheme
import app.nacre.player.ui.theme.CodaType

// Simple choices: enough for everyday listening without the full rule editors.
private val CROSSFADE_CHOICES_MS = listOf(3_000, 5_000, 8_000, 12_000)
private val SPEED_CHOICES = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

@Composable
private fun SheetTitle(text: String) {
    Box(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 6.dp)) {
        CodaText(text, style = CodaType.SectionTitle, maxLines = 1)
    }
}

@Composable
private fun SheetNote(text: String) {
    CodaText(
        text,
        style = CodaType.Caption,
        color = CodaTheme.colors.textSecondary,
        modifier = Modifier.padding(start = 22.dp, end = 22.dp, bottom = 2.dp),
    )
}

@Composable
private fun SheetSection(text: String) {
    CodaText(
        text.uppercase(),
        style = CodaType.Caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp),
        color = CodaTheme.colors.textSecondary,
        modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 2.dp),
    )
}

@Composable
private fun SheetToggle(label: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            CodaText(label, style = CodaType.Body)
            CodaText(detail, style = CodaType.Caption, color = CodaTheme.colors.textSecondary)
        }
        CodaSwitch(checked = checked, onCheckedChange = onChange)
    }
}

/** One row of pill chips; the chosen chip takes the accent tint. */
@Composable
private fun ChipRow(labels: List<String>, selectedIndex: Int, onPick: (Int) -> Unit) {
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
            val shades = if (colors.dark) option.dark else option.light
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .then(if (on) Modifier.border(2.dp, colors.text, CircleShape) else Modifier)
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

/** Top-level library folders; switch a folder on to hide its songs (and its subfolders) from the library. */
@Composable
fun HiddenFoldersSheet(controller: CodaController) {
    val context = controller.context
    val colors = CodaTheme.colors
    val excluded = AppSettings.excludedFoldersState
    val folders = remember(controller.allTracks) {
        controller.allTracks
            .groupBy { folderPathOf(it.folder).substringBefore('/') }
            .filterKeys { it.isNotEmpty() }
            .map { (name, list) -> name to list.size }
            .sortedBy { it.first.lowercase() }
    }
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
        folders.forEach { (name, count) ->
            val hidden = isFolderExcluded(name, excluded)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    CodaText(name, style = CodaType.Body, maxLines = 1)
                    CodaText(songCountLabel(count), style = CodaType.Caption, color = colors.textSecondary, maxLines = 1)
                }
                CodaSwitch(checked = hidden, onCheckedChange = { value ->
                    if (value) AppSettings.excludeFolder(context, name) else AppSettings.includeFolder(context, name)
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
