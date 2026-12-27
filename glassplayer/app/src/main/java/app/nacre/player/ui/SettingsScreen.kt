package app.nacre.player.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nacre.player.R
import app.nacre.player.i18n.AppLocaleStore
import app.nacre.player.info.APP_CHANGELOG
import app.nacre.player.info.APP_LICENCES
import app.nacre.player.playback.PlaybackToolsSession
import app.nacre.player.settings.AppSettings
import app.nacre.player.stats.StatsStore
import app.nacre.player.system.RhythmHapticsSession
import app.nacre.player.system.RhythmHapticsState
import app.nacre.player.system.rhythmHapticsState
import app.nacre.player.ui.theme.CodaTheme
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import app.nacre.player.ui.theme.CodaThemeMode
import app.nacre.player.ui.theme.CodaType

/** Settings page: theme and accent, playback switches, library actions and the about block. */
@Composable
fun SettingsScreen(controller: CodaController) {
    val colors = CodaTheme.colors
    val context = controller.context
    val player = controller.player
    val scroll = rememberScrollState()

    // Read live state, not a copy: a backup restore changes these while Settings stays open.
    val tools by PlaybackToolsSession.state.collectAsState()
    val skipSilence = tools.skipSilence
    val queueHistory = player.historyEnabled
    val listeningStats = StatsStore.enabled
    // Published by the playback service: whether this phone has a haptic generator, and the saved choice.
    val haptics by RhythmHapticsSession.state.collectAsState()
    val hapticsState = rhythmHapticsState(enabled = haptics.enabled, available = haptics.available)
    // The lower blocks are long, so they stay folded until asked for.
    var aboutOpen by remember { mutableStateOf(false) }
    var changelogOpen by remember { mutableStateOf(false) }
    var licencesOpen by remember { mutableStateOf(false) }
    val keepAwake = AppSettings.keepScreenAwakeState
    val shufflePersistent = player.shufflePersistent
    val hiddenFolders = AppSettings.excludedFoldersState.size
    val versionName = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "1.1"
    }

    val top = statusBarHeight()
    val topPad = top + 56.dp
    val headerFade = Brush.verticalGradient(
        0f to colors.background,
        0.72f to colors.background,
        1f to colors.background.copy(alpha = 0f),
    )
    Box(Modifier.fillMaxSize().background(colors.background)) {
        ScrollEdgeBlur(visible = scroll.value > 0, bandHeight = topPad + 16.dp, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(top = topPad, bottom = navigationBarHeight())) {
                SettingsSection("Appearance")
            ThemePicker(selected = AppSettings.themeModeState, onPick = { AppSettings.setThemeMode(context, it) })
            SettingsRow("Accent colour", detail = AppSettings.accentColorState.label, onClick = { controller.sheet = CodaSheetState.AccentColor })
            SettingsRow("Language", detail = AppLocaleStore.current(context).nativeName, onClick = { controller.sheet = CodaSheetState.Language })

            SettingsSection("Playback")
            SettingsToggle("Keep screen awake", keepAwake, detail = "While music plays") { AppSettings.setKeepScreenAwake(context, it) }
            SettingsToggle("Skip silence", skipSilence, detail = "Jump over quiet parts") { value ->
                player.setSkipSilence(value)
            }
            SettingsToggle("Shuffle stays on after restart", shufflePersistent) { player.updateShufflePersistent(it) }
            SettingsToggle("Keep the played songs in the queue", queueHistory) { value ->
                player.updateHistoryEnabled(value)
            }
            SettingsToggle(
                label = "Rhythm haptics",
                checked = hapticsState == RhythmHapticsState.On,
                detail = if (hapticsState == RhythmHapticsState.Unsupported) "Not supported on this phone" else "Vibrate with the music",
                enabled = hapticsState != RhythmHapticsState.Unsupported,
            ) { value -> player.setRhythmHaptics(value) }
            SettingsRow("Playback tools", onClick = { controller.sheet = CodaSheetState.PlaybackTools })
            SettingsRow("Sound", detail = "Equaliser, ReplayGain, loudness", onClick = { controller.sheet = CodaSheetState.Sound })

            SettingsSection("Library")
            SettingsToggle("Listening stats", listeningStats, detail = "Builds Top Songs and Recently Played") { value ->
                StatsStore.setEnabled(context, value)
            }
            SettingsRow("Refresh library", detail = "${songsLabel(controller.tracks.size)}", onClick = { controller.requestLibrary() })
            SettingsRow("Hidden folders", detail = if (hiddenFolders == 0) null else "$hiddenFolders hidden", onClick = { controller.sheet = CodaSheetState.HiddenFolders })
            SettingsRow("Backup and restore", onClick = { controller.sheet = CodaSheetState.Backup })

            SettingsSection("About")
            CollapsibleRow(label = "About Nacre", detail = localizedTemplate(R.string.ui_t_version, versionName), expanded = aboutOpen, onToggle = { aboutOpen = !aboutOpen }) {
                CodaText(
                    "A local music player for the audio files on this phone. Playlists, likes, lyrics, stats and settings stay on the device.",
                    style = CodaType.Secondary,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    CodaText("Offline only", style = CodaType.Body, modifier = Modifier.weight(1f))
                    CodaText("No network access", style = CodaType.Body.copy(fontSize = 15.sp), color = colors.textSecondary)
                }
            }
            CollapsibleRow(label = "Changelog", expanded = changelogOpen, onToggle = { changelogOpen = !changelogOpen }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    APP_CHANGELOG.forEach { entry ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CodaText(localizedTemplate(R.string.ui_t_version, entry.version), style = CodaType.CardTitle)
                                CodaText(entry.date, style = CodaType.Caption, color = colors.textSecondary)
                            }
                            entry.highlights.forEach { line ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CodaText("•", style = CodaType.Secondary, color = colors.textSecondary)
                                    CodaText(line, style = CodaType.Secondary, color = colors.textSecondary, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
            CollapsibleRow(label = "Open-source licences", expanded = licencesOpen, onToggle = { licencesOpen = !licencesOpen }) {
                APP_LICENCES.forEach { licence ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CodaText(licence.name, style = CodaType.TrackTitle, modifier = Modifier.weight(1f))
                        CodaText(licence.licence.name, style = CodaType.Caption, color = colors.textSecondary)
                    }
                }
                CodaText(
                    "Icons from Phosphor Icons (MIT licence).",
                    style = CodaType.Caption,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Spacer(Modifier.height(28.dp))
            }
        }
        // Header keeps the page colour so scrolled rows never ghost behind the title.
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(headerFade)
                .statusBarsPadding()
                .padding(start = 8.dp, end = 18.dp, top = 2.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton(onBack = { controller.showSettings = false })
            CodaText("Settings", style = CodaType.DetailTitle, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun SettingsSection(title: String) {
    // Translate first: the map holds the normal-case text, not the upper-case heading.
    CodaText(
        localizedText(title).uppercase(),
        style = CodaType.Caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp),
        color = CodaTheme.colors.textSecondary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 0.dp),
    )
}

/**
 * One settings row that folds its long content away. The chevron turns down while
 * it is open, and the content slides in or out under the row.
 */
@Composable
private fun CollapsibleRow(
    label: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    detail: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CodaTheme.colors
    val turn by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(220, easing = CodaMotion.Ease),
        label = "collapseChevron",
    )
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().tap(onToggle).padding(horizontal = 20.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CodaText(label, style = CodaType.Body, modifier = Modifier.weight(1f))
            if (detail != null) CodaText(detail, style = CodaType.Body.copy(fontSize = 15.sp), color = colors.textSecondary)
            Box(Modifier.padding(start = 6.dp).graphicsLayer { rotationZ = turn }) {
                CodaIcon(CodaIcons.ChevronRight, colors.textTertiary, size = 18.dp)
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(240, easing = CodaMotion.Ease)) + fadeIn(tween(200, easing = CodaMotion.Ease)),
            exit = shrinkVertically(tween(200, easing = CodaMotion.Ease)) + fadeOut(tween(140, easing = CodaMotion.Ease)),
        ) {
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp), content = content)
        }
    }
}

