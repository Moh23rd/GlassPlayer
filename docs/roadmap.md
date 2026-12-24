# Glass Player roadmap

Glass Player is growing from a half-finished local player into a complete
offline player. This file splits the full wish list into 18 segments.

We build one segment at a time. A segment is done only when its settings, data,
UI and controls are wired together, its logic has unit tests, the debug build
passes, the change is pushed to `main`, and CI is green. The next segment does
not start before that.

## Rules for every segment

- **Offline only.** No accounts, ads, analytics or network calls. Keep the
  manifest free of the `INTERNET` permission. The only requested items that
  need network are server lyrics and the optional LRCLIB lookup (Segment 13).
  They stay off and out unless you ask for them.
- **Glass stays on fixed floating controls.** It is never used on scrolling
  list content or inside bottom sheets.
- **Material Glass stays as it is.** The engine and components keep their
  original `dev.supergooey.materialglass.*` packages, the MIT licence and the
  credit.
- **No code from PixelPlayer.** That project is GPLv3 and Glass Player is MIT.
  We only look at its behaviour to understand what a feature means.
- **No device, no claim.** This workspace has no phone or emulator. Audio,
  Bluetooth and layout behaviour is marked "check on device" after each
  segment.
- **No half-wired features.** A setting without its control, or a control
  without its storage, is not merged.
- **Categorised settings.** Settings is split into sections (Appearance,
  Playback, Library, Playback tools, About), each with a heading and cards.
  Every new setting goes into the section it belongs to; no loose cards.

## Status

| # | Segment | Status | Depends on |
|---|---|---|---|
| 1 | Playback basics: gapless, play/pause fade, circular queue | Done | - |
| 2 | Crossfade and custom transitions for song pairs | Done | 1 |
| 3 | Tempo-matched smart crossfade | Done | 2 |
| 4 | Playback tools: skip silence, A-B repeat, speed, skips, history | Done | 1 |
| 5 | Shuffle 2.0: scope, rules, likes, persistence | Done | 1 |
| 6 | Loudness: ReplayGain, EBU R128 analysis, equaliser | Done | 1 |
| 7 | System integration: outputs, haptics, tiles, auto-play, restore | Done | 1, 5 |
| 8 | App shell, tabs, library sections, folders, search | Done | 1, 5 |
| 9 | Playlists, smart playlists and imports | Done | 6, 8 |
| 10 | Library tools and metadata editor | Done | 8 |
| 11 | Home cards, bookmarks, listening stats and Recaps | Done | 4, 8 |
| 12 | Mixes, radio, Keep playing and share cards | Done | 5, 11 |
| 13 | Lyrics: files, word timing, display, editing | Done | 8, 10 |
| 14 | Artwork, palette extraction, themes and app icons | Done | 8, 10 |
| 15 | Now Playing and app-wide UI polish, gestures, layouts | Done | 4, 6, 8, 9, 14 |
| 16 | Glance widgets and live lyrics widget | Done | 7, 13, 14 |
| 17 | Onboarding, info panels and 15 languages | Done | most |
| 18 | Backup and restore | Done | all data segments |

## Segment 1: Playback basics

Status: done in this change.

- **Gapless playback.** The queue is already one ExoPlayer playlist, so songs
  play back to back without a pause, stop or re-prepare between them. This
  stays true: the sleep timer's "stop at end of track" hold is the only thing
  that can pause at an item boundary, and only while it is armed. True gapless
  depends on the files' formats and their gapless metadata and cannot be heard
  without a device.
- **Play/pause fade timing.** A new `PlayPauseFadePlayer` sits between the
  MediaSession and ExoPlayer. It ramps the volume in on play and out on pause
  over the chosen time: Off, 100 ms, 250 ms, 500 ms or 1 s (saved, default
  100 ms). It works for in-app controls, the notification, the lock screen and
  headset buttons. A pause is reported to the session as soon as its fade
  starts, so the button answers at once. Stop and sleep-timer pauses do not
  add a second fade, and the sleep timer restores the same resting volume the
  fader uses.
- **Circular queue.** New saved setting: "When the queue ends, keep playing
  from the first song." When it is on and repeat is off, playback wraps from
  the last song to the first without showing repeat as All. Next on the last
  song goes to the first and Previous on the first song goes to the last; the
  repeat button still shows the listener's own repeat choice. The queue also
  wraps with the screen off because the effective repeat mode lives in the
  player.
- **Settings.** Playback card in Settings gets the fade choices, the circular
  queue switch and a short note on gapless playback. Repeat mode is now saved
  too, so the repeat button and circular queue agree after an app restart.
- **Tests.** Unit tests for the fade timing (marks, labels, volume ramp) and
  for circular next/previous/effective repeat. The player wrapper itself needs
  a device to hear and to check MediaSession button behaviour.

Check on device: no gap between tracks in a gapless album; play and pause
fade from the app, notification, lock screen and headphones; pause during a
sleep-timer fade; queue wraps at the end with circular queue on, including
with repeat showing Off.

## Segment 2: Crossfade and custom transitions

Status: done in this change.

- **Crossfade.** Settings has a Crossfade switch, a length (1 to 12 seconds,
  default 3 s) and a curve (Linear, Equal power, Smooth; default Equal power).
  The queue still runs as one ExoPlayer playlist, so gapless playback is
  unchanged. Near the end of a song a second audio deck preloads the next song;
  when the fade starts, the incoming deck becomes the session deck and plays
  from the start while the outgoing deck fades out and is parked when the fade
  ends. A fade starts no earlier than the middle of the outgoing song and
  fades in no longer than half of the incoming song, so short tracks still
  play. Songs with unknown lengths, repeat-one loops and a next deck that never
  becomes ready fall back to normal playback.
- **One logical player.** `CrossfadePlayer` (over two ExoPlayer decks, with
  `DelegatingPlayer` forwarding the Player calls to the active deck) sits
  under `PlayPauseFadePlayer` and the MediaSession. When the active deck
  switches, listeners get a normal auto media-item transition, a position
  discontinuity and the new metadata, so the notification and lock screen show
  the new song from the start of the fade and the Queue screen follows.
- **Controls stay responsive.** Next, Previous, seeks, queue edits, pause,
  stop and a change to the song-pair settings end a fade at once (the incoming
  song stays current) and drop any preload. Audio focus is handled in one place
  for both decks: play requests focus, a transient loss pauses and resumes on
  gain, can-duck lowers the volume to 20%, a permanent loss pauses, and
  unplugging headphones still pauses. The sleep timer's 10-second fade uses the
  same logical volume, and its end-of-track hold goes through the crossfade
  player, so no crossfade starts while the hold is armed.
- **Song pair transitions.** Saved rules for chosen ordered pairs of songs:
  first song, next song, a length or "No crossfade", and a curve or Default.
  A rule applies only when the first song ends by itself and the second one
  follows, and it overrides the default: it can force a crossfade while the
  main switch is off, or play that pair gaplessly while it is on. Settings
  lists the rules, edits a rule when tapped, deletes rules, and has an "Add
  transition" dialog with a searchable song picker for each side. Rules are
  stored as text in the settings.
- **Tests.** Unit tests for the fade lengths, the three curves, fitting a fade
  to song lengths, pair rules and their precedence, auto-next rules (repeat
  modes and the circular queue), rule list edits and the storage text. The
  two-deck player itself needs a device to hear and to check MediaSession
  button behaviour.

Check on device: audible equal-power blend between songs with the screen off;
the notification and lock screen switch at the fade start; pause, next,
previous and seek during a fade leave no double audio or stuck volume; a "No
crossfade" rule plays that pair gaplessly; a rule forces a fade for its pair
only; repeat-one loops without a fade; a call or unplugging headphones during
a fade pauses cleanly; the sleep timer's fade and end-of-track hold still work
with crossfade on.

## Segment 3: Tempo-matched smart crossfade

Status: done in this change.

- **BPM from tags.** A pure-Kotlin tag reader (`TagBpm`) reads the tempo from
  the ID3v2.3 / v2.4 `TBPM` frame (MP3), the Vorbis comment `BPM` field (FLAC)
  and the MP4 `tmpo` atom (M4A); `TagBpmSource` feeds it from the file's
  content URI, reading only the tag blocks and skipping the audio data. The
  value is stored on the track (`Track.bpm`, 0.0 when the file has no usable
  tempo tag) and carried in the media item's extras, so the player never reads
  the file again for a transition. No network and no DSP analysis: a song
  without a tempo tag has no tempo. Junk text and values outside 30..300 BPM
  count as missing.
- **Smart crossfade switch.** Settings → Playback has a Smart crossfade
  switch, saved with the other crossfade settings. It only shapes the normal
  crossfade: the main Crossfade switch still has to be on, and a saved
  song-pair rule still wins with its own length, curve or "No crossfade".
- **Tempo matching.** Two songs are compatible when their tempos match after
  folding half or double time (a 120 BPM song matches 60 or 240 BPM), within
  5%. Missing or clashing tempos fall back to the normal crossfade with the
  chosen length and curve.
- **Whole-bar fade length.** With compatible tempos the fade becomes the
  longest whole number of 4/4 bars of the outgoing song's tempo that fits
  within the chosen crossfade length (1 to 12 seconds). That is capped by 12
  seconds, half of the outgoing song and half of the incoming song, the same
  short-track guard as the normal fade, so the fade never runs past the end of
  the song. If not even one whole bar fits (for example a 1 s choice at
  160 BPM), the normal crossfade is used. A smart fade always uses the Smooth
  S-curve.
- **Player.** `CrossfadePlayer` passes both tracks' tempos to
  `crossfadeDecision`. Because a smart fade is never longer than the chosen
  length, the preload lead and fade timing work as before.
- **Tests.** Unit tests in `SmartCrossfadeTest` cover BPM text parsing and the
  accepted range, tempo matching (small differences, clashes, half and double
  time, missing tempos), bar length and rounding, whole-bar planning with the
  chosen length, the 12 second cap and the short-song guard, smart decisions
  (Smooth curve, fallback to normal, main switch off, pair rules winning) and
  the tag reader (ID3v2.3 and v2.4 `TBPM`, FLAC Vorbis comment `BPM`, MP4
  `tmpo`, junk and out-of-range values). The planner and the tag parsing are
  pure Kotlin; the Android tag reader and the audible result need a device.

Check on device: with two songs that share a BPM tag (including half or double
time) the fade lasts a whole number of bars with a smooth curve and ends at
the song end; a song without a BPM tag, or with a clashing tempo, keeps the
normal fade; a saved pair rule still overrides smart mode; a wrong BPM tag
makes the blend shorter or longer but still sounds clean; the library still
loads quickly on a phone with many songs.

## Segment 4: Playback tools

Status: done in this change.

- **Skip silence.** Settings → Playback tools has a Skip silence switch,
  saved with the other playback settings. `CrossfadePlayer` turns ExoPlayer's
  skip silence support on for both audio decks, so silent parts are jumped
  over while a song plays.
