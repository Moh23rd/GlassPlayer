package app.phonokeep.player.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phonokeep.player.Brand
import app.phonokeep.player.R
import app.phonokeep.player.diagnostics.DiagnosticsLog
import app.phonokeep.player.i18n.AppLocaleStore
import app.phonokeep.player.info.APP_CHANGELOG
import app.phonokeep.player.info.APP_LICENCES
import app.phonokeep.player.library.groupAlbums
import app.phonokeep.player.lyrics.lyricsFolderLabel
import app.phonokeep.player.playback.PlaybackToolsSession
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.settings.ProfileStore
import app.phonokeep.player.stats.StatsStore
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaThemeMode
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized
import app.phonokeep.player.update.UpdateManager
import app.phonokeep.player.update.UpdatePhase
import app.phonokeep.player.update.percentLabel

/** Settings page: profile, appearance, playback, library actions and the about block, each in its own card. */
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
    // The lower blocks are long, so they stay folded until asked for.
    var aboutOpen by remember { mutableStateOf(false) }
    var changelogOpen by remember { mutableStateOf(false) }
    var licencesOpen by remember { mutableStateOf(false) }
    // The local diagnostics log: the last warnings and errors, with a Copy button.
    var diagnosticsOpen by remember { mutableStateOf(false) }
    val diagnostics = DiagnosticsLog.entries
    val keepAwake = AppSettings.keepScreenAwakeState
    val audioBadge = AppSettings.audioBadgeState
    val hapticFeedback = AppSettings.hapticFeedbackState
    val shufflePersistent = player.shufflePersistent
    val hiddenFolders = AppSettings.excludedFoldersState.size
    val versionName = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "1.3"
    }
    // Live update state: the Settings row follows the check, download and install as they happen.
    val updatePhase by UpdateManager.phase.collectAsState()
    // The automatic update-check switch: on unless the user turned it off for zero network use.
    val autoUpdateCheck = AppSettings.autoUpdateCheckState

    val top = statusBarHeight()
    val topPad = top + 56.dp
    val headerFade = Brush.verticalGradient(
        0f to colors.background,
        0.72f to colors.background,
        1f to colors.background.copy(alpha = 0f),
    )
    Box(Modifier.fillMaxSize().background(colors.background)) {
        ScrollEdgeBlur(visible = scroll.value > 0, bandHeight = topPad + 16.dp, modifier = Modifier.fillMaxSize()) {
            // On tablets and wide screens the page keeps a comfortable reading width in the middle.
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight().verticalScroll(scroll).padding(top = topPad, bottom = navigationBarHeight())) {
                    ProfileCard(controller)

                    SettingsSection("Appearance")
                    SettingsCard {
                        ThemePicker(selected = AppSettings.themeModeState, onPick = { AppSettings.setThemeMode(context, it) })
                        SettingsDivider()
                        SettingsRow("Accent colour", detail = AppSettings.accentColorState.label, onClick = { controller.sheet = CodaSheetState.AccentColor })
                        SettingsDivider()
                        SettingsRow("Language", detail = AppLocaleStore.current(context).nativeName, onClick = { controller.sheet = CodaSheetState.Language })
                        SettingsDivider()
                        SettingsToggle("Audio quality badge", audioBadge, detail = "Show FLAC, MP3 and Lossless under the progress bar") { AppSettings.setAudioBadge(context, it) }
                    }

                    SettingsSection("Playback")
                    SettingsCard {
                        SettingsToggle("Keep screen awake", keepAwake, detail = "While music plays") { AppSettings.setKeepScreenAwake(context, it) }
                        SettingsDivider()
                        SettingsToggle("Skip silence", skipSilence, detail = "Jump over quiet parts") { value ->
                            player.setSkipSilence(value)
                        }
                        SettingsDivider()
                        SettingsToggle("Shuffle stays on after restart", shufflePersistent) { player.updateShufflePersistent(it) }
                        SettingsDivider()
                        SettingsToggle("Keep the played songs in the queue", queueHistory) { value ->
                            player.updateHistoryEnabled(value)
                        }
                        SettingsDivider()
                        SettingsToggle(
                            label = "Haptic feedback",
                            checked = hapticFeedback,
                            detail = "Soft ticks on taps and gestures",
                        ) { AppSettings.setHapticFeedback(context, it) }
                        SettingsDivider()
                        SettingsRow("Playback tools", onClick = { controller.sheet = CodaSheetState.PlaybackTools })
                        SettingsDivider()
                        SettingsRow("Sound", detail = "Equaliser, ReplayGain, loudness", onClick = { controller.sheet = CodaSheetState.Sound })
                    }

                    SettingsSection("Library")
                    SettingsCard {
                        SettingsToggle("Listening stats", listeningStats, detail = "Builds Top Songs, Recently Played and your personal mixes") { value ->
                            StatsStore.setEnabled(context, value)
                        }
                        SettingsDivider()
                        SettingsRow("Your listening stats", detail = "Top songs, artists and habits", onClick = { controller.open(CodaDetail.Stats) })
                        SettingsDivider()
                        SettingsRow("Refresh library", detail = songsLabel(controller.tracks.size), onClick = { controller.requestLibrary() })
                        SettingsDivider()
                        SettingsRow("Hidden folders", detail = if (hiddenFolders == 0) null else "$hiddenFolders hidden", onClick = { controller.sheet = CodaSheetState.HiddenFolders })
                        SettingsDivider()
                        SettingsRow(
                            "Lyrics folder",
                            detail = lyricsFolderLabel(AppSettings.lrcFolderUriState).takeIf { it.isNotBlank() },
                            onClick = { controller.sheet = CodaSheetState.LyricsFolder },
                        )
                        SettingsDivider()
                        SettingsRow("Backup and restore", onClick = { controller.sheet = CodaSheetState.Backup })
                    }

                    SettingsSection("About")
                    SettingsCard {
                        SettingsRow(label = "Software update", detail = updateRowDetail(context, updatePhase), onClick = { controller.sheet = CodaSheetState.SoftwareUpdate() })
                        SettingsDivider()
                        SettingsToggle(label = "Check for updates automatically", checked = autoUpdateCheck) { value ->
                            AppSettings.setAutoUpdateCheck(context, value)
                        }
                        SettingsDivider()
                        CollapsibleRow(label = "About ${Brand.NAME}", detail = localizedTemplate(R.string.ui_t_version, versionName), expanded = aboutOpen, onToggle = { aboutOpen = !aboutOpen }) {
                            CodaText(
                                "A local music player for the audio files on this phone. Playlists, likes, lyrics, stats and settings stay on the device.",
                                style = CodaType.Secondary,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                CodaText("No accounts, no ads", style = CodaType.Body, modifier = Modifier.weight(1f))
                                CodaText("No tracking", style = CodaType.Body.sized(15f), color = colors.textSecondary)
                            }
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                CodaText("Network use", style = CodaType.Body, modifier = Modifier.weight(1f))
                                CodaText("App updates only", style = CodaType.Body.sized(15f), color = colors.textSecondary)
                            }
                            CodaText(
                                "Built by MOH23RD.",
                                style = CodaType.Secondary,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        SettingsDivider()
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
                        SettingsDivider()
                        CollapsibleRow(label = "Open-source licences", expanded = licencesOpen, onToggle = { licencesOpen = !licencesOpen }) {
                            APP_LICENCES.forEach { licence ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    CodaText(licence.name, style = CodaType.TrackTitle, modifier = Modifier.weight(1f))
                                    CodaText(licence.licence.label, style = CodaType.Caption, color = colors.textSecondary)
                                }
                            }
                        }
                        SettingsDivider()
                        CollapsibleRow(
                            label = "Diagnostics",
                            detail = if (diagnostics.isEmpty()) null else "Warnings: ${diagnostics.size}",
                            expanded = diagnosticsOpen,
                            onToggle = { diagnosticsOpen = !diagnosticsOpen },
                        ) {
                            DiagnosticsPanel()
                        }
                    }
                    Box(Modifier.fillMaxWidth().padding(top = 22.dp), contentAlignment = Alignment.Center) {
                        CodaText("Built by MOH23RD.", style = CodaType.Caption, color = colors.textSecondary)
                    }
                    Box(Modifier.height(28.dp))
                }
            }
        }
        // Header keeps the page colour so scrolled rows never ghost behind the title.
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 640.dp)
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