/** Compact segmented row: System follows the phone, Light and Dark pin the look. */
@Composable
private fun ThemePicker(selected: CodaThemeMode, onPick: (CodaThemeMode) -> Unit) {
    val colors = CodaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CodaText("Theme", style = CodaType.Body, modifier = Modifier.weight(1f))
        Row(
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(colors.surface).padding(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CodaThemeMode.entries.forEach { option ->
                val on = option == selected
                val pill by animateColorAsState(
                    targetValue = if (on) (if (colors.dark) colors.surfaceStrong else colors.background) else Color.Transparent,
                    animationSpec = tween(180, easing = CodaMotion.Ease),
                    label = "themePill",
                )
                val label by animateColorAsState(
                    targetValue = if (on) colors.text else colors.textSecondary,
                    animationSpec = tween(180, easing = CodaMotion.Ease),
                    label = "themeLabel",
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(pill)
                        .semantics { this.selected = on }
                        .tap { onPick(option) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CodaText(
                        option.label,
                        style = CodaType.Secondary.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium),
                        color = label,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsToggle(label: String, checked: Boolean, detail: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        // One node for screen readers: the label and the switch state read together.
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = 20.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            CodaText(label, style = CodaType.Body)
            if (detail != null) CodaText(detail, style = CodaType.Caption, color = CodaTheme.colors.textSecondary)
        }
        CodaSwitch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun SettingsRow(label: String, detail: String? = null, onClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.tap(onClick) else Modifier).padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CodaText(label, style = CodaType.Body, modifier = Modifier.weight(1f))
        if (detail != null) CodaText(detail, style = CodaType.Body.copy(fontSize = 15.sp), color = CodaTheme.colors.textSecondary)
        if (onClick != null) {
            Spacer(Modifier.height(1.dp))
            Box(Modifier.padding(start = 6.dp)) { CodaIcon(CodaIcons.ChevronRight, CodaTheme.colors.textTertiary, size = 18.dp) }
        }
    }
}
