package app.phonokeep.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.phonokeep.player.R
import app.phonokeep.player.playback.EqualizerSession
import app.phonokeep.player.playback.LoudnessAnalysis
import app.phonokeep.player.playback.ReplayGainMode
import app.phonokeep.player.playback.eqBandDbLabel
import app.phonokeep.player.playback.eqFrequencyLabel
import app.phonokeep.player.playback.eqPresetChipIndex
import app.phonokeep.player.playback.eqPresetForChip
import app.phonokeep.player.playback.eqPresetNames
import app.phonokeep.player.playback.eqSteppedLevel
import app.phonokeep.player.playback.preampLabel
import app.phonokeep.player.playback.steppedPreampDb
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType

/**
 * Sound: the system equaliser, ReplayGain and the local loudness analysis.
 *
 * The equaliser state comes from [EqualizerSession] (written by the playback
 * service); the controls send commands through [app.phonokeep.player.player.PlayerController].
 * ReplayGain and the charging analysis are saved settings, read by the service
 * for each song, so the switches apply without a restart.
 */
@Composable
fun SoundSheet(controller: CodaController) {
    val context = controller.context
    val colors = CodaTheme.colors
    val player = controller.player
    val eq by EqualizerSession.state.collectAsState()
    val analysis by LoudnessAnalysis.state.collectAsState()
    var mode by remember { mutableStateOf(AppSettings.replayGainMode(context)) }
    var preamp by remember { mutableStateOf(AppSettings.replayGainPreampDb(context)) }
    var preventClipping by remember { mutableStateOf(AppSettings.replayGainPreventClipping(context)) }
    var chargeWatch by remember { mutableStateOf(AppSettings.analyzeWhileCharging(context)) }

    SheetTitle("Sound")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 10.dp),
    ) {
        // --- Equaliser -----------------------------------------------------------
        SheetSection("Equaliser")
        if (eq.ready && !eq.available) {
            SheetNote("This phone has no system equaliser.")
        } else {
            SheetToggle("Equaliser", "Turn the system equaliser on or off", eq.enabled) { value ->
                player.setEqualizerEnabled(value)
            }
            PresetChipsRow(eqPresetNames(eq.presetNames), eqPresetChipIndex(eq.preset)) { chip ->
                player.selectEqualizerPreset(eqPresetForChip(chip))
            }
            eq.bandLevelsMb.forEachIndexed { index, levelMb ->
                val minMb = eq.minLevelMb.toInt()
                val maxMb = eq.maxLevelMb.toInt()
                BandRow(
                    label = eqFrequencyLabel(eq.bandCenterHz.getOrElse(index) { 0 }),
                    value = eqBandDbLabel(levelMb.toInt()),
                    onMinus = { player.setEqualizerBand(index, eqSteppedLevel(levelMb.toInt(), -1, minMb, maxMb).toInt()) },
                    onPlus = { player.setEqualizerBand(index, eqSteppedLevel(levelMb.toInt(), 1, minMb, maxMb).toInt()) },
                )
            }
            if (eq.bandLevelsMb.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp)) {
                    PlayPill(
                        text = "Reset",
                        onClick = { player.resetEqualizer() },
                        icon = null,
                        background = colors.surface,
                        foreground = colors.text,
                    )
                }
            }
        }

        // --- ReplayGain ------------------------------------------------------------
        SheetSection("ReplayGain")
        SheetNote("Sets each song's volume from its loudness.")
        val modes = ReplayGainMode.entries
        ChipRow(modes.map { it.label }, modes.indexOf(mode)) { index ->
            mode = modes[index]
            AppSettings.setReplayGainMode(context, modes[index])
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CodaText("Pre-amp", style = CodaType.Body, modifier = Modifier.weight(1f))
            StepButton("−", localizedTemplate(R.string.ui_t_decrease, localizedText("Pre-amp"))) {
                preamp = steppedPreampDb(preamp, -1)
                AppSettings.setReplayGainPreampDb(context, preamp)
            }
            CodaText(
                preampLabel(preamp),
                style = CodaType.Secondary.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.width(68.dp),
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            StepButton("+", localizedTemplate(R.string.ui_t_increase, localizedText("Pre-amp"))) {
                preamp = steppedPreampDb(preamp, 1)
                AppSettings.setReplayGainPreampDb(context, preamp)
            }
        }
        SheetToggle("Prevent clipping", "Lower the boost when a song's peak would clip", preventClipping) { value ->
            preventClipping = value
            AppSettings.setReplayGainPreventClipping(context, value)
        }

        // --- Loudness analysis -----------------------------------------------------
        SheetSection("Loudness analysis")
        SheetToggle("Analyse while charging", "Analyse songs while the phone charges", chargeWatch) { value ->
            chargeWatch = value
            AppSettings.setAnalyzeWhileCharging(context, value)
            LoudnessAnalysis.setChargingWatch(context, value)
        }
        if (analysis.running) {
            SheetNote("Analysing loudness…")
            if (analysis.currentTitle.isNotBlank()) {
                CodaText(
                    analysis.currentTitle,
                    style = CodaType.Body,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 2.dp),
                    maxLines = 1,
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 6.dp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(colors.surface),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(analysis.progress)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(colors.accent),
                )
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp)) {
                PlayPill(
                    text = "Stop analysis",
                    onClick = { LoudnessAnalysis.cancel() },
                    icon = null,
                    background = colors.surface,
                    foreground = colors.text,
                )
            }
        } else {
            SheetAction(CodaIcons.Waveform, "Analyse missing songs now") { LoudnessAnalysis.startNow(context) }
        }
    }
}

/** Preset pills in a horizontal scroll row, because a phone can report many presets. */
@Composable
private fun PresetChipsRow(names: List<String>, selectedIndex: Int, onPick: (Int) -> Unit) {
    val colors = CodaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        names.forEachIndexed { index, label ->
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

/** One equaliser band: frequency, value, and the 1 dB step buttons. */
@Composable
private fun BandRow(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    val colors = CodaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CodaText(label, style = CodaType.Secondary, color = colors.textSecondary, modifier = Modifier.weight(1f), maxLines = 1)
        StepButton("−", localizedTemplate(R.string.ui_t_decrease, label), onMinus)
        CodaText(
            value,
            style = CodaType.Secondary.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.width(72.dp),
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        StepButton("+", localizedTemplate(R.string.ui_t_increase, label), onPlus)
    }
}

/** A small round step button with a symbol ("−" or "+") and a spoken name such as "Decrease 60 Hz". */
@Composable
private fun StepButton(symbol: String, description: String, onClick: () -> Unit) {
    val colors = CodaTheme.colors
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(50))
            .background(colors.surface)
            .semantics { contentDescription = description }
            .tap(onClick),
        contentAlignment = Alignment.Center,
    ) {
        CodaText(
            symbol,
            style = CodaType.Body.copy(fontWeight = FontWeight.SemiBold),
            color = colors.text,
            modifier = Modifier.semantics { hideFromAccessibility() },
        )
    }
}
