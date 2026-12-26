package app.nacre.player.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.nacre.player.data.Track
import app.nacre.player.ui.components.AmArtworkTile
import app.nacre.player.ui.components.AmCarousel
import app.nacre.player.ui.components.AmSectionHeader
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.util.rememberTrackArtwork

/**
 * A Home shelf of songs (spec 6.2): the section header with an optional "See
 * All" action, then a carousel of 152 dp artwork tiles. Tapping a tile calls
 * [onPlay] with that song.
 */
@Composable
fun TrackShelf(
    title: String,
    tracks: List<Track>,
    onPlay: (Track) -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    currentId: Long? = null,
    isPlaying: Boolean = false,
) {
    Column(modifier = modifier) {
        AmSectionHeader(
            title = title,
            actionLabel = actionLabel,
            onAction = onAction,
            modifier = Modifier.padding(horizontal = NacreSpace.screenH),
        )
        Spacer(Modifier.height(NacreSpace.headerGap))
        AmCarousel {
            items(tracks, key = { it.id }) { track ->
                AmArtworkTile(
                    title = track.title,
                    subtitle = track.artist,
                    artwork = rememberTrackArtwork(track, 256),
                    size = 152.dp,
                    isCurrent = track.id == currentId,
                    isPlaying = isPlaying,
                    onClick = { onPlay(track) },
                )
            }
        }
    }
}