- **A-B repeat.** From the loop button in Now Playing, a sheet sets A, sets B
  (at least half a second after A) and clears the marks, with the live
  position and the range shown. While both marks are set,
  `PlaybackToolsController` in `PlaybackService` jumps back from B to A,
  crossfades are suspended so a loop near the end of a song still repeats,
  seeking still works (landing past B returns to A), and a new song clears
  the marks. The loop runs in the service, so it keeps working with the app
  closed and the screen off.
- **Playback speed.** The speed button in Now Playing opens a sheet with
  presets, a fine-tune slider in 0.05 steps and a typed value, from 0.25x to
  3x, plus a "This song only" switch. A speed chosen as the default is
  saved; a speed chosen for one song applies to that song only for the life
  of the service. The service applies each song's speed when it becomes
  current, on both audio decks.
- **Previous button.** Settings → Playback tools chooses Restart track
  (after the first three seconds Previous restarts the current song; press
  it again to go back) or Previous track (always goes back). The rule lives
  in `CrossfadePlayer` for the Next and Previous buttons from the
  notification, the lock screen and the headphones, and the app's own button
  uses the same pure rule.
- **Auto-play on skip.** Settings → Playback tools has an Auto-play on skip
  switch (on by default, matching the earlier app behavior). With it on, a
  Next or Previous press while paused starts playback, from the app, the
  notification, the lock screen or the headphones, through the play/pause
  fade. With it off, the new song stays paused.
- **Queue history.** With the Queue history switch on, the Queue screen
  shows the songs played before the current one under a "Played" heading;
  tap one to play it again or clear the list. The history is capped at 50
  songs, skips an immediate repeat of the same song, drops a song when it is
  removed from the queue, and starts fresh with a new queue.
- **Tests.** Unit tests in `PlaybackToolsTest` cover the Previous button
  mode and threshold, auto-play on skip, Next and Previous index rules on a
  playlist, speed clamping, snapping, parsing, labels and every 0.05 step,
  A-B repeat marks, the 500 ms gap, clamping and loop target, and the queue
  history (order, repeats, cap, removal). The player-level behavior, the
  sheets, skip silence and the audible loop need a device.

Check on device: skip silence jumps over gaps without cutting music; A-B
repeat loops a part cleanly, including with the screen off, and seeking while
looping behaves as described; a speed change applies to the right songs and
keeps pitch; Previous behaves as chosen from the app, notification, lock
screen and headphones; with auto-play on skip off, skipping while paused stays
paused; the queue history shows, replays and clears songs and stays correct
after removing a song.

## Segment 5: Shuffle 2.0

Status: done in this change.

- **Shuffle scope.** Settings → Playback → Shuffle chooses Current queue
  (mix the songs queued after the playing song) or Whole library (keep the
  playing song, then put the whole library after it, shuffled). The choice is
  saved and applies the next time shuffle is turned on. The library songs are
  the ones the Library screen last loaded.
- **Shuffle rules.** Favor liked songs gives liked songs three times the
  weight of the others in a weighted shuffle, so they come earlier and more
  often. Spread out artists avoids two songs by the same artist back to back:
  each pick comes from the artist with the most songs left, never the artist
  just placed while another artist is left (unknown artists are not grouped).
  Both rules are saved and use seeded randomness, so tests can repeat them.
- **Liked songs.** Every song row in the Library and the current song in Now
  Playing have a heart. Liked songs are saved in the settings as track ids and
  feed the Favor liked songs rule. The Liked tab comes in Segment 8 and
  playlists in Segment 9.
- **Persistent shuffle.** A switch in Settings (on by default) saves the
  shuffle on/off state and the original queue order. When the app reconnects
  to a running session, shuffle stays on and turning it off restores the
  original queue order (library songs added by the Whole library scope stay at
  the end). Scope and rules are always saved, so they survive an app or
  service restart. With the switch off, the next start begins with shuffle
  off. While shuffle is on, Play all, a song tap and Shuffle all use the rules
  and keep the chosen song first.
- **Also in this change.** Settings is now organised into sections
  (Appearance, Playback, Playback tools, About), each with a heading and
  cards; new settings follow this from now on. The Queue is a modal bottom
  sheet opened from the queue button in Now Playing, not a whole screen; it
  keeps the history, clear, tap-to-play and remove actions.
- **Tests.** Unit tests in `ShuffleLogicTest` cover the default shuffle
  config and scope labels, artist keys, seeded repeatability, Favor liked
  songs (average position, first-place share, ignored when off, unknown liked
  ids), Spread out artists (no repeats while avoidable, forced repeats only
  when one artist is left, unknown artists not grouped), both rules together,
  Current queue and Whole library scope, turning shuffle off (original order
  restored, added library songs at the end), starting shuffled queues and
  Shuffle all, and the saved id text for liked songs and the original order.
  The hearts, the sheets and the audible shuffle need a device.

Check on device: with Current queue scope the played part stays and only the
songs ahead change; with Whole library scope the whole library follows the
playing song and turning shuffle off puts the original queue back; Favor liked
songs plays hearted songs earlier; Spread out artists avoids back-to-back
songs by one artist when another artist is left; shuffle on/off, scope and
rules are kept after closing and reopening the app; the hearts show in the
Library and Now Playing and stay after a restart; the queue sheet opens from
the queue button, scrolls, and closes after a tap on a song or history entry.

## Segment 6: Loudness and equaliser

Status: done in this change.

- **ReplayGain from tags.** MP3 ID3v2.3/2.4 `TXXX` frames with
  REPLAYGAIN_TRACK_GAIN, REPLAYGAIN_ALBUM_GAIN, REPLAYGAIN_TRACK_PEAK and
  REPLAYGAIN_ALBUM_PEAK, FLAC Vorbis comments and MP4 / M4A freeform `----`
  atoms are read while the library loads (no extra file reads while playing);
  the values travel with the song in its media item. Settings → Playback →
  Loudness picks Off, Track (each song's own value) or Album (the album value,
  falling back to the track value). A pre-amp from -12 to +12 dB in 0.5 dB
  steps is added to every value. With "Prevent clipping" on (default), the
  gain is lowered so that the song's peak (tag peak, or the analysis peak)
  never passes full scale. Gains are kept within -60 and +24 dB.
- **Applying the gain.** ExoPlayer's volume stops at 1.0, so a quiet song
  with a positive ReplayGain value could not be made louder with it. Instead
  each deck has a `ReplayGainAudioProcessor` in its audio sink (installed by
  `ReplayGainRenderersFactory`; skip silence and playback speed keep
  working). It scales 16-bit and float PCM and clips at full scale as a last
  resort. The player reads the gain for the active deck's song about once a
  second (so a settings change reaches the current song) and at once on a
  song change or a crossfade hand-over, so the old song fades out with its
  own gain. The deck volume still carries the session volume, audio-focus
  ducking, crossfade gain and the play/pause and sleep fades, so the
  ReplayGain gain and the fades multiply cleanly.
- **Local EBU R128 analysis.** Songs without a usable tag can be measured on
  the phone: EBU R128 / ITU-R BS.1770 integrated loudness (-18 LUFS target,
  K-weighting, 400 ms blocks over 100 ms hops, -70 LUFS absolute gate and
  -10 LU relative gate) with sample peak, in plain Kotlin
  (`EbuR128Meter`). `LoudnessAnalyzer` decodes the file with `MediaExtractor`
  and `MediaCodec` (no FFmpeg, no network) and feeds the meter. Analysis runs
  from Settings → Playback → Loudness → "Analyze songs now" with a progress
  bar and Stop button, or in the background while the phone charges when
  "Analyze while charging" is on (default); unplugging stops the pass.
  Results are saved per track id with the file's size and change time
  (`LoudnessStore`, text in the settings), are reused after a restart, and
  are measured again when the file changed. In Track and Album mode the
  analysis fills in when a song has no tag value (its gain is the -18 LUFS
  target minus the measured loudness).
- **Equaliser in the service.** `EqualizerController` lives in
  `PlaybackService` and attaches the platform
  `android.media.audiofx.Equalizer` to both decks' audio sessions (the decks
  get their session ids from `AudioManager.generateAudioSessionId()`), so the
  sound keeps its shape across a crossfade and with the app closed. It
  publishes the device's bands, band range, centre frequencies and preset
  names through `EqualizerSession`; the UI sends on/off, preset, band level
  and reset as custom MediaSession commands (`EqualizerCommands`). Choosing a
  preset uses the device's values, moving a band switches to Custom, and
  Reset puts every band at 0 dB. On/off, preset and bands are saved; a phone
  without a system equaliser shows an explanation instead of controls.
- **Settings and shortcut.** Settings → Playback has a new "Loudness" card
  (`LoudnessSection`: ReplayGain mode chips, pre-amp slider, Prevent
  clipping, Analyze while charging, analysis progress and the on-demand
  button); Settings → Playback tools has a new "Equaliser" card
  (`EqualizerControls`). Now Playing gets a glass equaliser button that opens
  `EqualizerSheet` (plain Material inside the sheet) and shows a dot when the
  equaliser is on with a band moved. Settings stay in their sections.
- **Tests.** Unit tests in `ReplayGainTest` (42) cover gain text and peak
  parsing, pre-amp snapping and labels, analysed gain, dB-to-volume, Off /
  Track / Album choice with fallbacks, the clipping guard for track, album
  and analysed peaks, gain clamping, ID3v2.3 and v2.4 TXXX (Latin-1, UTF-8,
  UTF-16), FLAC Vorbis comments and MP4 freeform atoms (including a truncated
  atom), the EBU R128 meter on tones (stereo, mono, +6 dB, 44.1 kHz, 100 Hz,
  silence, short audio, gating, chunked input), the saved analysis text,
  staleness checks and the gain audio processor on 16-bit and float PCM.
  `EqualizerLogicTest` (10) covers preset and band sanitising, snapping,
  slider steps, dB and frequency labels, flat and active states, preset names
  and the saved band text. The JVM tests do not decode a real file or attach
  an audio effect.

Check on device: with ReplayGain on Track or Album, quiet songs get louder
and loud songs quieter without distortion, the pre-amp and Prevent clipping
switches change the level, and the gain follows a crossfade and the play/pause
and sleep fades; "Analyze songs now" shows progress, finishes, and the results
survive a restart (and a replaced file is measured again); "Analyze while
charging" runs on plug-in and stops on unplug; the equaliser button in Now
Playing opens the sheet, a preset and a band slider change the sound, the
setting survives closing the app, and the dot shows while it is active.

## Segment 7: System integration

Status: done in this change.

- **Audio output picker.** Now Playing gets a glass output button that opens a
  plain Material "Play on" sheet. It lists Automatic (follow the phone's
  routing) and the connected outputs from `AudioManager` (phone speaker, wired
  headphones, USB audio, Bluetooth, hearing aids), marks the one in use and
  sends a choice to `PlaybackService`. `SystemIntegrationController` sets the
  chosen output as ExoPlayer's preferred audio device on both decks, so only
  Glass Player's own sound moves; picking Automatic, picking the phone's own
  route, or losing the chosen device hands routing back to Android. Android
  still decides the final route and may ignore a hint for some outputs, so the
  sheet says so and links to the system output switcher
  (`MediaRouter2.showSystemOutputSwitcher()`, else Bluetooth settings). The
  output kinds, names, priority and active-output rules are pure Kotlin
  (`AudioOutputLogic.kt`).
