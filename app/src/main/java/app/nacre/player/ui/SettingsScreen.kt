package app.nacre.player.ui

import app.nacre.player.ui.icons.Lucide as Icons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.nacre.player.R
import app.nacre.player.onboarding.OnboardingStore
import app.nacre.player.playback.PLAY_PAUSE_FADE_OPTIONS_MS
import app.nacre.player.playback.playPauseFadeLabel
import app.nacre.player.playlist.PlaylistStore
import app.nacre.player.player.PlayerController
import app.nacre.player.settings.AppSettings
import dev.supergooey.materialglass.glass.GlassScope

/**
 * Settings, organised into sections: Appearance, Playback, Library, Playback
 * tools and About. Each section has a heading ([SettingsSection]) and one or
 * more plain Material cards. New settings go into the section they belong to.
 *
 * Glass sits only on the fixed top bar ([GlassHorizontalFloatingToolbar]).
 * - Appearance: the Theme card ([ThemeSection]: theme mode, dynamic colour,
 *   AMOLED true black, theme presets, seed colour swatches, palette style,
 *   cover-art colours and palette accuracy), the Language card
 *   ([LanguageSection]: system default, English and 15 languages with the
 *   in-app picker), the Now Playing card
 *   ([NowPlayingStyleSection]: background, global Now Playing theme and the
 *   blur switches), the Now Playing look card ([NowPlayingLookSection]: seek
 *   bar, play/pause shape and spin, album carousel), the Now Playing buttons
 *   card ([NowPlayingButtonsSection]: order and visibility), the Mini-player
 *   card ([MiniPlayerSection]: progress style), the Gestures card
 *   ([GesturesSection]: haptics, song tap, row and mini-player swipes, tap
 *   background, double-tap seek) and the Layout card ([LayoutSection]:
 *   navigation layout, navigation-bar corners with live preview, compact
 *   mode, interface scale, smooth corners, scrollbar and system font), the App icon card ([AppIconSection]: six icons and PNG
 *   export), the App shell card ([AppShellSection]: bottom tabs, default tab
 *   and the sidebar shortcuts switch), the Home card ([HomeCardsSection]:
 *   which Home cards show), the Your Mix card ([CollageSettingsSection]:
 *   collage shape, motion, spacing and auto-rotate), the Share cards card
 *   ([ShareCardSettingsSection]: default style and size), the Lyrics card
 *   ([LyricsDisplaySection]: font size, highlight style, word highlight, glow,
 *   duet layout, background vocals, animated blur, auto-hide delay and
 *   immersive mode) and the Widgets card ([WidgetSection]: cover palette,
 *   next lyric line and Add buttons for the five home-screen widgets).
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
 *   Lyrics files ([LyricsFilesSection]), Artwork ([ArtworkSection]: artwork
 *   sources, the artwork folder and low-RAM decoding), Album-art cache
 *   ([ArtCacheSection]), Metadata editor ([MetadataEditorSection]), Listening stats
 *   ([ListeningStatsSection]), Audio bookmarks ([BookmarksSection]) and
 *   Mixes ([MixExclusionsSection]: songs and albums left out of Daily Mix and
 *   Your Mix).
 * - Playback tools: skip silence, Previous button, auto-play on skip and queue
 *   history ([PlaybackToolsSection]); device behaviour ([DeviceSection]: keep
 *   screen awake, rhythm haptics, headset resume, Bluetooth auto-play and the
 *   battery optimisation prompt); the equaliser ([EqualizerSection]); the
 *   Experimental card ([ExperimentalSection]: high-detail waveform and the
 *   local performance recorder).
 * - About: version, credits ([AboutSection]) and buttons for What's New, the
 *   changelog, open-source licences, device capabilities ([InfoPanelScreen])
 *   and the setup wizard ([SetupWizard]); the Report a bug card opens the
 *   offline bug report panel ([InfoPanel.ReportBug]); the Backup and restore
 *   card ([BackupSection]) exports and imports plain or passphrase-protected
 *   backups and shows restore history.
 * Theme, playback and library choices are saved, so they carry over to the
 * next launch.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(controller: PlayerController, onBack: () -> Unit) {
    val context = LocalContext.current
    var fadeMs by remember { mutableIntStateOf(AppSettings.playPauseFadeMs(context)) }
    val listState = rememberLazyListState()
    var panelKey by rememberSaveable { mutableStateOf("") }
    var showSetup by rememberSaveable { mutableStateOf(false) }
    var showWhatsNew by rememberSaveable { mutableStateOf(false) }
    val activePanel = InfoPanel.entries.firstOrNull { it.name == panelKey }
    val versionName = remember { OnboardingStore.versionName(context) }

    if (showSetup) {
        SetupWizard(onDone = { showSetup = false })
        return
    }
    if (activePanel != null) {
        InfoPanelScreen(panel = activePanel, onBack = { panelKey = "" })
        return
    }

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

                Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    // --- Appearance ---------------------------------------------------
                    item {
                        SettingsSection(title = stringResource(R.string.section_appearance)) {
                            SettingsCard(title = stringResource(R.string.card_theme)) {
                                ThemeSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_language)) {
                                LanguageSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_now_playing)) {
                                NowPlayingStyleSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_now_playing_look)) {
                                NowPlayingLookSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_now_playing_buttons)) {
                                NowPlayingButtonsSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_mini_player)) {
                                MiniPlayerSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_gestures)) {
                                GesturesSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_layout)) {
                                LayoutSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_app_icon)) {
                                AppIconSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_app_shell)) {
                                AppShellSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_home)) {
                                HomeCardsSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_your_mix)) {
                                CollageSettingsSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_share_cards)) {
                                ShareCardSettingsSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_lyrics)) {
                                LyricsDisplaySection()
                            }

                            SettingsCard(title = stringResource(R.string.card_widgets)) {
                                WidgetSection()
                            }
                        }
                    }

                    // --- Playback -----------------------------------------------------
                    item {
                        SettingsSection(title = stringResource(R.string.section_playback)) {
                            SettingsCard(title = stringResource(R.string.section_playback)) {
                                InfoRow(
                                    title = "Background playback",
                                    body = "Music keeps playing when you leave the app or lock the screen. " +
                                        "Pause or skip from the notification, the lock screen, or your headphones.",
                                )
                                InfoRow(
                                    title = "Audio focus",
                                    body = "Nacre pauses or lowers its volume for calls and other apps, " +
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

                            SettingsCard(title = stringResource(R.string.card_crossfade)) {
                                CrossfadeSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_shuffle)) {
                                ShuffleSection(controller)
                            }

                            SettingsCard(title = stringResource(R.string.card_keep_playing)) {
                                KeepPlayingSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_loudness)) {
                                LoudnessSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_playlists)) {
                                PlaylistSettingsSection()
                            }
                        }
                    }

                    // --- Library -------------------------------------------------------
                    item {
                        SettingsSection(title = stringResource(R.string.section_library)) {
                            SettingsCard(title = stringResource(R.string.card_library_filters)) {
                                LibraryFiltersSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_artist_parsing)) {
                                ArtistParsingSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_duplicates)) {
                                DuplicatesSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_lyrics_files)) {
                                LyricsFilesSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_artwork)) {
                                ArtworkSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_album_art_cache)) {
                                ArtCacheSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_metadata_editor)) {
                                MetadataEditorSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_listening_stats)) {
                                ListeningStatsSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_audio_bookmarks)) {
                                BookmarksSection()
                            }

                            SettingsCard(title = stringResource(R.string.card_mixes)) {
                                MixExclusionsSection()
                            }
                        }
                    }

                    // --- Playback tools -----------------------------------------------
                    item {
                        SettingsSection(title = stringResource(R.string.section_playback_tools)) {
                            SettingsCard(title = stringResource(R.string.section_playback_tools)) {
                                PlaybackToolsSection(controller)
                            }

                            SettingsCard(title = stringResource(R.string.card_device)) {
                                DeviceSection(controller)
                            }

                            SettingsCard(title = stringResource(R.string.card_equaliser)) {
                                EqualizerSection(controller)
                            }

                            SettingsCard(title = stringResource(R.string.card_experimental)) {
                                ExperimentalSection(
                                    onOpenRecorder = { panelKey = InfoPanel.Recorder.name },
                                )
                            }
                        }
                    }

                    // --- About ----------------------------------------------------------
                    item {
                        SettingsSection(title = stringResource(R.string.section_about)) {
                            SettingsCard(title = stringResource(R.string.about_title)) {
                                AboutSection(
                                    onOpenWhatsNew = { showWhatsNew = true },
                                    onOpenChangelog = { panelKey = InfoPanel.Changelog.name },
                                    onOpenLicences = { panelKey = InfoPanel.Licences.name },
                                    onOpenCapabilities = { panelKey = InfoPanel.Capabilities.name },
                                    onOpenSetup = {
                                        // Reopening starts at Welcome; the saved step
                                        // is then kept across a language-change recreation.
                                        app.nacre.player.onboarding.OnboardingStore.setWizardStep(context, 0)
                                        showSetup = true
                                    },
                                )
                            }

                            SettingsCard(title = "Report a bug") {
                                Text(
                                    text = "Build a bug report on your phone with the details needed to fix it. " +
                                        "Nothing is sent automatically; copy or share the report yourself.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OutlinedButton(
                                    onClick = { panelKey = InfoPanel.ReportBug.name },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Open bug report")
                                }
                            }

                            SettingsCard(title = "Backup and restore") {
                                BackupSection(onRestored = { controller.reloadFromSettings() })
                            }
                        }
                    }
                }
                    AppScrollbar(
                        state = listState,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(end = 6.dp, top = 100.dp, bottom = 28.dp),
                    )
                }
            }

            // The one MaterialGlass top bar: back FAB and the Settings title.
            NacreTopBar(
                title = stringResource(R.string.settings_title),
                onBack = onBack,
                backDescription = stringResource(R.string.common_back),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 8.dp),
            )
        }
    }

    if (showWhatsNew) {
        WhatsNewDialog(
            versionName = versionName,
            onDismiss = { showWhatsNew = false },
            onOpenChangelog = {
                showWhatsNew = false
                panelKey = InfoPanel.Changelog.name
            },
        )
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
 * The Playlists card in Settings → Playback: whether Nacre keeps an
 * M3U8 copy of every playlist in Download/Nacre and updates it when a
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
                    text = "Keep an M3U8 copy of every playlist in Download/Nacre and update it when " +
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
