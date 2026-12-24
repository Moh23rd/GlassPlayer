package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.widget.WidgetKind
import dev.moh23rd.glassplayer.widget.WidgetPinner
import dev.moh23rd.glassplayer.widget.WidgetRefresh
import dev.moh23rd.glassplayer.widget.WidgetSettings
import dev.moh23rd.glassplayer.widget.WidgetSettingsStore

/**
 * The Widgets card in Settings → Appearance: whether all widgets follow the
 * cover palette, whether the live lyrics widget shows the next synced line,
 * and an Add button for each home-screen widget. Choices are saved and every
 * widget redraws at once; when the launcher does not support pin requests, a
 * note explains how to add widgets from the launcher.
 */
@Composable
fun WidgetSection() {
    val context = LocalContext.current
    val settings = WidgetSettingsStore.settings
    val canPin = remember(context) { WidgetPinner.isSupported(context) }
    fun update(updated: WidgetSettings) {
        WidgetSettingsStore.set(context, updated)
        WidgetRefresh.request(context)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WidgetToggle(
            title = "Follow cover palette",
            body = "All widgets take their colours from the current song's cover art. Turn off to use the app's blue colours.",
            checked = settings.followCoverPalette,
            onChange = { update(settings.copy(followCoverPalette = it)) },
        )
        WidgetToggle(
            title = "Show next line",
            body = "The live lyrics widget shows the current synced line and the next one under it.",
            checked = settings.showNextLyric,
            onChange = { update(settings.copy(showNextLyric = it)) },
        )
        Text(
            text = "All widgets show the same song, controls and queue as the app. They stay offline and use local cover art and local lyrics.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "Add to Home screen",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        WidgetKind.entries.forEach { kind ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${kind.label} · ${kind.sizeLabel}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = kind.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (canPin) {
                    TextButton(onClick = { WidgetPinner.requestPin(context, kind) }) {
                        Text("Add")
                    }
                }
            }
        }
        if (!canPin) {
            Text(
                text = "This launcher does not support adding widgets from here. Long-press your home screen and choose Widgets to add a Glass Player widget.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WidgetToggle(
    title: String,
    body: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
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