/** Profile card at the top of Settings: avatar, name and the edit button. */
@Composable
private fun ProfileCard(controller: CodaController) {
    val colors = CodaTheme.colors
    val name = ProfileStore.name
    val albums = remember(controller.tracks, controller.parsing) { groupAlbums(controller.tracks, controller.parsing).size }
    val edit = { controller.sheet = CodaSheetState.EditProfile }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.clip(CircleShape).tap(edit, onClickLabel = "Edit profile")) {
            ProfileAvatar(62.dp)
        }
        Column(Modifier.weight(1f)) {
            CodaText(
                name.ifBlank { "Your name" },
                style = CodaType.SectionTitle.sized(20f),
                color = if (name.isBlank()) colors.textSecondary else colors.text,
                maxLines = 1,
            )
            CodaText(
                "${songsLabel(controller.tracks.size)} · ${albumsLabel(albums)}",
                style = CodaType.Secondary,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
        CircleButton(
            icon = CodaIcons.Pencil,
            onClick = edit,
            contentDescription = "Edit profile",
            background = colors.background,
            size = 36.dp,
            iconSize = 17.dp,
        )
    }
}

/** Section caption above a card of rows. */
@Composable
private fun SettingsSection(title: String) {
    // Translate first: the map holds the normal-case text, not the upper-case heading.
    CodaText(
        localizedText(title).uppercase(),
        style = CodaType.Caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp),
        color = CodaTheme.colors.textSecondary,
        modifier = Modifier.padding(start = 30.dp, end = 20.dp, top = 20.dp, bottom = 6.dp),
    )
}

