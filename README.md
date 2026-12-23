# Glass Player

An offline Android music player. Glass Player plays the audio files on your device — no network, no account, no ads, no analytics, no telemetry. It is built with Jetpack Compose and AndroidX Media3, and asks for no Internet permission at all.

> **Status:** the first roadmap segment (the app foundation) is complete; the second segment adds crossfade and custom song-pair transitions. See [docs/roadmap.md](docs/roadmap.md) for the full 18-segment plan and what is done so far.

## Features

- **Local library:** scans on-device audio files with MediaStore (folders you exclude are skipped), showing title, artist, album, duration and embedded artwork.
- **Playback:** background playback in a `MediaSessionService`; queue with play, pause, next, previous, seek, shuffle, repeat off/all/one and a circular queue option; embedded album art on the notification and lock screen.
- **Play/pause fade:** pausing fades the music out and resuming fades it in. Both lengths are chosen in Settings → Playback.
- **Crossfade:** when a song ends, the next one can fade in while the current one fades out. Crossfade can be switched on or off in Settings → Playback and lasts from 1 to 12 seconds. Three volume curves are offered: linear, equal power (the default, constant total loudness) and smooth. Short songs, or songs with an unknown length, play without a fade instead of being cut off. It runs in the playback service, so it works with the screen off, with the sleep timer, and with audio focus (another app taking focus pauses cleanly and playback resumes on gain).
- **Custom song-pair transitions:** a saved pair rule sets its own fade length, curve, or "No crossfade" for one ordered pair of songs (the first song must end into the second). A rule replaces the default crossfade settings and is edited or deleted in Settings → Playback.
- **Sleep timer:** countdown with pause, resume, +5 minutes, fade-out, and an "end of current track" mode; timers keep running while the app is closed.
- **Lyrics:** reads `.lrc` files and embedded lyrics.
- **Glass design:** white on deep black with translucent surfaces, using the vendored material-glass library (MIT) in `dev.supergooey.materialglass`.
- **Settings:** excluded folders, library view, play/pause fade, crossfade length and curve, custom transitions, circular queue, how songs flow, seek-forward step, lyrics source and sleep fade-out.

## Build

You need JDK 17 or newer (the build uses Java 21) and the Android SDK with API 34 or newer. The app targets and compiles against API 37.

```bash
./gradlew :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Tests

The app's pure logic is unit-tested on the JVM; the tests do not need a device or emulator:

```bash
./gradlew :app:testDebugUnitTest
```

There are 116 unit tests covering queue and repeat/circular-queue behaviour, play/pause fades, crossfade fitting, curves, song-pair rules and rule storage, the sleep timer countdown/fade/end-of-track state machine, lyrics parsing and library scanning logic.

## Roadmap

Glass Player is built in 18 segments, documented in [docs/roadmap.md](docs/roadmap.md). Segment 1 (app foundation) and Segment 2 (crossfade and custom transitions) are done.

## Tech

- Kotlin, Jetpack Compose, AndroidX Media3 (ExoPlayer + MediaSession), Kotlin Coroutines, Material 3.

## Credits

Glass Player is built by MOH ([@Moh23rd](https://github.com/Moh23rd)). The glass engine and components are the vendored material-glass library by SuperGooey (MIT); see `THIRD_PARTY_NOTICES.md` and the license files in the repository for details.
