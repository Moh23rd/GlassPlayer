package app.nacre.player.ui

import app.nacre.player.ui.icons.Lucide as Icons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import app.nacre.player.data.Track
import app.nacre.player.mixes.WhyKind
import app.nacre.player.mixes.mixAlbumKey
import app.nacre.player.mixes.whyThisSong
import app.nacre.player.player.PlayerController
import app.nacre.player.settings.AppSettings
import app.nacre.player.settings.LikedStore
import app.nacre.player.stats.StatsStore

/**
 * The frosted "Why this song?" sheet, opened from the "•••" menu in Now
 * Playing and Lyrics. It lists the reasons
 * [app.nacre.player.mixes.whyThisSong] finds (radio, liked, in a mix, plays,
 * recent listening, same artist, genre or album) and offers the actions: start
 * radio from this song, leave the song or its album out of Daily Mix and Your
 * Mix, and open the share card sheet.
 */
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
    val trackExcluded = track.id in exclusions.trackIds
    val album = track.album.trim()
    val albumExcluded = album.isNotEmpty() && mixAlbumKey(album) in exclusions.albums
    val library = tracks.ifEmpty { listOf(track) }
    val artist = track.artist.trim().ifEmpty { "Unknown artist" }

    GlassSheet(onDismissRequest = onDismiss) {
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
                    AppSettings.setMixTrackExcluded(context, track.id, !trackExcluded)
                    notify(
                        when {
                            !trackExcluded -> "Left out of Daily Mix and Your Mix"
                            albumExcluded -> "Song included, but its album is still excluded"
                            else -> "Back in Daily Mix and Your Mix"
                        },
                    )
                },
                enabled = !(albumExcluded && !trackExcluded),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    when {
                        trackExcluded -> "Include this song in mixes"
                        albumExcluded -> "Excluded with its album"
                        else -> "Exclude this song from mixes"
                    },
                )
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
