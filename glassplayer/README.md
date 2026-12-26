# Nacre

A local, offline music player for Android 14+ that shows off the liquid glass
components from [Material Glass](https://github.com/Rahkeen/MaterialGlass) in a
real app. Built by MOH ([@Moh23rd](https://github.com/Moh23rd)).

It plays the audio files on your phone through MediaStore. No network, no
accounts, no ads, no analytics.

## What's inside

**App shell**
- Home, Search and Library tabs in a floating glass tab bar
  (`GlassHorizontalFloatingToolbar` with a `GlassToolbarItem` per tab: icon and
  label, a sliding selection pill and sweep to switch tabs) with a persistent
  mini-player above it: a flat tonal panel with the art, title and artist,
  and glass play/pause and next buttons. The mini-player slides and fades in
  when a song starts. Tap the panel to open Now Playing. Its progress line has
  four styles (Line, Wave, Segmented, Dots); swipe it left or right to change
  song. It can use a compact size and smooth corners; the navigation bar
  corner radius is a setting.
- Three navigation layouts: a bottom tab bar, a navigation rail, or a left
  sidebar. Auto picks the bottom bar under 600 dp, the rail from 600 to
  839 dp, and the sidebar from 840 dp. A fixed sidebar falls back to the bottom
  bar below 600 dp wide. On screens 840 dp and wider, Now Playing
  and Lyrics open in a right-hand pane beside the shell.
- A right-hand Shortcuts sidebar (a flat tonal panel), opened from the glass
  shortcuts button in each tab header and detail bar: the visible tabs, every
  Library section, Now Playing when a song is loaded, and Settings. The
  sidebar button can be turned off in Settings.
- Settings → Appearance → App shell: hide and reorder the bottom tabs, pick
  the default tab (the app opens there, and Back returns there), and turn the
  sidebar shortcuts button on or off. At least one tab stays visible.
- System Back closes Now Playing, Lyrics, Settings, Listening stats and Recap
  first, then a library detail screen, then returns to the default tab.
- The shell owns the single MediaStore load (kept in `LibraryCache` for the
  Whole library shuffle scope) and the `READ_MEDIA_AUDIO` runtime request.

**Home**
- A landing page on the Nacre backdrop, built from flat tonal panels and
glass controls; every card has a switch in Settings → Appearance → Home:
  - Jump back in: the song loaded in the player with its progress, play/pause
    and next; tap the card for Now Playing.
  - Continue listening: a song left part way, with the position where it
    stopped and a Resume button that plays it from there (songs left at least
    10 seconds in and 10 seconds before the end).
  - Smart Mix: up to 30 songs built from top plays, likes and new songs, with
    three covers; play or shuffle it with the floating glass "Play Smart Mix /
    Shuffle Smart Mix" split button under the mix shelf.
  - Daily Mix: up to 40 songs from your likes and listening history, refreshed
    each day, with three covers; tap for the Daily Mix screen (see Mixes,
    radio and share cards).
  - Your Mix: a 2 x 2 preview of the collage in your chosen shape and spacing;
    tap for the Your Mix collage screen.
  - Listening stats: this month's minutes and plays and the top artist; tap
    for the Listening stats screen.
  - Recently played: a strip of the last songs played; tap one to play it.
  - Recently added: the five newest songs with See all; then the album strip
    and the shortcut chips (Shuffle all, Search, Liked, Albums, Folders,
    Playlists).

**Listening stats, Recaps and bookmarks**
- Listening stats are local: when playback leaves a song, the time heard sets
  the outcome — completed (natural end, the last 5 seconds or the last 10 %),
  skipped (before half the song, at most 30 seconds; a skip is not a play) or
  a plain play. Each listen is kept with its time and every song keeps its
  plays, skips, completions, listened time, last play and last position. The
  newest 1200 events feed the recaps; totals keep counting. The stats screen
  lists the latest 6 months and latest 5 years with listening. Recording can be
  turned off in Settings → Library → Listening stats, which also shows the
  count and has Clear listening stats. It runs while the app's player is
  connected to the session.
- Listening stats screen (from Home): overview (minutes, plays, finished,
  skipped, songs played, and "Share listening receipt" for a receipt share
  card of this month), Recaps (month chips and year chips), Top songs (tap
  to play the top songs from there), Top artists, Top albums, Top genres and
  every bookmark (tap to play its song from the mark, rename or delete).
- Monthly and yearly Recaps: the period heading ("Your December 2026", "Your
  2026 in music"), minutes, plays, songs heard and top artist, the Replay mix
  card, the period's top songs, artists, albums and genres, and a floating
  glass "Play replay mix / Shuffle mix" split button that plays the period's
  most played songs (up to 25).
- Audio bookmarks: the bookmark glass button in Now Playing opens a plain
  Material sheet for the current song. "Bookmark this position (m:ss)" saves
  the current spot with an optional name (blank names become "At m:ss"); the
  song's bookmarks show earliest first and tap to jump there, with rename and
  delete. Adding near an existing bookmark (within 1.5 seconds) updates it. A
  dot marks the button while the song has bookmarks. Settings → Library →
  Audio bookmarks shows the count and deletes them all.

**Mixes, radio and share cards**
- Daily Mix: up to 40 songs built from likes and listening history (liked 5,
  3 per play, 2 per completion, 3 more when played in the last 14 days, minus
  1 per skip), filled up with the rest of the library, mixed and spread by
  artist so one artist does not repeat back to back. The order is seeded by
  the day, so the mix stays the same all day and is fresh the next day. The
  Daily Mix screen lists the songs with the floating glass "Play Daily Mix /
  Shuffle Daily Mix" split button; tap a song to play the mix from there.
- Your Mix collage: up to 36 songs from the same rules with a fixed seed, so
  the collage keeps its songs between visits. Pages of 3 x 3 album-art tiles
  (swipe, or let auto-rotate turn the page every 6 seconds). 12 tile shapes
  (Circle, Rounded square, Soft square, Squircle, Diamond, Hexagon, Pill,
  Arch, Leaf, Star, Blob, Flower), three motion levels (Still, Gentle, Lively:
  the tiles sway out of step with each other), three spacings (Compact,
  Balanced, Airy) and auto-rotate, all in Settings → Appearance → Your Mix.
  Tap a tile to play the mix from that song; the floating glass "Play Your
  Mix / Shuffle mix" split button plays or shuffles the whole mix. The Your
  Mix card on Home previews the collage.
- Exclusions: songs and albums left out of Daily Mix and Your Mix, set from
  the Why this song sheet (Exclude / Include) and listed in Settings →
  Library → Mixes with Restore and Clear exclusions.
- Keep playing (Settings → Playback → Keep playing, off by default): when two
  songs or fewer are left after the current one, up to 10 library songs that
  are not already queued and not excluded are added, picked by how well they
  fit the current song and the two before it (same artist, genre and album,
  likes and plays), spread by artist. Radio and Keep playing add to the
  queue without trimming it.
- Start radio: an endless local stream from a song, an artist or a genre.
  A song radio starts with that song and then the songs closest to it (same
  artist, genre, album, likes and plays); an artist or genre radio starts
  with that artist's or genre's songs and then the most played and liked
  songs. The queue starts with 30 songs; when three or fewer songs are left
  after the current one, 15 more are added, leaving out the last 24 songs
  played. When the pool runs short, older songs come back (never the very
  last one played), so even a two-song library keeps playing. Start radio
  from "Start radio from this song" in the Why this song sheet, or from
  "Start artist radio" / "Start genre radio" on artist and genre screens.
  Radio ignores mix exclusions.
- Why this song?: the lightbulb button beside the artist in Now Playing opens
  a tonal bottom sheet with the plain reasons the song is in the queue or
  was picked: playing on radio, liked, a mix (or excluded from mixes), plays
  and finishes, played in the last 14 days, same artist, same genre, same
  album, or "A song from your library". From the sheet: start radio from
  this song, exclude or include the song or its album in mixes, or open the
  share card sheet.
- Share cards: a song card (from Now Playing), a lyrics image (up to 6 lines
  around the active line for timed lyrics, else the first 6; from the Lyrics
  top bar) or a listening receipt (this month's minutes, plays, songs heard,
  finishes, skips, top song, top artist and top genre; from "Share listening
  receipt" on the Listening stats overview). Six styles (Classic, Gradient,
  Sunset, Vinyl, Paper, Neon) and three sizes (Story 1080 x 1920, Portrait
  1080 x 1350, Square 1080 x 1080), chosen in the sheet or as defaults in
  Settings → Appearance → Share cards. The sheet has a live preview,
  "Save PNG" and "Share". Saving draws the card with Canvas (album
  art, plain shapes and the platform font) and writes a PNG to
  `Pictures/Nacre` through MediaStore, with no storage permission;
  Share opens Android's share sheet with the image.

**Search**
- Global search over songs, albums, artists, genres and playlists, with a
  filter chip per kind (all on by default). Song hits match title, artist or
  album; album hits match album name or artist.
- Recent searches (newest first, up to 8, saved) show as chips while the box
  is empty; Clear forgets them.
- Tapping a song plays it with the song hits as the queue. "Select" turns the
  song hits into checkboxes with Play, Play next, Add to queue and Done.
- "Locate current song" scrolls the results to the playing song when it is
  among the song hits, or says it is not in these results. Album, artist and
  genre hits open their Library detail screen; Back returns to Search.
- Playlist hits (saved and smart playlists, matched by name) show under
  their own heading; tapping one opens its detail screen. With no playlists
  yet the Playlists filter says so.

**Library**
- Every local audio file from MediaStore (title, artist, album, genre,
  folder, track number, cover art from the embedded picture, a folder cover
  file or a local artist image, duration).
- Section chips: Songs, Albums, Artists, Genres, Folders, Liked and
  Playlists. Albums, artists, genres and folders open their own detail
  screens: an album's art header then songs in track-number order, an
  artist's songs in album and track order, a genre's songs, and a folder's
  subfolders and songs. Artist and genre screens have a "Start artist radio"
  / "Start genre radio" chip at the top of the song list.
- Songs: sort menu (Title, Artist, Recently added), Play all / Shuffle all
  split button, long-press radial menu (Play next, Add to queue, Share,
  Details), like hearts and "Locate current song".
- Folders: the folder tree under "Storage", with subfolder rows (song and
  folder counts, cover art from the first song or the first subfolder with a
  song), "Files in Storage" for songs at the root, song rows in track order,
  and Play all with subfolders. "Hide folder" in a folder screen hides it and
  its subfolders from folder browsing; "N folders hidden / Show hidden"
  lists hidden folders with Restore.
- Library filters (Settings → Library → Library filters): hide songs under
  30 s, 1, 2 or 5 minutes, and songs on albums or by artists with fewer than
  2, 3 or 5 songs. The steps run in order (length, then album count, then
  artist count) and recount after each step. Songs, Albums, Artists, Genres
  and Folders use the filtered songs; a row in the Library tab says how many
  songs are hidden (Change opens Settings) and an empty state explains when
  nothing passes. Liked songs, playlists, Home and Search stay unfiltered.
- Artist parsing (Settings → Library → Artist parsing): split artist names
  on `;` `,` `&` `feat.` `ft.` `featuring` `with` `vs.` and `x` (a slash
  stays, so "AC/DC" is one artist); add featured artists from titles like
  "Song (feat. Name)" to a song's artists; and group albums by album artist
  so same-named albums by different main artists stay apart. Library, detail
  screens, Home and Search all follow the switches.
- Duplicate finder (Settings → Library → Duplicates): songs with the same
  title (ignoring case and punctuation) and the same artist, or a length
  within 2 seconds, are grouped with the reason. The review dialog lets you
  pick the copy to keep per group (the largest file is suggested), then
  Android's delete request removes the rest.
- Metadata editor (song Details → Edit tags in Library → Songs, or Settings
  → Library → Metadata editor → Edit a song): edit title, artist, album,
  lyrics and cover of MP3 (ID3v2.3/2.4), FLAC and MP4/M4A files; other tags
  and the audio data are kept. Cleanup suggestions fix extra spaces and
  ALL-CAPS text (Apply or Apply all). The cover can be replaced (JPEG, PNG
  or WebP up to 10 MB), removed or undone, and the original exported to
  Download/Nacre. Save keeps a backup copy in the app's files
  (metadata_backups), reads the file back to check it and restores the
  original if the check fails; when Android needs permission to write the
  file it shows its write request and the save runs again.
- Liked: the songs liked with the heart button, with Play all / Shuffle all.
  Liked songs are saved and feed the Favor liked songs shuffle rule.
- Playlists: a grid or list (the view choice is saved) of your playlists and
  smart playlists, with New playlist, Import and New smart playlist actions.
  A playlist card shows a collage cover from the first four songs over its
  chosen colour (or the theme colour), its name, and its song count and
  length. Playlist detail has Add songs (multi-select search over the
  library), a search box, Select mode (Remove, Play next, Add to queue,
  Done), a per-song menu (Play next, Add to queue, Move up, Move down,
  Remove from playlist), Rename, Cover colour (eight colours or the theme
  default), Export M3U8 / Update M3U8 and Delete; Play all / Shuffle all
  play the playlist with its own equaliser when it has one. Smart playlists
  pick songs from the library by rules on artist, genre, album, title, liked
  songs, length in minutes, added in the last N days and a song limit, with
  an order (Title, Artist, Recently added, Longest); their screen shows the
  rule summary, the matching songs and Edit rules / Rename / Delete. Import
  reads an M3U/M3U8 file, an Exportify CSV file (Track Name, Artist Name(s),
  Duration (ms)) or a pasted "Artist - Title" list, matches every song to
  the library (exact file URI, then title, then artist, with the folder as a
  tie-breaker) and shows a review step: found songs are added, ambiguous
  ones offer the candidates as chips, missing ones are skipped.
- Empty, loading and no-match states, with an "Allow access" button and a link
  to app settings when permission is missing.
- Glass controls: the sidebar and settings `GlassIconButton`s in the tab
  headers and detail bars, Play all / Shuffle all `GlassSplitButton`s, the
  sort `GlassFabMenu` and the long-press `GlassRadialMenu`. Lists, chips, rows
  and panels are flat tonal surfaces on the Nacre backdrop (a flat surface,
  a fine dot lattice and two tonal discs), so the glass on fixed controls
  reads well.

**Now Playing**
- Large album art on a blurred, darkened copy of the art as the full-screen
  backdrop. With the album carousel on, swipe the art left or right to see
  other albums; tap another album's art or "Play album" to play it. Below the
  current art sit the title, artist, like, why and share buttons.
- Double-tap the left or right side of the current art to seek 10 seconds back
  or forward, with a short hint on the art.
- Top bar: `GlassHorizontalFloatingToolbar` with a back FAB, the track title
  and a queue button that opens the queue as a modal bottom sheet. A
  predictive back gesture shrinks and fades the screen as it closes; tapping
  the empty background closes the screen too when that setting is on.
- Chips over the art: source (Library or radio), quality (opens the File info
  sheet: codec, bitrate, sample rate, bit depth, channels, file size, path,
  title, artist and album from local file data), audio output (opens the
  Output sheet) and equaliser state (opens the Equaliser sheet).
- Seek bar in the chosen style: Wavy (Material's wavy progress indicator, not
  glass), Waveform (48 loudness bars decoded from the local file, with a
  fallback pattern until decode finishes) or Flat, with current and total
  time. The wave flattens while paused or scrubbing.
- Action buttons in the saved order, with hidden buttons left out: shuffle and
  repeat (off / all / one) share one `GlassButtonGroup` when both are shown,
  next to lyrics, bookmarks, sleep timer, playback speed, A-B repeat,
  equaliser and audio output buttons. A small dot marks each button while its
  tool is active. Shuffle follows the saved scope and rules.
- `GlassMediaControls` for play/pause, previous (restarts the track after 3
  seconds) and next, with a Circle, Squircle or Pill halo behind the play/pause
  button that can spin slowly while a song plays.
- A heart button beside the artist likes or unlikes the song. Next to it,
  the lightbulb button opens the Why this song sheet (reasons, start radio
  from this song, exclude from mixes, share card) and the share button opens
  the share card sheet.
- Sleep timer sheet (from the glass bedtime button): 15, 30, 45 or 60 minute
  presets, a custom time (1 to 1440 minutes), and "stop at end of this song".
  A countdown shows the time left and lets you pause or resume the timer, add
  5 minutes, cancel, or turn the 10-second fade-out on or off. A small dot on
  the button marks an active timer. The fade-out choice is saved.
- The bookmark `GlassIconButton` opens the bookmark sheet (see Listening
  stats, Recaps and bookmarks).
- Playback speed sheet (from the speed button): presets, a fine-tune slider
  and a typed value from 0.25x to 3x in 0.05 steps, with a "This song only"
  switch. A-B repeat sheet (from the loop button): set A, set B (at least
  half a second after A), move or clear the marks, and the live position.
  Equaliser sheet (from the equaliser button): on/off, the phone's presets
  plus Custom, one slider per band and Reset to flat. Output sheet (from the
  output button): Automatic or a connected output (phone speaker, wired, USB,
  Bluetooth, hearing aid) with a link to the system output switcher.

**Gestures and look**
- Song row tap action (Settings → Appearance → Gestures): Play now, Play
  next, Add to queue, or Ask (a small dialog with those choices).
- Swipe a song row left to add it to the queue or right to play it next; both
  swipes can be turned off.
- Swipe the mini-player left or right to go to the next or previous song.
- Haptics on main controls (on by default), double-tap seek, predictive back
  and tap the background to close the player are switches in Gestures.
- Layout (Settings → Appearance → Layout): navigation layout (Auto, Bottom
  bar, Rail, Sidebar), compact mode, interface scale (Small, Default, Large,
  Larger), navigation bar corner radius (Square, Small, Medium, Large, with a
  live preview), smooth corners, scrollbar on the Settings list, and system
  font.

**Queue**
- A modal bottom sheet, opened from the queue button in Now Playing. Plain
  Material controls only: no glass inside a bottom sheet. It shows the song
  count and which song is playing. Tap a song to jump to it (the sheet then
  closes), remove it with the close button on the row, or clear the whole
  queue with the clear button in the sheet header. The playing track is marked
  in the primary color.
- Queue history (in Settings): with the switch on, the songs played before the
  current one show above the queue under "Played". Tap one to play it again
  (the sheet then closes), or clear the history. The list keeps the newest 50
  songs, skips an immediate repeat and drops a song when it is removed from
  the queue.

**Lyrics**
- Its own screen over the blurred album art. Lyrics come from three sources,
  in this order: text imported or edited on the phone (saved per song in the
  app settings), lyrics embedded in the audio file's tags: ID3v2 USLT / TXXX
  (MP3), Vorbis comments (FLAC) and the `©lyr` atom (MP4 / M4A), then the
  `.lrc` or `.ttml` file matched from the chosen lyrics folder. Server lyrics
  and online lookups stay off and nothing leaves the phone.
- Lyrics files (Settings → Library → Lyrics files): choose the folder that
  holds your `.lrc` and `.ttml` files with the system folder picker (Android
  only lets apps read those files that way), turn automatic scanning on or
  off (on by default) and scan now or when the library loads. Files are
  matched to songs by name (`Title.lrc`, `Artist - Title.ttml`,
  `Title - Artist.lrc`, with or without a leading track number, ignoring case
  and punctuation). Matches stay in memory for the session.
- Word timing: TTML files (word-by-word `<span>` timings, `ttm:agent` duet
  singers, `ttm:role="x-bg"` background vocals, clock and offset time values)
  and enhanced LRC (`<mm:ss.xx>` tags inside a line). Timed lines follow
  playback: the active line stands out (bold, glow or a theme-colour tint),
  words fill in as they are sung with an optional glow, duet lines sit on the
  left and right, background vocals show smaller and dimmer, and lines far
  from the active line blur out. The list scrolls to the active line and
  tapping a line seeks to it. Plain lyrics show as left-aligned text.
- Display settings (Settings → Appearance → Lyrics): font size (Small,
  Medium, Large, Extra large), highlight style (Bold, Glow, Accent), switches
  for word-by-word highlight, word glow, duet layout, background vocals,
  animated blur and immersive mode, and the auto-hide delay (Never, 3 s, 5 s,
  10 s). In immersive mode the controls and the title hide while a song plays
  after the delay; tap the lyrics to show them again. All choices are saved.
- The top bar has the edit and share buttons. Edit opens a tonal bottom
  sheet (glass stays on the top bar): import a local `.lrc`, `.ttml`
  or text file, edit the text and timings by hand, shift every time with the
  sync offset buttons (plus and minus, 0.5 s and 0.1 s steps), search inside
  the lyrics and tap a match to seek to it, copy the text, reset the imported
  lyrics (the tag or folder lyrics come back) and save. Saved text is the
  song's imported lyrics on this phone. The share button opens the share card
  sheet with a lyrics image (up to 6 lines around the active line for timed
  lyrics).
- When a song has no lyrics, the screen offers "Import lyrics file" (system
  file picker, saved as the song's imported lyrics) and "Search lyrics
  folder" (rescans the chosen folder), with a note that online lookups stay
  off.

**Artwork, palette and themes**
- Artwork sources, all local: the picture embedded in the audio file, folder
  cover files (cover, folder, front, album or artwork with .jpg, .jpeg, .png
  or .webp in an album folder) and local artist images (files named after the
  artist, for example Artist.jpg). Embedded covers are tried first, then
  folder covers, then artist images; each source has a switch in Settings →
  Library → Artwork. Folder covers and artist images come from a SAF folder
  chosen with the system folder picker (no storage permission, nothing is
  downloaded): Android does not let the app read those images from storage
  directly. The Artwork card also has Low-RAM artwork (decode covers at half
  size) and Scan now.
- Covers decode at a bounded size (512 px for list and player art, 320 px for
  the blurred backdrop), stay in a 24 MB memory cache and in the disk cache in
  `cacheDir/art_cache`. The album-art cache limit (100 MB, 250 MB, 500 MB or
  1 GB) in Settings → Library → Album-art cache caps that folder; the oldest
  covers are trimmed when it is full, and Clear cache empties both the disk
  and memory caches. Coil is no longer used; the loader is plain Android
  bitmap code. The notification and lock screen use the same sources at
  512 px.
- Palette extraction (`artwork/PaletteLogic.kt`): five colours (dominant,
  vibrant, muted, light and dark) are pulled from the cover with a
  deterministic bucket-and-score pass. Palette accuracy (Standard or High)
  chooses 4 or 5 bits per channel and how many pixels are sampled; changing
  it clears the cached palettes. Each song's palette is saved in the
  art-theme cache, newest first, up to 200 entries, keyed by its URI and file
  change time.
- Theme card (Settings → Appearance → Theme): theme mode (System, Light,
  Dark), Dynamic colour (wallpaper colours), AMOLED true black (pure black
  backgrounds and near-black containers in the dark theme), six theme presets
  (Default, Ocean, Forest, Sunset, Berry, Mono), the seed colour swatches,
  palette style (Calm, Expressive, Vibrant, Mono), "Use cover art colours in
  the app" (the app theme follows the current song's cover) and palette
  accuracy.
- Now Playing card (Settings → Appearance → Now Playing): background (Blurred
  cover, Cover colours, Theme gradient), Global Now Playing theme (use the
  app theme instead of the song's cover colours), Blur effects (master
  switch), Blur on player open (ease the blur in) and Blur behind navigation
  (a stronger blurred band behind the navigation bar). The Lyrics screen uses
  the same backdrop, so these choices apply there too.
- One launcher icon for the whole app: a deep jade field with ambient light
  pools and a frosted glass pearl carrying a play mark, a soft halo and a
  sparkle. It is an adaptive vector icon with a monochrome layer for themed
  icons. The app has no icon picker; the launcher icon is not changed from
  Settings.
- Type: Allo (https://allo.joshpuckett.me), bundled as one variable font. Its
  optical size follows each type step, roundness softens from headings to
  labels and four pinned weights avoid fake bold. The System font switch in
  Settings → Appearance → Layout falls back to the platform font.

**Home-screen widgets**
- Five Glance widgets for the home screen, added from Settings → Appearance →
  Widgets or from the launcher's widget list:
  - Bar (4 × 1): cover art, song, progress line, play/pause and next.
  - Controls (4 × 2): cover art, song, progress with times, shuffle,
    previous, play/pause, next and repeat.
  - Grid (2 × 2): cover art and song with progress, previous, play/pause and
    next.
  - Pill (2 × 1 or 4 × 1): a slim pill; the narrow size shows cover art, song
    and play/pause, and the wide size adds previous and next.
  - Live lyrics (4 × 2): the current synced lyric line, the next line under
    it, the song title and artist, and play/pause. Plain lyrics and songs
    without lyrics show a short note.
- Every widget follows the current song's cover palette by default and uses
  the app's theme colours when Follow cover palette is off or the song has no
  palette. Widget backgrounds, buttons, progress lines and lyrics stay dark
  and readable.
- Widget buttons map to the same `PlaybackService` and media session as the
  app, notification and lock screen. Play/pause, next, previous, shuffle and
  repeat stay in step with the app. With no queue in the service, Play starts
  the saved last queue. Shuffle follows the saved scope, rules and original
  order; repeat cycles Off → All → One → Off and is saved.
- Widgets draw from a saved local snapshot, local cover art and local lyrics
  (`LyricsSource`: imported or edited text, tags, then lyrics folder). They
  show the last song after the app or service stops, and a 250 ms ticker moves
  the live lyric lines while music plays. No network code is used.
- Settings → Appearance → Widgets has Follow cover palette, Show next line
  (the live lyrics widget shows the next synced line under the current one)
  and an Add button for each widget. Choices are saved and redraw all widgets
  at once. When the launcher does not support pin requests, the card shows a
  note on adding widgets from the launcher instead.

**Playback**
- media3 ExoPlayer inside a media3 `MediaSessionService`, so music keeps
  playing when the app goes to the background or the screen is off.
- Gapless playback: the queue is one ExoPlayer playlist, so consecutive songs
  play back to back without a pause between them.
- Crossfade: each song can fade into the next one instead of a hard change.
  Settings has the switch, the length (1 to 12 seconds) and the curve (Linear,
  Equal power, Smooth; default Equal power). A second audio deck preloads the
  next song and takes over when the fade starts, while the outgoing song fades
  out and is parked. A fade starts no earlier than the middle of the outgoing
  song and fades in no longer than half of the incoming song, so short tracks
  still play; repeat-one loops and songs with unknown lengths play without one.
- Smart crossfade: a switch in Settings. When both songs carry a matching BPM
  tag (ID3 `TBPM`, Vorbis `BPM` or MP4 `tmpo`; half and double time count as a
  match), the fade becomes whole bars of the outgoing song's tempo, up to the
  chosen length, with the smooth curve. Songs without a tempo tag, or with
  tempos that clash, keep the normal fade.
- Skip silence (in Settings): jumps over silent parts of a song with
  ExoPlayer's skip silence support.
- A-B repeat: loops a part of the current song between A and B from Now
  Playing. It runs in the service, so it keeps looping with the screen off;
  crossfades pause while it is on, seeking still works, and a new song clears
  the marks.
- Playback speed: the default speed (0.25x to 3x in 0.05 steps) is saved, and
  a speed picked with "This song only" applies to that song for the session.
- Auto-play on skip (on by default, in Settings): pressing next or previous
  while paused starts playback, from the app, the notification, the lock
  screen or headphones. With it off, the new song stays paused.
- Previous button (in Settings): Restart track restarts the current song
  after the first three seconds and goes back on a second press; Previous
  track always goes back. It applies everywhere.
- Shuffle 2.0 (Settings → Playback → Shuffle): shuffle scope is Current queue
  (mix the songs queued after the current one) or Whole library (keep the
  playing song, then put the whole library after it, shuffled). Shuffle rules
  can favor liked songs (liked songs come earlier and more often) and spread
  out artists (no two songs by the same artist back to back when an order
  allows it). Scope and rules apply the next time shuffle is turned on. While
  shuffle is on, Play all, a song tap and Shuffle all use the rules and keep
  the chosen song first.
- Persistent shuffle (on by default, in Settings → Playback → Shuffle): the
  shuffle on/off state and the original queue order are saved, so they survive
  an app restart and a service restart. Turning shuffle off restores the
  original queue order, with any library songs added by the Whole library
  scope at the end. With Persistent shuffle off, the next start begins with
  shuffle off. Liked songs (the hearts) are saved too.
- Song pair transitions: in Settings pick a first song and the song that
  follows it, then choose a length and curve or "No crossfade". A pair rule
  applies only when the first song ends by itself and the second one follows,
  and it overrides the default: it can force a crossfade while crossfade is
  off, or play that pair gaplessly while it is on. Rules can be edited, deleted
  and added from Settings.
- A media notification with play/pause, previous and next, and lock screen
  controls. They stay in sync with the in-app controls, which use a
  `MediaController` to the same session.
- The notification and the lock screen show the cover art from the same
  sources as the app (embedded picture, folder cover, local artist image), or
  a plain icon when the song has none.
- Play/pause fade: the volume ramps in on play and out on pause over 100 ms,
  250 ms, 500 ms or 1 s (or Off), chosen in Settings. It applies to the app,
  the notification, the lock screen and headset buttons, and Pause answers at
  once.
- ReplayGain (Settings → Playback → Loudness): Off, Track or Album mode
  sets each song's volume from its loudness. Gain, album gain and peak are
  read from the file's tags (ID3 TXXX, Vorbis comments, MP4 freeform atoms)
  while the library loads. The pre-amp adds -12 to +12 dB in 0.5 dB steps,
  and Prevent clipping (on by default) lowers the gain when a song's peak
  would pass full scale. The gain is applied inside each deck's audio sink,
  so quiet songs can be made louder as well as loud ones quieter, and it
  works together with the crossfade, play/pause fade and sleep fade.
- Local loudness analysis: for songs without ReplayGain tags, EBU R128
  integrated loudness is measured on the phone (no FFmpeg, no network).
  Settings → Playback → Loudness has "Analyze songs now" with a progress bar
  and Stop, and "Analyze while charging" (on by default) measures missing
  songs in the background while the phone charges and stops on unplug.
  Results are saved with the song and the file's size and change time, are
  reused after a restart, and are measured again when the file changed.
- Equaliser: the platform equaliser (bands, band range and presets from the
  device) runs in `PlaybackService` on both decks' audio sessions, so it
  survives crossfades and keeps working with the app closed. On/off, preset
  and band levels are saved; Reset puts every band at 0 dB. A phone without a
  system equaliser shows an explanation. Controls are in Settings → Playback
  tools → Equaliser and in the Now Playing equaliser sheet. A playlist can
  carry its own equaliser: while that playlist plays, the effects follow the
  playlist's switch, preset and bands instead of the app equaliser, and the
  controls name the playlist whose equaliser is active. Changing any
  equaliser control while a playlist equaliser is active takes its values
  over as the app equaliser first, and playing from anywhere else returns to
  the app equaliser. The playlist equaliser is on the playlist's own screen.
- Audio output picker: the output button in Now Playing opens a "Play on"
  sheet listing Automatic and the connected outputs (phone speaker, wired
  headphones, USB audio, Bluetooth, hearing aids), marks the one in use and
  sends playback to a chosen output through the preferred audio device of
  both decks. Picking Automatic, picking the phone's own route, or losing the
  chosen device hands routing back to Android. Android decides the final
  route, so the sheet says so and links to the system output switcher.
- Rhythm haptics (Settings → Playback tools → Device): Android's haptic
  generator follows the music on phones that support haptic audio; on other
  phones the switch is disabled and says so.
- Keep screen awake (Settings → Playback tools → Device): keeps the screen on
  while music plays.
- Headset resume (on by default, in Settings → Playback tools → Device): when
  playback pauses because headphones or a Bluetooth device went away,
  connecting a headset again within 5 minutes plays on. Pressing play or pause
  yourself clears it.
- Bluetooth auto-play (Settings → Playback tools → Device): when Bluetooth
  headphones, a speaker or a car stereo connect while nothing is playing,
  start the last queue, shuffle the library with the saved shuffle rules,
  play a chosen playlist (with its own equaliser), or do nothing. Pick the
  playlist in the Device card's Playlist row.
- Last queue restore: the queue, current song, position, shuffle (with the
  original order), repeat and circular queue are saved while you play. The
  system media resume card and the headset Play button bring the queue back
  through Media3 playback resumption, and the Last queue tile and Bluetooth
  auto-play use the same saved queue.
- Quick Settings tiles: Play music (active while music plays; toggles
  play/pause and plays the saved last queue when nothing is queued), Shuffle
  all, Last queue and Sleep timer (starts 30 minutes, tap again to cancel).
- Battery optimisation: Settings → Playback tools → Device shows when Android
  may limit background playback and opens the system battery optimisation
  prompt or list.
- Circular queue (in Settings): with repeat off, the queue wraps from the last
  song back to the first. Next on the last song goes to the first and Previous
  on the first song goes to the last; the repeat button keeps showing Off.
- Sleep timer runs inside `PlaybackService`, so it keeps counting with the
  app closed and the screen off. When a countdown ends, the music fades out
  for 10 seconds (if fade-out is on) and pauses; cancelling during the fade
  restores the volume. An end-of-track timer pauses at the end of the current
  song and leaves the queue parked at the start of the next track.
- Audio focus: the crossfade player handles focus for both audio decks: play
  asks for focus, a call pauses and resumes when it ends, another app's short
  sound ducks the volume, and unplugging headphones pauses.
- Closing the app from recents keeps playing while music is on; when paused,
  the service stops.

**Setup, info and languages**
- Splash screen: the Nacre backdrop with the Pearl mark on a deep ink tile,
  the name, tagline and three loading dots. It stays up for at least 650 ms
  and until the playback service connects. The launch theme uses the same deep
  ink splash background (`#0C1613`) and animated icon.
- First-run setup wizard (Nacre backdrop with tonal cards, five steps):
  Welcome, Language, Look
  (System / Light / Dark theme chips), Music (Allow music access and Allow
  notifications with runtime permission prompts and a tick when granted) and
  Ready, with a step counter, progress bar, Back, Next, Skip and Finish. The
  current page is saved, so a language change (which recreates the activity)
  resumes on the same page. Finish and Skip mark setup done. A fresh install
  sees the wizard; an existing install without a saved flag counts as set up,
  so an upgrade from 1.0 goes straight to the app. The wizard can be opened
  again from Settings → About → Open setup wizard, and system Back from a
  panel or the wizard returns to Settings.
- Version 1.1 (version code 2). After an upgrade, What's New opens once with
  the translated highlights of the installed version, Done and a Full
  changelog button; closing it notes the version so it does not open again.
- Settings → About → About card: app name, version (from the package),
  tagline, credit, licence note, and buttons for What's New, Changelog,
  Open-source licences, Device capabilities and Open setup wizard.
- Changelog panel: releases 1.1 (2026-12-24) and 1.0 (2026-12-23) with
  translated bullet lists. `releaseFor` matches exact versions, a `v` prefix
  and build suffixes such as `-beta` or `+debug`.
- Open-source licences panel: Nacre and Material Glass (MIT), Material
  Kolor, Jetpack Compose / Media3 / Glance / AndroidX, Lucide, Generative Icons and
  Allo, and Kotlin (Apache 2.0, MIT or SIL OFL as listed), each with its
  copyright line,
  plus a note that the full texts are in LICENSE and NOTICE.
- Device capabilities panel, read from the phone with no network: device and
  Android version, connected media audio outputs, output sample rate, frames
  per buffer, low-latency audio, rhythm haptics, system equaliser, common
  decoder formats (MP3, AAC, FLAC, Opus, Vorbis, WAV, ALAC), audio decoder
  count, battery optimisation state, total memory and free/total storage.
- Report a bug card in Settings → About: opens the Bug report panel with
  What happened?, Steps to reproduce (optional) and the local details that go
  into the report (app version, device, Android, theme, layout, screen size
  and font scale, library size). Copy report puts the plain text on the
  clipboard; Share report opens the Android share sheet. Nothing is sent
  automatically, no song names or file paths are included, and the app still
  has no network permission.
- Experimental card in Settings → Playback tools: High-detail waveform (96 bars
  on the Waveform seek bar instead of 48; clearing the decoded cache) and
  Performance recorder (off by default). The recorder keeps in-memory timings
  for app start, library load, artwork load and cover palette load, and
  counters for artwork loaded, palettes computed, palette cache hits and
  library loads. Its panel refreshes live, shows run counts with correct plural
  forms, average / longest / last times, Reset and Copy report (plain text to
  the clipboard). Nothing leaves the phone.
- Languages: System default, English and 15 translated languages — Arabic
  (right-to-left), Chinese Simplified, Czech, French, German, Indonesian,
  Italian, Korean, Norwegian Bokmål, Portuguese (Brazil), Russian, Slovak,
  Spanish, Turkish and Vietnamese. The picker is in Settings → Appearance →
  Language and in the setup wizard; `res/xml/locales_config.xml` and
  `android:localeConfig` expose the same 16 tags to Android. Plural rules
  follow CLDR for `plural_runs` and `plural_audio_outputs`. Segment 17 screens,
  Settings section headings and card titles are translated in all 15 locales;
  older screens outside Segment 17 still use English text.
- Still fully offline: no network code, no accounts, and no `INTERNET` or
  `ACCESS_NETWORK_STATE` permission. Server lyrics and LRCLIB stay off.

**Backup and restore**
- Settings → About → Backup and restore card (flat tonal card; English text
  like the other older Settings cards). An optional passphrase field sits
  above Export backup and Import backup. Export opens the system file picker
  (`CreateDocument`) with a suggested name
  `nacre-backup-YYYYMMDD-HHmmss.json`; Import opens the system file
  picker (`OpenDocument`). No network code is used and nothing leaves the
  phone except the file the listener picks.
- Plain backups are indented, readable JSON with format marker
  `nacre-backup`, version 1 and the groups `preferences`, `playlists`,
  `favourites`, `bookmarks`, `lyrics`, `transitions` and `stats`. Preferences
  hold the main settings by value type (strings, ints, longs, floats,
  booleans), the look / gesture / layout settings, experimental settings,
  widget look settings and the app language. Caches (`art_palette_cache`,
  `analysed_loudness`), playback session state (`last_queue`,
  `shuffle_enabled`, `shuffle_original_order`) and the data groups with their
  own sections are left out of the preference buckets. Playlists and smart
  playlists, bookmarks, imported and edited lyrics, custom song-pair
  transitions and listening stats are saved in their existing text codecs.
- Favourites (liked songs) are saved as title, artist, album and the original
  track id. On restore, every favourite with a title and artist is matched to
  the current library by title, artist and album, ignoring case and extra
  spaces; every local song with that triple is liked, duplicates included.
  Favourites without a title or artist, and favourites not found in the
  library, are skipped and counted in the Favourites warnings. The matched
  likes replace the old ones.
- Passphrase-protected backups encrypt the plain backup JSON with AES-256-GCM
  (128-bit tag) under a 256-bit key derived with PBKDF2-HMAC-SHA256 (120,000
  iterations) and a fresh random 16-byte salt and 12-byte IV. The file is JSON
  with format marker `nacre-backup-protected`, version 1, the cipher
  and KDF names, iteration count and Base64 salt, IV and ciphertext. A wrong
  passphrase and damaged data both fail the GCM check. A lost passphrase
  cannot be recovered. An empty passphrase writes a plain backup; a plain
  backup ignores any typed passphrase.
- Validation checks the JSON, format marker, version 1, encrypted envelope
  fields and required sections, with clear errors for a bad format, another
  app's file, an unsupported version, a missing passphrase and a wrong
  passphrase or damaged file. Import first shows a preview dialog with what
  will be restored and grouped warnings by category (Preferences, Playlists,
  Favourites, Bookmarks, Lyrics, Transitions, Stats): skipped preference
  values, invalid playlist / bookmark / lyric / transition / stat records,
  duplicate playlists, invalid favourite entries, likes without a title or
  artist, unmatched likes, and songs not in the library for playlists,
  bookmarks, lyrics, transitions and stats. Nothing changes until Restore is
  tapped; Cancel closes the preview.
- Restore replaces the saved preferences, likes, playlists, bookmarks,
  imported lyrics, transitions and stats, reloads the stores, saves a history
  entry and applies the backup language last through Android's per-app locale
  manager (which can recreate the activity). Restore history is kept in the
  `nacre_backup` preferences file as JSON, newest first, at most 20
  entries: time, file name, plain or protected, restore counts per group and
  skipped or missing item count. The card lists the history with Clear
  history.
- Still fully offline for backups: no network code, no accounts and no
  `INTERNET` permission.

**Settings**
- Organised into sections, each with a heading and one or more cards:
  Appearance (Theme, Language, Now Playing, Now Playing look, Now Playing
  buttons, Mini-player, Gestures, Layout, App icon, App shell, Home, Your Mix,
  Share cards, Lyrics, Widgets), Playback (Playback, Crossfade, Shuffle, Keep
  playing, Loudness, Playlists), Library (Library filters, Artist parsing,
  Duplicates, Lyrics files, Artwork, Album-art cache, Metadata editor,
  Listening stats, Audio bookmarks, Mixes), Playback tools (Playback tools,
  Device, Equaliser, Experimental) and About (About, with buttons and panels
  for What's New, Changelog, Open-source licences, Device capabilities and the
  setup wizard; Report a bug; and Backup and restore, with export, import,
  preview warnings and restore history). New settings go into the section they
  belong to.
- Appearance: the Theme card has theme mode (System, Light, Dark), Dynamic
  colour, AMOLED true black, theme presets (Nacre, Ocean, Forest, Sunset,
  Berry, Mono), the seed color picker (the Material Glass seed list, plus the
  wallpaper's dynamic colors), the palette style picker (Calm, Expressive,
  Vibrant, Mono), Use cover art colours in the app and palette accuracy
  (Standard, High). The default preset is Nacre, seeded with Nacre jade
  (#2F6B58). The Now Playing card holds the
  background style (Blurred cover, Cover colours, Theme gradient), Global Now
  Playing theme, Blur effects (master switch), Blur on player open and Blur
  behind navigation. The App shell card holds the bottom tabs in order
  (up/down buttons, show/hide switches), the default tab chips and the
  Sidebar shortcuts switch. The Home card has a switch per Home card (Jump
  back in, Continue listening, Smart Mix, Daily Mix, Your Mix, Listening
  stats, Recently played, Recently added). The Your Mix card holds the
  collage shape style, motion, spacing and auto-rotate; the Share cards card
  holds the default style and size; the Lyrics card holds the font size,
  highlight style, word-by-word highlight and glow, duet layout, background
  vocals, animated blur, immersive mode and the auto-hide delay. The Widgets
  card holds Follow cover palette, Show next line and Add buttons for the five
  home-screen widgets (Bar, Controls, Grid, Pill, Live lyrics), with a note
  when the launcher cannot pin widgets. The Now Playing look card holds the
  album carousel, seek bar style (Wavy, Waveform, Flat), play/pause shape
  (Circle, Squircle, Pill) and spin switches; the Now Playing buttons card
  reorders the action buttons (up/down) and shows or
  hides each one; the Mini-player card holds the progress style (Line, Wave,
  Segmented, Dots), compact size and swipe switches; the Gestures card holds
  haptics, the song tap action, row swipes, mini-player swipe, background tap
  to close and double-tap seek; the Layout card holds the navigation layout,
  compact mode, interface scale, navigation bar corner radius, smooth corners,
  scrollbar and system font. Choices are saved.
- Material 3 Expressive via Material Kolor, animated color roles.
- Language: System default, English and 15 translated languages (Arabic,
  Chinese Simplified, Czech, French, German, Indonesian, Italian, Korean,
  Norwegian Bokmål, Portuguese Brazil, Russian, Slovak, Spanish, Turkish and
  Vietnamese) in a radio list, with Arabic right-to-left. Choosing a language
  saves the tag and applies it with Android's per-app locale manager, which
  recreates the activity; Settings stays open. Segment 17 screens, Settings
  headings and card titles are translated; older screen text stays English.
- Playback: play/pause fade length, circular queue switch and playback notes;
  Crossfade: switch, length, curve, smart crossfade and song-pair transitions;
  Shuffle: scope, Favor liked songs, Spread out artists and Persistent
  shuffle; Keep playing: the switch and notes on how it picks songs; Loudness:
  ReplayGain mode, pre-amp, Prevent clipping, Analyze while
  charging, analysis progress and "Analyze songs now"; Playlists: Sync M3U8
  files (keep an M3U8 copy of every playlist in Download/Nacre and
  update it when a playlist changes) and a note that each playlist's
  equaliser and cover colour are on its own screen.
- Library: Library filters (minimum song length, minimum songs per album and
  per artist, with how many songs are hidden); Artist parsing (Split artist
  names, Featured artists from titles, Group albums by album artist);
  Duplicates (how many duplicate groups were found and Find duplicates);
  Lyrics files (automatic scan switch for `.lrc` and `.ttml` files, folder
  picker, Scan now and status); Artwork (Embedded cover, Folder cover files,
  Local artist images, Low-RAM artwork, artwork folder picker, Scan now and
  status); Album-art cache (100 MB / 250 MB / 500 MB / 1 GB limit, used space
  and Clear cache; the disk cache in `cacheDir/art_cache` follows the limit
  and trims the oldest covers);
  Metadata editor (Edit a song); Listening stats (Record listening stats
  switch, counted plays and songs, Clear listening stats); Audio bookmarks
  (bookmark count, Delete all bookmarks); Mixes (the excluded songs and
  albums with Restore, Clear exclusions and how to exclude). Choices are
  saved.
- Playback tools: skip silence, the Previous button choice, auto-play on skip
  and queue history; Device: keep screen awake, rhythm haptics, headset
  resume, Bluetooth auto-play and the battery optimisation prompt; Equaliser:
  on/off, presets, band sliders and Reset to flat; Experimental: High-detail
  waveform (96 seek-bar bars instead of 48) and Performance recorder (off by
  default; local timings and counters in memory only, with a panel for Reset
  and Copy report). Choices are saved.

## All 7 glass components

| Component | Where it is used |
|---|---|
| `GlassMediaControls` | Now Playing: play/pause, previous, next |
| `GlassSplitButton` | Library Songs, albums, artists, genres, folders, Liked, playlists and smart playlists: "Play all" with a shuffle toggle side; Home: "Play Smart Mix" with a shuffle side; Recaps: "Play replay mix" with a shuffle side; Daily Mix: "Play Daily Mix"; Your Mix: "Play Your Mix" |
| `GlassButtonGroup` | Now Playing: shuffle and repeat toggles (when both are shown) |
| `GlassIconButton` | Tab headers and detail bars: shortcuts sidebar, settings; detail folder: hide folder; playlist detail: playlist equaliser; mini-player: play/pause, next; Now Playing: shuffle, repeat, lyrics, bookmarks, sleep timer, playback speed, A-B repeat, equaliser, audio output (order and visibility are settings) |
| `GlassFloatingToolbar` | Bottom tab bar (Home / Search / Library, with `GlassToolbarItem`s); top bars: Now Playing (back, title, queue), Lyrics (back, title, edit, share), Settings, Listening stats, Recap, Daily Mix, Your Mix |
| `GlassFabMenu` | Library → Songs: sort options (Title, Artist, Recently added) |
| `GlassRadialMenu` | Library → Songs: long-press a song (Play next, Add to queue, Share, Details) |

The design rules stay as Material Glass wrote them: glass only on fixed,
floating controls and never on scrolling list content, one press formula
(`PressShape`), merging only while traveling, the wavy Material indicator for
progress. See [docs/appearance.md](docs/appearance.md) and
[docs/motion.md](docs/motion.md).

## Roadmap

Nacre is built in 18 segments, described in [docs/roadmap.md](docs/roadmap.md).
Segments 1 (gapless playback, play/pause fade and circular queue), 2 (crossfade
and song-pair transitions), 3 (tempo-matched smart crossfade) and 4 (playback
tools: skip silence, A-B repeat, playback speed, Previous button, auto-play on
skip and queue history), 5 (Shuffle 2.0: scope, rules, liked songs and
persistent shuffle; categorised Settings; the queue as a bottom sheet) and
6 (loudness: ReplayGain from tags, local EBU R128 analysis and the equaliser
in the service with a Now Playing shortcut), 7 (system integration: audio
outputs, rhythm haptics, Quick Settings tiles, Bluetooth auto-play, headset
resume and last queue restore), 8 (app shell: Home / Search / Library tabs
with a persistent mini-player, library sections, folder browsing, global
search, and tab hide/reorder with sidebar shortcuts), 9 (playlists, smart
playlists, M3U/M3U8 sync and import, Exportify CSV and pasted list import,
collage covers and per-playlist equaliser), 10 (library tools: filters,
artist parsing, duplicate finder, album-art cache limit, `.lrc` folder
scanning and the metadata editor), 11 (Home cards, audio bookmarks, local
listening stats, monthly and yearly Recaps, the floating glass tab bar and the
UI layout and motion pass), 12 (Daily Mix, Your Mix collage with shape
styles and motion, Keep playing, Start radio, the Why this song panel, share
cards and their settings), 13 (lyrics: `.lrc` and word-timed TTML files,
import and the lyrics editor with sync offset and search, and the lyrics
display settings), 14 (artwork sources, cover-art palette extraction and
themes, Now Playing backgrounds and blur switches), 15 (Now Playing carousel, chips and file info, seek bar
styles, configurable buttons and play/pause halo; mini-player styles and
swipe; navigation rail, sidebar and split layouts; gestures; and the new
Appearance cards), 16 (five offline home-screen Glance widgets: Bar,
Controls, Grid, Pill and Live lyrics; cover-palette colours, live synced lyric
lines, widget controls through `PlaybackService`, and the Appearance Widgets
card), 17 (onboarding: splash screen, five-step setup wizard, What's New,
About, changelog, open-source licences, device capabilities, experimental
settings, local performance recorder, and 15 languages with an in-app picker
and CLDR plural forms) and 18 (plain or passphrase-protected backup files for
preferences, playlists, favourites, bookmarks, imported lyrics, custom
transitions and listening stats, with validation, grouped warnings, restore
history and likes matched by title, artist and album) are done; each segment
started only after the one before it had a green CI run.

## Project layout

```
app/src/main/java/
  app/nacre/player/               the app: MainActivity, artwork/, backup/, bookmarks/, data/, i18n/,
                                  info/, library/, lyrics/, mixes/, onboarding/, playback/, player/,
                                  playlist/, settings/, share/, shell/, stats/, ui/, ux/, widget/
  dev/supergooey/materialglass/   from Material Glass, unchanged packages:
    glass/                        the rendering engine: GlassScope, Modifier.glass, AGSL shader
    components/                   the 7 glass components, PressShape, PressSpring
    ui/theme/                     MaterialGlassTheme, ThemeSettings, seeds, type
```

The glass engine and components keep their original package names so they stay
  close to the source. Nacre changes:

- `GlassMediaControls` side icons are previous / next instead of replay-10 /
  forward-10.
- The two `R` references point at the new app's namespace.
- `ui/theme/Theme.kt`: the default seed is Nacre jade, the default mode is
  System, Nacre's soft-square shapes are wired in and the theme state is
  shared by the app's screens.
- `ui/theme/Type.kt`: Nacre's M3 type scale in Allo, the app's variable font
  (`res/font/allo_variable.ttf`). Each step pins its optical size, roundness
  and weight; the System font switch uses the platform font instead. Material
  Glass's bundled Google Sans Flex / IBM Plex Mono files are left out.
- `ui/icons/GenIcons.kt`: most in-app, widget, tile and notification icons
  come from Generative Icons (generativeicons.com) on one 32 px grid with
  one stroke weight; the rest poses are compiled to vectors.
- `ui/icons/Lucide.kt`: the Now Playing screen (and the dock and transport it
  shares with Lyrics) uses Lucide icons (lucide.dev) on one 24 px grid.
- `ui/NacreAnim.kt`: the motion tokens (durations, curves and springs) every
  screen shares; reduced motion turns each token into an instant change.
- The launcher icon is one adaptive vector icon with a monochrome layer.
  `gradlew` is a small readable launcher that downloads Gradle 9.5.0 on first
  use and caches it under `~/.gradle`.

## Build and test

Requires JDK 17+ (CI uses 21), `curl` or `wget` and `unzip` on the first run
(for Gradle), and the Android SDK with platform 37.1 and build tools 37.0.0.
`minSdk` is 34 (Android 14+), `compileSdk` is 37.1. The first `./gradlew` run
downloads Gradle 9.5.0 into `~/.gradle`.

```sh
# unit tests for time formatting, library sort/filter, queue logic, playback fades, crossfade
# curves and pair rules, smart crossfade and BPM tag reading, playback tools (Previous button,
# auto-play on skip, speed, A-B repeat, queue history), shuffle 2.0 (scope, rules, liked weight,
# saved ids), loudness (ReplayGain tags and gain, EBU R128 meter, analysis storage, gain
# processor), equaliser logic, system integration (audio outputs, headset resume, Bluetooth auto-
# play, rhythm haptics, tiles, last queue snapshot), lyrics parsing, tag reading, TTML word
# timing, enhanced LRC, the lyrics editor (timing shifts, search, imported text round trip) and
# lyrics display settings, sleep timer logic, and the app shell, library sections and search
# (album, artist and genre grouping, track order, folder tree and hidden folders, search hits,
# filters and history, tabs, default tab and saved tab order), and playlists (playlist edits and
# saved text, smart rules and sorting, M3U/M3U8 reading and writing, Exportify CSV, pasted lists,
# import matching and review), library tools and the metadata editor (filters, duplicate groups,
# artist parsing, `.lrc` and `.ttml` matching, cleanup suggestions, tag editing for MP3, FLAC and
# M4A), and listening stats, bookmarks and Home cards (outcomes, Continue listening, Smart Mix,
# top lists, Recaps, saved text, bookmark rules), and mixes, radio, Keep playing, collage settings
# and share cards (exclusions, mix scores and Daily Mix / Your Mix, similar songs and Keep
# playing, radio seeds, pools, queues and next batches, Why this song reasons, collage shapes,
# motion, spacing, pages and auto-rotate, share card styles, sizes, lyric lines, receipts, file
# names and share text), and artwork, palettes, themes and icons (palette extraction, accuracy,
# art-theme cache text and trimming, gradients, cover file matching, artwork source order and
# switches, artwork and Now Playing settings round trips, theme modes, presets and
# cache pruning). Segment 15 tests cover settings encode/decode and sanitising, action order and
# hidden buttons, album carousel grouping and pages, chip labels, file info labels, waveform
# builder and 16-bit PCM decoding, swipe thresholds, double-tap seek, navigation layouts, sidebar
# width, smooth corners, segmented progress and interface scales. Segment 16 tests cover
# widget kinds, widget settings and snapshot encode/decode, widget colours from the cover
# palette, live lyric lines and pill width. Segment 17 tests cover the language catalog and tag
# matching, CLDR plural categories and counts for all languages, onboarding state, setup and
# What's New transitions, splash timing, changelog release matching, licences, byte and sample-rate
# formatters, decoder format order, experimental settings, the performance recorder, and every
# locale strings file (strings, placeholders, changelog arrays, plural categories), locales_config
# and the manifest (localeConfig present, no INTERNET permission). Segment 18 tests cover the JSON
# reader and writer, plain and passphrase-protected backup round trips, AES-256-GCM payload
# encryption and bad envelopes, invalid files and versions, likes matched by title / artist /
# album, building favourites from liked ids, missing-song and skipped-record warnings for every
# group, grouped warning order, preference buckets and excluded keys, restore history and the
# restore counts summary.
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug         # debug APK at app/build/outputs/apk/debug/app-debug.apk
```

Install on a connected phone:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

CI (`.github/workflows/build.yml`) runs on every push and on manual dispatch.
It runs the unit tests, builds the debug APK, and uploads it as the
`nacre-apk` artifact.

### Optional release signing

Without secrets, release builds are signed with the debug key. To sign release
builds with your own key, add these repository secrets:

| Secret | What it is |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | base64 of your keystore file |
| `RELEASE_KEYSTORE_PASSWORD` | keystore password |
| `RELEASE_KEY_ALIAS` | key alias |
| `RELEASE_KEY_PASSWORD` | key password |

CI then also builds and uploads `nacre-release-apk`.

## Credits and license

The glass engine, the glass components, the press physics, the theme setup and
the design rules come from **Material Glass** by **Rikin Marfatia**
(https://github.com/Rahkeen/MaterialGlass), MIT License, Copyright (c) 2026
Rikin Marfatia. See [LICENSE](LICENSE) and [NOTICE](NOTICE).

Also: Material Kolor for animated color schemes. Allo by Josh Puckett
(https://allo.joshpuckett.me, SIL Open Font License 1.1, based on Inter).
Most in-app UI icons, the radial menu, widget, tile and notification icons
come from Generative Icons (https://generativeicons.com, MIT License,
Copyright (c) LottieFiles), exported at one rest pose and one weight. The Now
Playing screen icons come from Lucide (https://lucide.dev, ISC License). The
launcher icon is drawn for Nacre.

Nacre itself is MIT licensed.
