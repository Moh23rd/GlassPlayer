# Glass Player — Roadmap

Glass Player is an offline Android music player for local audio files. It has no network, no account, no ads, no analytics and no telemetry, and it asks for no Internet permission. It is built with Kotlin, Jetpack Compose and AndroidX Media3 (ExoPlayer and MediaSession), and keeps the glass look: white on deep black with translucent surfaces from the vendored material-glass library (MIT) in `dev.supergooey.materialglass`. The list is built so that every segment leaves the app compiling, with its pure logic covered by JVM unit tests and the debug APK built.

## Status

| # | Segment | Status |
|---|---------|--------|
| 1 | App foundation | Done |
| 2 | Crossfade and custom transitions | Done in this change |
| 3 | Gapless and silence trimming | Planned |
| 4 | Equalizer and bass boost | Planned |
| 5 | ReplayGain and volume normalisation | Planned |
| 6 | Playback speed and pitch | Planned |
| 7 | Folder browser | Planned |
| 8 | Tag editor | Planned |
| 9 | Playlists | Planned |
| 10 | Search and smart filters | Planned |
| 11 | Play history and statistics | Planned |
| 12 | Advanced lyrics | Planned |
| 13 | Queue panel and drag reorder | Planned |
| 14 | Widgets and quick settings tile | Planned |
| 15 | Android Auto and Bluetooth | Planned |
| 16 | Backup and restore | Planned |
| 17 | Themes and appearance | Planned |
| 18 | Accessibility and localisation | Planned |

## Segment 1 — App foundation (done)

- Local library scan through MediaStore, showing title, artist, album, duration and embedded artwork.
- Background playback in a `MediaSessionService` with a queue: play, pause, next, previous, seek, shuffle, repeat off/all/one and a circular queue option.
- Embedded album art shown on the media notification and the lock screen.
- Play and pause fades, lyrics (`.lrc` files and embedded lyrics), and the sleep timer: a countdown with pause, resume, +5 minutes, fade-out over ten seconds and an "end of current track" hold.
- Settings for excluded folders, library view, play/pause fade lengths, circular queue, how songs flow, seek-forward step, lyrics source and sleep fade-out.
- Glass engine and components kept in `dev.supergooey.materialglass.*`, with the MIT license, notices and credit kept. Glass is only on fixed floating controls (mini player, navigation, floating action buttons); scrolling lists and dialogs stay plain Material.
- Offline only: no network code, no accounts, no ads, no analytics, and no `INTERNET` permission.

## Segment 2 — Crossfade and custom transitions (done in this change)

Goal: when a song ends, the next song fades in while the current one fades out, instead of a hard cut. Chosen pairs of songs can get their own transition.

What is in place:

