package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.R
import dev.moh23rd.glassplayer.info.ExperimentalStore

/**
 * The Experimental card content in Settings → Playback tools: the
 * high-detail waveform switch (96 bars instead of 48), the local performance
 * recorder switch and a button that opens the performance recorder panel.
 * Choices are saved by [ExperimentalStore] and apply at once. Plain Material;
 * no glass.
 */
@Composable
fun ExperimentalSection(onOpenRecorder: () -> Unit) {
    val context = LocalContext.current
    val settings = ExperimentalStore.settings
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = stringResource(R.string.experimental_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ExperimentalSwitchRow(
            title = stringResource(R.string.experimental_waveform_title),
            body = stringResource(R.string.experimental_waveform_body),
            checked = settings.highDetailWaveform,
            onCheckedChange = { on ->
                ExperimentalStore.set(context, settings.copy(highDetailWaveform = on))
            },
        )
        ExperimentalSwitchRow(
            title = stringResource(R.string.experimental_recorder_title),
            body = stringResource(R.string.experimental_recorder_body),
            checked = settings.performanceRecorder,
            onCheckedChange = { on ->
                ExperimentalStore.set(context, settings.copy(performanceRecorder = on))
            },
        )
        OutlinedButton(onClick = onOpenRecorder, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.experimental_open_recorder))
        }
    }
}

@Composable
private fun ExperimentalSwitchRow(
    title: String,
    body: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
