# Frame for Android

Frame scans folders you choose, groups local episodes into shows and saves where you stopped. Play a file directly, open a stream or connect TMDB to explore releases. Local browsing, playback and watch history work offline.

![Home with a featured film and Continue watching, beside the local movie library](docs/assets/readme/home-library.webp)

## Build your library

1. Open **Library**, tap the folder icon and choose **Add folder**. In Android’s picker, select a directory and grant Frame access. Add exclusions for any subfolders you want to skip.
2. Use a movie title and year for films and season and episode numbers for shows. Frame recognizes names such as `Film (2024).mkv` and `Series.S01E02.mp4`. Unmatched files remain playable.
3. Browse **Movies** or **TV Shows**. Sort by date added, title, release year or rating. Long-press a poster to correct a metadata match. Use the refresh icon after changing files.

On Home, the Frame mark and circular search button float over the featured film. Tap search to find a local title or explore TMDB. The Home feature draws from the local library. With no network artwork, Frame can display a still from the file. **Radar** features results from **Trending**, **Digital** or **Upcoming**. A title discovered in Radar can have a details page before you own a playable copy.

## Play and resume

Frame uses libmpv for local files and direct URLs, with hardware and software decoding, HDR and shaders, track selection, equalization, picture-in-picture and gesture controls. It can advance through consecutive local episodes and stops at a gap. The player supports embedded and external subtitles, timing adjustments and subtitle styling.

![The video player with its playback controls and timeline over a scene from Tears of Steel](docs/assets/readme/player.webp)

The timeline expands as you scrub. Tap the info button beside the title to see resolution, codecs, audio tracks and format details. The player uses the active app palette, including Material You on Android 12 and later.

*Film still from Tears of Steel, © Blender Foundation, licensed under [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/).*

- **Continue watching** shows unfinished movies and episodes with their saved progress. When duration is available, it also shows the remaining time.
- **Quick Resume** is the circular play button above Library’s navigation bar. It opens the most recently played accessible unfinished item at its saved position. An episode starts with its local queue.
- **History** supports tap-to-play, watched status, individual removal with undo, long-press selection and bulk removal. **Clear history** asks for confirmation. These actions reset the affected progress and watched status while keeping files, source permissions and library entries.

## Make Frame yours

Open **Settings → Theme Studio** for the Frame palette, cinematic presets, Material You, light and dark modes, AMOLED black and custom colors. The Frame mark follows the active accent and foreground.

The **Navigation island** preview uses the same component as the four main tabs. Choose a capsule, rounded rectangle or edge-to-edge bar. Adjust the active indicator, label visibility and geometry. Glass surfaces expose intensity, opacity, blur and edge highlights. Frame uses supported backdrop effects on capable devices and a simpler material on older or low-memory devices. Undo, redo and reset include navigation changes.

![Radar discovery and the Settings screen with the Theme Studio entry](docs/assets/readme/radar-settings.webp)

## Metadata, subtitles and privacy

- In **Settings → Metadata services → TMDB**, enter your own TMDB API key or read token to enable metadata matching, artwork and Radar. Digital dates come from reported digital release records. They can differ by market.
- In **Settings → Subtitles → OpenSubtitles**, configure your API key, preferred languages and optional account. Subtitle searches contact the selected provider.
- Source permissions, playback history and service configuration are stored on the device. Local scanning and playback do not require a Frame account. Online matching sends title queries to metadata services. Opening a stream connects to its host. **Offline mode** uses cached metadata and artwork. **Cache management** clears artwork and Radar data independently of your library.

## Installation

Install a signed APK from the [Frame releases page](https://github.com/A67med/Frame-Mobile/releases) or from the developer. Choose the APK for your Android architecture. Standard builds support **arm64-v8a**, **armeabi-v7a**, **x86** and **x86_64**. A universal APK contains the ABIs included in that build. The **noVulkan** and **fongmi** distributions use alternative native playback builds.

Android may ask you to allow installation from the app opening the APK. To update in place and keep your library, install a build with the same application ID and signing certificate. Debug builds install under a separate ID.

## Build from source

Use JDK 21 and an Android SDK with platform `android-37.2` and build tools `36.0.0`. Point `ANDROID_HOME` or `sdk.dir` in `local.properties` at the SDK. Run the Gradle wrapper from the project root. On Windows, use `gradlew.bat`.

```sh
./gradlew :app:testStandardDebugUnitTest :app:lintStandardDebug
./gradlew :app:assembleStandardDebug -PtargetAbi=arm64-v8a
./gradlew :app:assembleStandardRelease -PtargetAbi=arm64-v8a
```

Run `:app:connectedStandardDebugAndroidTest` with a connected Android device or emulator. For an x86_64 emulator, pass `-PtargetAbi=x86_64`.

APKs are written under `app/build/outputs/apk/standard/`. For signed release builds, configure `storeFile`, `storePassword`, `keyAlias` and `keyPassword` in a local `keystore.properties`, or set `FRAME_KEYSTORE_PATH`, `FRAME_KEYSTORE_PASSWORD`, `FRAME_KEY_ALIAS` and `FRAME_KEY_PASSWORD` in the build environment.

## Credits and licensing

Frame is built with Kotlin, Jetpack Compose, Room and libmpv. It derives from [mpvRx](https://github.com/Riteshp2001/mpvRx), building on mpvKt and mpv-android. Frame is distributed under the [GNU Affero General Public License v3.0 or later](LICENSE). Upstream copyright notices and third-party component licenses are collected in [NOTICE.md](NOTICE.md).

This product uses the TMDB API but is not endorsed or certified by TMDB.