- **Rhythm haptics.** Settings → Playback tools → Device has a Rhythm haptics
  switch. On phones that support haptic audio (`HapticGenerator.isAvailable()`),
  `SystemIntegrationController` attaches Android's `HapticGenerator` to both
  decks' audio sessions, so the haptic motor follows the music. On other
  phones the switch is disabled and says the phone does not support it. The
  choice is saved.
- **Keep screen awake.** A saved switch in the same Device card keeps the
  screen on while music plays (`keepScreenOn` on the app's view).
- **Battery optimisation.** The Device card shows whether Android is allowed
  to put Glass Player to sleep. When it is not unrestricted, the card explains
  that background playback and the sleep timer may stop, and a button opens
  the system prompt to run without battery optimisation (falling back to the
  system battery optimisation list).
- **Headset resume.** On by default. When playback pauses because a headset
  went away (the audio became noisy or the headset output disappeared while
  playing), a headset connecting back within 5 minutes plays again. A
  deliberate play or pause clears this, and turning the option off stops it.
  `SystemIntegrationController` watches audio devices with an
  `AudioDeviceCallback` and the player's becoming-noisy pause; the rule is
  pure Kotlin (`headsetResumeDecision`).
- **Bluetooth auto-play.** The Device card picks Off, Last queue, Library
  shuffle or Playlist. When a Bluetooth audio output connects while nothing
  is playing, Last queue plays the current queue or the saved last queue,
  Library shuffle loads the phone's songs and plays them shuffled with the
  saved shuffle scope and rules, and Playlist plays the chosen playlist
  (from Segment 9) with its own equaliser. The Playlist row lists the saved
  playlists and its choice is saved.
- **Quick Settings tiles.** Four tiles: Play music (active while music plays;
  toggles play/pause and plays the saved last queue when nothing is queued),
  Shuffle all (needs music access), Last queue (shows the saved song; plays it
  again) and Sleep timer (starts a 30 minute timer, tap again to cancel). The
  tiles connect a short-lived `MediaController` to the session and use the
  custom system and sleep timer commands.
- **Last queue restore.** `LastQueueKeeper` saves the queue, the current song
  and its position, shuffle (with the original order), repeat and the
  circular queue as plain text in the settings (`QueueSnapshot`,
  `encodeQueueSnapshot` / `decodeQueueSnapshot`: every track field is kept,
  the position is saved every 5 seconds while playing, and clearing the queue
  clears the snapshot). `PlaybackService` answers Media3 playback resumption
  (`onPlaybackResumption`) with the saved items and start position, so the
  system media resume card and a headset Play button bring the last queue
  back after the service has gone away; the Last queue tile and Bluetooth
  auto-play restore it the same way.
- **Settings.** The new "Device" card sits in the Playback tools section
  (`DeviceSection`): Keep screen awake, Rhythm haptics, Headset resume,
  Bluetooth auto-play and Battery optimisation. The output picker is a sheet
  from Now Playing. Settings stay in their sections.
- **Tests.** Unit tests in `SystemLogicTest` (22) cover output kinds, the
  media output filter, names, priority, duplicate Bluetooth profiles, the
  active output choice, clearing the preference on the phone's own route,
  headset and Bluetooth output types, headset resume (disconnect, noisy
  pause, reconnect within and after the window, option off, no queue,
  already playing, deliberate play and pause, a second disconnect) and
  Bluetooth auto-play (labels, parsing, every start and no-start case),
  rhythm haptics support states and the tile states (play, shuffle all, last
  queue, sleep timer). `LastQueueLogicTest` (8) covers building a snapshot,
  shuffle and original order, a full text round trip with special characters
  and every track field, clamping on decode, skipping bad lines, rejecting
  malformed text and unknown original-order ids. The device APIs (preferred
  output, haptic generator, device callbacks, tiles, Media3 resumption) need
  a phone.

Check on device: the output button opens the "Play on" sheet with the
connected outputs and the active one marked; choosing another output moves
this app's sound where Android allows it, Automatic returns to the phone's
routing, losing headphones clears the choice, and the system output picker
opens; turning on Rhythm haptics makes a supported phone vibrate with the
music and the switch is disabled on a phone without support; Keep screen
awake keeps the display on only while music plays; the battery prompt opens
and the card shows unrestricted after allowing it; unplugging headphones and
plugging them back in within 5 minutes resumes, a longer wait or a manual play
or pause does not, and turning Headset resume off stops it; a Bluetooth
connect plays the last queue or a library shuffle as chosen and does nothing
while music is already playing; all four tiles appear in Quick Settings and
work with the app closed; and the system media resume card and a headset Play
button bring back the last queue, song, position, shuffle, repeat and
circular queue after the service has stopped.

## Segment 8: App shell, tabs, library sections, folders and search

Status: done in this change.

- **App shell.** Home, Search and Library in a Material navigation bar with a
  persistent mini-player above it: a plain Material pill with a thin progress
  bar, the art, title and artist, and glass play/pause and next buttons; tap
  it for Now Playing. The shell owns the single MediaStore load (kept in
  `LibraryCache`), the permission request, the Now Playing, Lyrics and
  Settings overlays, and Back: overlays close first, then a detail screen,
  then back to the default tab.
- **Library sections** (`LibrarySections.kt`). Section chips for Songs,
  Albums, Artists, Genres, Folders, Liked and Playlists; detail screens for
  albums (art header, track numbers), artists (songs in album and track
  order, album count), genres and folders. Songs keeps the sort menu,
  Play all / Shuffle all, the long-press radial menu, like hearts and
  Locate current song.
- **Folders.** Folder tree from the MediaStore relative path with subfolder
  rows, song and folder counts, total length and cover art from the first
  song (or the first subfolder with a song); root songs under "Files in
  Storage"; track-number order; Play all with subfolders; hidden folders
  stay out of the tree and are listed under "Show hidden" for Restore.
  Hidden folders are saved.
- **Global Search** (`SearchLogic.kt`): songs, albums, artists, genres and
  playlists (names from the saved and smart playlists); a filter chip per
  kind; recent searches
  (newest first, up to 8, saved) while the box is empty; multi-select on song
  hits with Play, Play next and Add to queue; tapping a song plays it with
  the song hits as the queue; Locate current song scrolls to or reports the
  playing song; album, artist and genre hits open their detail screen and
  Back returns to Search.
- **Liked** uses `LikedStore`; **Playlists** hosts the Playlists section
  (grid or list, smart playlists and imports, filled in by Segment 9).
- **Tabs and sidebar** (`ShellLogic.kt`): Settings → Appearance → App shell
  hides and reorders the bottom tabs, picks the default tab and turns the
  sidebar shortcuts button on or off. The sidebar is a plain Material panel
  from the right with the visible tabs, every Library section, Now Playing
  and Settings. At least one tab stays visible.
- **Tests.** `LibrarySectionsTest` (17) covers unknown-tag labels, album
  grouping (track order, cover, artist), artist and genre grouping, track
  number and album ordering, folder path helpers, folder exclusion, the
  folder tree, counts, cover fallback, findFolder, subtree play order, saved
  folder lists and count and length labels. `SearchLogicTest` (11) covers
  search hits and order, filters, playlists, no match, history order, dedupe,
  limit and saved history. `ShellLogicTest` (9) covers the default tabs,
  sanitising, showing and hiding (last tab stays), moving, default tab
  fallback, saved default tab and saved tab lists.

Check on device: Home, Search and Library switch in the bar with the
mini-player above it, its progress bar moves and its glass play/pause and
next buttons work; the shortcuts button opens the sidebar from the right and
its rows jump to tabs, sections, Now Playing and Settings; the permission
prompt appears on first start and Allow loads the songs; albums, artists,
genres and folders group as expected and open their detail screens, and Back
returns to the right tab; folder Play all plays the folder and its
subfolders, Hide folder removes it and Show hidden restores it; search shows
hits per kind, history chips and Clear, select mode Play, Play next and Add
to queue work, and Locate current song scrolls; Settings → Appearance → App
shell hides, reorders and sets the default tab, the bar updates at once and
at least one tab stays; the sidebar switch hides the shortcuts button; genre,
track number and folder path read correctly from the phone's files.

## Segment 9: Playlists, smart playlists and imports

Status: done in this change.

- **Playlists** (`playlist/PlaylistLogic.kt`, `PlaylistStore.kt`): create,
  rename and delete playlists; add songs from the library (multi-select with
  search, skipping songs the playlist already has); remove songs one by one
  or in select mode; move songs up and down; search inside a playlist; a
  grid or list view saved in the settings. Names are cleaned, blank names
  become "New playlist" and a taken name gets a number ("Road Trip 2").
  Playlists are saved as text in the settings (`encodePlaylists` /
  `decodePlaylists`), each with its id, name, songs in order, cover colour,
  M3U8 URI and optional equaliser.
- **Playlists section and detail** (`ui/PlaylistUI.kt`, `ui/PlaylistDetail.kt`):
  Library → Playlists shows the regular and smart playlists as cards (grid)
  or rows (list) with a collage cover built from the first four songs' art
  over the playlist's cover colour (one song fills the square, two split it,
  three or four make a 2×2 grid; a playlist with no colour uses the theme
  colour, and one with no songs shows a playlist icon). New playlist,
  Import, New smart playlist and the grid/list toggle sit above. The detail
  screen has the collage header, Add songs, Select mode (Remove, Play next,
  Add to queue, Done), a per-song menu (Play next, Add to queue, Move up,
  Move down, Remove from playlist), Rename, Cover colour (eight colours or
  the theme default), Export M3U8 / Update M3U8, Delete (with a confirm
  dialog) and Play all / Shuffle all. Glass stays on the fixed header
  buttons (back, playlist equaliser, shortcuts, settings) and the Play all /
  Shuffle all split button; dialogs and the equaliser sheet are plain
  Material.
- **Smart playlists** (`playlist/SmartPlaylistLogic.kt`): rules on artist,
  genre, album and title (contains, ignoring case), liked songs only, a
  length range in minutes, "added in the last N days" and a song limit, with
  an order (Title, Artist, Recently added, Longest). The rules pick and sort
  songs from the library each time the playlist is shown, so a smart
  playlist updates itself when songs are added or liked. The smart playlist
  screen shows a one-line rule summary, how many songs match now, the songs
  with hearts, Play all / Shuffle all, Edit rules (name and the rule
  editor), Rename and Delete. A play count rule waits for the listening
  stats in Segment 11.
- **Per-playlist equaliser.** A playlist can carry its own equaliser (switch,
  preset and band levels), edited in a plain Material bottom sheet opened
  from the equaliser glass button in its header: turning Own equaliser on
  seeds it from what the app equaliser shows now; presets, band sliders and
  Reset to flat edit the playlist's values; Save stores them on the
  playlist. `PlayerController` sends the playlist equaliser to the service
  as an override command when that playlist starts (in order or shuffled)
  and clears it for any other start or when the queue is cleared.
  `EqualizerController` applies the override instead of the app equaliser
  while it is active, publishes the playlist name in the snapshot so the
  controls say which playlist is active, and when a control is changed
  mid-override it takes the override's values over as the app equaliser
  first, so the sound stays the same and the change applies at once. The
  override is not saved; the app equaliser is unchanged by a playlist.
