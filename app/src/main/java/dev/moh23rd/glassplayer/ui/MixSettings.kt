package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.library.LibraryCache
import dev.moh23rd.glassplayer.mixes.CollageMotion
import dev.moh23rd.glassplayer.mixes.CollageShape
import dev.moh23rd.glassplayer.mixes.CollageSpacing
import dev.moh23rd.glassplayer.mixes.mixAlbumKey
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.share.ShareCardSize
import dev.moh23rd.glassplayer.share.ShareCardStyle

/**
 * The Settings cards of Segment 12, each in its own section and its own
 * plain Material card:
 * - [CollageSettingsSection]: Your Mix collage shape, motion, spacing and
 *   auto-rotate, in Settings → Appearance → Your Mix.
 * - [ShareCardSettingsSection]: the default share card style and size, in
 *   Settings → Appearance → Share cards.
 * - [KeepPlayingSection]: the Keep playing switch, in Settings → Playback →
 *   Keep playing.
 * - [MixExclusionsSection]: the songs and albums left out of Daily Mix and
 *   Your Mix, with Restore and Clear, in Settings → Library → Mixes.
 */

/** The Your Mix card in Settings → Appearance. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CollageSettingsSection() {
    val context = LocalContext.current
    val settings = AppSettings.collageSettingsState
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Shape style",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CollageShape.entries.forEach { shape ->
                FilterChip(
                    selected = settings.shape == shape,
                    onClick = { AppSettings.setCollageSettings(context, settings.copy(shape = shape)) },
                    label = { Text(shape.label) },
                )
            }
        }
        Text(
            text = "Motion",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CollageMotion.entries.forEach { motion ->
                FilterChip(
                    selected = settings.motion == motion,
                    onClick = { AppSettings.setCollageSettings(context, settings.copy(motion = motion)) },
                    label = { Text(motion.label) },
                )
            }
        }
        Text(
            text = when (settings.motion) {
                CollageMotion.Still -> "Tiles stay in place."
                CollageMotion.Gentle -> "Tiles sway slowly out of step with each other."
                CollageMotion.Lively -> "Tiles sway faster and further."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "Spacing",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CollageSpacing.entries.forEach { spacing ->
                FilterChip(
                    selected = settings.spacing == spacing,
                    onClick = { AppSettings.setCollageSettings(context, settings.copy(spacing = spacing)) },
                    label = { Text(spacing.label) },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Auto-rotate",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Turn to the next collage page every 6 seconds when Your Mix has more than one page.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = settings.autoRotate,
                onCheckedChange = { AppSettings.setCollageSettings(context, settings.copy(autoRotate = it)) },
            )
        }
    }
}

/** The Share cards card in Settings → Appearance. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareCardSettingsSection() {
    val context = LocalContext.current
    val style = AppSettings.shareCardStyleState
    val size = AppSettings.shareCardSizeState
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Style",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ShareCardStyle.entries.forEach { option ->
                FilterChip(
                    selected = style == option,
                    onClick = { AppSettings.setShareCardStyle(context, option) },
                    label = { Text(option.label) },
                )
            }
        }
        Text(
            text = "Size",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ShareCardSize.entries.forEach { option ->
                FilterChip(
                    selected = size == option,
                    onClick = { AppSettings.setShareCardSize(context, option) },
                    label = { Text(option.label) },
                )
            }
        }
        Text(
            text = "Song cards, lyrics images and listening receipts start with this style and size " +
                "(${size.width} × ${size.height} pixels). Change them for one card in the share sheet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The Keep playing card in Settings → Playback. */
@Composable
fun KeepPlayingSection() {
    val context = LocalContext.current
    val enabled = AppSettings.keepPlayingEnabledState
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Keep playing",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "When two songs or fewer are left in the queue, add up to 10 similar songs from your " +
                        "library so music keeps playing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = { AppSettings.setKeepPlayingEnabled(context, it) },
            )
        }
        Text(
            text = "Keep playing picks songs by the same artist, genre and album, your liked songs and your most " +
                "played songs. Songs already in the queue and songs excluded from mixes are left out. For a " +
                "stream that never plans an end, use Start radio from a song, an artist or a genre.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The Mixes card in Settings → Library: the songs and albums left out of Daily Mix and Your Mix. */
@Composable
fun MixExclusionsSection() {
    val context = LocalContext.current
    val exclusions = AppSettings.mixExclusionsState
    val library = LibraryCache.tracks
    val byId = remember(library) { library.associateBy { it.id } }
    val albumNames = remember(library) {
        buildMap {
            library.forEach { track ->
                val key = mixAlbumKey(track.album)
                if (key.isNotEmpty() && key !in this) put(key, track.album.trim())
            }
        }
    }
    val songCount = exclusions.trackIds.size
    val albumCount = exclusions.albums.size
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = if (exclusions.isEmpty) {
                "No songs or albums are excluded from Daily Mix and Your Mix."
            } else {
                "${if (songCount == 1) "1 song" else "$songCount songs"} and " +
                    "${if (albumCount == 1) "1 album" else "$albumCount albums"} left out of Daily Mix and Your Mix."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        exclusions.trackIds.sorted().forEach { id ->
            val track = byId[id]
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = track?.title?.ifBlank { "Untitled" } ?: "Song $id",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track?.artist?.trim()?.ifEmpty { "Unknown artist" } ?: "Not in the library now",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(onClick = { AppSettings.setMixTrackExcluded(context, id, false) }) {
                    Text("Restore")
                }
            }
        }
        exclusions.albums.sorted().forEach { key ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = albumNames[key] ?: key,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )
                TextButton(onClick = { AppSettings.setMixAlbumExcluded(context, key, false) }) {
                    Text("Restore")
                }
            }
        }
        OutlinedButton(
            onClick = { AppSettings.clearMixExclusions(context) },
            enabled = !exclusions.isEmpty,
        ) {
            Text("Clear exclusions")
        }
        Text(
            text = "To leave a song or album out, open Now Playing → Why this song? and tap Exclude. " +
                "Exclusions apply to Daily Mix and Your Mix; radio and other queues are not affected.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
