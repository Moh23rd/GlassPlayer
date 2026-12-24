@file:OptIn(ExperimentalLayoutApi::class)

package dev.moh23rd.glassplayer.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.artwork.AppIcon
import dev.moh23rd.glassplayer.artwork.AppIcons
import dev.moh23rd.glassplayer.artwork.ArtworkFolderScanner
import dev.moh23rd.glassplayer.artwork.NowPlayingBackground
import dev.moh23rd.glassplayer.artwork.PaletteAccuracy
import dev.moh23rd.glassplayer.artwork.THEME_PRESETS
import dev.moh23rd.glassplayer.artwork.ThemePreset
import dev.moh23rd.glassplayer.artwork.artworkFolderLabel
import dev.moh23rd.glassplayer.library.ArtCache
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.supergooey.materialglass.ui.theme.Seeds
import dev.supergooey.materialglass.ui.theme.ThemeMode
import dev.supergooey.materialglass.ui.theme.ThemeSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The cards of Settings → Appearance added in Segment 14: [ThemeSection]
 * (theme mode, dynamic colour, AMOLED true black, theme presets, seed, palette
 * style, cover-art colours and palette accuracy), [NowPlayingStyleSection]
 * (background, the global Now Playing theme and the blur switches) and
 * [AppIconSection] (the default icon plus five alternates, and PNG export).
 * [ArtworkSection] is the Artwork card in Settings → Library.
 */

@Composable
private fun SettingSwitch(
    title: String,
    body: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

private fun isPresetSelected(preset: ThemePreset): Boolean =
    !ThemeSettings.dynamicColor &&
        ThemeSettings.seed == Color(preset.seedArgb) &&
        ThemeSettings.style == preset.style

// --- Appearance → Theme -----------------------------------------------------------

@Composable
fun ThemeSection() {
    val context = LocalContext.current
    val mode = ThemeSettings.mode
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Theme mode",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ThemeMode.entries.forEach { option ->
                FilterChip(
                    selected = mode == option,
                    onClick = { AppSettings.setThemeMode(context, option) },
                    label = { Text(option.label) },
                )
            }
        }
        SettingSwitch(
            title = "Dynamic colour",
            body = "Use the wallpaper's colours instead of the seed colour.",
            checked = ThemeSettings.dynamicColor,
            onChange = { AppSettings.setDynamicColor(context, it) },
        )
        SettingSwitch(
            title = "AMOLED true black",
            body = "Use pure black backgrounds in the dark theme.",
            checked = ThemeSettings.amoled,
            onChange = { AppSettings.setAmoled(context, it) },
        )
        Text(
            text = "Theme preset",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            THEME_PRESETS.forEach { preset ->
                FilterChip(
                    selected = isPresetSelected(preset),
                    onClick = { AppSettings.applyThemePreset(context, preset) },
                    label = { Text(preset.label) },
                )
            }
        }
        Text(
            text = "Seed colour",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Seeds.forEach { seed ->
                SeedSwatch(
                    seed = seed,
                    selected = !ThemeSettings.dynamicColor && seed == ThemeSettings.seed,
                    onClick = { AppSettings.setSeed(context, seed) },
                )
            }
        }
        Text(
            text = "Palette style",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppSettings.styles.forEach { (style, label) ->
                FilterChip(
                    selected = ThemeSettings.style == style,
                    onClick = { AppSettings.setStyle(context, style) },
                    label = { Text(label) },
                )
            }
        }
        SettingSwitch(
            title = "Use cover art colours in the app",
            body = "Take the app's colours from the current song's cover art, instead of the seed colour.",
            checked = ThemeSettings.useArtworkColours,
            onChange = { AppSettings.setUseArtworkColours(context, it) },
        )
        Text(
            text = "Palette accuracy",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PaletteAccuracy.entries.forEach { option ->
                FilterChip(
                    selected = AppSettings.paletteAccuracyState == option,
                    onClick = { AppSettings.setPaletteAccuracy(context, option) },
                    label = { Text(option.label) },
                )
            }
        }
        Text(
            text = "A palette is pulled from each cover once and saved per song. High accuracy samples more pixels " +
                "and groups them more finely. Changing it reads the covers again.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// --- Appearance → Now Playing -----------------------------------------------------

@Composable
fun NowPlayingStyleSection() {
    val context = LocalContext.current
    val settings = AppSettings.nowPlayingSettingsState
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Background",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NowPlayingBackground.entries.forEach { option ->
                FilterChip(
                    selected = settings.background == option,
                    onClick = { AppSettings.setNowPlayingSettings(context, settings.copy(background = option)) },
                    label = { Text(option.label) },
                )
            }
        }
        Text(
            text = "Blurred cover blurs the song's art. Cover colours paints a gradient from the cover's palette. " +
                "Theme gradient uses the app's colours.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SettingSwitch(
            title = "Global Now Playing theme",
            body = "Use the app theme in Now Playing instead of the song's cover colours. Overrides the background style.",
            checked = settings.globalTheme,
            onChange = { AppSettings.setNowPlayingSettings(context, settings.copy(globalTheme = it)) },
        )
        SettingSwitch(
            title = "Blur effects",
            body = "Master blur switch. When it is off, the player and navigation bar show no blur.",
            checked = settings.blurEnabled,
            onChange = { AppSettings.setNowPlayingSettings(context, settings.copy(blurEnabled = it)) },
        )
        SettingSwitch(
            title = "Blur on player open",
            body = "Ease the blur in when Now Playing opens.",
            checked = settings.blurOnOpen,
            enabled = settings.blurEnabled,
            onChange = { AppSettings.setNowPlayingSettings(context, settings.copy(blurOnOpen = it)) },
        )
        SettingSwitch(
            title = "Blur behind navigation",
            body = "Add a stronger blurred band behind the navigation bar in the player.",
            checked = settings.blurBehindNavigation,
            enabled = settings.blurEnabled,
            onChange = { AppSettings.setNowPlayingSettings(context, settings.copy(blurBehindNavigation = it)) },
        )
    }
}