- **M3U / M3U8 sync and import.** `PlaylistStore` keeps an M3U8 copy of a
  playlist up to date: when a playlist has a linked file in
  `Download/GlassPlayer`, or Settings → Playback → Playlists → "Sync M3U8
  files" is on, every change (tracks, order, name, cover, equaliser) rewrites
  that file through MediaStore (`M3uFiles`), renaming it when the playlist is
  renamed and deleting it with the playlist. Export M3U8 in the playlist menu
  writes or refreshes the copy. The writer emits `#EXTM3U`,
  `#PLAYLIST:<name>`, `#EXTINF:<seconds>,<artist> - <title>` and the song's
  URI; the parser reads `#EXTINF` info and plain locations (taking a title
  from the file name with leading track numbers stripped) and `#PLAYLIST`
  names. Import matches M3U entries to library songs by exact file URI
  first, then title, then artist, with the folder as a tie-breaker.
- **Exportify CSV and pasted lists.** `parseCsv` follows RFC 4180 (quoted
  cells, commas, newlines, doubled quotes, BOM, CRLF). `parseExportifyCsv`
  needs a "Track Name" column and uses "Artist Name(s)" (first artist) and
  "Duration (ms)" when present. A pasted list takes one song per line as
  "Artist - Title" (dash, en/em dash or tab; a line without a separator is a
  title alone). `matchImport` marks a clear match as Matched, a title that
  fits several songs (or only songs by another artist) as Ambiguous with its
  candidates, and no match as Missing. The review dialog lets you edit the
  playlist name, shows the found / need-a-choice / not-found counts, offers
  the candidates as chips for ambiguous rows and adds the chosen songs in
  the list order.
- **Search and Bluetooth auto-play.** Search finds saved and smart playlists
  by name and opens their detail screen. Bluetooth auto-play gets a fourth
  choice, Playlist: pick a playlist in the Device card and connecting
  Bluetooth while nothing is playing starts it with its own equaliser.
- **Settings.** Settings → Playback gets a "Playlists" card with the Sync
  M3U8 files switch and a note that per-playlist equalisers and cover colours
  live on each playlist's screen. Settings stay in their sections.
- **Tests.** `PlaylistLogicTest` (18) covers name cleaning, unique names,
  creating, renaming, deleting, adding (no duplicates), removing one or
  many, moving, updating, resolving songs, cover songs, subtitles, colours
  and the saved text round trip with special characters and broken records.
  `SmartPlaylistLogicTest` (13) covers rule sanitising, every rule, liked
  songs, length limits, days added, ordering (title, artist, recently added,
  longest), the limit, the rule summary and the saved smart playlist text.
  `PlaylistImportTest` (18) covers "Artist - Title" splitting, file name
  stems, M3U/M3U8 parsing and writing, `#PLAYLIST`, CSV parsing, Exportify
  columns and errors, pasted lists, matching (URI, title, artist, folder
  tie-break, ambiguous, missing), resolving choices and the summary.
  `SystemLogicTest` also covers the Playlist Bluetooth option. The file
  pickers, MediaStore writes, the sheets and the audible playlist equaliser
  need a device.

Check on device: creating, renaming and deleting playlists and smart
playlists; adding, removing, reordering and selecting songs and searching
inside a playlist; the collage cover and colour picker; the grid/list toggle
staying after a restart; Export M3U8 appearing in Download/GlassPlayer and
updating on change (and with Sync M3U8 files on); importing an M3U8 file, an
Exportify CSV and a pasted list, with clear, ambiguous and missing matches in
the review dialog; smart playlists updating when songs are added or liked;
the per-playlist equaliser changing the sound while its playlist plays and
the app equaliser returning for other queues; changing a control mid-override
keeping the sound and turning the playlist equaliser off; Bluetooth auto-play
with a chosen playlist; playlists appearing in Search and opening their
detail screen.

## Segment 10: Library tools and metadata editor

Status: done in this change.

- **Library filters** (`library/LibraryTools.kt`): minimum song length (Off,
  30 s, 1 min, 2 min, 5 min) and minimum songs per album and per artist
  (Off, 2, 3, 5), saved in the settings. The steps run in order — length,
  then the songs left in each album, then the songs left by each artist —
  and count again after each step. Songs, Albums, Artists, Genres and
  Folders use the filtered songs; the Library tab shows "N songs hidden by
  library filters" with Change opening Settings, and an empty state when
  nothing passes. Liked songs, playlists, Home and Search stay unfiltered.
- **Artist parsing** (`library/ArtistParsing.kt`): three switches, all off
  by default. Split artist names on `;` `,` `&` `feat.` `ft.` `featuring`
  `with` `vs.` and `x` (a slash stays, so "AC/DC" is one artist). Reading
  featured artists from titles ("(feat. Name)", "[ft. Name]", "feat. Name")
  adds them to the song's artists. Group albums by album artist keeps
  same-named albums by different main artists apart. `groupAlbums`,
  `groupArtists` and `searchLibrary` take the parsing; Library, detail
  screens, Home and Search read the saved switches.
- **Duplicate finder** (Settings → Library → Duplicates): songs with the
  same normalised title (ignoring case, punctuation and extra spaces) and
  the same artist, or a length within 2 seconds, are grouped transitively.
  The review dialog shows each group with its reason, a radio button per
  copy (the largest file, lowest id on a tie, is suggested and marked) and
  "Remove N songs"; Android's delete request asks for confirmation, then the
  library reloads.
- **Album-art cache** (`library/ArtCache.kt`): Coil's shared image loader
  gets a `DiskCache` in `cacheDir/art_cache` with a limit of 100 MB, 250 MB
  (default), 500 MB or 1 GB. Changing the limit saves it, clears the cache
  and rebuilds the loader. Settings → Library → Album-art cache shows the
  used space and has Clear cache (memory and disk cache).
- **Lyrics files** (`lyrics/LyricsFilesLogic.kt`, `LyricsFolderScanner.kt`):
  `.lrc` and `.ttml` are not media types, so Android only lets the app read
  them through the system folder picker. Settings → Library → Lyrics files
  has Choose lyrics folder (persisted read permission), an automatic-scan
  switch (on by default) and Scan now, with a status line. The scan walks the
  folder and its subfolders and matches `.lrc` and `.ttml` files by name
  (`Title.lrc`, `Artist - Title.lrc`, `Title - Artist.lrc`, with or without
  a leading track number, ignoring case and punctuation). Matches are kept in
  memory per song and the Lyrics screen falls back to them when a song has no
  imported lyrics and no lyrics in its tags.
- **Metadata editor** (`library/TagEditor.kt`, `MetadataLogic.kt`,
  `MetadataWriter.kt`, `ui/MetadataEditorDialog.kt`): edits title, artist,
  album, lyrics and cover of MP3 (ID3v2.3 / v2.4; a bare MP3 gets a new
  ID3v2.3 tag), FLAC (Vorbis comments and PICTURE) and MP4/M4A
  (`moov/udta/meta/ilst`), keeping other tags and the audio data; when a
  `moov` box before the audio grows, `stco` / `co64` chunk offsets move by
  the same amount. Other formats are reported as not editable. Cleanup
  suggestions cover extra spaces and all-capitals text (Apply, Apply all).
  The cover can be replaced (JPEG, PNG or WebP up to 10 MB), removed or
  undone, and the original cover exports to Download/GlassPlayer. Save keeps
  a backup copy in the app's files (`metadata_backups/<id>.bak`), writes the
  file, reads it back and checks it, and restores the original when the
  check fails; when Android asks for write permission the system request is
  shown and the save runs again. The editor opens from Details → Edit tags
  in Library → Songs and from Settings → Library → Metadata editor (Edit a
  song). Saved tags reload the library through `LibraryEvents`.
- **Settings.** Settings gets a fifth section, **Library**, between Playback
  and Playback tools, with the cards Library filters, Artist parsing,
  Duplicates, Lyrics files, Album-art cache and Metadata editor.
- **Tests.** `LibraryToolsTest` (18) covers the filters (length, album
  count after the length step, artist count after the album step, case,
  order, sanitising, labels, hidden count), duplicate groups (same artist,
  close length, 2-second boundary, transitive links, blank titles, keeper
  choice, removal list, order and summary) and the cache limit and size
  helpers. `ArtistParsingTest` (14) covers every separator (and the slash
  that stays), featured artists and title stripping, `artistNamesFor`,
  grouping by split and featured artists, album-artist grouping and search.
  `MetadataLogicTest` (8) covers cleanup suggestions, space collapsing, caps
  detection, title case, image type sniffing and cover file names.
  `LyricsFilesTest` (10) covers file stems, keys, track-number prefixes,
  matching by title and both artist forms, punctuation, folder labels and
  the in-memory store. `TagEditorTest` (17) builds MP3, FLAC and M4A bytes in
  memory and checks reading, editing, keeping other tags and the audio,
  cover replace/remove, bare MP3, ID3v2.4, ID3v2.2 replacement, TXXX lyrics,
  FLAC vendor and picture blocks, M4A boxes created from scratch, `stco`
  offsets when `moov` moves, empty values, unsupported formats and verify.
  The folder picker, MediaStore reads and writes, the delete request, the
  write-permission request and the art cache need a device.

Check on device: library filters hiding songs and the hidden row with Change;
filtering in album, artist, genre and folder screens; artist parsing
switches changing Artists, Albums, Home and Search; Find duplicates with the
suggested keeper and Android's delete confirmation; choosing a lyrics folder,
the persisted permission, automatic scan on start and Scan now, and `.lrc`
lyrics showing when the file has none embedded; the album-art cache limit
applying, Clear cache, and covers still loading; opening the metadata editor
from Details → Edit tags and from Settings, cleanup suggestions, replacing,
removing, undoing and exporting the cover, saving MP3, FLAC and M4A files
with the write-permission request, the backup copy, tags updating in the
Library after save, and playback still working after an edit.

## Segment 11: Home cards, bookmarks, listening stats and Recaps

Status: done in this change.

- **Listening stats** (`stats/ListeningLogic.kt`, `stats/StatsStore.kt`):
  local play, skip and completion events only, saved as text in the app
  settings. When playback leaves a song, the time heard decides the outcome:
  a natural end (or hearing the last 5 seconds / last 10 %) is a completion;
  leaving before half the song (at most 30 seconds) is a skip, which does not
  count as a play; anything in between is a play without completion. Each
  listen becomes one event (song, time, milliseconds heard, outcome) and
  updates the song's all-time plays, skips, completions, listened time, last
  play and last position. The newest 1200 events feed the recaps and top
  lists; the totals keep counting. `PlayerController` times each stay with a
  wall clock that runs only while playing, and records the listen on next,
  previous, a queue jump, an outside media transition, a queue change,
  clearing the queue, the end of the queue and Repeat One loops. An outside
  auto-advance counts as a completion. Listens under one second are ignored
  unless the song ended by itself.
