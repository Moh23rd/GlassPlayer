# Nacre

Nacre is a local music player for Android. It plays the audio files on your phone and keeps playlists, likes, lyrics, stats and settings on the device. It has no accounts, no ads, no analytics and no tracking. The only network use is the in-app updater.

The app is written in Kotlin with Jetpack Compose and AndroidX Media3. The Android project lives in the [`glassplayer/`](glassplayer) folder (the folder keeps the repository's first name).

The app name lives in one place: `app.name` in [`glassplayer/gradle.properties`](glassplayer/gradle.properties). The build makes the launcher label, the shortcut label, every screen text (through the `{app}` placeholder in the translations) and the release file names from it. After a change, run the unit tests: `AppNameTest` fails if the old name is still in any user-facing text. Keep the package `app.nacre.player`, saved-data keys and file names that start with `nacre_` or `nacre-`, the `nacre-backup` markers and the keystore alias as they are, so installed apps keep their data and can still update.

## Features

- Local library from the phone's audio files: songs, albums, artists, genres, playlists and smart playlists.
- A short welcome tour on first launch, with theme and accent picks, and a home screen widget with live covers, controls and progress.
- In-app updates: the app checks GitHub Releases quietly (at most once a day), shows the changelog of a new version before you choose to update, downloads and verifies the APK, and shows a What's new sheet once after the update. A full changelog is also in Settings.
- Home, Explore and Library tabs with Daily Mix, Your Mix, Top Songs, Recently Played, likes and search.
- Launcher shortcuts (long-press the app icon): Search, Shuffle all and Now Playing.
- Now Playing with cover art, synced and plain lyrics, the queue, swipe down to close and a Close button.
- Sleep timer, playback tools (skip silence, playback speed, play/pause fade), equaliser and system equaliser, ReplayGain loudness analysis, crossfade with per-pair rules, and a sound output picker.
- Backup and restore to a plain or passphrase-protected JSON file, with a preview, warnings and restore history.
- Rhythm haptics, headset resume and Bluetooth auto-play where the phone supports them.
- Quick Settings tiles for play/pause, shuffle all, last queue and sleep timer.
- 15 languages with an in-app picker: Arabic, Chinese (Simplified), Czech, French, German, Indonesian, Italian, Korean, Norwegian Bokmål, Portuguese (Brazil), Russian, Slovak, Spanish, Turkish and Vietnamese.
- Screen reader labels on icon-only controls.

## Build

Requirements:

- JDK 21
- Android SDK with platform 37.1, build-tools 37.0.0 and platform-tools
- Android device or emulator with Android 14 (API 34) or newer

Run the commands from the `glassplayer` folder:

```sh
cd glassplayer
./gradlew :app:assembleDebug          # debug APK in app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest      # JVM unit tests
./gradlew :app:connectedDebugAndroidTest   # Compose UI tests on a device or emulator (English app language)
```

### Signing and updates

Debug and release builds are both signed with the project's own key, `glassplayer/keystore/nacre-release.jks` (alias `nacre`, password `nacre-release`). The key is public and is kept in the repository on purpose: every build has the same signature, so a new build installs over the old one as an update — no uninstall needed, and installed data stays.

Release builds are signed with your own key instead when `GLASS_PLAYER_KEYSTORE`, `GLASS_PLAYER_KEYSTORE_PASSWORD`, `GLASS_PLAYER_KEY_ALIAS` and `GLASS_PLAYER_KEY_PASSWORD` are set. A build signed with a different key cannot install over the project-key build; uninstall once before switching keys.

Builds made before 1.2 (version code 3) were signed with a throwaway debug key, so 1.2 is the last time an uninstall is needed. After that, each new version updates in place.

### Publishing an update

1. Bump `versionCode` and `versionName` in `glassplayer/app/build.gradle.kts` and add the same version at the top of `APP_CHANGELOG` in `glassplayer/app/src/main/java/app/nacre/player/info/InfoLogic.kt`.
2. Commit the change, then tag it with the changelog in the tag body and push the tag:

   ```sh
   git tag -a v1.3 -m "Nacre 1.3" -m "- First change" -m "- Second change"
   git push origin v1.3
   ```

The `release` job in the workflow builds the release APK, writes `update.json` (version code, version name, date, SHA-256, size and the notes) and publishes both files as a GitHub Release. Installed apps read the latest release from the public GitHub Releases API, show its notes in the update sheet, and install the APK only after its SHA-256 and signing certificate match the installed app. `UpdateFeed.baseUrl` is the one place that names the repository the updater reads.

The GitHub Actions workflow in [`.github/workflows/build.yml`](.github/workflows/build.yml) runs the unit tests, builds the debug APK and uploads it as an artifact.

## Project layout

```
glassplayer/
  app/src/main/java/app/nacre/player/
    ui/          Compose screens, sheets and the text map (UiTextMap.kt)
    player/      PlayerController and queue logic
    playback/    PlaybackService, crossfade, equaliser, ReplayGain, sleep timer
    library/     MediaStore loading, library sections and filters
    playlist/    Playlists, smart playlists and playlist import
    mixes/       Daily Mix and Your Mix
    stats/       Listening stats
    widget/      Home screen Now Playing widget and its sync
    update/      In-app updater: release feed, download, install and changelog decisions
    lyrics/      Lyrics loading and editing
    backup/      Backup, restore and the backup sheet flow
    system/      Audio outputs, rhythm haptics, tiles and system rules
    sleep/       Sleep timer
    settings/    Saved preferences
  app/src/main/res/values*/strings.xml   UI text, one file per language
  app/src/test/              JVM unit tests
  app/src/androidTest/       Compose UI tests
```

All UI text is passed through `localizedText()` and the map in `ui/UiTextMap.kt`, so it is translated in every language. Count phrases ("12 songs") and phrase templates ("Artist: Rock", "Version 1.1") use the `ui_t_*` templates in the same files.

## Licence

Nacre is released under the MIT Licence; see [`glassplayer/LICENSE`](glassplayer/LICENSE). Third-party licence texts are in [`glassplayer/licenses/`](glassplayer/licenses): Allo font (OFL), Phosphor Icons (MIT) and LiquidDroid glass RuneBackdrop (Apache 2.0).
