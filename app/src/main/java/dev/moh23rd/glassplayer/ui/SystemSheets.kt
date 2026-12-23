package dev.moh23rd.glassplayer.ui

import android.content.Context
import android.content.Intent
import android.media.MediaRouter2
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.system.AudioOutputKind
import dev.moh23rd.glassplayer.system.AudioOutputSession
import dev.moh23rd.glassplayer.system.outputKindLabel

/**
 * The "Play on" output picker, opened from the glass output button in Now
 * Playing. Plain Material controls; the glass stays on the Now Playing buttons.
 *
 * It lists Automatic (follow the phone's routing) and the connected outputs
 * (phone speaker, wired headphones, USB audio, Bluetooth and hearing aids),
 * marks the one in use and sends the user's choice to PlaybackService. Android
 * decides the final route and may ignore a hint for some outputs, so the sheet
 * says so and links to the system output switcher.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OutputSheet(controller: PlayerController, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val snapshot by AudioOutputSession.state.collectAsState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Speaker,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = "Play on",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            when {
                !snapshot.ready -> Text(
                    text = "Looking for audio outputs…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                snapshot.outputs.isEmpty() -> Text(
                    text = "No audio outputs found.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutputRow(
                        icon = Icons.Rounded.Autorenew,
                        title = "Automatic",
                        subtitle = "Follow the phone's audio routing",
                        selected = snapshot.followsSystem,
                        onClick = { controller.followSystemOutput() },
                    )
                    snapshot.outputs.forEach { option ->
                        val active = snapshot.active
                        val inUse = active != null && active.id == option.id
                        OutputRow(
                            icon = outputIcon(option.kind),
                            title = option.name,
                            subtitle = if (inUse) {
                                "${outputKindLabel(option.kind)} · In use"
                            } else {
                                outputKindLabel(option.kind)
                            },
                            selected = !snapshot.followsSystem && snapshot.preferredId == option.id,
                            onClick = { controller.selectAudioOutput(option.id) },
                        )
                    }
                }
            }

            Text(
                text = "Android picks the final audio route. If a connected device does not switch, " +
                    "use the system output picker to connect or choose another device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { openSystemOutputSwitcher(context) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("System output picker")
            }
        }
    }
}

/** One choice in the output picker: icon, name, kind and a radio mark when selected. */
@Composable
private fun OutputRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) colors.primary else colors.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        RadioButton(selected = selected, onClick = null)
    }
}

private fun outputIcon(kind: AudioOutputKind): ImageVector = when (kind) {
    AudioOutputKind.PhoneSpeaker -> Icons.Rounded.PhoneAndroid
    AudioOutputKind.Wired -> Icons.Rounded.Headphones
    AudioOutputKind.Usb -> Icons.Rounded.Usb
    AudioOutputKind.Bluetooth -> Icons.Rounded.Bluetooth
    AudioOutputKind.HearingAid -> Icons.Rounded.Hearing
    AudioOutputKind.Other -> Icons.Rounded.Speaker
}

/** Android 14+ system output switcher, else Bluetooth settings to connect a paired device. */
private fun openSystemOutputSwitcher(context: Context) {
    val shown = runCatching { MediaRouter2.getInstance(context).showSystemOutputSwitcher() }.getOrDefault(false)
    if (shown) return
    runCatching {
        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