// --- Appearance → App icon --------------------------------------------------------

@Composable
fun AppIconSection() {
    val context = LocalContext.current
    val notify = rememberNotifier()
    val scope = rememberCoroutineScope()
    val selected = AppSettings.appIconState
    var exporting by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Launcher icon",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppIcon.entries.forEach { icon ->
                FilterChip(
                    selected = selected == icon,
                    onClick = {
                        AppIcons.apply(context, icon)
                        notify("Launcher icon: ${if (icon == AppIcon.Default) "Music note" else icon.label}")
                    },
                    label = { Text(if (icon == AppIcon.Default) "Default" else icon.label) },
                )
            }
        }
        Text(
            text = "The default music note and five alternates: waveform, vinyl, glass, spark and moon. " +
                "The launcher may take a moment to show the new icon. Every icon supports themed icons.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            enabled = !exporting,
            onClick = {
                exporting = true
                scope.launch {
                    val uri = withContext(Dispatchers.IO) { AppIcons.exportPng(context, AppSettings.appIconState) }
                    exporting = false
                    notify(
                        if (uri != null) "Saved the icon PNG to Pictures/GlassPlayer" else "Could not save the icon image",
                    )
                }
            },
        ) {
            Text(if (exporting) "Exporting…" else "Export icon as PNG")
        }
        Text(
            text = "The PNG export saves the chosen icon at 512 × 512 pixels in Pictures/GlassPlayer.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// --- Library → Artwork --------------------------------------------------------------

@Composable
fun ArtworkSection() {
    val context = LocalContext.current
    val notify = rememberNotifier()
    val scope = rememberCoroutineScope()
    val settings = AppSettings.artworkSettingsState
    val scanning = ArtworkFolderScanner.scanning
    val scanned = ArtworkFolderScanner.scanned
    val failed = ArtworkFolderScanner.failed
    val index = ArtworkFolderScanner.index
    val totalImages = ArtworkFolderScanner.totalImages
    val folderUri = settings.artworkFolderUri

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            AppSettings.setArtworkFolderUri(context, uri.toString())
            ArtCache.clear(context)
            scope.launch {
                val result = ArtworkFolderScanner.scan(context, uri.toString())
                notify(
                    "Found ${result.folderCovers.size} folder ${if (result.folderCovers.size == 1) "cover" else "covers"} " +
                        "and ${result.artistImages.size} artist ${if (result.artistImages.size == 1) "image" else "images"}",
                )
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SettingSwitch(
            title = "Embedded cover",
            body = "Read the cover picture stored inside each audio file.",
            checked = settings.embedded,
            onChange = { AppSettings.setArtworkSettings(context, settings.copy(embedded = it)) },
        )
        SettingSwitch(
            title = "Folder cover files",
            body = "Look for cover.jpg, folder.jpg, front.jpg and similar files in the artwork folder.",
            checked = settings.folderCovers,
            onChange = {
                AppSettings.setArtworkSettings(context, settings.copy(folderCovers = it))
                ArtCache.clear(context)
            },
        )
        SettingSwitch(
            title = "Local artist images",
            body = "Look for images named after the artist (Artist.jpg) in the artwork folder.",
            checked = settings.artistImages,
            onChange = {
                AppSettings.setArtworkSettings(context, settings.copy(artistImages = it))
                ArtCache.clear(context)
            },
        )
        SettingSwitch(
            title = "Low-RAM artwork",
            body = "Decode covers at half size to use less memory.",
            checked = settings.lowRamDecoding,
            onChange = { AppSettings.setArtworkSettings(context, settings.copy(lowRamDecoding = it)) },
        )
        Text(
            text = if (folderUri.isBlank()) "No artwork folder chosen" else "Folder: ${artworkFolderLabel(folderUri)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { folderPicker.launch(null) }) {
                Text(if (folderUri.isBlank()) "Choose artwork folder" else "Change folder")
            }
            OutlinedButton(
                enabled = folderUri.isNotBlank() && !scanning,
                onClick = {
                    ArtCache.clear(context)
                    scope.launch {
                        val result = ArtworkFolderScanner.scan(context, folderUri)
                        notify(
                            if (result.folderCovers.isEmpty() && result.artistImages.isEmpty()) {
                                "No artwork images found in the folder"
                            } else {
                                "Found ${result.folderCovers.size} folder ${if (result.folderCovers.size == 1) "cover" else "covers"} " +
                                    "and ${result.artistImages.size} artist ${if (result.artistImages.size == 1) "image" else "images"}"
                            },
                        )
                    }
                },
            ) {
                Text("Scan now")
            }
        }
        Text(
            text = when {
                scanning -> "Scanning the artwork folder…"
                failed -> "Could not read the artwork folder."
                scanned && folderUri.isBlank() -> "Choose a folder to use folder covers and local artist images."
                scanned -> "Found ${index.folderCovers.size} folder ${if (index.folderCovers.size == 1) "cover" else "covers"} " +
                    "and ${index.artistImages.size} artist ${if (index.artistImages.size == 1) "image" else "images"} " +
                    "in $totalImages image ${if (totalImages == 1) "file" else "files"}."
                else -> "Choose the folder that holds your cover files and artist images, then scan."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "Android does not let the app read folder covers and artist images from your storage directly, " +
                "so choose a folder that holds them. Put cover.jpg (or folder.jpg, front.jpg, album.jpg) inside a " +
                "folder named after the album, or Artist.jpg at the top for a local artist image. Embedded covers " +
                "are tried first, then folder covers, then artist images. Nothing leaves your phone.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
