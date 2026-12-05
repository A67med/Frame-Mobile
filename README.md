# Frame Mobile

**A local-first Android library and player for movies, TV and music.** Organize the folders you already have, pick up where you left off, and play video and audio with libmpv.

**[Download for Android][latest]** · [Release notes][releases]

![Frame Mobile showing Home with Continue Watching and the Library with movie posters and Quick Resume](docs/assets/readme/showcase/home-library.webp)

## Get started

1. Download the signed **ARM64 Standard APK** from the [latest release][latest]. Frame requires Android 8.0 or later and an ARM64 device.
2. From **Home**, use **Open file** to play a local video or **Stream URL** when you have a direct video link.
3. To build a library, grant access to your movie and TV folders during setup or in **Settings → Video library → Video source folders**. Add audio folders separately under **Settings → Music library & player**.

Frame keeps your library, history and playback progress on the device. Playback from local files works offline. Online discovery, metadata, subtitles and lyrics use their respective services when available.

## Watch

Home puts unfinished titles within reach. Library groups episodes by show and separates movies, TV and history. Filter by category, sort your collection, or jump back into a title with Quick Resume.

![Frame's landscape libmpv video player with a seek bar, track controls, subtitles and picture-in-picture](docs/assets/readme/showcase/video-playback.webp)

Choose audio and subtitle tracks, adjust subtitle styling and timing, or keep video playing in picture-in-picture. The player supports hardware decoding, HDR on compatible displays, and configurable shaders. It can use embedded subtitles, local subtitle files, and online subtitle search.

## Listen

Browse the music folders you select by song, album, artist or folder. Choose which sections appear, save playlists and favorites, and follow synchronized lyrics in the full-screen player. Use the Mini-Player across tabs, or configure gapless playback, crossfade and the equalizer.

![Frame's local music library, full-screen Now Playing controls, and synchronized lyrics view](docs/assets/readme/showcase/music.webp)

MusicBrainz and Cover Art Archive can enrich track information and fill in missing album art. Starting a video pauses active music and restores the queue and position when you leave the video player.

## Explore

Radar surfaces trending films, digital releases and upcoming titles. Matched library titles can open details with a synopsis, credits and recommendations, with links to IMDb, Letterboxd and Rotten Tomatoes where available.

![Radar's featured film carousel beside a movie detail screen with cast and external links](docs/assets/readme/showcase/radar-details.webp)

### Connect optional services

- **TMDB** adds video metadata, artwork and Radar browsing. In **Settings → Subtitles & metadata → TMDB**, enter a v3 API key or a v4 Read Access Token. [TMDB API settings](https://www.themoviedb.org/settings/api)
- **OpenSubtitles** adds online subtitle search. In **Settings → Subtitles & metadata → OpenSubtitles**, enter your consumer API key. You can also add your OpenSubtitles.com account for authenticated searches. [Manage OpenSubtitles API consumers](https://www.opensubtitles.com/en/consumers)

## Personalize

**Theme Studio** offers built-in palettes, Material You, light, dark and AMOLED modes, and controls for typography, spacing and the navigation island. Use Settings Search to jump to a specific control. The Music and Radar tabs can each be hidden.

![Frame Settings with a search button, a Theme Studio card and grouped navigation, music and video library controls](docs/assets/readme/showcase/settings.webp)

The showcase uses [device captures](docs/assets/readme/captures/) from [Frame Mobile v0.5.0][showcase-release]. Check for compatible updates in **Settings → About Frame**.

## Build from source

Use **JDK 21**, Android SDK platform **37.2** and build tools **36.0.0**. Set `ANDROID_HOME` or `sdk.dir` in `local.properties`. Run the Gradle wrapper from the repository root. On Windows, use `gradlew.bat`.

```sh
./gradlew :app:assembleStandardDebug -PtargetAbi=arm64-v8a
./gradlew :app:testStandardDebugUnitTest :app:lintStandardRelease
```

<details>
<summary>Device tests and release builds</summary>

Run `:app:connectedStandardDebugAndroidTest` with a connected device or emulator. Use `-PtargetAbi=x86_64` for an x86_64 emulator.

For a signed build, configure `storeFile`, `storePassword`, `keyAlias` and `keyPassword` in local `keystore.properties`, or set `FRAME_KEYSTORE_PATH`, `FRAME_KEYSTORE_PASSWORD`, `FRAME_KEY_ALIAS` and `FRAME_KEY_PASSWORD`.

```sh
./gradlew :app:assembleStandardRelease -PtargetAbi=arm64-v8a
```

APKs are written under `app/build/outputs/apk/standard/`. The in-app updater matches signed assets named `Frame-v<version>-<abi>.apk` to the corresponding stable GitHub tag.

</details>

## License and credits

Frame Mobile is built with Kotlin, Jetpack Compose, Room and libmpv. It is derived from [mpvRx](https://github.com/Riteshp2001/mpvRx) and distributed under the [GNU Affero General Public License v3.0 or later](LICENSE). See [third-party and upstream notices](NOTICE.md).

This product uses the TMDB API but is not endorsed or certified by TMDB.

[latest]: https://github.com/A67med/Frame-Mobile/releases/latest
[releases]: https://github.com/A67med/Frame-Mobile/releases
[showcase-release]: https://github.com/A67med/Frame-Mobile/releases/tag/v0.5.0
