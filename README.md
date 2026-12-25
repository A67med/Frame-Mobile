<div align="center">

<img src="docs/assets/branding/frame-logo.png" alt="Frame logo" width="96" height="96">

# Frame Mobile

**Your movies, shows and music, in one cinematic home on Android.**

Frame turns the folders you choose into a personal media library, with a libmpv video player,<br>
a full music player and signed, verified updates.

[![Release v1.2.0](https://img.shields.io/badge/release-v1.2.0-f3ae69?style=flat-square)][release]
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3a4a55?style=flat-square)](#install)
[![ARM64](https://img.shields.io/badge/ABI-arm64--v8a-3a4a55?style=flat-square)](#install)
[![License: AGPL-3.0-or-later](https://img.shields.io/badge/license-AGPL--3.0--or--later-3a4a55?style=flat-square)](LICENSE)
[![Frame Android CI](https://github.com/A67med/Frame-Mobile/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/A67med/Frame-Mobile/actions/workflows/build.yml)

[**Download APK**][apk] &nbsp;&nbsp;·&nbsp;&nbsp; [**Screenshots**](#screenshots) &nbsp;&nbsp;·&nbsp;&nbsp; [**Release notes**][release] &nbsp;&nbsp;·&nbsp;&nbsp; [**Build from source**](#build-from-source)

</div>

<br>

![Frame Mobile on Android: library insights, the movie grid, Home, the music player and albums](docs/assets/showcase/hero.webp)

<p align="center"><sub>Real captures of Frame on an Android emulator. Every film, show, person, artist and song in them is invented. Frame is a player for media you already have; it does not stream, host or include any titles.</sub></p>

---

## Contents

[Movies & TV](#movies--tv) · [Video player](#video-player) · [Music](#music) · [Personalization](#personalization) · [Smart Updates](#smart-updates) · [Privacy](#privacy-and-local-first-design) · [Install](#install) · [Build from source](#build-from-source) · [Credits & license](#credits-and-license)

## Movies & TV

![The movie grid, a show with its episodes, a movie collection and library insights](docs/assets/showcase/movies-tv.webp)

Point Frame at your video folders and it builds a library you can browse by poster.

- **Home** opens with what fits best right now: the film you stopped halfway, the next episode, or something you have not seen. **Continue Watching**, **Recently added**, **Your next watch** and more follow, and **Home sections** reorders or hides them.
- **Movies, TV shows and history** in one Library, in a grid or a list. Filter by genre, year, rating, length, dates, watch state, folder and quality, and combine filters with search and sorting.
- **Series and seasons** are grouped from file names, with episode lists, per-episode progress and **Play / Resume** for the next local episode.
- **Collections** group the films of a series, show which ones you are missing, and can be made by hand.
- **Library care**: pages for titles that were not identified, for duplicates and for missing files. With several copies of a film, you choose the one to play. Frame never deletes anything on its own.
- **Insights** show what your library holds, how much space it takes and what you watched, worked out on your device.
- **Artwork and details** from TMDB when you add a key, saved so they stay available offline. Fix a wrong title with **Match**.
- **Radar** shows trending, digital and upcoming releases from TMDB, separately from your own library.
- **One search** for movies, shows, episodes, people, music and settings. “show s2e5” finds that episode.

## Video player

![Frame's landscape video player with the subtitle panel open](docs/assets/showcase/player.webp)

Playback runs on **libmpv**, so Frame handles the formats mpv handles, with hardware decoding where the device supports it.

- **Audio and subtitles** — switch tracks, load external subtitle files (including those next to the video), and show two subtitle tracks at once. Frame remembers your choice for every video.
- **Find subtitles** online and see at a glance which result was made for your file, a similar release, or something else.
- **Subtitle styling** — font (including bundled Arabic typefaces), size, position, timing and line spacing, adjusted live.
- **AI subtitle translation** from the Subtitles panel: pick a source and a language, stop and continue whenever you like, and keep the result with the video. It sends the subtitle text to the AI provider you configure.
- **Playback settings** for gestures, speed, aspect and zoom, HDR and shaders, and **picture-in-picture** on supported devices.
- Panels open from the side in landscape and as bottom sheets in portrait, and never pause playback on their own.

## Music

![Songs, an album, the full-screen player and the queue](docs/assets/showcase/music.webp)

A complete local music player lives beside your films.

- **Songs, albums, artists, folders and playlists**, with album artists, discs and compilations, favorites, filters and multi-select.
- **Smart playlists** that collect songs by your rules, such as genre, year, length or when they were last played.
- **Full-screen player and mini-player** with shuffle, repeat, gapless playback, crossfade and an equalizer.
- **Queue** you can see, reorder, undo and save as a playlist. Frame keeps it, and your place in it, after a restart.
- **Lyrics**, synchronized or plain, from sidecar `.lrc` files or key-less online lyrics providers you can switch on or off.
- **Metadata and artwork** from your tags first, with optional MusicBrainz and Cover Art Archive lookups to fill gaps.
- Starting a video pauses music; Frame resumes the same track, queue and position afterwards.

## Personalization

![Appearance settings in Frame, Frame Black and Material You, and the widget gallery](docs/assets/showcase/personalize.webp)

- **Three themes** — **Frame** (cinematic slate and amber, the default), **Frame Black** (pure AMOLED black) and **Material You** (your wallpaper's accent colors).
- **Navigation Bar or Navigation Island**, an optional scroll-aware mode, and switches to hide the **Music** or **Radar** tab.
- **Interface scale**, and a reset for each page that keeps your library, history and credentials.
- **Six home-screen widgets**: Continue Watching, Continue Watching Collection, Next Episode, Surprise Me, and two music players (standard and compact pill). They follow your theme, fit every size and resume a title with one tap. **Settings → Home screen widgets** shows and adds them.
- **Storage** shows what Frame keeps besides your library, and clears each part separately.
- **Settings search** leads straight to the control you need.

## Smart Updates

Frame updates itself from this repository's GitHub releases. Open **Settings → Software updates**.

**Two ways to update**

| | Full APK | Smart Update |
| --- | --- | --- |
| What downloads | The complete signed APK | A small patch for your exact installed APK |
| v1.1.1 size | 33.9 MB | 6.3 – 7.3 MB, depending on your version |
| Works from | Any earlier version | For v1.1.1: v0.8.1, v0.8.5, v0.9.1, v1.0.0 and v1.1.0 |

**When Frame offers a Smart Update.** Frame reads a release manifest and checks its signature against Frame's pinned release key. A patch is offered only when it was built for your exact installed APK — the same SHA-256 digest, size, version code, CPU architecture and build variant — and when it saves at least 30% compared with the full download. Frame also checks that there is enough free space before it starts.

**How the result is verified.** Frame rebuilds the new APK in its private storage, then checks the rebuilt file's SHA-256 digest, package name, version code and signing certificate before handing it to Android. Android still asks you to confirm the installation.

**Automatic fallback.** Frame uses the full APK whenever the manifest is missing or fails verification, Frame was installed as split APKs, the installed file was modified, no patch exists for your version, or savings or storage fall short. If a Smart Update fails after it has started, Frame asks before switching to the larger download.

**Why the full APK is always there.** Every release publishes the complete signed APK. You can choose it from the update sheet at any time, install it manually, or use it to upgrade versions older than v0.7.5, which cannot apply patches.

<details>
<summary>For developers: how patches are produced</summary>

The [release workflow](.github/workflows/release.yml) builds and signs the APK, then [`scripts/smart_update_release.py`](scripts/smart_update_release.py) creates direct [HDiffPatch](https://github.com/sisong/HDiffPatch) patches from up to five earlier stable releases (v0.7.5 or newer). Each patch is applied in CI and must reproduce the signed APK byte for byte and pass `apksigner` before it is published. Patches that save less than 30% are dropped. The manifest is signed with [`scripts/ManifestSigner.java`](scripts/ManifestSigner.java) and published as `update-manifest.json` with a detached `update-manifest.json.sig`. Patches are never chained; each one goes straight to the new version.

</details>

## Privacy and local-first design

Frame is a player for files on your device and folders you choose. It is not a streaming service and does not distribute movies, shows or music.

There is no Frame account to sign in to, and the app includes no analytics, advertising or crash-reporting SDKs. Settings, watch history, playlists and the API keys you enter are stored on the device. Exported backups leave out credentials and device-specific settings.

**Works offline:** playing local video and music, browsing your library, watch progress, playlists, lyrics already saved, and artwork and metadata that have already been downloaded.

**Uses the internet, only when you use the feature:**

| Feature | Service | Needs your key |
| --- | --- | --- |
| Movie and TV metadata, artwork, Radar | [TMDB](https://www.themoviedb.org) | Yes ([get one](https://developer.themoviedb.org/docs/getting-started)) |
| Online subtitle search | OpenSubtitles, Wyzie, Subtitle Hub | OpenSubtitles only ([guide](https://opensubtitles.tawk.help/article/getting-started)) |
| AI subtitle translation | The AI provider you choose | Yes |
| Music tags and cover art | MusicBrainz, Cover Art Archive | No |
| Online lyrics | Key-less lyrics providers, each can be turned off | No |
| Update checks and downloads | GitHub Releases | No |
| **Play link** on Home | The link you enter | — |

Those requests go directly from your device to that service and follow its own privacy policy.

## Install

**Requirements:** Android 8.0 (API 26) or later on a 64-bit ARM device (`arm64-v8a`). That covers nearly every Android phone and tablet from the last several years. x86 and 32-bit ARM builds are not published.

1. Download **[`Frame-v1.1.1-arm64-v8a.apk`][apk]** (33.9 MB) from the [v1.1.1 release][release].
2. Open the file. If Android asks, allow your browser or file manager to install unknown apps, then tap **Install**.
3. Open Frame and choose the folders with your videos and your music, or skip that and add them later under **Settings → Library**.
4. Optional: add a TMDB key under **Settings → Library**, and OpenSubtitles or AI translation keys under **Settings → Subtitles**. Local playback works without any.

Frame asks for access to the folders you pick (Android's folder picker), media and notification permissions, and permission to install updates when you use the updater.

**Upgrading.** Use **Settings → About Frame → Check for Updates Now**, or install the new APK over your existing copy. **Do not uninstall first** — uninstalling deletes your library, watch history, playlists and settings. Official releases are signed with the same key, so they install over each other without losing data.

<details>
<summary>Release assets</summary>

Each stable release contains:

- `Frame-v<version>-arm64-v8a.apk` — the full signed APK
- `update-manifest.json` and `update-manifest.json.sig` — the signed Smart Update manifest
- `Frame-v<from>-to-v<to>-standard-arm64-v8a.hdiff` — patches used by the in-app updater; you don't need to download these

</details>

## Build from source

**Requirements**

| Tool | Version |
| --- | --- |
| JDK | 21 |
| Android SDK platform | API 37.2 (`compileSdk`), target API 36, minimum API 26 |
| Android Build-Tools | 36.0.0 |
| Android NDK | 27.3.13750724 |
| CMake | 3.22.1 |

The Gradle wrapper (Gradle 9.8.2) is included. Point Gradle at your SDK with `ANDROID_HOME` or `sdk.dir` in `local.properties`.

```sh
# Debug build for one ABI (installs as com.a67med.frame.debug, next to a release copy)
./gradlew :app:assembleStandardDebug -PtargetAbi=arm64-v8a

# Unit tests and release lint
./gradlew :app:testStandardDebugUnitTest :app:lintStandardRelease -PtargetAbi=arm64-v8a

# Instrumentation tests on a running x86_64 emulator
./gradlew :app:connectedStandardDebugAndroidTest -PtargetAbi=x86_64

# Minified release build
./gradlew :app:assembleStandardRelease -PtargetAbi=arm64-v8a
```

On Windows, use `gradlew.bat`. `-PtargetAbi` accepts one ABI or a comma-separated list (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`); without it, Gradle builds per-ABI APKs for all four plus a universal APK. Output goes to `app/build/outputs/apk/standard/`.

**Signing a release build.** Without signing details, `assembleStandardRelease` produces an unsigned APK. To sign, create a private `keystore.properties` in the project root with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`, or set `FRAME_KEYSTORE_PATH`, `FRAME_KEYSTORE_PASSWORD`, `FRAME_KEY_ALIAS` and `FRAME_KEY_PASSWORD`. Both are ignored by Git. A build signed with your own key has a different signing identity, so Android will not install it over an official copy, and official releases cannot update it.

Maintainers: release and Smart Update procedures are documented in [`AGENTS.md`](AGENTS.md).

## Under the hood

Kotlin · Jetpack Compose and Material 3 · Navigation 3 · Room · WorkManager · Koin · OkHttp · kotlinx.serialization · libmpv and FFmpeg (via mpvlib Android) · HDiffPatch (C, via JNI) · Inter and Lucide icons

```text
app/src/main/java/com/a67med/frame/   Frame screens, library, music, subtitles, widgets and theme
app/src/main/java/app/gyrolet/mpvrx/  Player, player settings and updater (from mpvRx)
app/src/main/cpp/                     HDiffPatch and the JNI patch bridge
app/schemas/                          Room schema history for migrations
scripts/                              Release packaging and manifest signing
.github/workflows/                    CI and release automation
docs/assets/                          README images and branding
```

## Screenshots

All captures come from Frame v1.2.0 on an Android emulator with a demonstration library.

<table>
  <tr>
    <td align="center" width="25%"><img src="docs/assets/screenshots/movies/home.webp" alt="Home"><br><sub>Home</sub></td>
    <td align="center" width="25%"><img src="docs/assets/screenshots/movies/movies.webp" alt="Movie library as a grid of posters"><br><sub>Movies</sub></td>
    <td align="center" width="25%"><img src="docs/assets/screenshots/movies/shows.webp" alt="TV shows"><br><sub>TV shows</sub></td>
    <td align="center" width="25%"><img src="docs/assets/screenshots/movies/episodes.webp" alt="A show with its seasons and episodes"><br><sub>Episodes</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/movies/movie-details.webp" alt="Movie details"><br><sub>Movie details</sub></td>
    <td align="center"><img src="docs/assets/screenshots/movies/collection.webp" alt="A collection with its movies in order"><br><sub>Collections</sub></td>
    <td align="center"><img src="docs/assets/screenshots/movies/insights.webp" alt="Library insights"><br><sub>Insights</sub></td>
    <td align="center"><img src="docs/assets/screenshots/app/search.webp" alt="Search results from the whole app"><br><sub>Search</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/music/songs.webp" alt="Songs and the mini-player"><br><sub>Songs and mini-player</sub></td>
    <td align="center"><img src="docs/assets/screenshots/music/album.webp" alt="An album with its songs"><br><sub>Albums</sub></td>
    <td align="center"><img src="docs/assets/screenshots/music/now-playing.webp" alt="Music player"><br><sub>Now playing</sub></td>
    <td align="center"><img src="docs/assets/screenshots/music/queue.webp" alt="The queue in the music player"><br><sub>Queue</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/app/widgets.webp" alt="The widget gallery in Settings"><br><sub>Widgets</sub></td>
    <td align="center"><img src="docs/assets/screenshots/app/appearance-frame.webp" alt="Appearance settings in the Frame theme"><br><sub>Frame theme</sub></td>
    <td align="center"><img src="docs/assets/screenshots/app/appearance-frame-black.webp" alt="Appearance settings in Frame Black"><br><sub>Frame Black</sub></td>
    <td align="center"><img src="docs/assets/screenshots/app/appearance-material-you.webp" alt="Appearance settings in Material You"><br><sub>Material You</sub></td>
  </tr>
</table>

<p align="center"><img src="docs/assets/screenshots/player/video-player.webp" alt="Landscape video player" width="80%"><br><sub>Video player</sub></p>

## Credits and license

Frame is a modified version of [mpvRx](https://github.com/Riteshp2001/mpvRx) by Ritesh Pandit and contributors, which builds on mpvKt and [mpv-android](https://github.com/mpv-android/mpv-android). It is distributed under the [GNU Affero General Public License v3.0 or later](LICENSE). Third-party components, fonts, shaders and their licenses are listed in [NOTICE.md](NOTICE.md).

**TMDB.** This product uses the TMDB API but is not endorsed or certified by TMDB. Movie and TV metadata and images shown in Frame come from [The Movie Database](https://www.themoviedb.org) when you add your own API key.

**Pictures in this README.** The films, shows, people, artists, songs, posters and covers in the screenshots were made up for them.

Contributions are welcome. Please open an issue before large changes, and follow the [Code of Conduct](CODE_OF_CONDUCT.md). By contributing you agree that your work is licensed under AGPL-3.0-or-later.

[release]: https://github.com/A67med/Frame-Mobile/releases/tag/v1.1.1
[apk]: https://github.com/A67med/Frame-Mobile/releases/download/v1.1.1/Frame-v1.1.1-arm64-v8a.apk