- **Stats and top lists** (`ui/StatsScreen.kt`): opened from the Listening
  stats card on Home. Overview (minutes, plays, finished, skipped, songs
  played), Recaps (month chips and year chips), Top songs (tap to play the
  top songs from there), Top artists, Top albums, Top genres and every audio
  bookmark (tap to play its song from the mark, rename or delete).
- **Monthly and yearly Recaps** (`ui/RecapScreen.kt`): a Recap shows the
  period heading ("Your December 2026", "Your 2026 in music"), minutes,
  plays, songs heard and top artist, the Replay mix card, and the period's
  top songs (up to 10), artists, albums and genres. The floating glass
  "Play replay mix / Shuffle mix" split button plays the period's most played
  songs (up to 25) in order or shuffled. The month and year lists come from
  the event times, newest first, and the period bounds use the phone's time
  zone.
- **Audio bookmarks** (`bookmarks/BookmarkLogic.kt`, `BookmarkStore.kt`,
  `ui/BookmarkSheet.kt`): the bookmark glass button in Now Playing opens a
  plain Material sheet for the current song: "Bookmark this position (m:ss)"
  with an optional name (blank names become "At m:ss", names are cleaned and
  cut to 40 characters), the song's bookmarks earliest first, tap to jump,
  rename, delete. Adding at the same spot (within 1.5 seconds) updates that
  bookmark instead of duplicating it. A dot marks the button while the song
  has bookmarks.
- **Home cards** (`ui/HomeTab.kt`, `stats/HomeCards.kt`): Jump back in (the
  loaded song with progress, play/pause, next; tap for Now Playing),
  Continue listening (the song left part way with Resume at its saved
  position, at least 10 seconds in and 10 seconds before the end), Smart Mix
  (top plays, likes and new songs scored 3 per play, 2 per completion, 4 when
  liked, 2 more when played in the last 14 days, minus 2 per skip, spread so
  artists repeat as little as possible; up to 30 songs, played or shuffled
  with the floating glass "Play Smart Mix / Shuffle Smart Mix" split button),
  Listening stats (this month's minutes and plays plus the top artist; tap
  for the stats screen), Recently played (a strip of the last songs played),
  Recently added (the five newest with See all), the album strip and the
  shortcut chips.
- **Settings.** Appearance gets a Home card with one switch per Home card.
  Library gets Listening stats (Record listening stats switch, the counted
  plays and songs, Clear listening stats) and Audio bookmarks (bookmark
  count, Delete all bookmarks). All sections keep their existing cards.
- **UI pass** (`ui/AppShell.kt`, `ui/NowPlayingScreen.kt`,
  `ui/SongControls.kt`, `ui/SettingsScreen.kt`, `ui/Common.kt`, lists): the
  bottom tabs are now a floating glass `GlassHorizontalFloatingToolbar` with a
  `GlassToolbarItem` per tab (icon and label, sliding selection pill, sweep to
  switch). The Now Playing controls are two centred rows (shuffle/repeat
  group, lyrics and bookmarks; then five narrow tool buttons) so they no
  longer wrap into three uneven rows. Home cards use the same 28 dp cards and
  20 dp padding as Settings; the new content screens share `ContentCard`,
  `StatTile`, `RankedTrackRow` and `NameRow`; `PlayAllButton` takes custom
  labels for the Smart Mix and replay mix. Animations: the mini-player slides
  and fades in and out, list items in Home, Library, detail, folder and
  search lists use `Modifier.animateItem()`, and the existing Material Glass
  spring presses, sliding toolbar selection, FAB menu and radial menu are
  used on every fixed control.
- **Tests.** `ListeningLogicTest` (29) covers the outcome lines, tiny
  listens, partial plays, completions, auto ends, skips clearing the resume
  position, the event cap, Continue listening (latest, near-end skip, short
  listens, missing songs), Recently played order, Smart Mix scores, ranking
  and artist spreading, top songs/artists/albums/genres, period totals and
  replay mix, empty periods, recap ranges and labels, month/year lists,
  period filtering, the saved text round trip and bad lines, and the number
  labels. `BookmarkLogicTest` (13) covers label cleaning, default names, ids,
  add and clamp, nearby update, rename, delete, per-song delete, position
  order, newest-first order, the saved text round trip and bad lines.
  `HomeCardsTest` (4) covers the defaults, show/hide, saved text and unknown
  names.

Check on device: stats recording as songs play, skip and finish (including
from the notification, the lock screen and headphones); Home cards changing as
the switches in Settings → Appearance → Home are flipped; Resume in Continue
listening starting at the saved spot; Smart Mix and the replay mix playing in
order and shuffled; the Listening stats screen opening from Home and Back
returning; month chips and year chips opening a Recap and Back returning to
the stats; adding, jumping to, renaming and deleting bookmarks in Now Playing
and on the stats screen; the glass tab bar's selection pill, sweep switching,
labels and insets with gesture and button navigation; the mini-player
animation; the two Now Playing control rows on narrow and wide screens; and
all layouts at larger font scales.

## Segment 12: Mixes, radio, Keep playing and share cards

Status: done in this change.

- **Mix rules** (`mixes/MixLogic.kt`): exclusions (song ids and album names
  stored trimmed in lower case, saved as `T|<id>` and `A|<album>` lines), a
  mix score (liked 5, 3 per play, 2 per completion, 3 more when played in
  the last 14 days, minus 1 per skip), and a mix builder: songs with a
  positive score first (best first), then the rest of the library drawn with
  a seeded random, then the whole mix is mixed and spread by artist so one
  artist does not repeat back to back. Excluded songs and albums stay out.
- **Daily Mix** (`mixes/MixLogic.kt`, `ui/MixScreens.kt`): up to 40 songs
  from likes and listening history, filled up with the rest of the library.
  The order is seeded by the day (`LocalDate.toEpochDay()`), so the mix stays
  the same all day and is fresh the next day. A Home card (three covers,
  "Refreshed today") opens the Daily Mix screen: the song list with the
  floating glass "Play Daily Mix / Shuffle Daily Mix" split button. The card
  can be turned off in Settings → Appearance → Home.
- **Your Mix collage** (`mixes/CollageLogic.kt`, `ui/MixScreens.kt`): up to
  36 songs from the same builder with a fixed seed, so the collage keeps its
  songs between visits. The screen splits the mix into pages of 3 × 3 album
  art tiles in a horizontal pager. 12 tile shapes (Circle, Rounded square,
  Soft square, Squircle, Diamond, Hexagon, Pill, Arch, Leaf, Star, Blob,
  Flower), three motion levels (Still, Gentle, Lively: tiles sway out of step
  with each other; Still keeps them in place), three spacings (Compact,
  Balanced, Airy) and auto-rotate (turns to the next page every 6 seconds
  while it is on and there is more than one page). Tap a tile to play the mix
  from that song; the floating glass "Play Your Mix / Shuffle mix" split
  button plays or shuffles the whole mix. A Home card shows a 2 × 2 preview
  of the collage in the chosen shape and spacing and opens the screen; the
  card can be turned off in Settings → Appearance → Home.
- **Keep playing** (`mixes/MixLogic.kt`, `player/PlayerController.kt`): the
  queue is topped up when two songs or fewer are left after the current one.
  Up to 10 library songs that are not already queued and not excluded are
  picked by how well they fit the current song and the two before it (same
  artist 3, same genre 2, same album 2, liked 1, one point per play up to
  3), best first and spread by artist. It runs on a song change, a queue
  change, a queue jump, Next, Previous, the end of a song, a new queue and a
  new radio, both from the app and from the notification, lock screen or
  headphones. It is a switch in Settings → Playback → Keep playing (off by
  default). Radio and Keep playing do not trim the queue: it grows as songs
  are added.
- **Start radio** (`mixes/MixLogic.kt`, `player/PlayerController.kt`): an
  endless local stream from a song, an artist or a genre. A radio queue
  starts with 30 songs (the seed song first for a song radio, then the best
  fitting songs, drawn and spread by artist). A song radio scores songs by
  how close they are to the seed song (same artist 3, genre 2, album 2, liked
  1, plays up to 3); an artist or genre radio puts that artist's or genre's
  songs first, then the most played and liked songs. When three songs or
  fewer are left after the current one, a new batch of 15 songs is added,
  leaving out the last 24 queued songs; when the pool runs short it fills up
  with older songs other than the very last one played, and the seed song
  can come back, so even a two-song library keeps playing. Radio starts from
  "Start radio from this song" in the Why this song sheet and from "Start
  artist radio" / "Start genre radio" chips on artist and genre screens.
  Radio ignores mix exclusions.
