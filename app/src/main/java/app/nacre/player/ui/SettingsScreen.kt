package app.nacre.player.ui

import app.nacre.player.ui.icons.Lucide as Icons

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nacre.player.R
import app.nacre.player.library.songCountLabel
import app.nacre.player.onboarding.OnboardingStore
import app.nacre.player.playback.PLAY_PAUSE_FADE_OPTIONS_MS
import app.nacre.player.playback.crossfadeDurationLabel
import app.nacre.player.playback.playPauseFadeLabel
import app.nacre.player.playback.playbackSpeedLabel
import app.nacre.player.player.PlayerController
import app.nacre.player.playlist.PlaylistStore
import app.nacre.player.settings.AppSettings
import app.nacre.player.settings.ProfileStore
import app.nacre.player.stats.HomeCard
import app.nacre.player.ux.UxSettingsStore
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.glass.GlassScope
import dev.supergooey.materialglass.ui.theme.ThemeSettings
import kotlinx.coroutines.launch

/**
 * The Settings page, grouped into six categories like the new design:
 * Appearance, Player, Playback, Home, Library and App.
 *
 * The hub ([SettingsHub]) has a glass back pill ("< Home"), the Settings
 * title, a glass search field, the profile card (avatar, name and photo) and
 * one tonal panel with the six category rows. Each row shows an icon tile, the
 * category name, a one-line summary of the current choice (for example
 * "Light", "Compact", "1x, 3 s crossfade", "8 sections", "2 songs" or the app
 * version) and a chevron.
 *
 * Typing in the search field searches every setting card in every category
 * (its title, its category and a list of setting names). A result opens its
 * category page and scrolls to that card.
 *
 * A category page ([SettingsCategoryScreen]) repeats the glass back pill
 * ("< Settings"), the large category title, the summary line and the cards
 * from the old Settings screen that belong to the category (each card is a
 * plain Material panel, [SettingsCard]):
 * - Appearance: Theme, Language, App icon, App shell, Layout and Widgets.
 * - Player: Now Playing, Now Playing look, Now Playing buttons, Gestures
 *   and Lyrics.
 * - Playback: Playback (notes, play/pause fade, circular queue), Crossfade,
 *   Shuffle, Keep playing, Loudness, Playlists, Playback tools, Device and
 *   Equaliser.
 * - Home: Home (which cards show), Your Mix and Share cards.
 * - Library: Library filters, Artist parsing, Duplicates, Lyrics files,
 *   Artwork, Album-art cache, Metadata editor, Listening stats, Audio
 *   bookmarks and Mixes.
 * - App: About Nacre, Report a bug, Backup and restore and Experimental.
 *
 * The profile page ([ProfileScreen]) edits the name and the circle photo that
 * replaces the settings icon in the tab headers. The photo is copied to the
 * app's private storage, so it works offline and survives restarts.
 *
 * Glass rules stay the same as the rest of the app: only the fixed floating
 * controls are glass (the back pill, the search field, the profile page's back
 * button), with the navigation bar's own glass tint and appearance; cards and
 * lists are plain Material on a plain theme page ([PlainPageBackdrop]):
 * no dot lattice and no pearls. The page takes the theme surface colour, so
 * it is light in the light theme, dark in the dark theme (pure black with
 * AMOLED true black) and follows the seed, dynamic and cover colours.
 */
