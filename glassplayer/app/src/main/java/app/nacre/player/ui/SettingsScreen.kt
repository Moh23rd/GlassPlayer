package app.nacre.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nacre.player.info.APP_CHANGELOG
import app.nacre.player.info.APP_LICENCES
import app.nacre.player.settings.AppSettings
import app.nacre.player.stats.StatsStore
import app.nacre.player.ui.theme.CodaAccent
import app.nacre.player.ui.theme.CodaTheme
import app.nacre.player.ui.theme.CodaType

/** Settings page: playback switches, library actions and the about block. */
@Composable
fun SettingsScreen(controller: CodaController) {
    val colors = CodaTheme.colors
    val context = controller.context
    val player = controller.player
    val scroll = rememberScrollState()

    var skipSilence by remember { mutableStateOf(AppSettings.skipSilenceEnabled(context)) }
    var queueHistory by remember { mutableStateOf(AppSettings.queueHistoryEnabled(context)) }
    var listeningStats by remember { mutableStateOf(StatsStore.enabled) }
    val keepAwake = AppSettings.keepScreenAwakeState
    val shufflePersistent = player.shufflePersistent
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
            AccentPicker(selected = AppSettings.accentColorState, onPick = { AppSettings.setAccentColor(context, it) })

            SettingsSection("Playback")
            SettingsToggle("Keep screen awake", keepAwake, detail = "While music plays") { AppSettings.setKeepScreenAwake(context, it) }
            SettingsToggle("Skip silence", skipSilence, detail = "Jump over quiet parts") { value ->
                skipSilence = value
                player.setSkipSilence(value)
            }
            SettingsToggle("Shuffle stays on after restart", shufflePersistent) { player.updateShufflePersistent(it) }
            SettingsToggle("Keep the played songs in the queue", queueHistory) { value ->
                queueHistory = value
                AppSettings.setQueueHistoryEnabled(context, value)
            }

            SettingsSection("Library")
            SettingsToggle("Listening stats", listeningStats, detail = "Builds Top Songs and Recently Played") { value ->
                listeningStats = value
                StatsStore.setEnabled(context, value)
            }
            SettingsRow("Refresh library", detail = "${songsLabel(controller.tracks.size)}", onClick = { controller.requestLibrary() })

            SettingsSection("About")
            SettingsRow("Version", detail = versionName)
            SettingsRow("Offline only", detail = "No network access")
            CodaText(
                "A local music player for the audio files on this phone. Playlists, likes, lyrics, stats and settings stay on the device.",
                style = CodaType.Secondary,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )

            SettingsSection("Changelog")
            APP_CHANGELOG.forEach { entry ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CodaText("Version ${entry.version}", style = CodaType.CardTitle)
                    CodaText(entry.date, style = CodaType.Caption, color = colors.textSecondary)
                    entry.highlights.forEach { line ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CodaText("•", style = CodaType.Secondary, color = colors.textSecondary)
                            CodaText(line, style = CodaType.Secondary, color = colors.textSecondary, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            SettingsSection("Open-source licences")
            APP_LICENCES.forEach { licence ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 7.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CodaText(licence.name, style = CodaType.TrackTitle, modifier = Modifier.weight(1f))
                    CodaText(licence.licence.name, style = CodaType.Caption, color = colors.textSecondary)
                }
            }
            Spacer(Modifier.height(14.dp))
            CodaText(
                "In-app icons from Lucide (ISC licence). Launcher icon from Phosphor Icons (MIT licence).",
                style = CodaType.Caption,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
                Spacer(Modifier.height(36.dp))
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
    CodaText(
        title.uppercase(),
        style = CodaType.Caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp),
        color = CodaTheme.colors.textSecondary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 6.dp),
    )
}

/** Row of colour dots: tap one to recolour highlights, switches and the tab bar. */
@Composable
private fun AccentPicker(selected: CodaAccent, onPick: (CodaAccent) -> Unit) {
    val colors = CodaTheme.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        CodaText("Accent colour", style = CodaType.Body)
        CodaText("Highlights, switches and the tab bar", style = CodaType.Caption, color = colors.textSecondary)
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CodaAccent.entries.forEach { option ->
                val on = option == selected
                val shades = if (colors.dark) option.dark else option.light
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .then(if (on) Modifier.border(2.dp, colors.text, CircleShape) else Modifier)
                        .tap { onPick(option) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(shades.accent), contentAlignment = Alignment.Center) {
                        if (on) CodaIcon(CodaIcons.Check, Color.White, size = 15.dp, strokeScale = 1.15f)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsToggle(label: String, checked: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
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

@Composable
private fun SettingsRow(label: String, detail: String? = null, onClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.tap(onClick) else Modifier).padding(horizontal = 20.dp, vertical = 13.dp),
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