/** Rounded card that holds the rows of one section. */
@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(CodaTheme.colors.surface)
            .padding(vertical = 4.dp),
        content = content,
    )
}

/** Thin line between the rows of a card, inset to line up with the row text. */
@Composable
private fun SettingsDivider() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(0.7.dp).background(CodaTheme.colors.separator))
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
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).tap(onToggle).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CodaText(label, style = CodaType.Body, modifier = Modifier.weight(1f), maxLines = 1)
            if (detail != null) CodaText(detail, style = CodaType.Body.sized(15f), color = colors.textSecondary, maxLines = 1)
            Box(Modifier.padding(start = 6.dp).graphicsLayer { rotationZ = turn }) {
                CodaIcon(CodaIcons.ChevronRight, colors.textTertiary, size = 18.dp)
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(240, easing = CodaMotion.Ease)) + fadeIn(tween(200, easing = CodaMotion.Ease)),
            exit = shrinkVertically(tween(200, easing = CodaMotion.Ease)) + fadeOut(tween(140, easing = CodaMotion.Ease)),
        ) {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp), content = content)
        }
    }
}

/** Compact segmented row: System follows the phone, Light and Dark pin the look. */
@Composable
private fun ThemePicker(selected: CodaThemeMode, onPick: (CodaThemeMode) -> Unit) {
    val colors = CodaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CodaText("Theme", style = CodaType.Body, modifier = Modifier.weight(1f), maxLines = 1)
        Row(
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(colors.background.copy(alpha = 0.55f)).padding(2.dp),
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
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).semantics(mergeDescendants = true) {}.padding(horizontal = 16.dp, vertical = 8.dp),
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
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .then(if (onClick != null) Modifier.tap(onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CodaText(label, style = CodaType.Body, maxLines = 1)
        if (detail != null) {
            // The detail keeps its place at the right and gives way first when
            // both do not fit, so the row label is never cut to "Sou…".
            CodaText(
                detail,
                style = CodaType.Body.sized(15f),
                color = CodaTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
        } else if (onClick != null) {
            Spacer(Modifier.weight(1f))
        }
        if (onClick != null) {
            Box(Modifier.padding(start = 6.dp)) { CodaIcon(CodaIcons.ChevronRight, CodaTheme.colors.textTertiary, size = 18.dp) }
        }
    }
}

/**
 * The "Software update" row detail in the phone language for the live update
 * state. The update logic keeps its plain English status text; the row fills
 * the matching translated template here, so the status reads in every language.
 */
@Composable
private fun updateRowDetail(context: android.content.Context, phase: UpdatePhase): String {
    val installed = remember(phase) { UpdateManager.installedVersionName(context) }
    return when (phase) {
        UpdatePhase.Idle -> localizedTemplate(R.string.ui_t_version, installed)
        UpdatePhase.Checking -> localizedText("Checking…")
        UpdatePhase.UpToDate -> localizedText("Up to date")
        is UpdatePhase.Available -> localizedTemplate(R.string.ui_t_update_available, phase.versionName)
        is UpdatePhase.Downloading -> localizedTemplate(R.string.ui_t_update_downloading, percentLabel(phase.fraction))
        is UpdatePhase.Installing -> localizedText("Installing…")
        is UpdatePhase.NeedsPermission -> localizedTemplate(R.string.ui_t_update_available, phase.versionName)
        is UpdatePhase.Failed ->
            if (phase.versionName.isBlank()) localizedTemplate(R.string.ui_t_version, installed)
            else localizedTemplate(R.string.ui_t_update_available, phase.versionName)
        is UpdatePhase.Installed -> localizedText("Update finished")
    }
}
