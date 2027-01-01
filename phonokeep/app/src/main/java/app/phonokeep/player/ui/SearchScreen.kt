package app.phonokeep.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.DEFAULT_SEARCH_KINDS
import app.phonokeep.player.library.groupGenres
import app.phonokeep.player.library.searchLibrary
import app.phonokeep.player.lyrics.ExternalLyricsStore
import app.phonokeep.player.lyrics.ImportedLyricsStore
import app.phonokeep.player.lyrics.LyricsLineHit
import app.phonokeep.player.lyrics.LyricsSource
import app.phonokeep.player.lyrics.searchLyricsTexts
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Top bar of the search page: back button, the field and the Songs/Lyrics switch. */
private const val HEADER_HEIGHT = 50
private const val HEADER_EXTRA = 18
private const val MODE_ROW_HEIGHT = 48

/**
 * Full-screen search: recent searches and genres on an empty field, grouped results
 * once typed. A Songs/Lyrics switch under the field picks what is searched: song
 * details (title, artist, album, genre, playlist) or the words in every song's
 * lyrics, with the matching line shown under each song that holds them.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(controller: CodaController) {
    val colors = CodaTheme.colors
    val context = controller.context
    // The typed query lives on the controller, so Back from a result (an album or an artist)
    // returns to the same results, not to an empty search page.
    var query by remember { mutableStateOf(controller.searchQuery) }
    // Lyrics mode searches the words inside lyrics instead of song details.
    var lyricsMode by remember { mutableStateOf(false) }
    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fieldFocus.requestFocus() } }

    val tracks = controller.tracks
    val playlists = controller.playlists
    val smart = controller.smartPlaylists
    val history = AppSettings.searchHistoryState
    val results = remember(query, tracks, playlists, smart, controller.parsing) {
        searchLibrary(
            tracks = tracks,
            query = query,
            kinds = DEFAULT_SEARCH_KINDS,
            playlists = playlists.map { it.name } + smart.map { it.name },
            parsing = controller.parsing,
        )
    }
    // Lyrics search looks in each song's lyrics: embedded, imported or edited, and the
    // lyrics folder files. Every song is read once when Lyrics mode opens, and again
    // when the library or the lyrics change. Nothing leaves the phone.
    val importedLyrics = ImportedLyricsStore.lyrics
    val folderLyrics = ExternalLyricsStore.lyrics
    var lyricTexts by remember(tracks, importedLyrics, folderLyrics) { mutableStateOf<Map<Long, String>?>(null) }
    LaunchedEffect(lyricsMode, tracks, importedLyrics, folderLyrics) {
        if (lyricsMode && lyricTexts == null) {
            // The imported and folder lyrics are read here, on the main thread, so the background
            // read never sees an older snapshot; the files themselves are read off the main thread.
            val imported = importedLyrics
            val folder = folderLyrics
            lyricTexts = withContext(Dispatchers.IO) {
                tracks.mapNotNull { track ->
                    val raw = imported[track.id]
                        ?: LyricsSource.loadRaw(context, track, includeImported = false)
                        ?: folder[track.id]
                    raw?.let { track.id to it }
                }.toMap()
            }
        }
    }
    val lyricHits = remember(lyricsMode, query, lyricTexts, tracks) {
        val texts = lyricTexts
        if (!lyricsMode || texts == null) {
            emptyList()
        } else {
            searchLyricsTexts(query, tracks.mapNotNull { track -> texts[track.id]?.let { track.id to it } })
        }
    }
    val tracksById = remember(tracks) { tracks.associateBy { it.id } }
    val commit: () -> Unit = { if (query.isNotBlank()) AppSettings.addSearchHistory(context, query) }

    val top = statusBarHeight()
    val topPad = top + HEADER_HEIGHT.dp + MODE_ROW_HEIGHT.dp
    val emptyScroll = rememberScrollState()
    val resultsState = rememberLazyListState()
    val scrolled = if (query.isBlank()) {
        emptyScroll.value > 0
    } else {
        resultsState.firstVisibleItemIndex > 0 || resultsState.firstVisibleItemScrollOffset > 0
    }
    // A new mode starts at the top of its results.
    LaunchedEffect(lyricsMode) { resultsState.scrollToItem(0) }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        ScrollEdgeBlur(visible = scrolled, bandHeight = topPad + HEADER_EXTRA.dp, modifier = Modifier.fillMaxSize()) {
            // Results keep a comfortable measure in the middle on tablets and wide screens.
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                if (query.isBlank() && lyricsMode) {
                    Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().fillMaxHeight().verticalScroll(emptyScroll).padding(top = topPad)) {
                        EmptyState(CodaIcons.Lyrics, "Search lyrics", "Type words to find them in your lyrics.")
                    }
                } else if (query.isBlank()) {
                    Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().fillMaxHeight().verticalScroll(emptyScroll).padding(top = topPad)) {
                        if (history.isNotEmpty()) {
                            SectionHeader(
                                title = "Recent Searches",
                                trailing = {
                                    CodaText(
                                        "Clear",
                                        style = CodaType.Secondary.copy(fontWeight = FontWeight.Medium),
                                        color = colors.accent,
                                        // The padding sits inside the tap area, so the small label is easy to hit.
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).tap {
                                            runCatching { AppSettings.clearSearchHistory(context) }
                                        }.padding(horizontal = 6.dp, vertical = 4.dp),
                                    )
                                },
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                history.forEach { term ->
                                    CodaChip(term, onClick = { query = term; commit() })
                                }
                            }
                        }
                        val genres = remember(tracks) { groupGenres(tracks) }
                        if (genres.isNotEmpty()) {
                            SectionHeader(title = "Browse by Genre")
                            FlowRow(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                genres.take(14).forEach { genre ->
                                    CodaChip(genre.name, onClick = { controller.open(CodaDetail.Genre(genre.name)) })
                                }
                            }
                        }
                        if (history.isEmpty() && genres.isEmpty()) {
                            EmptyState(CodaIcons.Search, "Find your music", "Search by song, artist, album, genre or playlist.")
                        }
                    }
                } else if (lyricsMode) {
                    LazyColumn(
                        state = resultsState,
                        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().fillMaxHeight(),
                        contentPadding = PaddingValues(top = topPad, bottom = 56.dp),
                    ) {
                        val texts = lyricTexts
                        when {
                            texts == null -> item(key = "lyrics-loading") {
                                Box(Modifier.fillMaxWidth().padding(vertical = 30.dp), contentAlignment = Alignment.Center) {
                                    CodaText("Searching lyrics…", style = CodaType.Secondary, color = colors.textSecondary)
                                }
                            }
                            lyricHits.isEmpty() -> item(key = "lyrics-empty") {
                                EmptyState(CodaIcons.Search, "No results for \u201C${query.trim()}\u201D", "Check the spelling or try a different word.")
                            }
                            else -> items(lyricHits, key = { "lyric-${it.trackId}" }) { hit ->
                                val track = tracksById[hit.trackId] ?: return@items
                                LyricsHitRow(
                                    track = track,
                                    lines = hit.lines,
                                    isActive = controller.player.currentTrack?.id == track.id,
                                    onClick = {
                                        commit()
                                        val queue = lyricHits.mapNotNull { tracksById[it.trackId] }
                                        controller.play(track, queue)
                                        // Open the player on the Lyrics page, where the words are.
                                        NowPlayingResume.mode = NowPlayingMode.Lyrics
                                        controller.showNowPlaying = true
                                    },
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = resultsState,
                        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().fillMaxHeight(),
                        contentPadding = PaddingValues(top = topPad, bottom = 56.dp),
                    ) {
                        if (results.isEmpty) {
                            item {
                                EmptyState(CodaIcons.Search, "No results for \u201C${query.trim()}\u201D", "Check the spelling or try a different word.")
                            }
                        }
                        if (results.songs.isNotEmpty()) {
                            item(key = "songs-header") { SectionHeader(title = "Songs") }
                            // Each song is its own lazy row: a long result list only builds the rows on screen.
                            items(results.songs.take(20), key = { "song-${it.id}" }) { track ->
                                TrackRow(
                                    track = track,
                                    onClick = {
                                        commit()
                                        controller.play(track, results.songs)
                                    },
                                    isActive = controller.player.currentTrack?.id == track.id,
                                    onMore = {
                                        commit()
                                        controller.sheet = CodaSheetState.TrackMenu(track)
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                )
                            }
                        }
                        if (results.albums.isNotEmpty()) {
                            item(key = "albums-header") { SectionHeader(title = "Albums") }
                            item(key = "albums-shelf") {
                                ShelfRow {
                                    items(results.albums, key = { it.key }) { album ->
                                        AlbumShelfCard(album, onClick = { commit(); controller.open(CodaDetail.Album(album.key)) }, width = 140.dp)
                                    }
                                }
                            }
                        }
                        if (results.artists.isNotEmpty()) {
                            item(key = "artists-header") { SectionHeader(title = "Artists") }
                            items(results.artists, key = { "artist-${it.name}" }) { artist ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().tap { commit(); controller.open(CodaDetail.Artist(artist.name)) }.padding(horizontal = 20.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    ArtworkImage(rememberArtistArt(artist.name, artist.tracks.firstOrNull(), 160), Modifier.size(52.dp), shape = CircleShape, seed = artist.name, glyph = CodaIcons.User, glyphSize = 20.dp)
                                    Column(Modifier.weight(1f)) {
                                        CodaText(artist.name, style = CodaType.CardTitle, maxLines = 1)
                                        CodaText("${songsLabel(artist.tracks.size)} · ${albumsLabel(artist.albumCount)}", style = CodaType.Secondary.sized(13f), color = colors.textSecondary, maxLines = 1)
                                    }
                                    CodaIcon(CodaIcons.ChevronRight, colors.textTertiary, size = 18.dp)
                                }
                            }
                        }
                        if (results.genres.isNotEmpty()) {
                            item(key = "genres-header") { SectionHeader(title = "Genres") }
                            item(key = "genres-chips") {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    results.genres.forEach { genre ->
                                        CodaChip(genre.name, onClick = { commit(); controller.open(CodaDetail.Genre(genre.name)) })
                                    }
                                }
                            }
                        }
                        if (results.playlists.isNotEmpty()) {
                            item(key = "playlists-header") { SectionHeader(title = "Playlists") }
                            itemsIndexed(results.playlists, key = { index, name -> "playlist-$index-$name" }) { _, name ->
                                val regular = playlists.firstOrNull { it.name == name }
                                val smartOne = smart.firstOrNull { it.name == name }
                                Row(
                                    modifier = Modifier.fillMaxWidth().tap {
                                        commit()
                                        when {
                                            regular != null -> controller.open(CodaDetail.Playlist(regular.id))
                                            smartOne != null -> controller.open(CodaDetail.Smart(smartOne.id))
                                        }
                                    }.padding(horizontal = 20.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(colors.accentSoft), contentAlignment = Alignment.Center) {
                                        CodaIcon(if (smartOne != null) CodaIcons.Shuffle else CodaIcons.List, colors.accent, size = 20.dp)
                                    }
                                    CodaText(name, style = CodaType.TrackTitle, maxLines = 1, modifier = Modifier.weight(1f))
                                    CodaIcon(CodaIcons.ChevronRight, colors.textTertiary, size = 18.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
        // Pinned top bar: the results scroll under it and blur as they pass.
        Column(
            modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 680.dp).fillMaxWidth().statusBarsPadding().padding(top = 6.dp, bottom = 4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackButton(onBack = { controller.showSearch = false })
                SearchField(
                    value = query,
                    onValueChange = {
                        query = it
                        controller.searchQuery = it
                    },
                    placeholder = if (lyricsMode) "Search in lyrics" else "Songs, artists, albums, playlists",
                    modifier = Modifier.weight(1f).focusRequester(fieldFocus),
                    onSearch = commit,
                    label = "Search",
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 64.dp, top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RangeChip("Songs", selected = !lyricsMode) { lyricsMode = false }
                RangeChip("Lyrics", selected = lyricsMode) { lyricsMode = true }
            }
        }
    }
}

/** One song found by the Lyrics search: the song, then the lines that hold the words. */
@Composable
private fun LyricsHitRow(track: Track, lines: List<LyricsLineHit>, isActive: Boolean, onClick: () -> Unit) {
    val colors = CodaTheme.colors
    val art = rememberTrackArt(track, 160)
    Row(
        modifier = Modifier.fillMaxWidth().tap(onClick).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ArtworkImage(
            art = art,
            modifier = Modifier.size(48.dp),
            corner = 8.dp,
            seed = track.album.ifBlank { track.title },
            glyph = CodaIcons.MusicNote,
            glyphSize = 18.dp,
        )
        Column(Modifier.weight(1f)) {
            CodaText(track.title, style = CodaType.TrackTitle, color = if (isActive) colors.accent else colors.text, maxLines = 1)
            CodaText(trackSubtitle(track), style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
            lines.forEach { hit ->
                CodaText(
                    hit.text,
                    style = CodaType.Secondary,
                    color = colors.accent,
                    maxLines = 2,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
