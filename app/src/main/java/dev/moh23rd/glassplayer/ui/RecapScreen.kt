package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.stats.RecapPeriod
import dev.moh23rd.glassplayer.stats.StatsStore
import dev.moh23rd.glassplayer.stats.formatListeningMinutes
import dev.moh23rd.glassplayer.stats.periodStats
import dev.moh23rd.glassplayer.stats.playsLabel
import dev.moh23rd.glassplayer.stats.recapHeading
import dev.moh23rd.glassplayer.stats.recapKindLabel
import dev.moh23rd.glassplayer.stats.songsLabel
import dev.moh23rd.glassplayer.stats.topAlbums
import dev.moh23rd.glassplayer.stats.topArtists
import dev.moh23rd.glassplayer.stats.topGenres
import dev.supergooey.materialglass.components.GlassHorizontalFloatingToolbar
import dev.supergooey.materialglass.glass.GlassScope
import java.time.ZoneId

/**
 * A monthly or yearly Recap: the period's minutes, plays, top songs, artists,
 * albums and genres, and the replay mix built from the period's most played
 * songs. Opened from the Recaps card on [StatsScreen].
 *
 * Glass sits on the fixed controls only: the top bar
 * ([GlassHorizontalFloatingToolbar] with the back button) and the floating
 * "Play replay mix / Shuffle mix" split button over the list. The recap cards
 * are plain Material.
 */
@Composable
fun RecapScreen(
    period: RecapPeriod,
    controller: PlayerController,
    tracks: List<Track>,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val fromSec = remember(period) { period.fromSec(zone) }
    val toSec = remember(period) { period.toSec(zone) }
    val stats = StatsStore.stats
    val summary = remember(stats, tracks, fromSec, toSec) {
        periodStats(stats, tracks, fromSec, toSec, limit = 25)
    }
    val mix = summary.replayMix
    var shuffleMode by rememberSaveable { mutableStateOf(false) }

    GlassScope(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            CalmBackdrop(Modifier.matchParentSize())

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                // Room for the floating toolbar above.
                Spacer(Modifier.height(96.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    if (summary.isEmpty) {
                        EmptyState(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "No plays in ${period.label()}",
                            body = "Play songs in this period and its recap, with a replay mix, appears here.",
                            modifier = Modifier.align(Alignment.Center),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = if (mix.isNotEmpty()) 112.dp else 40.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            // --- Hero ------------------------------------------------------
                            item(key = "hero") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(28.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.82f),
                                    tonalElevation = 1.dp,
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        Text(
                                            text = recapKindLabel(period),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                        )
                                        Text(
                                            text = recapHeading(period),
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            StatTile(
                                                value = formatListeningMinutes(summary.minutes),
                                                label = "listened",
                                                modifier = Modifier.weight(1f),
                                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                labelColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                            )
                                            StatTile(
                                                value = playsLabel(summary.plays),
                                                label = "played",
                                                modifier = Modifier.weight(1f),
                                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                labelColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                            )
                                        }
                                        val topArtist = summary.topArtists.firstOrNull()?.name
                                        Text(
                                            text = buildString {
                                                append(songsLabel(summary.uniqueSongs))
                                                append(" heard")
                                                if (topArtist != null) append(" · Top artist $topArtist")
                                            },
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.86f),
                                        )
                                    }
                                }
                            }

                            // --- Replay mix ------------------------------------------------
                            item(key = "replay-mix") {
                                ContentCard(title = "Replay mix") {
                                    Text(
                                        text = if (mix.isNotEmpty()) {
                                            "The ${songsLabel(mix.size)} you played most in ${period.label()}, " +
                                                "ready to play again from your top songs."
                                        } else {
                                            "No songs to replay yet."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            // --- Top songs -------------------------------------------------
                            if (summary.topSongs.isNotEmpty()) {
                                item(key = "top-songs") {
                                    ContentCard(title = "Top songs") {
                                        val queue = mix
                                        summary.topSongs.take(10).forEachIndexed { index, count ->
                                            RankedTrackRow(
                                                rank = index + 1,
                                                track = count.track,
                                                detail = "${playsLabel(count.plays)} · ${formatListeningMinutes(count.listenedMs / 60_000L)}",
                                                onClick = {
                                                    controller.playTrack(count.track, queue)
                                                    onOpenNowPlaying()
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            // --- Top artists, albums and genres ----------------------------
                            if (summary.topArtists.isNotEmpty()) {
                                item(key = "top-artists") {
                                    ContentCard(title = "Top artists") {
                                        summary.topArtists.forEachIndexed { index, item ->
                                            NameRow(
                                                rank = index + 1,
                                                name = item.name,
                                                detail = "${playsLabel(item.plays)} · ${formatListeningMinutes(item.listenedMs / 60_000L)}",
                                            )
                                        }
                                    }
                                }
                            }
                            if (summary.topAlbums.isNotEmpty()) {
                                item(key = "top-albums") {
                                    ContentCard(title = "Top albums") {
                                        summary.topAlbums.forEachIndexed { index, item ->
                                            NameRow(
                                                rank = index + 1,
                                                name = item.name,
                                                detail = "${playsLabel(item.plays)} · ${formatListeningMinutes(item.listenedMs / 60_000L)}",
                                            )
                                        }
                                    }
                                }
                            }
                            if (summary.topGenres.isNotEmpty()) {
                                item(key = "top-genres") {
                                    ContentCard(title = "Top genres") {
                                        summary.topGenres.forEachIndexed { index, item ->
                                            NameRow(
                                                rank = index + 1,
                                                name = item.name,
                                                detail = "${playsLabel(item.plays)} · ${formatListeningMinutes(item.listenedMs / 60_000L)}",
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // The floating glass control: play or shuffle the replay mix.
                        if (mix.isNotEmpty()) {
                            PlayAllButton(
                                controller = controller,
                                tracks = mix,
                                shuffleMode = shuffleMode,
                                onShuffleChange = { shuffleMode = it },
                                onPlayed = onOpenNowPlaying,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(16.dp),
                                playLabel = "Play replay mix",
                                shuffleLabel = "Shuffle mix",
                                trailingDescription = "Shuffle replay mix",
                            )
                        }
                    }
                }
            }

            // The top bar: back FAB and the period name.
            GlassHorizontalFloatingToolbar(
                showFab = true,
                onFabClick = onBack,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 8.dp),
                fabIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        modifier = Modifier.fillMaxSize(),
                    )
                },
            ) {
                Text(
                    text = period.label(),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp),
                )
            }
        }
    }
}
