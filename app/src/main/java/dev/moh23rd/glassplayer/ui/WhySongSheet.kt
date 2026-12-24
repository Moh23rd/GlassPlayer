package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.mixes.WhyKind
import dev.moh23rd.glassplayer.mixes.isExcluded
import dev.moh23rd.glassplayer.mixes.mixAlbumKey
import dev.moh23rd.glassplayer.mixes.whyThisSong
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.settings.LikedStore
import dev.moh23rd.glassplayer.stats.StatsStore

/**
 * The plain Material "Why this song?" bottom sheet, opened from the lightbulb
 * button in Now Playing. It lists the reasons [dev.moh23rd.glassplayer.mixes.whyThisSong]
 * finds (radio, liked, in a mix, plays, recent listening, same artist, genre
 * or album) and offers the actions: start radio from this song, leave the
 * song or its album out of Daily Mix and Your Mix, and open the share card
 * sheet. Glass stays on the Now Playing controls; the sheet is plain Material.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhySongSheet(
    controller: PlayerController,
    track: Track,
    tracks: List<Track>,
    onShareCard: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val notify = rememberNotifier()
    val stats = StatsStore.stats
    val likedIds = LikedStore.ids
    val exclusions = AppSettings.mixExclusionsState
    val radioLabel = controller.radioSeed?.label
    val reasons = remember(track, tracks, stats, likedIds, exclusions, radioLabel) {
        whyThisSong(
            track = track,
            tracks = tracks,
            stats = stats,
            likedIds = likedIds,
            exclusions = exclusions,
            radioLabel = radioLabel,
        )
    }
    val excluded = isExcluded(track, exclusions)
    val album = track.album.trim()
    val albumExcluded = album.isNotEmpty() && mixAlbumKey(album) in exclusions.albums
    val library = tracks.ifEmpty { listOf(track) }
    val artist = track.artist.trim().ifEmpty { "Unknown artist" }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Why this song?",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                AlbumArt(track = track, modifier = Modifier.size(52.dp), corner = 14.dp)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title.ifBlank { "Untitled" },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                reasons.forEach { reason ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = whyIcon(reason.kind),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = reason.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Button(
                onClick = {
                    controller.startRadioFromTrack(track, library)
                    onDismiss()
                },
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Radio, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Start radio from this song")
            }
            OutlinedButton(
                onClick = {
                    AppSettings.setMixTrackExcluded(context, track.id, !excluded)
                    notify(
                        if (!excluded) "Left out of Daily Mix and Your Mix" else "Back in Daily Mix and Your Mix",
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (excluded) "Include this song in mixes" else "Exclude this song from mixes")
            }
            if (album.isNotEmpty()) {
                OutlinedButton(
                    onClick = {
                        AppSettings.setMixAlbumExcluded(context, album, !albumExcluded)
                        notify(
                            if (!albumExcluded) {
                                "Left \"$album\" out of Daily Mix and Your Mix"
                            } else {
                                "Put \"$album\" back in Daily Mix and Your Mix"
                            },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (albumExcluded) "Include \"$album\" in mixes" else "Exclude \"$album\" from mixes",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            TextButton(
                onClick = onShareCard,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Share card")
            }
        }
    }
}

/** The icon of each kind of reason in the Why this song panel. */
private fun whyIcon(kind: WhyKind): ImageVector = when (kind) {
    WhyKind.Radio -> Icons.Rounded.Radio
    WhyKind.Liked -> Icons.Rounded.Favorite
    WhyKind.Mix -> Icons.Rounded.AutoAwesome
    WhyKind.Plays -> Icons.Rounded.PlayArrow
    WhyKind.History -> Icons.Rounded.History
    WhyKind.Artist -> Icons.Rounded.Person
    WhyKind.Genre -> Icons.Rounded.Category
    WhyKind.Album -> Icons.Rounded.Album
    WhyKind.Library -> Icons.Rounded.LibraryMusic
}
