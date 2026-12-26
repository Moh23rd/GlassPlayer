package app.nacre.player.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.nacre.player.mixes.similarTracks
import app.nacre.player.settings.AppSettings
import app.nacre.player.stats.recentlyPlayed

/** Tab 1 · Recommended: Daily Mix, liked-based picks and recently played songs. */
@Composable
fun HomeScreen(controller: CodaController) {
    val tracks = controller.tracks
    val hasMini = controller.player.currentTrack != null
    PageScroll(bottomPad = chromeClearance(hasMini)) {
        LargeTitle("Recommended")
        if (tracks.isEmpty()) {
            LibraryEmptyState(controller)
            return@PageScroll
        }
        val likedIds = controller.liked
        val stats = controller.stats
        val exclusions = AppSettings.mixExclusionsState
        val mixes = remember(tracks, likedIds, stats, exclusions) { controller.dailyMixTracks() }
        SectionHeader(
            title = "Daily Mix",
            onClick = { controller.open(CodaDetail.Mix(MixKind.Daily)) },
            trailing = {
                PillButton("Liked", onClick = { controller.open(CodaDetail.Collection(CollectionKind.Liked)) }, icon = CodaIcons.Heart)
                PillButton("Shuffle", onClick = { controller.shuffle(tracks) }, icon = CodaIcons.Radio)
            },
        )
        mixes.take(3).forEach { track ->
            TrackRow(
                track = track,
                onClick = { controller.play(track, mixes) },
                modifier = Modifier.padding(horizontal = 8.dp),
                dense = true,
                isActive = controller.player.currentTrack?.id == track.id,
                onMore = { controller.sheet = CodaSheetState.TrackMenu(track) },
            )
        }

        val suggestions = remember(tracks, likedIds, stats) {
            val seeds = tracks.filter { it.id in likedIds }.take(3)
            if (seeds.isEmpty()) {
                emptyList()
            } else {
                val groups = seeds.map { seed ->
                    similarTracks(seed, tracks, stats, likedIds, AppSettings.mixExclusionsState, limit = 12)
                }
                interleave(groups, 3, excluding = likedIds)
            }
        }
        if (suggestions.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            SectionHeader(title = "Because You Liked", onClick = { controller.open(CodaDetail.Collection(CollectionKind.Liked)) })
            suggestions.forEach { track ->
                TrackRow(
                    track = track,
                    onClick = { controller.play(track, suggestions) },
                    modifier = Modifier.padding(horizontal = 8.dp),
                    dense = true,
                    isActive = controller.player.currentTrack?.id == track.id,
                )
            }
        }

        val recent = remember(tracks, stats) { recentlyPlayed(stats, tracks, 12) }
        if (recent.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            SectionHeader(title = "Recently Played", onClick = { controller.open(CodaDetail.Collection(CollectionKind.Recent)) })
            recent.take(3).forEach { track ->
                TrackRow(
                    track = track,
                    onClick = { controller.play(track, recent) },
                    modifier = Modifier.padding(horizontal = 8.dp),
                    dense = true,
                    isActive = controller.player.currentTrack?.id == track.id,
                )
            }
        }
    }
}
