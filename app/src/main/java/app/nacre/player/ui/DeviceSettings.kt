package app.nacre.player.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.nacre.player.player.PlayerController
import app.nacre.player.playlist.PlaylistStore
import app.nacre.player.settings.AppSettings
import app.nacre.player.system.BLUETOOTH_AUTO_PLAY_OPTIONS
import app.nacre.player.system.BluetoothAutoPlay
import app.nacre.player.system.RhythmHapticsSession
import app.nacre.player.system.bluetoothAutoPlayLabel
import app.nacre.player.system.isIgnoringBatteryOptimizations
import app.nacre.player.system.openBatteryOptimizationSettings

/**
 * The Device part of Settings, in the Playback tools section: Keep screen
 * awake, Rhythm haptics (with the phone's capability check), Headset resume,
 * Bluetooth auto-play and the battery optimisation prompt. Plain Material
 * controls inside the Settings card; no glass.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceSection(controller: PlayerController) {
    val context = LocalContext.current
    val haptics by RhythmHapticsSession.state.collectAsState()
    val keepAwake = AppSettings.keepScreenAwakeState
    val playlists = PlaylistStore.playlists
    var headsetResume by remember { mutableStateOf(AppSettings.headsetResume(context)) }
    var autoPlay by remember { mutableStateOf(AppSettings.bluetoothAutoPlay(context)) }
    var chosenPlaylist by remember { mutableStateOf(AppSettings.bluetoothPlaylistIdState) }
    var batteryIgnored by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryIgnored = isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        DeviceSwitchRow(
            title = "Keep screen awake",
            body = "Keep the screen on while music plays.",
            checked = keepAwake,
            onCheckedChange = { AppSettings.setKeepScreenAwake(context, it) },
        )

        DeviceSwitchRow(
            title = "Rhythm haptics",
            body = if (haptics.available) {
                "Feel the music through the phone's haptic motor while it plays. " +
                    "Works with the phone speaker and wired headphones on phones that support haptic audio."
            } else {
                "This phone does not support rhythm haptics."
            },
            checked = haptics.available && haptics.enabled,
            enabled = haptics.available,
            onCheckedChange = { controller.setRhythmHaptics(it) },
        )

        DeviceSwitchRow(
            title = "Headset resume",
            body = "When headphones or a Bluetooth device connect again within 5 minutes of a pause, " +
                "play the song again. Pressing play or pause yourself clears it.",
            checked = headsetResume,
            onCheckedChange = {
                headsetResume = it
                controller.setHeadsetResume(it)
            },
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Bluetooth auto-play",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "When Bluetooth headphones, a speaker or your car connect while nothing is playing, " +
                    "start music: the last queue, all songs on the phone shuffled with the saved shuffle rules, " +
                    "or one of your playlists from its first song.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BLUETOOTH_AUTO_PLAY_OPTIONS.forEach { option ->
                    FilterChip(
                        selected = autoPlay == option,
                        onClick = {
                            autoPlay = option
                            AppSettings.setBluetoothAutoPlay(context, option)
                        },
                        label = { Text(bluetoothAutoPlayLabel(option)) },
                    )
                }
            }
            if (autoPlay == BluetoothAutoPlay.Playlist) {
                if (playlists.isEmpty()) {
                    Text(
                        text = "You have no playlists yet. Create one in Library → Playlists first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "Playlist to start",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        playlists.forEach { playlist ->
                            FilterChip(
                                selected = chosenPlaylist == playlist.id,
                                onClick = {
                                    chosenPlaylist = playlist.id
                                    AppSettings.setBluetoothPlaylistId(context, playlist.id)
                                },
                                label = { Text(playlist.name) },
                            )
                        }
                    }
                    if (playlists.none { it.id == chosenPlaylist }) {
                        Text(
                            text = "Pick the playlist to start when Bluetooth connects.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Battery optimisation",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (batteryIgnored) {
                    "Background playback is unrestricted. Android will not put Nacre to sleep " +
                        "while music plays."
                } else {
                    "Android may limit background playback to save battery, which can stop music or " +
                        "the sleep timer. Allow Nacre to run without battery optimisation so " +
                        "playback keeps going with the screen off."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = {
                    openBatteryOptimizationSettings(context)
                    batteryIgnored = isIgnoringBatteryOptimizations(context)
                },
            ) {
                Text(if (batteryIgnored) "Open battery settings" else "Allow background playback")
            }
        }
    }
}

@Composable
private fun DeviceSwitchRow(
    title: String,
    body: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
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
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}