@Composable
fun SettingsScreen(
    controller: PlayerController,
    trackCount: Int,
    onBack: () -> Unit,
    backLabel: String = "Home",
) {
    val context = LocalContext.current
    var groupName by rememberSaveable { mutableStateOf("") }
    var showProfile by rememberSaveable { mutableStateOf(false) }
    var focusCardId by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var panelKey by rememberSaveable { mutableStateOf("") }
    var showSetup by rememberSaveable { mutableStateOf(false) }
    var showWhatsNew by rememberSaveable { mutableStateOf(false) }
    val activePanel = InfoPanel.entries.firstOrNull { it.name == panelKey }
    val versionName = remember { OnboardingStore.versionName(context) }
    val group = SettingsCategory.entries.firstOrNull { it.name == groupName }

    if (showSetup) {
        SetupWizard(onDone = { showSetup = false })
        return
    }
    if (activePanel != null) {
        InfoPanelScreen(panel = activePanel, onBack = { panelKey = "" })
        return
    }

    val categories = settingsCategories(
        controller = controller,
        onOpenWhatsNew = { showWhatsNew = true },
        onOpenPanel = { panelName -> panelKey = panelName.name },
        onOpenSetup = {
            // Reopening starts at Welcome; the saved step
            // is then kept across a language-change recreation.
            OnboardingStore.setWizardStep(context, 0)
            showSetup = true
        },
    )

    when {
        showProfile -> ProfileScreen(onBack = { showProfile = false })

        group != null -> {
            val cards = categories.firstOrNull { it.first == group }?.second.orEmpty()
            SettingsCategoryScreen(
                group = group,
                summary = categorySummary(group, trackCount, versionName),
                cards = cards,
                focusCardId = focusCardId,
                backLabel = stringResource(R.string.settings_title),
                onBack = {
                    groupName = ""
                    focusCardId = ""
                },
            )
        }

        else -> {
            val summaries = linkedMapOf<SettingsCategory, String>()
            SettingsCategory.entries.forEach { category ->
                summaries[category] = categorySummary(category, trackCount, versionName)
            }
            SettingsHub(
                query = query,
                onQueryChange = { query = it },
                backLabel = backLabel,
                onBack = onBack,
                categories = categories,
                summaries = summaries,
                onOpenProfile = { showProfile = true },
                onOpenGroup = { category ->
                    groupName = category.name
                    focusCardId = ""
                },
                onOpenCard = { category, card ->
                    groupName = category.name
                    focusCardId = card.id
                },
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

// ---------------------------------------------------------------------------
// Settings hub, search and category pages

/** One category of the Settings hub: its icon tile, name and search words. */
internal enum class SettingsCategory(
    val label: String,
    val titleRes: Int,
    val icon: ImageVector,
    val tile: Color,
    val keywords: String,
) {
    Appearance(
        label = "Appearance",
        titleRes = R.string.section_appearance,
        icon = Icons.Rounded.Sun,
        tile = Color(0xFFFFA000),
        keywords = "appearance look colours colors",
    ),
    Player(
        label = "Player",
        titleRes = R.string.settings_player,
        icon = Icons.Rounded.Sliders,
        tile = Color(0xFFF43F5E),
        keywords = "player",
    ),
    Playback(
        label = "Playback",
        titleRes = R.string.section_playback,
        icon = Icons.Rounded.Headphones,
        tile = Color(0xFF2FB865),
        keywords = "playback audio sound",
    ),
    Home(
        label = "Home",
        titleRes = R.string.card_home,
        icon = Icons.Rounded.Home,
        tile = Color(0xFF2F87F5),
        keywords = "home",
    ),
    Library(
        label = "Library",
        titleRes = R.string.section_library,
        icon = Icons.Rounded.LibraryMusic,
        tile = Color(0xFFA855F7),
        keywords = "library",
    ),
    App(
        label = "App",
        titleRes = R.string.settings_app,
        icon = Icons.Rounded.Settings,
        tile = Color(0xFF7A808A),
        keywords = "app",
    ),
}

/**
 * One settings card: [id] is stable for search jumps, [titleRes] is the shown
 * and translated title, [title] the English title used for search, and
 * [keywords] lists the setting names inside the card for search.
 */
internal class SettingCard(
    val id: String,
    val titleRes: Int?,
    val title: String,
    val keywords: String,
    val content: @Composable () -> Unit,
)

private fun resCard(
    id: String,
    titleRes: Int,
    title: String,
    keywords: String,
    content: @Composable () -> Unit,
) = SettingCard(id, titleRes, title, keywords, content)

private fun textCard(
    id: String,
    title: String,
    keywords: String,
    content: @Composable () -> Unit,
) = SettingCard(id, null, title, keywords, content)

@Composable
private fun SettingCard.displayTitle(): String {
    val context = LocalContext.current
    return if (titleRes != null) context.getString(titleRes) else title
}

/** Every category with its cards, in the order the category pages show them. */
@Composable
private fun settingsCategories(
    controller: PlayerController,
    onOpenWhatsNew: () -> Unit,
    onOpenPanel: (InfoPanel) -> Unit,
    onOpenSetup: () -> Unit,
): List<Pair<SettingsCategory, List<SettingCard>>> = listOf(
    SettingsCategory.Appearance to listOf(
        resCard(
            "theme", R.string.card_theme, "Theme",
            "theme mode light dark system dynamic colour color amoled true black preset seed colour swatch " +
                "palette style cover art colours accuracy",
        ) { ThemeSection() },
        resCard(
            "language", R.string.card_language, "Language",
            "language system default english locale app language",
        ) { LanguageSection() },
        resCard(
            "app_icon", R.string.card_app_icon, "App icon",
            "app icon launcher logo export png home screen icon",
        ) { AppIconSection() },
        resCard(
            "app_shell", R.string.card_app_shell, "App shell",
            "app shell bottom tabs bar sidebar shortcuts default tab navigation",
        ) { AppShellSection() },
        resCard(
            "layout", R.string.card_layout, "Layout",
            "layout navigation bar rail sidebar corners compact mode interface scale smooth corners " +
                "scrollbar system font",
        ) { LayoutSection() },
        resCard(
            "widgets", R.string.card_widgets, "Widgets",
            "widgets home screen widget cover palette next lyric line",
        ) { WidgetSection() },
    ),
    SettingsCategory.Player to listOf(
        resCard(
            "now_playing", R.string.card_now_playing, "Now Playing",
            "now playing background blurred cover global theme blur navigation bar blur on open",
        ) { NowPlayingStyleSection() },
        resCard(
            "now_playing_look", R.string.card_now_playing_look, "Now Playing look",
            "now playing look seek bar wavy waveform flat play pause shape spin album carousel",
        ) { NowPlayingLookSection() },
        resCard(
            "now_playing_buttons", R.string.card_now_playing_buttons, "Now Playing buttons",
            "now playing buttons order visibility show hide reset actions",
        ) { NowPlayingButtonsSection() },
        resCard(
            "gestures", R.string.card_gestures, "Gestures",
            "gestures haptics vibration song tap swipe rows queue play next mini player swipe " +
                "background close double tap seek",
        ) { GesturesSection() },
        resCard(
            "lyrics", R.string.card_lyrics, "Lyrics",
            "lyrics font size highlight word glow duet background vocals blur auto hide immersive",
        ) { LyricsDisplaySection() },
    ),
    SettingsCategory.Playback to listOf(
        resCard(
            "playback_overview", R.string.section_playback, "Playback",
            "playback background playback audio focus gapless play pause fade circular queue",
        ) { PlaybackOverviewSection(controller) },
        resCard(
            "crossfade", R.string.card_crossfade, "Crossfade",
            "crossfade fade length curve smart crossfade song pair transitions gapless",
        ) { CrossfadeSection() },
        resCard(
            "shuffle", R.string.card_shuffle, "Shuffle",
            "shuffle scope rules favour liked spread artists persistent original order",
        ) { ShuffleSection(controller) },
        resCard(
            "keep_playing", R.string.card_keep_playing, "Keep playing",
            "keep playing similar songs top up queue",
        ) { KeepPlayingSection() },
        resCard(
            "loudness", R.string.card_loudness, "Loudness",
            "loudness replaygain preamp clipping guard ebu r128 analysis volume",
        ) { LoudnessSection() },
        resCard(
            "playlists", R.string.card_playlists, "Playlists",
            "playlists m3u8 sync files export copy download",
        ) { PlaylistSettingsSection() },
        resCard(
            "playback_tools", R.string.section_playback_tools, "Playback tools",
            "playback tools skip silence previous button auto play on skip queue history",
        ) { PlaybackToolsSection(controller) },
        resCard(
            "device", R.string.card_device, "Device",
            "device keep screen awake rhythm haptics headset resume bluetooth auto play battery optimisation",
        ) { DeviceSection(controller) },
        resCard(
            "equaliser", R.string.card_equaliser, "Equaliser",
            "equaliser equalizer bass bands preset audio effects",
        ) { EqualizerSection(controller) },
    ),
    SettingsCategory.Home to listOf(
        resCard(
            "home_cards", R.string.card_home, "Home",
            "home cards sections jump back continue listening smart mix daily mix your mix listening stats " +
                "recently played recently added",
        ) { HomeCardsSection() },
        resCard(
            "your_mix", R.string.card_your_mix, "Your Mix",
            "your mix collage shape motion spacing auto rotate",
        ) { CollageSettingsSection() },
        resCard(
            "share_cards", R.string.card_share_cards, "Share cards",
            "share cards style size share a song",
        ) { ShareCardSettingsSection() },
    ),
    SettingsCategory.Library to listOf(
        resCard(
            "library_filters", R.string.card_library_filters, "Library filters",
            "library filters hide short songs albums artists duration",
        ) { LibraryFiltersSection() },
        resCard(
            "artist_parsing", R.string.card_artist_parsing, "Artist parsing",
            "artist parsing split separators featured title album artist grouping",
        ) { ArtistParsingSection() },
        resCard(
            "duplicates", R.string.card_duplicates, "Duplicates",
            "duplicates find remove duplicate songs files",
        ) { DuplicatesSection() },
        resCard(
            "lyrics_files", R.string.card_lyrics_files, "Lyrics files",
            "lyrics files lrc folder auto scan external lyrics",
        ) { LyricsFilesSection() },
        resCard(
            "artwork", R.string.card_artwork, "Artwork",
            "artwork sources embedded folder covers artist images low ram decoding",
        ) { ArtworkSection() },
        resCard(
            "art_cache", R.string.card_album_art_cache, "Album-art cache",
            "album art cache limit clear mb storage",
        ) { ArtCacheSection() },
        resCard(
            "metadata_editor", R.string.card_metadata_editor, "Metadata editor",
            "metadata editor tags title artist album edit",
        ) { MetadataEditorSection() },
        resCard(
            "listening_stats", R.string.card_listening_stats, "Listening stats",
            "listening stats record plays minutes clear history",
        ) { ListeningStatsSection() },
        resCard(
            "bookmarks", R.string.card_audio_bookmarks, "Audio bookmarks",
            "audio bookmarks delete all saved positions",
        ) { BookmarksSection() },
        resCard(
            "mixes", R.string.card_mixes, "Mixes",
            "mixes exclusions daily mix your mix songs albums leave out",
        ) { MixExclusionsSection() },
    ),
    SettingsCategory.App to listOf(
        resCard(
            "about", R.string.about_title, "About Nacre",
            "about nacre version credits what's new changelog licences capabilities setup wizard",
        ) {
            AboutSection(
                onOpenWhatsNew = onOpenWhatsNew,
                onOpenChangelog = { onOpenPanel(InfoPanel.Changelog) },
                onOpenLicences = { onOpenPanel(InfoPanel.Licences) },
                onOpenCapabilities = { onOpenPanel(InfoPanel.Capabilities) },
                onOpenSetup = onOpenSetup,
            )
        },
        textCard(
            "report_bug", "Report a bug",
            "report a bug bug report share copy offline",
        ) {
            Text(
                text = "Build a bug report on your phone with the details needed to fix it. " +
                    "Nothing is sent automatically; copy or share the report yourself.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { onOpenPanel(InfoPanel.ReportBug) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Open bug report")
            }
        },
        textCard(
            "backup", "Backup and restore",
            "backup restore export import passphrase history",
        ) {
            BackupSection(onRestored = { controller.reloadFromSettings() })
        },
        resCard(
            "experimental", R.string.card_experimental, "Experimental",
            "experimental high detail waveform performance recorder timings",
        ) {
            ExperimentalSection(onOpenRecorder = { onOpenPanel(InfoPanel.Recorder) })
        },
    ),
)

/** The one-line summary of the current choices for [group], shown on the hub row and the category page. */
@Composable
private fun categorySummary(group: SettingsCategory, trackCount: Int, versionName: String): String {
    val context = LocalContext.current
    return when (group) {
        SettingsCategory.Appearance -> ThemeSettings.mode.label
        SettingsCategory.Player -> if (UxSettingsStore.settings.compactMode) "Compact" else "Comfortable"
        SettingsCategory.Playback -> {
            val speed = playbackSpeedLabel(AppSettings.playbackSpeed(context))
            val crossfade = if (AppSettings.crossfadeEnabled(context)) {
                "${crossfadeDurationLabel(AppSettings.crossfadeMs(context))} crossfade"
            } else {
                "Crossfade off"
            }
            "$speed, $crossfade"
        }
        SettingsCategory.Home -> {
            val count = HomeCard.entries.count { AppSettings.homeCardsState.shows(it) }
            if (count == 1) "1 section" else "$count sections"
        }
        SettingsCategory.Library -> songCountLabel(trackCount)
        SettingsCategory.App -> versionName
    }
}

/**
 * The Settings hub: glass back pill, big Settings title, glass search field,
 * then the profile card and the category panel. While a query is typed the
 * list shows matching settings instead of the profile and categories.
 */
@Composable
private fun SettingsHub(
    query: String,
    onQueryChange: (String) -> Unit,
    backLabel: String,
    onBack: () -> Unit,
    categories: List<Pair<SettingsCategory, List<SettingCard>>>,
    summaries: Map<SettingsCategory, String>,
    onOpenProfile: () -> Unit,
    onOpenGroup: (SettingsCategory) -> Unit,
    onOpenCard: (SettingsCategory, SettingCard) -> Unit,
) {
    val hubState = rememberLazyListState()
    val searchState = rememberLazyListState()
    GlassScope(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            PlainPageBackdrop(Modifier.matchParentSize())

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                    GlassBackPill(label = backLabel, onClick = onBack)
                    Spacer(Modifier.height(10.dp))
                    SettingsTitle(text = stringResource(R.string.settings_title))
                    Spacer(Modifier.height(10.dp))
                    SettingsSearchField(query = query, onQueryChange = onQueryChange)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    if (query.isBlank()) {
                        HubList(
                            state = hubState,
                            categories = categories,
                            summaries = summaries,
                            onOpenProfile = onOpenProfile,
                            onOpenGroup = onOpenGroup,
                        )
                    } else {
                        SearchResults(
                            state = searchState,
                            query = query,
                            categories = categories,
                            onOpenCard = onOpenCard,
                        )
                    }
                    AppScrollbar(
                        state = if (query.isBlank()) hubState else searchState,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(end = 6.dp, top = 8.dp, bottom = 28.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsTitle(text: String) {
    // Fill the row: with the full width the paragraph is measured against the
    // page width, so a long Arabic title in RTL is not cut with an ellipsis.
    Text(
        text = text,
        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * The glass "‹ Home" back pill. It shares the navigation bar's material glass
 * (tint and appearance), so the two floating controls read as one family.
 */
@Composable
private fun GlassScope.GlassBackPill(label: String, onClick: () -> Unit) {
    val colours = rememberShellNavColours()
    Row(
        modifier = Modifier
            .glass(
                cornerRadius = 50.dp,
                tint = colours.tint,
                appearance = ShellNavGlassAppearance,
            )
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 10.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = null,
            tint = colours.accent,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colours.accent,
            maxLines = 1,
        )
    }
}

/** The glass search field: glass pill, Search icon, text field and a clear button. */
@Composable
private fun GlassScope.SettingsSearchField(query: String, onQueryChange: (String) -> Unit) {
    val colours = rememberShellNavColours()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .glass(
                cornerRadius = 28.dp,
                tint = colours.tint,
                appearance = ShellNavGlassAppearance,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(14.dp))
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = colours.muted,
            modifier = Modifier.size(NacreIconSize.large),
        )
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(56.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { focusRequester.requestFocus() },
                ),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) {
                Text(
                    text = "Search settings",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colours.muted,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colours.content),
                cursorBrush = SolidColor(colours.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) {
                        onQueryChange("")
                        focusManager.clearFocus()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear search",
                    tint = colours.muted,
                    modifier = Modifier.size(NacreIconSize.medium),
                )
            }
        } else {
            Spacer(Modifier.width(6.dp))
        }
    }
}

/** The scrolling part of the hub with no query: the profile card and the category panel. */
@Composable
private fun HubList(
    state: LazyListState,
    categories: List<Pair<SettingsCategory, List<SettingCard>>>,
    summaries: Map<SettingsCategory, String>,
    onOpenProfile: () -> Unit,
    onOpenGroup: (SettingsCategory) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "profile") {
            NacrePanel {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClick = onOpenProfile)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProfileAvatar(size = 52.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = ProfileStore.displayName(),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Name and photo",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(NacreIconSize.large),
                    )
                }
            }
        }
        item(key = "categories") {
            NacrePanel {
                Column {
                    SettingsCategory.entries.forEachIndexed { index, category ->
                        if (index > 0) NacreHairline()
                        SettingsCategoryRow(
                            category = category,
                            summary = summaries[category].orEmpty(),
                            onClick = { onOpenGroup(category) },
                        )
                    }
                }
            }
        }
    }
}

