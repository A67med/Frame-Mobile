<p align="center"><img src="docs/assets/frame-logo.png" width="96" alt="Frame logo"></p>

# Frame for Android

Frame brings your local movie, TV, and music libraries together in one Android app. It groups episodes by show, remembers where you stopped, plays video and audio directly with `libmpv`, and pairs offline-first local libraries with optional TMDB, MusicBrainz, Cover Art Archive, and lyrics enrichment.

![Frame Home and Library](docs/assets/readme/home-library.webp)

## Install and set up

Frame requires Android 8.0 (API 26) or later. Download the signed Standard APK for your device architecture. Most recent Android phones use `arm64-v8a`. Android may ask you to allow installations from the app opening the download. [Frame Mobile releases](https://github.com/A67med/Frame-Mobile/releases)

1. On a fresh installation, tap **Continue**, choose a movie or TV folder, then grant read access in Android’s folder picker. You can skip setup and configure these options later.
2. To fetch film details, open **Settings → Metadata services → TMDB**. Enter your TMDB v3 API key or v4 Read Access Token. Expand **How to get an API key?** for the official account and API links.
3. For online subtitle search, open **Settings → Metadata services → OpenSubtitles**. Enter your consumer API key. You can also enter an OpenSubtitles.com username and password. Choose your preferred subtitle languages in Settings.
4. Add or exclude folders in **Settings → Library and storage → Source and excluded folders**. Names such as `Film (2024).mkv` and `Series.S01E02.mp4` give the scanner a title, year or episode number to match. Unmatched files remain playable.

## Browse, watch, listen and resume

- **Home** stays dedicated to movies and TV shows, featuring Continue Watching, search, **Open file**, and **Stream URL**.
- **Music** provides a strictly local music library (Songs, Albums, Artists, Playlists, Favorites) from user-selected folders or device audio, with a full-screen player, global Mini-Player, synchronized in-player lyrics from audited key-less providers, MusicBrainz metadata & Cover Art Archive artwork fallback, gapless playback, configurable Crossfade, Equalizer, home-screen widgets, and automatic pause/resume coordination with video playback.
- **Library** uses a headerless layout with scroll-aware floating pills (`Movies`, `TV Shows`, `History`), a compact Library Management sheet (folders, rescan, unmatched filter), watched indicators, and a cinematic **Quick Resume** capsule coordinated with the Navigation Island and Mini-Player.
- **Radar** presents an edge-to-edge swipeable featured carousel behind the status bar with Adaptive Glass category pills (`Trending`, `Digital`, `Upcoming`) and filters. Movie details include full-color circular IMDb, Letterboxd, and Rotten Tomatoes links below the overview.
- **Navigation & Music Settings** default to `Home → Music → Library → Radar → Settings` with independent toggles to show or hide **Music** and **Radar**, plus **Settings → Music** for folders, playback, crossfade, metadata, lyrics providers, Light/Dark music appearance, and widget preferences.

![Frame Music library and player](docs/assets/readme/player.webp)

The player supports hardware and software decoding, HDR on compatible displays, shaders, audio track selection, equalization, picture-in-picture and background playback. On supported devices, the picture-in-picture button at the lower right keeps the video playing in a floating window. The timeline expands while you scrub. Use the information panel for codecs, resolution and track details. Embedded and external subtitles support styling and timing adjustments. Online subtitle search and AI Subtitles are available from the player. Configure speech recognition and translation in **Settings → Subtitles → AI Subtitles**.

## Appearance, updates and recovery

**Settings → Theme Studio** controls colors, typography, spacing, corners and backgrounds. Choose Default, La La Land, Dracula, Arctic Bloom or Verdant Atelier, or enable Material You. You can switch between light, dark and AMOLED modes and adjust the navigation island’s shape, labels and glass effects.

![Settings and Music preferences](docs/assets/readme/settings-theme.webp)

Frame checks for stable releases on launch. You can also check in **Settings → About Frame**. When a compatible update is available, Frame shows its release notes. Choose **Later** to dismiss it for the session, or **Update** to download the matching Standard APK. Frame verifies the package, version and signing identity before Android asks you to approve installation.

**Reset settings** restores playback and appearance defaults. Library folders, saved matches, watch history, credentials and user-authored player configuration stay on the device. Settings backups contain portable preferences. After upgrading an installation with old Secure Folder items, open **Settings → Recover private media**, unlock the recovery dialog and select a destination. Frame verifies each copy before removing its private original.

## Build from source

Use JDK 21 and an Android SDK with platform `android-37.2` and build tools `36.0.0`. Point `ANDROID_HOME` or `sdk.dir` in `local.properties` at the SDK. Run the Gradle wrapper from the project root. On Windows, use `gradlew.bat`.

```sh
./gradlew :app:testStandardDebugUnitTest :app:lintStandardDebug
./gradlew :app:assembleStandardDebug -PtargetAbi=arm64-v8a
./gradlew :app:assembleStandardRelease -PtargetAbi=arm64-v8a
```

Run `:app:connectedStandardDebugAndroidTest` with a connected Android device or emulator. For an x86_64 emulator, pass `-PtargetAbi=x86_64`.

APKs are written under `app/build/outputs/apk/standard/`. For signed release builds, configure `storeFile`, `storePassword`, `keyAlias` and `keyPassword` in a local `keystore.properties`, or set `FRAME_KEYSTORE_PATH`, `FRAME_KEYSTORE_PASSWORD`, `FRAME_KEY_ALIAS` and `FRAME_KEY_PASSWORD` in the build environment.

For GitHub Releases, the updater recognizes signed files named `Frame-v<version>-<abi>.apk` on the matching stable tag. For example, rename the arm64 Standard release output to `Frame-v0.4.0-arm64-v8a.apk` when preparing that release. GitHub supplies the asset size and SHA-256 digest used during verification.

## Credits and licensing

Frame is built with Kotlin, Jetpack Compose, Room and libmpv. It derives from [mpvRx](https://github.com/Riteshp2001/mpvRx), building on mpvKt and mpv-android. Frame is distributed under the [GNU Affero General Public License v3.0 or later](LICENSE). Upstream copyright notices and third-party component licenses are collected in [NOTICE.md](NOTICE.md).

Screenshots were captured from Frame 0.4.0 on an Android emulator. Film stills are from *Big Buck Bunny* (© 2008 Blender Foundation), *Sintel* (© 2010 Blender Foundation / Durian Open Movie Team) and *Tears of Steel* (© 2012 Blender Foundation). [Big Buck Bunny](https://peach.blender.org/about/) · [Sintel](https://durian.blender.org/) · [Tears of Steel](https://mango.blender.org/about/) · [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)

This product uses the TMDB API but is not endorsed or certified by TMDB.
