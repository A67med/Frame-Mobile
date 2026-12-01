<div align="center">

<img src="docs/assets/frame-logo.png" width="88" alt="Frame logo">

# Frame for Android

**Your movies and TV shows, in your pocket.**

The Android edition of [Frame](https://github.com/A67med/Frame). Add your video folders, follow the people behind the films you love, and pick up the next episode where you left it.

[**Download the latest APK**](https://github.com/A67med/Frame-Mobile/releases/latest) · [Frame Desktop](https://github.com/A67med/Frame) · [Library](#your-library) · [Playback](#in-the-player) · [Themes](#theme-studio) · [Build](#building-from-source)

[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-335c82)](#install)
[![Playback engine libmpv](https://img.shields.io/badge/playback-libmpv-623b73)](#in-the-player)
[![AGPL-3.0 license](https://img.shields.io/badge/license-AGPL--3.0-406252)](LICENSE)

</div>

> [!NOTE]
> Looking for Windows? **[Frame Desktop](https://github.com/A67med/Frame)** is the original Frame app. The Android edition shares its look, its themes and its `.framestyle` format, but runs on its own. It does not sync with the desktop app and you don't need an account.

## Your library

Open **Library** and pick one or more folders with Android's folder picker. Frame looks through them for films and episodes and reads names like `Dune.Part.Two.2024.2160p.mkv`, `Severance.S02E04.mkv` and `Season 2/Episode 06.mkv`. It groups episodes into series and seasons.

- **Matching:** with a TMDB key, titles get posters, overviews, cast and release dates. You can rematch or unmatch any title by hand.
- **Progress:** each profile keeps its own Continue Watching, History, Watchlist and Collections. Positions are saved from the player as you watch.
- **Missing drives:** if a folder can't be reached, its history stays. Titles show as unavailable until the folder is back.
- **Other sources:** play a single file, a direct video URL, or a share over SMB, WebDAV or SFTP.

## Radar and Following

Radar shows what's trending, what came out recently and what's coming soon. Connect TMDB under **You → Metadata & Subtitle Services** to use it.

- **Digital Releases:** digital release dates from every TMDB market, with no region to pick. Each title says how many markets have a date. Theatrical, physical and TV dates are left out.
- **Times:** dates without a time stay on their calendar day. Full timestamps are converted to Cairo time.
- **Following:** follow as many actors, directors, writers and creators as you like. Their recent and upcoming work is shown separately. Cameos, archive footage, playing themselves and one-off TV guest spots are left out. A title that several followed people worked on appears once and lists all of them.
- **Offline:** the last Radar and Following results stay readable when you lose your connection.

## In the player

Frame plays video with [libmpv](https://mpv.io), the same engine as Frame Desktop.

- Hardware or software decoding with Vulkan or OpenGL rendering
- HDR tone mapping and optional Anime4K upscaling shaders
- Audio track choice, dual subtitles, subtitle timing and styling
- Gestures for seeking, volume and brightness, plus picture-in-picture

**Subtitles:** search OpenSubtitles with your own API key. You can also sign in and match by file hash, TMDB or IMDb ID. Wyzie and SubtitleHub are also available. Arabic and English are the default languages, and Arabic displays right-to-left.

## Theme Studio

Open **You → Appearance & Theme Studio** and start from a preset: **Frame**, **Project Hail Mary**, **La La Land**, **Dune**, **Doomsday** or **Zodiac**. You can also use Material You or an AMOLED black theme.

You can change colors, corner radius, spacing and background dim and see the result as you edit, with undo and redo. Save as many themes as you like. Themes import and export as `.framestyle` files, the same format Frame Desktop uses.

## Install

Download from [Releases](https://github.com/A67med/Frame-Mobile/releases/latest):

| File | For |
| --- | --- |
| `Frame-<version>-arm64-v8a.apk` | Most modern Android phones (recommended) |
| `Frame-<version>-universal.apk` | Every supported architecture |
| `Frame-<version>-SHA256SUMS.txt` | Checksums to check the download |

Frame works without any accounts. TMDB and OpenSubtitles are optional and use your own keys. Add them under **You → Metadata & Subtitle Services**. Keys are stored only on your device. Frame doesn't ship with any keys.

## Building from source

Requirements: **JDK 21** and the Android SDK with `platforms;android-37.2` and `build-tools;36.0.0`.

```bash
./gradlew testStandardDebugUnitTest                      # unit tests
./gradlew assembleStandardDebug -PtargetAbi=arm64-v8a    # debug APK
./gradlew assembleStandardRelease                        # signed release APKs
```

Release signing comes from a local `keystore.properties` file (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) or from the `FRAME_KEYSTORE_PATH`, `FRAME_KEYSTORE_PASSWORD`, `FRAME_KEY_ALIAS` and `FRAME_KEY_PASSWORD` environment variables. Neither is committed to the repository.

## License and credits

Frame for Android is free software under the [GNU Affero General Public License v3.0](LICENSE).

It is a modified version of [mpvRx](https://github.com/Riteshp2001/mpvRx) by Ritesh Pandit and contributors, based on release `v3.2.0` (`5866ca5`). The full upstream history is kept in this repository. mpvRx builds on mpvKt and mpv-android. Third-party components such as libmpv, FFmpeg, Anime4K and hdr-toys keep their own licenses, listed in [NOTICE.md](NOTICE.md).

Metadata and images come from [TMDB](https://www.themoviedb.org). Frame is not endorsed or certified by TMDB.

<div align="center">
<sub>Part of the <a href="https://github.com/A67med/Frame">Frame</a> family · Made by <a href="https://github.com/A67med">A67med</a></sub>
</div>