- **Crossfade switch and length:** a switch in Settings → Playback turns crossfade on or off. The fade length is chosen from 1, 2, 3 (default), 4, 5, 6, 8, 10 or 12 seconds.
- **Volume curves:** linear, equal power (the default: the incoming and outgoing songs use a sine/cosine pair, so total loudness stays constant through the fade) and smooth (an S-curve that starts and ends gently).
- **Short-track guard:** the fade is cut to fit both songs (never more than half of either song's length, and never more than 12 seconds). If it cannot fit at least one second, or either song's length is unknown or zero, the song change stays a normal hard cut or gapless transition. A fade never starts on the last 250 ms of a song, and a fade that starts late still lasts at least 300 ms.
- **Runs in the playback service:** a two-deck player (`CrossfadePlayer`) sits under the session's player. One deck plays the current song; near the end of the song the next one is prepared on the second deck. When the fade starts, the incoming deck becomes the session deck: it plays from the start and ramps up while the outgoing deck ramps down and is parked when the fade ends. Because it runs in `PlaybackService`, it keeps working with the screen off and the app's screens closed.
- **One logical player everywhere:** the media session, notification and lock screen keep talking to one player. At the start of the crossfade the session is told (with a normal auto media-item transition, a position discontinuity and the new metadata) that the next song has begun, so the notification switches to the new song at the start of the fade.
- **Works with the rest of playback:** the sleep timer (its countdown, fade-out and "end of current track" hold), audio focus, the play/pause fade, and the circular queue / repeat modes all keep working. Repeat one loops the same song with no crossfade; a single-song queue never fades into itself. While the end-of-track hold is armed no crossfade starts.
- **Audio focus:** handled once for the whole two-deck player instead of by each ExoPlayer: play requests focus, a transient loss pauses and resumes on gain, can-duck lowers the volume to 20%, and a permanent loss pauses. Headphone unplug still pauses through ExoPlayer's becoming-noisy handling.
- **Clean edits during a transition:** skipping, seeking, pausing, stopping, or editing the queue during a fade or a preload ends the fade cleanly (the incoming song stays the current one) and drops the preload, so the controls keep answering. If the incoming song is not ready in time, the fade is skipped and the change stays gapless.
- **Custom song-pair transitions:** in Settings → Playback the listener can add a transition for an ordered pair of songs ("when this song is playing" → "and then this song starts"): its own fade length, "No crossfade" (a gapless hard cut for that pair), or the default, and its own curve (or Default to follow the Settings curve). A pair rule only applies when the first song ends by itself into the second, and it replaces the main crossfade settings for that change (a saved rule also applies while the main switch is off). Up to 100 rules are kept; the list in Settings shows each rule, and tapping one opens the same dialog to edit it or delete it. Rules are saved in SharedPreferences as text lines, with bad lines skipped on load. Rules use the song's library ID, which is also the player's media ID.
- **Roadmap note:** crossfade blends the end of one song into the start of the next, so it only applies to natural end-of-song changes (auto-advance, repeat-all wrapping to the first song, and the circular queue). Manual skips remain instant.

Tests and checks:

- JVM unit tests in `CrossfadeLogicTest` cover the curve shapes and their start/end points, the equal-power constant-power sum, curve monotonicity, length sanitising, fitting to both songs, the short-track guard and unknown-length guard, the pair-rule decision (including "No crossfade", rule overriding the switch, Default curve and fitted rule lengths), rule add/update/remove and the 100-rule cap, rule storage round-trip with bad-line skipping, and the repeat-aware next-song target.
- Local check: `./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon` passes (116 tests) and builds the debug APK; CI runs the same unit tests, builds the debug APK and uploads it as the `glass-player-apk` artifact.

Check on device (not verifiable with JVM tests alone):

- Crossfade is audible and smooth with each curve and length (1–12 s), with the screen off and with the app closed.
- Short songs (including under 6 seconds) change without being cut off, and songs with unknown lengths play normally.
- A saved pair transition (custom length, custom curve, or "No crossfade") applies only when that ordered pair plays, and editing or deleting it in Settings takes effect without a restart.
- Skipping, seeking, pausing, editing the queue or clearing the queue during a fade or preload leaves one song playing correctly and the controls responsive.
- The notification and lock screen switch to the new song at the start of the fade and show embedded artwork.
- Another app taking audio focus pauses playback cleanly, playback resumes on transient gain, ducking lowers the volume, and unplugging headphones pauses.
- The sleep timer (countdown, fade-out and end-of-track hold) and the circular queue / repeat modes behave correctly with crossfade on.

## Segment 3 — Gapless and silence trimming (planned)

- Make gapless playback tight across track boundaries and add optional silence trimming at the start and end of songs.
- Pure logic: trimming decision (how much silence to skip, with a minimum and a guard for short tracks), per-track on/off and tests.
- Player: apply the trim to playback without breaking crossfade, seek positions or the duration shown.
- Settings: switch and minimum-silence length; list of trimmed songs.
- Check on device: albums rip without gaps, trims do not clip the first or last sound.

## Segment 4 — Equalizer and bass boost (planned)

- System equalizer (AudioEffect) with presets, manual bands and a bass boost, wired to the playback audio session.
- Pure logic: band layout, preset values, clamping and tests.
- Settings: preset list, band sliders, bass boost strength, enable switch.
- Check on device: changes are audible, presets differ, settings survive restart, no clipping.

## Segment 5 — ReplayGain and volume normalisation (planned)

- Per-track and per-album loudness tags (ReplayGain and R128) read from tags, with track/album mode, a pre-amp and a "prevent clipping" option.
- Pure logic: gain maths (dB to linear, clipping guard, unknown-tag fallback) and tests.
- Player: apply the track gain on song change and album gain across an album, without fighting the sleep-timer fade or crossfade.
- Settings: mode, pre-amp, clipping guard; per-track tag display.
- Check on device: quiet and loud tracks sound level-matched, no clipping on loud tracks.

## Segment 6 — Playback speed and pitch (planned)

- Speed control (0.5×–2.0×) with an optional pitch-preserving mode and a pitch shift.
- Pure logic: speed steps, clamping, label formatting and tests.
- Player: apply speed/pitch to both decks of the crossfade player so fades keep working.
- UI: speed button on the Now Playing screen and a speed sheet; setting remembered per session.
- Check on device: speed and pitch change audibly, preserve pitch works, crossfade still works at non-1× speed.

## Segment 7 — Folder browser (planned)

- Browse the library by folder with a breadcrumb path and play a folder as a queue.
- Pure logic: folder tree building, sorting, path joins, filtering and tests.
- UI: folder tab with the same list/grid views and art as the library.
- Check on device: deep folder paths open correctly, excluded folders are respected.

## Segment 8 — Tag editor (planned)

- Edit title, artist, album, track number, year and genre of local files with a safe write (temp copy then replace) and a MediaStore refresh.
- Pure logic: tag validation, field limits, diffing and tests.
- UI: edit dialog on a song, plain Material, with save and discard.
- Check on device: edits persist across restarts, other players see them, a failed write leaves the original intact.

## Segment 9 — Playlists (planned)

- Local playlists stored in the app: create, rename, delete, add/remove songs, reorder, play and shuffle.
- Pure logic: playlist model, ordering, add/remove/dedupe, storage round-trip and tests.
- Storage: SharedPreferences or a small JSON file in the app's files folder.
- UI: playlists in the library area and an "Add to playlist" action on a song.
- Check on device: playlists survive restart, edits are reflected in playback, deleted songs are skipped.

## Segment 10 — Search and smart filters (planned)

- Search across songs, albums, artists, folders and lyrics; smart filters such as recently added, most played, longest, never played and lossless formats.
- Pure logic: query matching, tokenising, filter predicates and tests.
- UI: search bar in the library and a filter sheet.
- Check on device: typing filters live, filters combine, empty states read well.

## Segment 11 — Play history and statistics (planned)

- Log plays (time, song, listened length) and show listening statistics: top songs/artists/albums, recent plays and total time.
- Pure logic: play log model, aggregation, date grouping, cap and tests.
- Storage: JSON file in the app's files folder.
- UI: history and stats screens with plain Material lists and cards.
- Check on device: plays are logged after a listen threshold, stats add up, history can be cleared.

## Segment 12 — Advanced lyrics (planned)

- Enhanced lyrics: synced line highlighting, tap a line to seek, offset adjustment, larger text, translation line display, and saving edited `.lrc` files.
- Pure logic: LRC parsing with offsets, line lookup, translation pairing and tests.
- UI: in the Now Playing lyrics view, with offset controls in Settings → Lyrics.
- Check on device: lines highlight on time, tap-to-seek works, offsets persist, edited lyrics save and reload.

## Segment 13 — Queue panel and drag reorder (planned)

- A queue panel on Now Playing: see the upcoming songs, drag to reorder, swipe to remove, tap to jump, with "play next" and "add to queue" actions.
- Pure logic: queue reorder/remove/jump operations, boundary rules, tests.
- UI: plain Material bottom sheet, not glass, because it scrolls.
- Check on device: reorder and removal during playback keep the current song playing, the panel reflects the queue.

## Segment 14 — Widgets and quick settings tile (planned)

- Home-screen widgets (small now-playing with art and play/pause; larger with next/previous) and a Quick Settings tile for play/pause.
- Pure logic: widget state mapping and tests.
- Android: AppWidgetProvider and TileService talking to the MediaSession through a MediaController.
- Check on device: widgets update on song change, play/pause from the widget and tile works with the screen off.

## Segment 15 — Android Auto and Bluetooth (planned)

- Android Auto browse tree (songs, albums, artists, folders, playlists) and Bluetooth metadata/controls.
- Pure logic: browse tree building, ID mapping and tests.
- Android: MediaBrowserService compatibility through Media3's MediaLibraryService, manifest entries and permissions.
- Check on device: the car head unit browses and plays, headset buttons and metadata work, audio focus is correct.

## Segment 16 — Backup and restore (planned)

- Export settings, playlists, saved transitions, sleep preferences and play history to a local JSON file chosen with the system file picker, and import it back with validation.
- Pure logic: serialisation, versioning, validation, merge/replace choices and tests.
- UI: Backup section in Settings with export and import buttons.
- Check on device: export then import on a clean install restores settings, a bad file is rejected without changing anything.

## Segment 17 — Themes and appearance (planned)

- Theme options beyond the glass default (glass, dark, black, dynamic colour from the wallpaper), accent colours, and a compact list option.
- Pure logic: theme model, colour derivation and tests.
- UI: Appearance section in Settings → Library with live previews.
- Check on device: switching theme restyles the whole app, glass surfaces stay readable, the choice persists.

## Segment 18 — Accessibility and localisation (planned)

- Content descriptions on every control, large text and touch targets, talkback-friendly ordering, reduced motion, and translatable strings.
- Pure logic: string resources, plural handling and tests.
- UI: audit with TalkBack and large font sizes.
- Check on device: TalkBack reads every control, large text does not clip, the app works in each language.

## How each segment is done

1. Read the code the segment touches and plan the change.
2. Write the pure logic in plain Kotlin with JVM unit tests.
3. Wire it into playback, the UI and Settings, keeping the offline and glass rules.
4. Run the unit tests and the debug build; push to `main`; wait for CI to pass and report the run and artifact links.
5. Note the device checks that unit tests cannot cover.