- **Why this song?** (`ui/WhySongSheet.kt`): the lightbulb button beside the
  artist in Now Playing opens a plain Material sheet (glass stays on the
  controls). It lists the plain reasons the song is in the queue or was
  picked, in a fixed order: playing on radio (with the radio's name), you
  liked it, a mix (excluded from Daily Mix and Your Mix, in your Daily Mix
  for today, in your Smart Mix or in your collage mix), plays and finishes,
  played in the last 14 days, same artist as a played song, one of your top
  artists, same genre, same album, and "A song from your library" when there
  is no personal signal. The sheet also starts radio from the song, excludes
  or restores the song or its album from Daily Mix and Your Mix, and opens
  the share card sheet.
- **Share cards** (`share/ShareCardLogic.kt`, `share/ShareCardRenderer.kt`,
  `ui/ShareCardSheet.kt`): three kinds — song card, lyrics image (up to 6
  non-blank lines around the active line for timed lyrics, else the first
  6; lines longer than 64 characters are cut with an ellipsis) and listening
  receipt (this month's minutes, plays, songs heard, finishes, skips, top
  song, top artist and top genre). Six styles (Classic, Gradient, Sunset,
  Vinyl, Paper, Neon) and three sizes (Story 1080 × 1920, Portrait
  1080 × 1350, Square 1080 × 1080). The sheet shows a plain Material preview,
  style and size chips (saved as the defaults), "Save PNG" and "Share".
  Saving draws the card with Canvas (album art when the file has it, plain
  shapes and the platform font, no fonts or libraries added) and writes a
  PNG to `Pictures/GlassPlayer` through MediaStore, which needs no storage
  permission; Share then opens Android's share sheet with the image. The
  sheet opens from Now Playing (song card), the Lyrics top bar (lyrics
  image) and "Share listening receipt" on the Listening stats overview
  (receipt). File names are `glassplayer-<kind>-<title>-<date-time>.png`.
- **Settings** (`ui/MixSettings.kt`, `ui/SettingsScreen.kt`): Appearance →
  Your Mix (shape style chips, motion chips, spacing chips, auto-rotate
  switch) and Share cards (default style and size chips); Playback → Keep
  playing (switch and notes); Library → Mixes (the excluded songs and albums
  with Restore, Clear exclusions and a hint how to exclude). Every new
  setting lives in its own section card and is saved.
- **Tests.** `MixLogicTest` (21) covers the mix score, exclusion text round
  trip and bad lines, album keys and matching, Daily Mix (exclusions, likes
  and history first, same-day stability, next-day freshness, limits, empty
  and all-excluded libraries, artist spreading), Your Mix, similarity
  scores, Keep playing (trigger line, picks, exclusions, artist spreading,
  three-song seeds, full queue), radio seeds and labels, song/artist/genre
  radio queues, the ranked pool, next batches avoiding recent songs and
  filling up from older ones, the endless two-song library, and Why this
  song reasons (radio, liked, mix, plays, history, artist, genre, album,
  excluded, library fallback, limit). `CollageLogicTest` (10) covers the 12
  shapes, 3 motion levels, 3 spacings, defaults, settings text round trip
  and bad parts, collage pages and page counts, auto-rotate page order and
  the page of a track. `ShareCardLogicTest` (14) covers the 6 styles and 3
  sizes, song cards and blank names, lyric line windows for synced and plain
  lyrics, long-line cutting, empty lyrics, receipt rows and empty periods,
  time ranges, file names and share text. The collage animation, the sheet
  and preview, the PNG drawing and MediaStore save, radio and Keep playing
  in the player, exclusions and the sheets need a device.

Check on device: the Daily Mix and Your Mix cards on Home opening their
screens and Back returning; Daily Mix changing the next day; the collage
pages swiping and auto-rotating, and choosing each shape, motion, spacing and
auto-rotate in Settings → Appearance → Your Mix; tapping a collage tile
playing from that song; Keep playing adding songs near the end of a queue
with the switch on and doing nothing with it off; radio from a song, an
artist and a genre playing on and extending the queue (also with the screen
off and from the notification); the Why this song sheet listing the reasons,
starting radio, excluding and restoring a song and an album, and the excluded
items showing in Settings → Library → Mixes; share cards from Now Playing,
Lyrics and Listening stats with each style and size, the preview matching the
saved PNG, "Save PNG" putting the image in Pictures/GlassPlayer and "Share"
opening the share sheet; shared card defaults surviving a restart.

## Segment 13: Lyrics

Status: done in this change.

- **TTML and word timing** (`lyrics/LyricsLogic.kt`, `lyrics/TtmlParser.kt`):
  embedded lyrics still come from the file's tags. `LyricsParser` now reads
  TTML files (each `<p>` a line with `begin` / `end`, timed `<span>` words,
  `ttm:agent` duet singers, background vocals from a `ttm:role="x-bg"`
  paragraph or nested span, clock and offset time values, XML entities) and
  enhanced LRC word tags (`<mm:ss.xx>`). `activeWordIndex` gives the word
  being sung, and the main line wins over a background line at the same
  time. Server lyrics and the LRCLIB lookup stay off: no network code and no
  `INTERNET` permission were added.
- **Lyrics files and import** (`lyrics/LyricsFilesLogic.kt`,
  `LyricsFolderScanner.kt`, `lyrics/LyricsSource.kt`,
  `ImportedLyricsStore.kt`): the lyrics folder scan reads `.ttml` files as
  well as `.lrc` and matches both by name. Lyrics order is imported or
  edited text (saved per song as text in the app settings), then the file's
  tags, then the lyrics folder file. `LyricsSource.loadRaw` reads that order
  without parsing.
- **Editor** (`lyrics/LyricsEditing.kt`, `ui/LyricsEditorSheet.kt`): a plain
  Material bottom sheet opens from the edit button in the Lyrics top bar:
  import a local `.lrc` / `.ttml` / text file (up to 512 KB), edit the text
  in a monospace field, shift every time with the sync offset buttons
  (+/- 0.5 s and +/- 0.1 s; LRC line tags, enhanced LRC word tags and TTML
  `begin` / `end` values move, never below zero, and the offset label shows
  the total), search inside the lyrics and tap a line to seek to it, copy to
  the clipboard, reset the imported lyrics and save. Imported text is escaped
  as one record per song (`id<TAB>text`).
- **Display** (`lyrics/LyricsDisplay.kt`, `ui/LyricsScreen.kt`,
  `ui/LyricsSettings.kt`): synced line highlight with Bold, Glow or Accent
  style, word-by-word highlight and glow on the active word-timed line,
  duet layout (first two singers left and right, others centred), background
  vocals smaller and dimmer (or hidden by the switch), animated blur for
  lines far from the active line, font size scale (Small, Medium, Large,
  Extra large), immersive mode with auto-hide delay (Never, 3 s, 5 s, 10 s)
  and tapping a line seeks to it. The new Lyrics card sits in Settings →
  Appearance; choices are saved in the app settings (`lyrics_display`). The
  top bar stays on the glass toolbar (back, title, edit, share); the sheet
  and Settings stay plain Material. When a song has no lyrics, the screen
  offers "Import lyrics file" and "Search lyrics folder", with a note that
  server lyrics and online lookups stay off.

Tests: `LyricsSegment13Test` (15) covers TTML words, times, agents,
entities, background vocals and malformed input; enhanced LRC word ends;
active line and word; `.ttml` file stems; timing shifts for LRC, enhanced LRC
and TTML (including clamping at zero and kept fraction digits); offset
labels; lyric search; imported text round trip with escapes and bad lines;
and display settings defaults, round trip, bad parts, clamping and labels.
The existing `LyricsLogicTest` and `LyricsFilesTest` still pass. On the JVM
only the logic and text run; the sheet, the screen, the blur, the glow and
the file pickers need a device.

Check on device: the Lyrics top bar (back, title, edit, share) on the glass
toolbar; lyrics appearing in the right order (imported or edited, then tags,
then the `.lrc` / `.ttml` file from the lyrics folder); TTML word-by-word
highlight and glow on the word being sung; enhanced LRC word tags; duet
lines on the left and right; background vocals smaller, dimmer and hidden by
their switch; lines far from the active line blurring; each font size and
highlight style; tapping a line to seek; immersive mode hiding the controls
after the chosen delay while a song plays and a tap showing them again; the
edit sheet: importing a file, editing text, the four sync offset buttons and
their total, searching and tapping a match, copying, resetting imported
lyrics, saving and cancelling; "Import lyrics file" and "Search lyrics
folder" when a song has no lyrics (and the note when no folder is chosen);
the new Lyrics card in Settings → Appearance with all choices surviving a
restart; and the lyrics share card still working.

## Segment 14: Artwork, palette extraction, themes and app icons

- Artwork sources: embedded cover, folder cover files, local artist images;
  low-RAM decoding and the album-art cache size cap.
- Palette extraction from cover art: app and Now Playing colours, palette
  styles, accuracy option, cached art themes, cover-colour backgrounds and
  blurred cover background.
- Themes: dynamic colour, AMOLED true black, theme presets, light/dark/system,
  global Now Playing theme; blur settings (master off, blur on player open,
  blur behind navigation).
- 5 alternate app icons, themed icon support and PNG icon export.

**Files:** `artwork/PaletteLogic.kt` (palette extraction, accuracy,
palette cache text and trimming, gradients), `artwork/ArtworkLogic.kt`
(sources, folder and artist keys, candidates, cache key, folder label),
`artwork/ThemeLogic.kt` (Now Playing background and blur settings, theme
presets, app icon list), `artwork/ArtCacheFiles.kt` (cache trimming),
`artwork/ArtworkLoader.kt` (embedded, folder and artist reads, bounded
decoding, memory cache, palette read), `artwork/ArtworkFolderScanner.kt`
(SAF scan), `artwork/ArtThemeSession.kt` (current palette and app seed),
`artwork/AppIcons.kt` (alias switching and PNG export),
`library/ArtCache.kt` (disk cache with the size cap),
`ui/ArtworkSettings.kt` (Theme, Now Playing, App icon and Artwork cards),
`ui/Common.kt` (album art and backdrop), `ui/AppShell.kt`,
`ui/SettingsScreen.kt`, `ui/ShareCardSheet.kt`, `share/ShareCardRenderer.kt`,
`playback/TrackArtworkLoader.kt`, `settings/AppSettings.kt`,
`MainActivity.kt`, five new adaptive icon XMLs and five foreground vectors,
`AndroidManifest.xml` (six launcher aliases), `app/build.gradle.kts` and
`gradle/libs.versions.toml` (Coil removed).

Tests: `ArtworkSegment14Test` (16) covers palette extraction (dominant,
light and dark, default fallback, High accuracy), palette text and cache
(newest first, cap, file change time), gradients and blending, cover file
names and priority, folder and artist keys, artwork candidates and source
switches, cache keys, artwork and Now Playing settings round trips, theme
mode resolution, presets and icons, and cache trimming. The existing tests
still pass. On the JVM only the logic runs; the loaders, SAF folder picker,
bitmap decoding, launcher aliases, PNG export and the blur need a device.

Check on device: embedded covers showing from audio files; folder cover
files and local artist images from the chosen artwork folder; each source
switch; Low-RAM artwork; Scan now and its status; the album-art cache limit,
used space and Clear cache; cover-art colours in the app updating with the
song; Standard and High accuracy; every theme preset; System, Light and Dark;
Dynamic colour; AMOLED true black; the three Now Playing backgrounds; Global
Now Playing theme; blur off, blur on open and blur behind navigation; all six
launcher icons (including the themed icon and the launcher delay); Export
icon as PNG in Pictures/GlassPlayer; the share card cover; the notification
and lock screen cover; and the Lyrics backdrop following the same choices.

## Segment 15: Now Playing and app-wide UI polish

Status: done in this change.

- Material 3 Expressive wavy sliders, shape morphs and expressive controls.
- Now Playing: configurable buttons and order; play/pause shape (3 shapes,
  optional spin); mini-player progress styles (4); double-tap the left or
  right side of the art to seek 10 seconds; quality chip and file info (codec,
  bitrate, sample rate, bit depth, channels, path); source and output chips;
  equaliser shortcut; album carousel.
- Seek bar styles: Wavy, Waveform (loudness bars for local songs) and Flat.
- Gestures: predictive back, tap the background to close the player,
  mini-player swipe to skip, swipe song rows to queue or play next, song-tap
  action (play now / play next / add to queue / ask), haptics.
- Layout: tablet and foldable split layouts; bottom nav, rail or sidebar;
  compact mode; navigation-bar corner radius with live preview; interface
  scale; smooth corners; scrollbar toggle; system font.
- Mini-player: progress styles (Line, Wave, Segmented, Dots), compact
  size, smooth corners and swipe left or right to change song.
- Settings: new Appearance cards Now Playing look, Now Playing buttons,
  Mini-player, Gestures and Layout; all stay in their section and are saved.

**Files:** `ux/UxLogic.kt`, `ux/UxSettingsStore.kt`, `ux/MediaInfoLogic.kt`,
`ux/AudioFileInspector.kt`, `ux/WaveformStore.kt`, `ui/UxComponents.kt`,
`ui/UxSettings.kt`, `ui/NowPlayingScreen.kt`, `ui/NowPlayingParts.kt`,
`ui/AppShell.kt`, `ui/ShellPanes.kt`, `ui/SongControls.kt`,
`ui/SettingsScreen.kt`, `ui/theme/Theme.kt`, `ui/theme/Type.kt`,
`MainActivity.kt` and `AndroidManifest.xml`.

Tests: `UxSegment15Test` (43) covers settings encode/decode and sanitising,
action order and hidden buttons, album carousel grouping and pages, chip
labels, file info labels, waveform builder and 16-bit PCM decoding, swipe
thresholds, double-tap seek, navigation layouts, sidebar width, smooth
corners, segmented progress and interface scales. The existing tests still
pass. On the JVM only the logic runs; the carousel, double-tap seek, waveform
decode, file info inspection, predictive back, rail/sidebar/split layouts,
haptics, swipes, corner preview, interface scale, system font and scrollbar
need a device.

Check on device: swipe the album carousel and tap another album's art or Play
album; double-tap the left and right of the art to seek 10 seconds back and
forward; the quality chip and File info sheet (codec, bitrate, sample rate,
bit depth, channels, size, path); the Wavy, Waveform and Flat seek bars and
scrubbing the waveform; reordering and hiding action buttons; the three
play/pause halo shapes and the spin; each mini-player progress style, compact
size and swipe to skip; song row tap actions, Ask dialog and row swipes;
predictive back and background tap to close; bottom bar, rail, sidebar and
split pane at phone, tablet and foldable widths; dock corner radius preview,
smooth corners, interface scale, system font and the Settings scrollbar; and
haptic feedback on main controls.

## Segment 16: Glance widgets

Status: done in this change.

- Widgets: 4x1 bar, 4x2 full controls with shuffle and repeat, 2x2 grid, pill
  (2x1 and 4x1) and the live lyrics widget (current and next synced line).
- All widgets follow the cover palette.
- Widget state and controls map to the same `PlaybackService` and media session.
- **Glance widgets** (`widget/GlassWidgets.kt`, `widget/WidgetContent.kt`):
  five Glance widgets and their home-screen receivers, using Glance 1.2.0.
  Bar shows cover art, song, progress line, play/pause and next; Controls
  shows cover, song, progress with times, shuffle, previous, play/pause, next
  and repeat; Grid shows cover, song, progress and previous/play/next; Pill
  grows from 2x1 (cover, song, play/pause) to 4x1 (adds previous and next);
  Live lyrics shows the current synced line, the next line, the song line and
  play/pause, with a short note for plain or missing lyrics. Controls, Pill
  and Live lyrics use responsive sizes. A widget with no saved song shows a
  Glass Player label and a Tap to open note. They draw from local data only.
- **Snapshot, palette and lyrics** (`widget/WidgetLogic.kt`,
  `widget/WidgetStore.kt`, `widget/WidgetPlaybackController.kt`,
  `widget/WidgetRefresh.kt`): `WidgetPlaybackController` runs inside
  `PlaybackService` and saves the song, playing state, position, duration,
  shuffle, repeat, cover palette and live lyric lines in a local snapshot
  (`glass_player_widgets` preferences). It reads the cover palette from local
  cover art and lyrics through `LyricsSource` (imported or edited text, tags,
  then the lyrics folder), ticks every 250 ms to move the lyric lines while
  music plays, and redraws all widgets. A fresh service keeps the last saved
  song with `isPlaying=false` so the widget's Play button can restore the last
  queue; an emptied queue clears the widgets. No network code is used.
- **Controls and modes** (`widget/WidgetActions.kt`, `widget/WidgetCommands.kt`,
  `widget/WidgetPinner.kt`, `player/PlaybackSync.kt`,
  `playback/PlaybackService.kt`, `player/PlayerController.kt`): widget buttons
  open short-lived `MediaController` connections to `PlaybackService` and use
  play/pause, next, previous and custom widget commands for shuffle and
  repeat. Shuffle uses the saved scope, rules and original order; repeat
  cycles Off → All → One → Off and is saved. `PlaybackSync` keeps the app's
  queue and mode buttons in step after a widget changes them, and the app
  sends its shuffle state to the widgets. With no queue in the service, Play
  sends `tilePlayMusic` to restore the saved last queue.
- **Settings** (`ui/WidgetSettings.kt`, `ui/SettingsScreen.kt`,
  `MainActivity.kt`): the new Widgets card sits in Settings → Appearance after
  Lyrics. It has Follow cover palette (on by default), Show next line (on by
  default) and an Add button for each widget that asks the launcher to pin it
  (`AppWidgetManager.requestPinAppWidget`). When the launcher cannot pin
  widgets, the card shows a note on adding widgets from the launcher. Choices
  are saved and redraw all widgets at once. The five receivers and their
  `widget_*_info.xml` metadata are in `AndroidManifest.xml`.

**Files:** `widget/WidgetLogic.kt`, `widget/WidgetStore.kt`,
`widget/WidgetRefresh.kt`, `widget/WidgetCommands.kt`,
`widget/WidgetPlaybackController.kt`, `widget/WidgetActions.kt`,
`widget/WidgetContent.kt`, `widget/GlassWidgets.kt`, `widget/WidgetPinner.kt`,
`ui/WidgetSettings.kt`, `player/PlaybackSync.kt`, `player/PlayerController.kt`,
`playback/PlaybackService.kt`, `ui/SettingsScreen.kt`, `MainActivity.kt`,
`AndroidManifest.xml`, `res/values/strings.xml`, five `res/xml/widget_*_info.xml`
files, eight `res/drawable/ic_widget_*.xml` icons, `app/build.gradle.kts` and
`gradle/libs.versions.toml` (Glance 1.2.0).

Tests: `WidgetSegment16Test` (31) covers the five widget kinds and labels,
widget settings defaults, encode/decode and bad input, snapshot fields, text
escaping, clamping, palette round trip, snapshot-to-track conversion, progress
clamping, widget colours from the cover palette and fallback, live lyric lines
(no lyrics, plain lyrics, before the first line, current and next line, last
line, next line off, background vocals and blank lines) and pill compact
width. The existing tests still pass. On the JVM only the logic and text run;
the widget rendering, pin flow, buttons, media session controls, live lyric
ticks and Settings card need a device.

Check on device: add each widget from Settings → Appearance → Widgets and from
the launcher's widget list (including a launcher that cannot pin widgets);
each widget's layout at 2x1, 4x1, 2x2, 4x2 and wider sizes; cover art and the
fallback note; cover-palette colours with Follow cover palette on and off;
Play, pause, next, previous, shuffle and repeat from each widget and the app
staying in step; the widget Play button restoring the saved last queue after
the service stops; the empty state; live lyrics moving with the current and
next synced line while music plays, the next-line switch, plain and missing
lyric notes; and widget updates after a restart.

## Segment 17: Onboarding, info and languages

Status: done in this change.

- Setup wizard, splash screen, What's New panel, About, open-source licences,
  changelog, device capabilities, experimental settings and performance
  recorder.
- 15 languages with an in-app picker and correct plural forms.
- **Onboarding and splash** (`onboarding/OnboardingLogic.kt`,
  `onboarding/OnboardingStore.kt`, `ui/SplashScreen.kt`, `ui/SetupWizard.kt`,
  `MainActivity.kt`): the in-app splash screen (app icon, name, tagline and a
  progress ring) stays up for at least 650 ms and until the playback service
  connects. Fresh installs then see a plain Material five-step setup wizard:
  Welcome, Language, Look (System / Light / Dark theme chips saved through
  `AppSettings.setThemeMode`), Music (runtime buttons for `READ_MEDIA_AUDIO`
  and `POST_NOTIFICATIONS` with granted marks) and Ready, with a step counter,
  progress bar, Back, Next, Skip and Finish. The wizard page is saved so a
  language change (which recreates the activity) resumes on the same page.
  Finishing or skipping marks setup done and notes the installed version; an
  existing install without a saved flag counts as set up, so an upgrade from
  1.0 goes straight to the app and shows What's New once. The wizard can be
  reopened from Settings → About, and Back from the wizard or an info panel
  returns to Settings. `AppShell` and `SettingsScreen` keep the tab, overlay
  and panel state across the language-change recreation with
  `rememberSaveable`.
- **Version, What's New and changelog** (`app/build.gradle.kts`: versionCode
  2 / versionName "1.1"; `info/InfoLogic.kt`, `ui/InfoPanels.kt`):
  `APP_CHANGELOG` lists 1.1 (2026-12-24) and 1.0 (2026-12-23); `releaseFor`
  matches exact, `v`-prefixed and build-suffixed versions. The What's New
  dialog shows the translated highlights of the installed release with Done
  and Full changelog; closing it notes the version so it does not open again.
  The changelog panel lists every release with translated bullet arrays
  (`changelog_1_1`, `changelog_1_0`).
