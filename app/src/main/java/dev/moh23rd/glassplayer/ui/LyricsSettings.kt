package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.lyrics.LYRICS_AUTO_HIDE_OPTIONS_SEC
import dev.moh23rd.glassplayer.lyrics.LyricsFontSize
import dev.moh23rd.glassplayer.lyrics.LyricsHighlightStyle
import dev.moh23rd.glassplayer.lyrics.lyricsAutoHideLabel
import dev.moh23rd.glassplayer.settings.AppSettings

/**
 * The Lyrics card in Settings → Appearance: font size, the active line
 * highlight style, word-by-word highlight and glow, duet layout, background
 * vocals, animated blur, the auto-hide delay and immersive mode. Every choice
 * is saved and applies to the Lyrics screen at once. Server lyrics and online
 * lookups stay off; nothing leaves the phone.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LyricsDisplaySection() {
    val context = LocalContext.current
    val settings = AppSettings.lyricsDisplayState
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Font size",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LyricsFontSize.entries.forEach { option ->
                FilterChip(
                    selected = settings.fontSize == option,
                    onClick = { AppSettings.setLyricsDisplay(context, settings.copy(fontSize = option)) },
                    label = { Text(option.label) },
                )
            }
        }
        Text(
            text = "Highlight style",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LyricsHighlightStyle.entries.forEach { option ->
                FilterChip(
                    selected = settings.highlightStyle == option,
                    onClick = { AppSettings.setLyricsDisplay(context, settings.copy(highlightStyle = option)) },
                    label = { Text(option.label) },
                )
            }
        }
        Text(
            text = settings.highlightStyle.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LyricsSwitchRow(
            title = "Word-by-word highlight",
            body = "Words fill in as they are sung in word-timed LRC and TTML lyrics.",
            checked = settings.wordHighlight,
            onChange = { AppSettings.setLyricsDisplay(context, settings.copy(wordHighlight = it)) },
        )
        LyricsSwitchRow(
            title = "Word glow",
            body = "Sung words glow. Works together with word-by-word highlight.",
            checked = settings.wordGlow,
            onChange = { AppSettings.setLyricsDisplay(context, settings.copy(wordGlow = it)) },
        )
        LyricsSwitchRow(
            title = "Duet layout",
            body = "Lines from two singers sit on the left and on the right.",
            checked = settings.duetLayout,
            onChange = { AppSettings.setLyricsDisplay(context, settings.copy(duetLayout = it)) },
        )
        LyricsSwitchRow(
            title = "Background vocals",
            body = "Show backing vocal lines smaller and dimmer.",
            checked = settings.backgroundVocals,
            onChange = { AppSettings.setLyricsDisplay(context, settings.copy(backgroundVocals = it)) },
        )
        LyricsSwitchRow(
            title = "Animated blur",
            body = "Lines far from the active line soften as they fade out.",
            checked = settings.animatedBlur,
            onChange = { AppSettings.setLyricsDisplay(context, settings.copy(animatedBlur = it)) },
        )
        LyricsSwitchRow(
            title = "Immersive mode",
            body = "Hide the lyrics controls while a song plays. Tap the lyrics to show them again.",
            checked = settings.immersiveMode,
            onChange = { AppSettings.setLyricsDisplay(context, settings.copy(immersiveMode = it)) },
        )
        Text(
            text = "Auto-hide delay",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LYRICS_AUTO_HIDE_OPTIONS_SEC.forEach { option ->
                FilterChip(
                    selected = settings.autoHideDelaySec == option,
                    onClick = { AppSettings.setLyricsDisplay(context, settings.copy(autoHideDelaySec = option)) },
                    label = { Text(lyricsAutoHideLabel(option)) },
                )
            }
        }
        Text(
            text = "How long the controls stay in immersive mode while a song plays before they hide. " +
                "Never keeps them on screen. Lyrics come from the audio file's tags, .lrc and .ttml files in " +
                "your lyrics folder, or text you import or edit on the Lyrics screen. Server lyrics and online " +
                "lookups stay off: nothing leaves your phone.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LyricsSwitchRow(
    title: String,
    body: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
