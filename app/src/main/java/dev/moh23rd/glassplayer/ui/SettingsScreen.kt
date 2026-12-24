package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.playback.PLAY_PAUSE_FADE_OPTIONS_MS
import dev.moh23rd.glassplayer.playback.playPauseFadeLabel
import dev.moh23rd.glassplayer.playlist.PlaylistStore
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.supergooey.materialglass.components.GlassHorizontalFloatingToolbar
import dev.supergooey.materialglass.glass.GlassScope
import dev.supergooey.materialglass.ui.theme.Seeds
import dev.supergooey.materialglass.ui.theme.ThemeSettings

/**
 * Settings, organised into sections: Appearance, Playback, Library, Playback
 * tools and About. Each section has a heading ([SettingsSection]) and one or
 * more plain Material cards. New settings go into the section they belong to.
 *
 * Glass sits only on the fixed top bar ([GlassHorizontalFloatingToolbar]).
 * - Appearance: dark mode, seed colour swatches, palette style chips, the
 *   App shell card ([AppShellSection]: bottom tabs, default tab and the
 *   sidebar shortcuts switch), the Home card ([HomeCardsSection]: which
 *   Home cards show), the Your Mix card ([CollageSettingsSection]: collage
 *   shape, motion, spacing and auto-rotate), the Share cards card
 *   ([ShareCardSettingsSection]: default style and size) and the Lyrics card
 *   ([LyricsDisplaySection]: font size, highlight style, word highlight, glow,
 *   duet layout, background vocals, animated blur, auto-hide delay and
 *   immersive mode).
 * - Playback: playback notes, play/pause fade and the circular queue; the
 *   crossfade controls ([CrossfadeSection]); the shuffle controls
 *   ([ShuffleSection]: scope, rules and Persistent shuffle); the Keep
 *   playing card ([KeepPlayingSection]); the loudness controls
 *   ([LoudnessSection]: ReplayGain mode, pre-amp, clipping guard and the
 *   local EBU R128 analysis); and the playlists card
 *   ([PlaylistSettingsSection]: M3U8 sync).
 * - Library: the library tools, the metadata editor, listening stats,
 *   bookmarks and mixes: Library filters ([LibraryFiltersSection]), Artist
 *   parsing ([ArtistParsingSection]), Duplicates ([DuplicatesSection]),
 *   Lyrics files ([LyricsFilesSection]), Album-art cache ([ArtCacheSection]),
 *   Metadata editor ([MetadataEditorSection]), Listening stats
 *   ([ListeningStatsSection]), Audio bookmarks ([BookmarksSection]) and
 *   Mixes ([MixExclusionsSection]: songs and albums left out of Daily Mix and
 *   Your Mix).
 * - Playback tools: skip silence, Previous button, auto-play on skip and queue
 *   history ([PlaybackToolsSection]); device behaviour ([DeviceSection]: keep
 *   screen awake, rhythm haptics, headset resume, Bluetooth auto-play and the
 *   battery optimisation prompt); the equaliser ([EqualizerSection]).
 * - About: version and credits.
 * Theme, playback and library choices are saved, so they carry over to the
 * next launch.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(controller: PlayerController, onBack: () -> Unit) {
    val context = LocalContext.current
    var fadeMs by remember { mutableIntStateOf(AppSettings.playPauseFadeMs(context)) }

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
                androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 96.dp))

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    // --- Appearance ---------------------------------------------------
                    item {
                        SettingsSection(title = "Appearance") {
                            SettingsCard(title = "Theme") {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Dark theme",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "Use dark colours",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = ThemeSettings.dark,
                                        onCheckedChange = { AppSettings.setDark(context, it) },
                                    )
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
                                            selected = seed == ThemeSettings.seed,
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
                            }

                            SettingsCard(title = "App shell") {
                                AppShellSection()
                            }

                            SettingsCard(title = "Home") {
                                HomeCardsSection()
                            }

                            SettingsCard(title = "Your Mix") {
                                CollageSettingsSection()
                            }

                            SettingsCard(title = "Share cards") {
                                ShareCardSettingsSection()
                            }

                            SettingsCard(title = "Lyrics") {
                                LyricsDisplaySection()
                            }
                        }
                    }

                    // --- Playback -----------------------------------------------------
                    item {
                        SettingsSection(title = "Playback") {
                            SettingsCard(title = "Playback") {
                                InfoRow(
                                    title = "Background playback",
                                    body = "Music keeps playing when you leave the app or lock the screen. " +
                                        "Pause or skip from the notification, the lock screen, or your headphones.",
                                )
                                InfoRow(
                                    title = "Audio focus",
                                    body = "Glass Player pauses or lowers its volume for calls and other apps, " +
                                        "and pauses when you unplug your headphones.",
                                )
                                InfoRow(
                                    title = "Gapless playback",
                                    body = "Songs in the queue play as one continuous list, with no pause between tracks.",
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Play/pause fade",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Fade the volume in and out when you play or pause.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        PLAY_PAUSE_FADE_OPTIONS_MS.forEach { option ->
                                            FilterChip(
                                                selected = option == fadeMs,
                                                onClick = {
                                                    fadeMs = option
                                                    AppSettings.setPlayPauseFadeMs(context, option)
                                                },
                                                label = { Text(playPauseFadeLabel(option)) },
                                            )
                                        }
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Circular queue",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "When the queue ends, keep playing from the first song.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = controller.circularQueue,
                                        onCheckedChange = { controller.updateCircularQueue(it) },
                                    )
                                }
                            }

                            SettingsCard(title = "Crossfade") {
                                CrossfadeSection()
                            }

                            SettingsCard(title = "Shuffle") {
                                ShuffleSection(controller)
                            }

                            SettingsCard(title = "Keep playing") {
                                KeepPlayingSection()
                            }

                            SettingsCard(title = "Loudness") {
                                LoudnessSection()
                            }

                            SettingsCard(title = "Playlists") {
                                PlaylistSettingsSection()
                            }
                        }
                    }

                    // --- Library -------------------------------------------------------
                    item {
                        SettingsSection(title = "Library") {
                            SettingsCard(title = "Library filters") {
                                LibraryFiltersSection()
                            }

                            SettingsCard(title = "Artist parsing") {
                                ArtistParsingSection()
                            }

                            SettingsCard(title = "Duplicates") {
                                DuplicatesSection()
                            }

                            SettingsCard(title = "Lyrics files") {
                                LyricsFilesSection()
                            }

                            SettingsCard(title = "Album-art cache") {
                                ArtCacheSection()
                            }

                            SettingsCard(title = "Metadata editor") {
                                MetadataEditorSection()
                            }

                            SettingsCard(title = "Listening stats") {
                                ListeningStatsSection()
                            }

                            SettingsCard(title = "Audio bookmarks") {
                                BookmarksSection()
                            }

                            SettingsCard(title = "Mixes") {
                                MixExclusionsSection()
                            }
                        }
                    }

                    // --- Playback tools -----------------------------------------------
                    item {
                        SettingsSection(title = "Playback tools") {
                            SettingsCard(title = "Playback tools") {
                                PlaybackToolsSection(controller)
                            }

                            SettingsCard(title = "Device") {
                                DeviceSection(controller)
                            }

                            SettingsCard(title = "Equaliser") {
                                EqualizerSection(controller)
                            }
                        }
                    }

                    // --- About ----------------------------------------------------------
                    item {
                        SettingsSection(title = "About") {
                            SettingsCard(title = "About") {
                                InfoRow(
                                    title = "Glass Player",
                                    body = "Version 1.0. A local, offline music player. " +
                                        "No network, no accounts, no ads.",
                                )
                                InfoRow(
                                    title = "Material Glass",
                                    body = "The glass engine and components come from Material Glass " +
                                        "by Rikin Marfatia, under the MIT licence.",
                                )
                                InfoRow(
                                    title = "MOH",
                                    body = "Built by MOH (@Moh23rd).",
                                )
                            }
                        }
                    }
                }
            }

            // The top bar: back FAB and the title.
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
                    text = "Settings",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp),
                )
            }
        }
    }
}

@Composable
private fun InfoRow(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The Playlists card in Settings → Playback: whether Glass Player keeps an
 * M3U8 copy of every playlist in Download/GlassPlayer and updates it when a
 * playlist changes. Per-playlist equalisers and cover colours are in each
 * playlist's own screen.
 */
@Composable
private fun PlaylistSettingsSection() {
    val context = LocalContext.current
    val sync = AppSettings.m3uSyncState
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Sync M3U8 files",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Keep an M3U8 copy of every playlist in Download/GlassPlayer and update it when " +
                        "a playlist changes. A playlist with a linked file always updates that file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = sync,
                onCheckedChange = { on ->
                    AppSettings.setM3uSync(context, on)
                    if (on) PlaylistStore.syncAll(context)
                },
            )
        }
        Text(
            text = "Each playlist has its own equaliser and cover colour on its screen. " +
                "M3U8 files, Exportify CSV files and pasted song lists import from Library → Playlists.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
