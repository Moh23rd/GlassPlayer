package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.library.LyricsSource
import dev.moh23rd.glassplayer.player.RepeatMode
import dev.moh23rd.glassplayer.playback.FADE_OPTIONS_MS
import dev.moh23rd.glassplayer.playback.fadeDurationLabel
import dev.moh23rd.glassplayer.settings.AppSettings

/** The Settings screen: library, playback, lyrics and sleep options. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { AppSettings(context) }
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
        ) {
            SectionTabs(
                tabs = listOf("Library", "Playback", "Lyrics", "Sleep"),
                selected = selectedTab,
                onSelect = { selectedTab = it },
            )
            Spacer(Modifier.size(12.dp))
            when (selectedTab) {
                0 -> LibrarySettings(settings)
                1 -> PlaybackSettings(settings)
                2 -> LyricsSettings(settings)
                else -> SleepSettings(settings)
            }
        }
    }
}

/** Library tab: where lyrics are saved and how the library is scanned. */
@Composable
private fun LibrarySettings(settings: AppSettings) {
    var viewMode by remember { mutableIntStateOf(settings.libraryViewMode) }
    var excludedFolders by remember { mutableStateOf(settings.excludedFolders) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        SettingsCard {
            Text("Songs", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.size(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Excluded folders", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Folders the scan skips. Use one line per folder name or path fragment.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.size(8.dp))
            OutlinedInput(
                value = excludedFolders,
                onValueChange = {
                    excludedFolders = it
                    settings.excludedFolders = it
                },
                placeholder = "Recordings",
                singleLine = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.size(12.dp))
        SettingsCard {
            Text("Appearance", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.size(8.dp))
            Text(
                "Library view",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("List", "Grid").forEachIndexed { index, label ->
                    FilterChip(
                        selected = viewMode == index,
                        onClick = {
                            viewMode = index
                            settings.libraryViewMode = index
                        },
                        label = { Text(label) },
                    )
                }
            }
        }
        Spacer(Modifier.size(20.dp))
    }
}

/** Playback tab: play/pause fade, crossfade, circular queue and how songs flow. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaybackSettings(settings: AppSettings) {
    var pauseFadeMs by remember { mutableIntStateOf(settings.pauseFadeMs) }
    var playFadeMs by remember { mutableIntStateOf(settings.playFadeMs) }
    var circularQueue by remember { mutableStateOf(settings.circularQueueEnabled) }
    var repeatMode by remember { mutableIntStateOf(settings.repeatMode) }
    var seekForwardMs by remember { mutableIntStateOf(settings.seekForwardMs) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        SettingsCard {
            Text("Playback", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.size(8.dp))
            Text(
                "Pause fade: how long the music takes to fade out after pausing",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FADE_OPTIONS_MS.forEach { option ->
                    FilterChip(
                        selected = pauseFadeMs == option,
                        onClick = {
                            pauseFadeMs = option
                            settings.pauseFadeMs = option
                        },
                        label = { Text(fadeDurationLabel(option)) },
                    )
                }
            }
            Spacer(Modifier.size(8.dp))
            Text(
                "Play fade: how long the music takes to fade in after pressing play",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FADE_OPTIONS_MS.forEach { option ->
                    FilterChip(
                        selected = playFadeMs == option,
                        onClick = {
                            playFadeMs = option
                            settings.playFadeMs = option
                        },
                        label = { Text(fadeDurationLabel(option)) },
                    )
                }
            }
            CrossfadeSection()
            Spacer(Modifier.size(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.size(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Circular queue", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "When the queue reaches the end, go back to the first song instead of stopping.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = circularQueue,
                    onCheckedChange = { checked ->
                        circularQueue = checked
                        settings.circularQueueEnabled = checked
                    },
                )
            }
            Spacer(Modifier.size(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.size(12.dp))
            Text(
                "How songs flow",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RepeatMode.entries.forEach { mode ->
                    FilterChip(
                        selected = repeatMode == mode.value,
                        onClick = {
                            repeatMode = mode.value
                            settings.repeatMode = mode.value
                        },
                        label = { Text(mode.label) },
                    )
                }
            }
            Spacer(Modifier.size(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.size(12.dp))
            Text(
                "Seek forward button",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10_000, 15_000, 30_000).forEach { option ->
                    FilterChip(
                        selected = seekForwardMs == option,
                        onClick = {
                            seekForwardMs = option
                            settings.seekForwardMs = option
                        },
                        label = { Text(if (option == 10_000) "10 seconds" else "${option / 1000} seconds") },
                    )
                }
            }
        }
        Spacer(Modifier.size(20.dp))
    }
}

/** Lyrics tab: where lyrics come from and how they line up. */
@Composable
private fun LyricsSettings(settings: AppSettings) {
    var source by remember { mutableIntStateOf(settings.lyricsSource) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        SettingsCard {
            Text("Lyrics", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.size(8.dp))
            Text(
                "Lyrics source",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LyricsSource.entries.forEach { option ->
                    FilterChip(
                        selected = source == option.value,
                        onClick = {
                            source = option.value
                            settings.lyricsSource = option.value
                        },
                        label = { Text(option.label) },
                    )
                }
            }
        }
        Spacer(Modifier.size(20.dp))
    }
}

/** Sleep tab: fade-out length and the end-of-track behaviour. */
@Composable
private fun SleepSettings(settings: AppSettings) {
    var fadeOut by remember { mutableStateOf(settings.sleepFadeOut) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        SettingsCard {
            Text("Sleep timer", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.size(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Fade out before pausing", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "When a countdown ends, fade the music out over ten seconds before pausing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = fadeOut,
                    onCheckedChange = { checked ->
                        fadeOut = checked
                        settings.sleepFadeOut = checked
                    },
                )
            }
        }
        Spacer(Modifier.size(20.dp))
    }
}

/** A rounded plain-Material card used for each group of settings. */
@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(16.dp),
    ) {
        content()
    }
}
