# Glass Player

A local, offline music player for Android 14+ that shows off the liquid glass
components from [Material Glass](https://github.com/Rahkeen/MaterialGlass) in a
real app. Built by MOH ([@Moh23rd](https://github.com/Moh23rd)).

It plays the audio files on your phone through MediaStore. No network, no
accounts, no ads, no analytics.

## What's inside

**Library**
- Every local audio file from MediaStore (title, artist, album art via Coil,
  duration). Asks for `READ_MEDIA_AUDIO` at runtime on Android 13+.
- Search field that filters by title, artist or album.
- Empty, loading and no-match states, with an "Allow access" button and a link
  to app settings when permission is missing.
- Glass controls: search and settings `GlassIconButton`s in the header, a
  "Play all" / "Shuffle all" `GlassSplitButton`, a sort `GlassFabMenu`
  (Title, Artist, Recently added), and a long-press `GlassRadialMenu` on each
  song (Play next, Add to queue, Share, Details).
- Calm theme gradient backdrop with soft blurred color blobs, so the glass
  reads well. The list itself is not glass.

**Now Playing**
- Large album art with a blurred, darkened copy of the art as the full-screen
  backdrop.
- Top bar: `GlassHorizontalFloatingToolbar` with a back FAB, the track title
  and a queue button.
- `GlassMediaControls` for play/pause, previous (restarts the track after 3
  seconds) and next.
- Shuffle and repeat (off / all / one) toggles in a `GlassButtonGroup`, next
  to lyrics, sleep timer, playback speed and A-B repeat
  `GlassIconButton`s.
- Sleep timer sheet (from the glass bedtime button): 15, 30, 45 or 60 minute
  presets, a custom time (1 to 1440 minutes), and "stop at end of this song".
  A countdown shows the time left and lets you pause or resume the timer, add
  5 minutes, cancel, or turn the 10-second fade-out on or off. A small dot on
  the button marks an active timer. The fade-out choice is saved.
- Seek bar uses Material's wavy progress indicator, not glass, with current
  and total time.
- Playback speed sheet (from the speed button): presets, a fine-tune slider
  and a typed value from 0.25x to 3x in 0.05 steps, with a "This song only"
  switch. A-B repeat sheet (from the loop button): set A, set B (at least
  half a second after A), move or clear the marks, and the live position. A
  small dot marks each button while its tool is active.

**Queue**
- Its own screen on a calm gradient backdrop. Tap a song to jump to it, or
  remove it with the close button on the row. Clear the whole queue from the
  top bar. The playing track is marked in the primary color.
- Queue history (in Settings): with the switch on, the songs played before the
  current one show above it under "Played". Tap one to play it again, or clear
  the history. The list keeps the newest 50 songs, skips an immediate repeat
  and drops a song when it is removed from the queue.

**Lyrics**
- Its own screen over the blurred album art. It reads lyrics embedded in the
  audio file: ID3v2 USLT / TXXX (MP3), Vorbis comments (FLAC) and the `©lyr`
  atom (MP4 / M4A).
- Timed lines (LRC) follow playback: the active line is bright and bold, the
  list scrolls to it, and tapping a line seeks to it. Plain lyrics show as
  left-aligned text. Songs without lyrics show a short explanation.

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
- Song pair transitions: in Settings pick a first song and the song that
  follows it, then choose a length and curve or "No crossfade". A pair rule
  applies only when the first song ends by itself and the second one follows,
  and it overrides the default: it can force a crossfade while crossfade is
  off, or play that pair gaplessly while it is on. Rules can be edited, deleted
  and added from Settings.
- A media notification with play/pause, previous and next, and lock screen
  controls. They stay in sync with the in-app controls, which use a
  `MediaController` to the same session.
- The notification and the lock screen show the cover art from the picture
  embedded in the audio file (the same art as the app), or a plain icon when
  the file has none.
- Play/pause fade: the volume ramps in on play and out on pause over 100 ms,
  250 ms, 500 ms or 1 s (or Off), chosen in Settings. It applies to the app,
  the notification, the lock screen and headset buttons, and Pause answers at
  once.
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

**Settings**
- Its own screen with appearance, playback notes and about.
- Light / dark switch, a seed color picker (the Material Glass seed list,
  plus the wallpaper's dynamic colors) and a palette style picker (Calm,
  Expressive, Vibrant, Mono). The default seed is blue. Choices are saved.
- Material 3 Expressive via Material Kolor, animated color roles.
- Playback settings: play/pause fade length, the crossfade switch, length,
  curve, the smart crossfade switch and song-pair transitions, and the circular
  queue switch.
- Playback tools card: skip silence, the Previous button choice, auto-play on
  skip and queue history. Choices are saved.

## All 7 glass components

| Component | Where it is used |
|---|---|
| `GlassMediaControls` | Now Playing: play/pause, previous, next |
| `GlassSplitButton` | Library: "Play all" with a shuffle toggle side |
| `GlassButtonGroup` | Now Playing: shuffle and repeat toggles |
| `GlassIconButton` | Library: search, settings, clear search; Now Playing: lyrics, sleep timer |
| `GlassFloatingToolbar` | Top bars: Now Playing (back, title, queue); Queue (back, clear); Lyrics; Settings |
| `GlassFabMenu` | Library: sort options (Title, Artist, Recently added) |
| `GlassRadialMenu` | Library: long-press a song (Play next, Add to queue, Share, Details) |

The design rules stay as Material Glass wrote them: glass only on fixed,
floating controls and never on scrolling list content, one press formula
(`PressShape`), merging only while traveling, the wavy Material indicator for
progress. See [docs/appearance.md](docs/appearance.md) and
[docs/motion.md](docs/motion.md).

## Roadmap

Upcoming features are split into 18 segments in [docs/roadmap.md](docs/roadmap.md).
Segments 1 (gapless playback, play/pause fade and circular queue), 2 (crossfade
and song-pair transitions), 3 (tempo-matched smart crossfade) and 4 (playback
tools: skip silence, A-B repeat, playback speed, Previous button, auto-play on
skip and queue history) are done; each later segment starts only after the one
before it has a green CI run.

## Project layout

```
app/src/main/java/
  dev/moh23rd/glassplayer/        the app: MainActivity, data/, library/, lyrics/,
                                  playback/, player/, settings/, ui/
  dev/supergooey/materialglass/   from Material Glass, unchanged packages:
    glass/                        the rendering engine: GlassScope, Modifier.glass, AGSL shader
    components/                   the 7 glass components, PressShape, PressSpring
    ui/theme/                     MaterialGlassTheme, ThemeSettings, seeds, type
```

The glass engine and components keep their original package names so they stay
close to the source. Small changes:

- `GlassMediaControls` side icons are previous / next instead of replay-10 /
  forward-10.
- The two `R` references point at the new app's namespace.
- `ui/theme/Theme.kt`: the default seed is blue and the theme state is shared
  by the app's screens.
- `ui/theme/Type.kt`: the stock M3 type scale in the platform's system font.
  Material Glass's bundled Google Sans Flex / IBM Plex Mono files are left out
  to keep the APK small.
- No binary files in the repo: `gradlew` is a small readable launcher that
  downloads Gradle 9.5.0 (from `gradle/wrapper/gradle-wrapper.properties`) on
  first use and caches it under `~/.gradle`, and the launcher icon is the
  adaptive vector icon only.

## Build and test

Requires JDK 17+ (CI uses 21), `curl` or `wget` and `unzip` on the first run
(for Gradle), and the Android SDK with platform 37.1 and build tools 37.0.0.
`minSdk` is 34 (Android 14+), `compileSdk` is 37.1. The first `./gradlew` run
downloads Gradle 9.5.0 into `~/.gradle`.

```sh
./gradlew :app:testDebugUnitTest     # unit tests for time formatting, library sort/filter, queue logic, playback fades, crossfade curves and pair rules, smart crossfade and BPM tag reading, playback tools (Previous button, auto-play on skip, speed, A-B repeat, queue history), lyrics parsing, tag reading and sleep timer logic
./gradlew :app:assembleDebug         # debug APK at app/build/outputs/apk/debug/app-debug.apk
```

Install on a connected phone:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

CI (`.github/workflows/build.yml`) runs on every push and on manual dispatch.
It runs the unit tests, builds the debug APK, and uploads it as the
`glass-player-apk` artifact.

### Optional release signing

Without secrets, release builds are signed with the debug key. To sign release
builds with your own key, add these repository secrets:

| Secret | What it is |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | base64 of your keystore file |
| `RELEASE_KEYSTORE_PASSWORD` | keystore password |
| `RELEASE_KEY_ALIAS` | key alias |
| `RELEASE_KEY_PASSWORD` | key password |

CI then also builds and uploads `glass-player-release-apk`.

## Credits and license

The glass engine, the glass components, the press physics, the theme setup and
the design rules come from **Material Glass** by **Rikin Marfatia**
(https://github.com/Rahkeen/MaterialGlass), MIT License, Copyright (c) 2026
Rikin Marfatia. See [LICENSE](LICENSE) and [NOTICE](NOTICE).

Also from Material Glass: Material Kolor for animated color schemes, Google
Sans Flex and IBM Plex Mono under the SIL Open Font License (not bundled in
Glass Player), and Phosphor Icons (MIT) for the radial menu icons.

Glass Player itself is MIT licensed.
