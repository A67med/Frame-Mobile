<p align="center"><img src="docs/assets/frame-logo.png" width="76" alt="Frame"></p>

# Frame for Android

Frame organizes the movies and shows stored on your device and plays them with libmpv. Add a folder to build a library, or open a single video straight from your file manager. Local playback, episode grouping and playback history work offline.

## Inside Frame

| Home | Library | Radar | Settings |
| --- | --- | --- | --- |
| ![Home with recently added local videos](docs/screenshots/home.webp) | ![Library showing two local movies](docs/screenshots/library.webp) | ![Radar with its three categories and TMDB connection prompt](docs/screenshots/radar.webp) | ![Settings with appearance, storage and playback controls](docs/screenshots/settings.webp) |

These screens were captured on an Android emulator with a small demonstration library. The titles use Frame’s offline poster fallback. Connecting TMDB enables artwork, title matching and Radar.

### Set up your library

1. Open **Settings → Library & storage → Source and excluded folders**. Choose one or more video folders in Android’s folder picker and grant access.
2. Open **Library** to browse movies, shows or history. Frame recognizes names such as `Northbound (2024).mp4` and `Signal Coast.S01E02.mkv`. Tap a show to see its local episodes in season order.
3. Add an exclusion to skip a folder and its descendants. Frame checks for changes when you return to the app if automatic refresh is enabled. Use the refresh button in Library for an immediate scan.

Removing a file takes it out of the active library while preserving its history. If an entire source becomes inaccessible, reconnect the storage or restore folder access to bring its titles back.

### Watch and resume

Use **Open file** or **Stream URL** on Home, or select a title from your library. Long-press a local poster for actions such as resuming, correcting a match or marking a title watched. Unfinished titles appear in **Continue Watching**. For shows, the player can advance to the next consecutive local episode and stops at a gap. Adjust this under **Settings → Playback → Player behavior**.

![Frame playing Northbound with Arabic subtitles and playback controls](docs/screenshots/player.webp)

The player supports hardware and software decoding, audio track selection, external subtitles, subtitle timing and styling, and gestures for seeking, volume and brightness. Configure OpenSubtitles under **Settings → Subtitles**.

### Discovery and appearance

Connect your own TMDB key under **Settings → Metadata services**. Radar offers **Trending**, **Digital** and **Upcoming**, with search and a compact media-type filter. Digital uses digital release records supplied by TMDB. Availability varies by title and market.

**Theme Studio** applies appearance changes as you make them. Choose a built-in theme, Material You or AMOLED, then adjust the accent, surfaces, typography and spacing. On supported Android launchers, the system’s themed-icons option also recolors the Frame icon. **Application & cache** shows how much space artwork and Radar data use and lets you clear them while preserving your library and progress.

## Install

Download the signed APK from the [published releases](https://github.com/A67med/Frame-Mobile/releases), or open a signed test APK supplied directly to you. Choose `arm64-v8a` for a Samsung Galaxy A57. Open the APK on the phone and, if Android asks, allow installation from the app you used to open it. Install over an existing copy signed by the same developer to retain its data.

## Build

Use JDK 21 and the Android SDK with `platforms;android-37.2` and `build-tools;36.0.0`. Run these commands from the repository root. On Windows, use `gradlew.bat` in place of `./gradlew`.

```sh
./gradlew :app:testStandardDebugUnitTest :app:lintStandardDebug
./gradlew :app:assembleStandardDebug -PtargetAbi=arm64-v8a
./gradlew :app:assembleStandardRelease -PtargetAbi=arm64-v8a
```

APKs are written under `app/build/outputs/apk/standard/`. For release signing, supply a local `keystore.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`, or set `FRAME_KEYSTORE_PATH`, `FRAME_KEYSTORE_PASSWORD`, `FRAME_KEY_ALIAS` and `FRAME_KEY_PASSWORD` in your build environment.

## Credits and license

Frame is a Kotlin Android app using Jetpack Compose, Room and libmpv. It is based on [mpvRx](https://github.com/Riteshp2001/mpvRx), which builds on mpvKt and mpv-android. Frame is distributed under the [GNU Affero General Public License v3.0](LICENSE). See [third-party notices](NOTICE.md) for playback libraries, shaders and other bundled components.

This product uses the TMDB API but is not endorsed or certified by TMDB.