- **About, licences and device capabilities** (`ui/InfoPanels.kt`,
  `info/DeviceCapabilitiesCollector.kt`, `info/InfoLogic.kt`): the About card
  shows the app name, version (from the package), tagline, credit and licence
  note, plus buttons for What's New, Changelog, Open-source licences, Device
  capabilities and Open setup wizard. The licences panel lists Glass Player,
  Material Glass, Material Kolor, Jetpack Compose / Media3 / Glance / AndroidX,
  Material Icons, Phosphor Icons and Kotlin with their licence family (MIT or
  Apache 2.0) and copyright line, and points to the LICENSE and NOTICE files.
  The device capabilities panel reads everything locally: device and Android
  version, media audio outputs (reusing the Segment 7 output helpers), output
  sample rate, frames per buffer, low-latency audio feature, rhythm haptics
  and equaliser support, common decoder formats (MP3, AAC, FLAC, Opus, Vorbis,
  WAV, ALAC) and decoder count, battery optimisation state, memory and
  storage. No network code is used.
- **Experimental settings and performance recorder**
  (`info/ExperimentalLogic.kt`, `info/ExperimentalStore.kt`,
  `info/PerformanceRecorder.kt`, `ui/ExperimentalSettings.kt`,
  `ui/InfoPanels.kt`, `ux/WaveformStore.kt`, `ui/NowPlayingScreen.kt`,
  `ui/Common.kt`, `ui/AppShell.kt`, `artwork/ArtThemeSession.kt`): the
  Experimental card sits in Settings → Playback tools after Equaliser. It has
  High-detail waveform (96 bars instead of 48; clears the decoded waveform
  cache and bumps the store version) and Performance recorder (off by default,
  saved in `glass_player_experimental`). The recorder keeps timings for app
  start, library load, artwork load and cover palette load, and counters for
  artwork loaded, palettes computed, palette cache hits and library loads, in
  memory only. Turning it off keeps recorded data but stops new records;
  Reset clears it. The recorder panel refreshes every second, shows localized
  timing names, run counts (`plural_runs`) and average / longest / last times,
  and has Reset and Copy report (plain text to the clipboard). Nothing leaves
  the phone.
