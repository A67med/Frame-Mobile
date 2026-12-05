<p align="center"><img src="docs/assets/frame-logo.png" width="96" alt="Frame logo"></p>

# Frame for Android

Frame brings your local movie, TV, and music libraries together in one Android app. It groups episodes by show, remembers where you stopped, plays video and audio directly with `libmpv`, and pairs offline-first local libraries with optional TMDB, MusicBrainz, Cover Art Archive, and lyrics enrichment.

<p align="center">
  <img src="docs/assets/readme/home.webp" width="180" alt="Frame Home with featured films and Continue Watching">
  <img src="docs/assets/readme/library.webp" width="180" alt="Movie library with category filters and Quick Resume">
  <img src="docs/assets/readme/radar.webp" width="180" alt="Radar with the featured carousel and trending films">
  <img src="docs/assets/readme/movie-details.webp" width="180" alt="Movie details with an overview, external links, cast and recommendations">
</p>

## Install and set up

Frame requires Android 8.0 (API 26) or later. Download the signed Standard APK for your device architecture. Most recent Android phones use `arm64-v8a`. Android may ask you to allow installations from the app opening the download. [Frame Mobile releases](https://github.com/A67med/Frame-Mobile/releases)

1. On a fresh installation, tap **Continue**, choose a movie or TV folder, then grant read access in Android’s folder picker. You can skip setup and configure these options later.
2. To fetch film details, open **Settings → Subtitles & metadata → TMDB**. Enter your TMDB v3 API key or v4 Read Access Token. Expand **How to get an API key?** for the official account and API links.
3. For online subtitle search, open **Settings → Subtitles & metadata → OpenSubtitles**. Enter your consumer API key. You can also enter an OpenSubtitles.com username and password. Choose your preferred subtitle languages in Settings.
4. Add or exclude movie and TV folders in **Settings → Video library → Video source folders**. Names such as `Film (2024).mkv` and `Series.S01E02.mp4` give the scanner a title, year or episode number to match. Unmatched files remain playable.

## Browse, watch, listen and resume

- **Home** stays dedicated to movies and TV shows, featuring Continue Watching, search, **Open file**, and **Stream URL**.
- **Music** plays audio from the folders you select in **Settings → Music library & player**. Browse Songs, Albums, Artists, Folders, Playlists and Favorites, and choose which sections appear. Follow synchronized lyrics in the full-screen player and control playback from any tab with the Mini-Player. Playback options include gapless playback, crossfade and an equalizer. Music can use MusicBrainz for metadata and Cover Art Archive for missing artwork. Starting video pauses active music and resumes it when you exit the video player.
- **Library** uses a headerless layout with scroll-aware floating pills (`Movies`, `TV Shows`, `History`), a compact Library Management sheet (folders, rescan, unmatched filter), watched indicators, and a cinematic **Quick Resume** capsule coordinated with the Navigation Island and Mini-Player.
- **Radar** presents an edge-to-edge swipeable featured carousel behind the status bar with Adaptive Glass category pills (`Trending`, `Digital`, `Upcoming`) and filters. Movie details include full-color circular IMDb, Letterboxd, and Rotten Tomatoes links below the overview.
- The navigation island lets you switch between Home, Music, Library, Radar and Settings. Use **Settings → Navigation** to show or hide Music and Radar independently.

<p align="center">
  <img src="docs/assets/readme/music.webp" width="240" alt="Music library with songs, albums and playlists">
  <img src="docs/assets/readme/music-player.webp" width="240" alt="Full-screen music player with album artwork and playback controls">
  <img src="docs/assets/readme/music-player-lyrics.webp" width="240" alt="Music player showing synchronized lyrics">
</p>

The video player supports hardware and software decoding, HDR on compatible displays, shaders, audio track selection, equalization, picture-in-picture and background playback. The timeline expands while you scrub. Use the information panel for codecs, resolution and track details. Embedded and external subtitles support styling and timing adjustments. Online subtitle search and AI subtitles are available from the player. Configure speech recognition and translation in **Settings → Subtitles & metadata → AI subtitles**.

<p align="center">
  <img src="docs/assets/readme/video-player.webp" width="720" alt="Landscape video player with timeline and playback controls">
</p>

## Appearance, updates and recovery

**Settings** groups options by feature. Use the search button to find a setting and jump straight to it. **Theme Studio** controls colors, typography, spacing, corners and backgrounds. Choose Default, La La Land, Dracula, Arctic Bloom or Verdant Atelier, or enable Material You. You can switch between light, dark and AMOLED modes and adjust the navigation island’s shape, labels and glass effects.

<p align="center">
  <img src="docs/assets/readme/settings.webp" width="240" alt="Settings with search, Theme Studio, and navigation, music and video library options">
</p>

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

For GitHub Releases, the updater recognizes signed files named `Frame-v<version>-<abi>.apk` on the matching stable tag. For example, rename the arm64 Standard release output to `Frame-v0.5.0-arm64-v8a.apk` when preparing that release. GitHub supplies the asset size and SHA-256 digest used during verification.

## Credits and licensing

Frame is built with Kotlin, Jetpack Compose, Room and libmpv. It derives from [mpvRx](https://github.com/Riteshp2001/mpvRx), building on mpvKt and mpv-android. Frame is distributed under the [GNU Affero General Public License v3.0 or later](LICENSE). Upstream copyright notices and third-party component licenses are collected in [NOTICE.md](NOTICE.md).

Screenshots show Frame 0.5.0 on Android.

This product uses the TMDB API but is not endorsed or certified by TMDB.