/** One hub row: coloured icon tile, category name, summary and chevron. */
@Composable
private fun SettingsCategoryRow(
    category: SettingsCategory,
    summary: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(category.tile),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = category.icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = stringResource(category.titleRes),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (summary.isNotEmpty()) {
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .widthIn(max = 150.dp),
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(NacreIconSize.large),
        )
    }
}

/** Flat search results for [query]: every card whose title, category or setting names contain all the words. */
@Composable
private fun SearchResults(
    state: LazyListState,
    query: String,
    categories: List<Pair<SettingsCategory, List<SettingCard>>>,
    onOpenCard: (SettingsCategory, SettingCard) -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val tokens = remember(query) {
        query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    }
    val results = remember(query, categories, context) {
        if (tokens.isEmpty()) {
            emptyList()
        } else {
            categories.flatMap { (category, cards) ->
                val categoryTitle = context.getString(category.titleRes)
                cards.mapNotNull { card ->
                    val title = if (card.titleRes != null) context.getString(card.titleRes) else card.title
                    val haystack = "$title $categoryTitle ${category.label} ${category.keywords} ${card.keywords}".lowercase()
                    if (tokens.all { it in haystack }) category to card else null
                }
            }
        }
    }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "count") {
            Text(
                text = when (results.size) {
                    0 -> "No settings found"
                    1 -> "1 setting"
                    else -> "${results.size} settings"
                },
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp),
            )
        }
        if (results.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = "No settings match \"$query\". Try a word like theme, crossfade or backup.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        } else {
            item(key = "results") {
                NacrePanel {
                    Column {
                        results.forEachIndexed { index, (category, card) ->
                            if (index > 0) NacreHairline()
                            val title = if (card.titleRes != null) context.getString(card.titleRes) else card.title
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) { onOpenCard(category, card) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(category.tile),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = category.icon,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(NacreIconSize.medium),
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp),
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = context.getString(category.titleRes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(NacreIconSize.medium),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One category page: glass back pill, big title, summary and the category's settings cards. */
@Composable
private fun SettingsCategoryScreen(
    group: SettingsCategory,
    summary: String,
    cards: List<SettingCard>,
    focusCardId: String,
    backLabel: String,
    onBack: () -> Unit,
) {
    val listState = rememberLazyListState()
    val scheme = MaterialTheme.colorScheme
    val targetIndex = cards.indexOfFirst { it.id == focusCardId }
    LaunchedEffect(focusCardId) {
        if (targetIndex >= 0) listState.scrollToItem(targetIndex)
    }
    BackHandler(onBack = onBack)

    GlassScope(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            PlainPageBackdrop(Modifier.matchParentSize())

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)) {
                    GlassBackPill(label = backLabel, onClick = onBack)
                    Spacer(Modifier.height(10.dp))
                    SettingsTitle(text = stringResource(group.titleRes))
                    if (summary.isNotEmpty()) {
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(cards, key = { it.id }) { card ->
                            SettingsCard(title = card.displayTitle()) { card.content() }
                        }
                    }
                    AppScrollbar(
                        state = listState,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(end = 6.dp, top = 8.dp, bottom = 28.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Profile page

/**
 * The Profile page: glass back button and Profile title, the large circle
 * avatar, "Choose photo" (the system photo picker) and "Remove photo", a Name
 * field and a Save button. The photo applies at once; Save stores the name and
 * returns to Settings.
 */
@Composable
private fun ProfileScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val notify = rememberNotifier()
    val focusManager = LocalFocusManager.current
    val scheme = MaterialTheme.colorScheme
    val colours = rememberShellNavColours()
    var name by rememberSaveable { mutableStateOf(ProfileStore.displayName()) }
    var importing by remember { mutableStateOf(false) }
    val hasPhoto = ProfileStore.photoState.path.isNotEmpty()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            importing = true
            scope.launch {
                val saved = ProfileStore.importPhoto(context, uri)
                if (saved) {
                    ProfileStore.refreshPhoto(context)
                } else {
                    notify("Could not use that photo")
                }
                importing = false
            }
        }
    }
    BackHandler(onBack = onBack)

    GlassScope(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            PlainPageBackdrop(Modifier.matchParentSize())

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .imePadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassIconButton(
                        onClick = onBack,
                        size = GlassButtonSize.Medium,
                        containerColor = colours.tint,
                        contentColor = colours.content,
                        tintAlpha = 1f,
                        appearance = ShellNavGlassAppearance,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                            modifier = Modifier.size(NacreIconSize.large),
                        )
                    }
                    SettingsTitle(text = "Profile")
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(8.dp))
                    ProfileAvatar(size = 156.dp, ring = true)
                    Spacer(Modifier.height(22.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(scheme.primaryContainer)
                            .clickable(enabled = !importing, role = Role.Button) {
                                picker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            }
                            .padding(horizontal = 22.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Images,
                            contentDescription = null,
                            tint = scheme.onPrimaryContainer,
                            modifier = Modifier.size(NacreIconSize.medium),
                        )
                        Text(
                            text = if (importing) "Choosing photo…" else "Choose photo",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = scheme.onPrimaryContainer,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = { ProfileStore.removePhoto(context) },
                        enabled = hasPhoto,
                    ) {
                        Text(
                            text = "Remove photo",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    NacrePanel {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Name",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                            BasicTextField(
                                value = name,
                                onValueChange = { if (it.length <= 32) name = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.titleLarge.copy(
                                    color = scheme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                cursorBrush = SolidColor(scheme.primary),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words,
                                    imeAction = ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(50))
                            .background(scheme.primary)
                            .clickable(role = Role.Button) {
                                ProfileStore.saveName(context, name)
                                focusManager.clearFocus()
                                onBack()
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = scheme.onPrimary,
                            modifier = Modifier.size(NacreIconSize.medium),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Save",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = scheme.onPrimary,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Playback overview card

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
 * The Playback card in Settings → Playback: playback notes (background
 * playback, audio focus, gapless playback), the play/pause fade chips and the
 * circular queue switch.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaybackOverviewSection(controller: PlayerController) {
    val context = LocalContext.current
    var fadeMs by remember { mutableIntStateOf(AppSettings.playPauseFadeMs(context)) }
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