- **Languages and plurals** (`i18n/LanguageLogic.kt`, `i18n/AppLocaleStore.kt`,
  `ui/LanguageSettings.kt`, `ui/SetupWizard.kt`, `res/xml/locales_config.xml`,
  `AndroidManifest.xml`, `res/values*/strings.xml`): the picker offers System
  default, English and 15 translated languages: Arabic (RTL), Chinese
  Simplified, Czech, French, German, Indonesian, Italian, Korean, Norwegian
  Bokmål, Portuguese (Brazil), Russian, Slovak, Spanish, Turkish and
  Vietnamese. The Language card sits in Settings → Appearance after Theme and
  the same picker is in the setup wizard. `AppLocaleStore` saves the tag and
  applies it through Android's per-app `LocaleManager`; `locales_config.xml`
  and `android:localeConfig` expose the same 16 tags to the system. The 125
  Segment 17 strings (including Settings section headings and card titles),
  two changelog arrays and `plural_runs` / `plural_audio_outputs` live in the
  base file and all 15 locale folders. Plural categories follow CLDR:
  one/other for English, German, Norwegian and Turkish; all six for Arabic;
  one/few/many/other for Czech, Slovak and Russian; one/many/other for
  Spanish, French, Italian and Portuguese; other only for Indonesian, Korean,
  Vietnamese and Chinese. Arabic RTL comes from the existing
  `supportsRtl="true"`. Older screens outside Segment 17 still use English
  text; translating them is left for a later pass.
- **Offline and splash theme** (`AndroidManifest.xml`, `res/values/themes.xml`,
  `res/values/colors.xml`): no network code and no `INTERNET` or
  `ACCESS_NETWORK_STATE` permission; server lyrics and LRCLIB stay off. The
  launch theme sets the splash window background `#0B1B2B` and the animated
  icon to `ic_launcher_foreground`; the in-app splash uses plain Material.

**Files:** `i18n/LanguageLogic.kt`, `i18n/AppLocaleStore.kt`,
`onboarding/OnboardingLogic.kt`, `onboarding/OnboardingStore.kt`,
`info/InfoLogic.kt`, `info/ExperimentalLogic.kt`, `info/PerformanceRecorder.kt`,
`info/ExperimentalStore.kt`, `info/DeviceCapabilitiesCollector.kt`,
`ui/SplashScreen.kt`, `ui/SetupWizard.kt`, `ui/LanguageSettings.kt`,
`ui/ExperimentalSettings.kt`, `ui/InfoPanels.kt`, `ui/SettingsScreen.kt`,
`ui/AppShell.kt`, `ui/NowPlayingScreen.kt`, `ui/Common.kt`,
`artwork/ArtThemeSession.kt`, `ux/WaveformStore.kt`, `MainActivity.kt`,
`AndroidManifest.xml`, `app/build.gradle.kts`, `res/values/colors.xml`,
`res/values/themes.xml`, `res/values/strings.xml`, `res/xml/locales_config.xml`
and the 15 `res/values-*/strings.xml` files.

Tests: `Segment17Test` (34) covers the language catalog and tag matching
(including regional, legacy `id` / `no` and unknown tags), plural categories
and quantity samples for every language, onboarding state for fresh installs,
upgrades and explicit flags, What's New and setup transitions, splash timing,
changelog release matching, licence coverage, byte / sample-rate formatters
and decoder format order, experimental encode/decode/defaults, waveform bar
count, performance recorder timing statistics, counters, reset,
 enabled/disabled behaviour, `timed` and report text, plus resource checks for
all 16 locales: every new string is present with the same placeholders as
English, both changelog arrays have the right item counts, both plurals
include every CLDR category for the locale, `locales_config.xml` lists all 16
tags and the manifest has no `INTERNET` permission and declares the locale
config. The existing tests still pass. On the JVM only the logic and resource
files run; the splash, wizard pages, permission prompts, theme chips, live
language switch and Activity recreation, About / What's New dialogs, panels,
recorder panel, clipboard copy, RTL layout and Settings navigation need a
device.

Check on device: fresh install shows splash then the five-step wizard; Skip
and Finish open the app without What's New; upgrading from version 1.0 shows
What's New once and not again; language change from Settings and from the
wizard switches language at once, keeps Settings open and resumes the wizard
on the same step; Arabic lays out right to left; System default follows the
phone language; each Settings → Appearance → Language entry shows its native
name; both permission buttons in the wizard and the notification prompt after
setup; About version reads 1.1 (2); What's New, Changelog, licences, device
capabilities and setup wizard open and close from Settings → About; Android
Back from a panel returns to Settings; the Experimental waveform switch
changes the seek bar from 48 to 96 bars; performance recorder off/on, timings
appear after start / library load / artwork load / palette load, Reset clears,
Copy report copies; and the device capabilities values match the phone.

## Segment 18: Backup and restore

- Export and import plain or passphrase-protected backups: preferences,
  playlists, favourites, bookmarks, lyrics, transitions and stats.
- Validation, grouped warnings and restore history; likes are restored by
  matching title, artist and album.
- **Backup file and Settings card** (`backup/BackupJson.kt`,
  `backup/BackupLogic.kt`, `backup/BackupStore.kt`, `ui/BackupSettings.kt`,
  `ui/SettingsScreen.kt`): the Backup and restore card sits in Settings →
  About after the About card (plain Material, English text like the other
  older Settings cards; the 15 Segment 17 locales are unchanged). Export and
  Import use Android's system file picker (`CreateDocument` and
  `OpenDocument`). A plain backup is indented, readable JSON with format
  marker `glass-player-backup`, version 1 and the groups `preferences`,
  `playlists`, `favourites`, `bookmarks`, `lyrics`, `transitions` and `stats`.
  The suggested file name is `glass-player-backup-YYYYMMDD-HHmmss.json`. No
  network code is used; the backup goes only to the file the listener picks.
- **What is saved**: preferences are the main settings file by value type
  (strings, ints, longs, floats, booleans) plus the look / gesture / layout
  settings, experimental settings, widget look settings and app language.
  Caches (`art_palette_cache`, `analysed_loudness`), playback session state
  (`last_queue`, `shuffle_enabled`, `shuffle_original_order`) and the data
  groups with their own sections (`playlists`, `smart_playlists`,
  `listening_stats`, `bookmarks`, `imported_lyrics`, `crossfade_rules`) are
  left out of the preference buckets (`AppSettings.backupExcludedKeys`).
  Playlists and smart playlists, bookmarks, imported and edited lyrics,
  custom song-pair transitions and listening stats use their existing text
  codecs. Favourites are saved as title, artist, album and original track id.
- **Likes restored by song details**: every favourite with a title and artist
  is matched against the current library by title, artist and album, ignoring
  case and extra spaces. Every local song with that triple is liked,
  duplicates included. Favourites without a title or artist, and favourites
  with no local match, are skipped and counted in the Favourites warnings.
  The matched likes replace the saved likes.
- **Passphrase protection** (`backup/BackupCrypto.kt`): with a passphrase the
  plain backup JSON is encrypted with AES-256-GCM (128-bit tag) under a
  256-bit key derived with PBKDF2-HMAC-SHA256 (120,000 iterations) and a fresh
  random 16-byte salt and 12-byte IV. The outer file is JSON with format
  marker `glass-player-backup-protected`, version 1, the cipher and KDF
  names, iteration count and Base64 salt, IV and ciphertext. A wrong
  passphrase and damaged data both fail the GCM check; an unusable envelope
  is an invalid format. A lost passphrase cannot be recovered. An empty
  passphrase writes a plain backup; a plain backup ignores a typed passphrase.
- **Validation and grouped warnings**: opening checks the JSON, format
  marker, version 1, the encrypted envelope and the required sections. Errors
  are `InvalidFormat`, `NotBackup`, `UnsupportedVersion`, `PassphraseRequired`
  and `WrongPassphraseOrDamaged`, each with a message. Skipped or missing
  items become `BackupWarning` counts grouped by category (Preferences,
  Playlists, Favourites, Bookmarks, Lyrics, Transitions, Stats): skipped
  preference values, invalid playlist / bookmark / lyric / transition / stat
  records, duplicate playlists, invalid favourite entries, likes without a
  title or artist, unmatched likes, and songs not in the library for
  playlists, bookmarks, lyrics, transitions and stats. Import first shows a
  preview dialog with the restore counts and the grouped warnings; nothing
  changes until Restore is tapped, and Cancel closes the preview.
- **Restore behaviour and history** (`backup/BackupStore.kt`,
  `settings/AppSettings.kt`, `settings/LikedStore.kt`,
  `playlist/PlaylistStore.kt`, `bookmarks/BookmarkStore.kt`,
  `lyrics/ImportedLyricsStore.kt`, `stats/StatsStore.kt`,
  `ux/UxSettingsStore.kt`, `info/ExperimentalStore.kt`,
  `widget/WidgetStore.kt`): restore replaces the saved preference values,
  likes, playlists, bookmarks, imported lyrics, transitions and stats, reloads
  the stores, saves a history entry, then applies the backup language last
  through Android's per-app locale manager (which can recreate the activity).
  Restore history is kept in the `glass_player_backup` preferences file as
  JSON, newest first, at most 20 entries: time, file name, plain or protected,
  restore counts per group and skipped or missing item count. The card lists
  the history and has Clear history.

**Files:** `backup/BackupJson.kt`, `backup/BackupCrypto.kt`,
`backup/BackupLogic.kt`, `backup/BackupStore.kt`, `ui/BackupSettings.kt`,
`ui/SettingsScreen.kt`, `settings/AppSettings.kt`, `settings/LikedStore.kt`,
`playlist/PlaylistStore.kt`, `bookmarks/BookmarkStore.kt`,
`lyrics/ImportedLyricsStore.kt`, `stats/StatsStore.kt`,
`ux/UxSettingsStore.kt`, `info/ExperimentalStore.kt`,
`widget/WidgetStore.kt`, `README.md` and `docs/roadmap.md`.

Tests: `Segment18Test` (32) covers the JSON reader and writer (escapes, numbers,
nesting, byte-order mark, malformed text), the plain backup round trip with
every group and counts, the empty backup, plain backups ignoring a passphrase,
the protected backup round trip with fresh salt / IV, the missing passphrase,
wrong passphrase and damaged data, bad encrypted envelopes, payload validation
and crypto round trip, invalid files and versions, title / artist / album like
matching (case and spaces, duplicates, blank album, missing details, unmatched,
unknown songs), building favourites from liked ids, missing-song warnings for
every group, skipped and invalid record warnings, duplicate playlists, invalid
preference buckets, warning grouping and ordering, warning and error text,
preference buckets by type with exclusions, backup excluded keys, file name
formatting, restore history limits and round trip, broken history entries and
the restore counts summary. The existing tests still pass. On the JVM only the
pure logic runs; the system file picker, file read and write, SharedPreferences
export and restore, store reloads, activity recreation on language change, the
preview dialog, history list and the Settings card layout need a device.

Check on device: open Settings → About → Backup and restore; export a plain
backup, change some settings, playlists, likes, bookmarks, lyrics, a
transition and listening stats, then import the file, check the preview counts
and warnings, tap Restore and confirm every group came back; like a song on
another device or after a library rescan and confirm the like returns by
title, artist and album; export with a passphrase, confirm the file has no
readable song titles, import with no passphrase (asks for one), with a wrong
passphrase (error) and with the right one (restores); tamper a protected file
and confirm it is rejected; import a bad or newer-version file and confirm
the error; confirm missing songs are grouped under the right headings in the
preview and nothing changes on Cancel; restore twice and check the restore
history entries and Clear history; set the backup language to another
language and confirm the app switches and returns to Settings; confirm there
is no network use and no INTERNET permission.
