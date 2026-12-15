<div align="center">

# Frame Mobile

**Movies, series and music from your own folders, together on Android.**

[![Frame v0.8.1](https://img.shields.io/badge/Frame-v0.8.1-f3ae69?style=flat-square)](https://github.com/A67med/Frame-Mobile/releases/tag/v0.8.1)
[![Frame Android CI](https://github.com/A67med/Frame-Mobile/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/A67med/Frame-Mobile/actions/workflows/build.yml)
[![AGPL 3.0 or later](https://img.shields.io/badge/license-AGPL--3.0--or--later-506171?style=flat-square)](LICENSE)

[**Download for Android**][apk] &nbsp; · &nbsp; [Release notes][release] &nbsp; · &nbsp; [Gallery](docs/assets/readme/originals) &nbsp; · &nbsp; [Build from source](#build-from-source)

</div>

![Frame Home and movie grid, with artwork, watch progress and the floating navigation island](docs/assets/readme/showcase/overview.webp)

Frame turns the folders you choose into a personal media library. Browse by poster, jump back into an episode, or queue an album while you decide what to watch. Frame is a local player. It doesn’t offer a streaming service or include the media shown here.

## Start with your files

1. Install the [signed v0.8.1 APK][apk] on an **ARM64 device running Android 8.0 or later**. If Android asks, allow the app you used to open the APK to install it, then confirm.
2. Choose **Open file** on Home, or add a folder under **Settings → Library → Video source folders**. For music, choose **Settings → Music → Source folders**.
3. Open **Settings → Integrations** to add artwork, title information or online subtitle search. Local playback works without API keys.

## Watch

![Series posters and Severance episode list in Frame](docs/assets/readme/showcase/series.webp)

**Library** separates films, series and history. Frame groups episodes by season, lets you correct a title match and remembers progress for each local copy. **Continue watching** brings unfinished titles back to Home. Use **Resume** in Library to pick one directly.

| From the library | During playback |
| --- | --- |
| Search titles, sort the grid and rescan selected folders. | Seek with gestures, select audio tracks or switch to picture-in-picture. |
| Keep downloaded artwork and saved metadata available offline. | Load external subtitles, pair two tracks and tune font, timing and line spacing. |
| Explore trending and upcoming films in Radar with TMDB. | Use **Stream URL** on Home for a direct media link you provide. |

![Frame landscape video player showing transport controls over a still-image test clip](docs/assets/readme/showcase/playback.webp)

The libmpv player keeps audio, subtitle and playback options within reach. Controls open in side panels in landscape and bottom sheets in portrait. Hardware decoding and HDR depend on device support.

**AI subtitle translation** works from the Subtitles panel. Choose the source track and target language, then reuse a cached translation when available. Translation sends subtitle text to the provider you configure.

## Listen

![Album covers in the music library and the full-screen music player](docs/assets/readme/showcase/music.webp)

Browse songs, albums, artists, folders and playlists. Drag tracks to reorder the [queue](docs/assets/readme/originals/queue.png), follow synchronized or plain lyrics when available, and choose gapless playback or a crossfade. The [mini-player](docs/assets/readme/originals/tracks.png) keeps transport controls visible as you browse. Starting a video pauses music and preserves your queue.

## Make it yours

![Movie details and the organized Settings screen](docs/assets/readme/showcase/details.webp)

- **Appearance** — Choose the default slate and amber Frame theme, pure black Frame Black or Material You. Adjust interface scale, hide Music or Radar and preview navigation styles in **Settings → General**.
- **Navigation Island** — The optional floating bar uses filled icons to mark the current tab. Turn on scroll-aware navigation to hide the bar while browsing.
- **Widgets** — Resume a title, see up to three unfinished videos, open the next local episode or let Surprise Me pick an unwatched movie. Separate music widgets control playback.

[View the original Android captures](docs/assets/readme/originals) · [See what changed in v0.8.1](CHANGELOG.md)

## Optional services

| Service | Configuration |
| --- | --- |
| TMDB | In **Settings → Integrations → TMDB**, enter a [v3 API key or v4 Read Access Token](https://developer.themoviedb.org/docs/getting-started) for metadata, artwork, credits and Radar. |
| OpenSubtitles | In **Settings → Integrations → OpenSubtitles**, enter a [consumer API key](https://opensubtitles.tawk.help/article/getting-started). Account login is optional. |
| AI subtitles | In **Settings → Subtitles → AI subtitle translation**, select a provider, configure its credentials and choose a model. |
| Music metadata | MusicBrainz and Cover Art Archive can fill gaps in local tags and cover art. |

## Installation and Smart Updates

**[Frame Mobile v0.8.1][release]** ships as a [full signed Standard APK][apk]. To upgrade, install it over your existing official copy. Uninstalling first can erase local settings and history.

Check for updates under **Settings → About Frame**. When a verified direct patch for your exact installed APK saves at least 30%, Frame shows **Smart Update** with the smaller download size. You can always choose the complete APK. For v0.7.5 and earlier, use the full APK to reach v0.8.1.

<details>
<summary>How Frame checks a Smart Update</summary>

Frame checks a signed manifest against its pinned release key and matches the installed APK by SHA-256, size, version code, ABI and variant. A missing manifest, split install, changed base file, unavailable patch engine or insufficient temporary space selects the full download.

Frame verifies the patch, reconstructs a separate APK in private storage and checks its digest, package, version and signing certificate. Android asks you to confirm installation. If a patch fails after downloading begins, Frame asks before switching to the larger download.

The [release workflow](.github/workflows/release.yml) uses [HDiffPatch](https://github.com/sisong/HDiffPatch) to create direct patches from up to five eligible stable versions. Each patch must reconstruct the exact signed APK. The full APK, manifest and detached signature accompany eligible patches on the [release page][release]. Patch files are for the in-app updater.

</details>

## Build from source

Frame uses Kotlin, Jetpack Compose, Room, libmpv and a small native HDiffPatch bridge. Install **JDK 21**, Android SDK **37.2**, Build-Tools **36.0.0**, NDK **27.3.13750724** and CMake **3.22.1**. Set `ANDROID_HOME` or `sdk.dir` in `local.properties`.

```sh
./gradlew :app:assembleStandardDebug -PtargetAbi=arm64-v8a
./gradlew :app:testStandardDebugUnitTest :app:lintStandardRelease -PtargetAbi=arm64-v8a
./gradlew :app:connectedStandardDebugAndroidTest -PtargetAbi=x86_64
```

Use `gradlew.bat` on Windows. The last command requires a running x86_64 emulator. Find builds under `app/build/outputs/apk/standard/`.

<details>
<summary>Signing and packaging</summary>

For a signed build, supply `storeFile`, `storePassword`, `keyAlias` and `keyPassword` in a private `keystore.properties`, or set `FRAME_KEYSTORE_PATH`, `FRAME_KEYSTORE_PASSWORD`, `FRAME_KEY_ALIAS` and `FRAME_KEY_PASSWORD`. Run `./gradlew :app:assembleStandardRelease -PtargetAbi=arm64-v8a`. Keep signing material out of Git.

GitHub Actions takes the keystore as `FRAME_KEYSTORE_BASE64` and requires the other three secrets. The [packaging script](scripts/smart_update_release.py) checks the official signing identity. The workflow verifies uploaded asset sizes and hashes before promotion.

</details>

## Credits and license

Frame is derived from [mpvRx](https://github.com/Riteshp2001/mpvRx) and distributed under the [GNU Affero General Public License v3.0 or later](LICENSE). The interface uses Inter and Lucide icons. See [third-party notices](NOTICE.md).

This product uses the TMDB API but is not endorsed or certified by TMDB.

The gallery shows Frame running on an isolated Android emulator. Demonstration entries use artwork and metadata from Cinemeta, MetaHub, [TVmaze](https://www.tvmaze.com/shows/44933/severance) and Deezer. Playback examples use a locally generated still-image clip and silent audio. Artwork belongs to its respective rights holders.

[release]: https://github.com/A67med/Frame-Mobile/releases/tag/v0.8.1
[apk]: https://github.com/A67med/Frame-Mobile/releases/download/v0.8.1/Frame-v0.8.1-arm64-v8a.apk
