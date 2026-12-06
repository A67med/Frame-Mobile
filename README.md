# Frame Mobile

**A local-first Android library and player for movies, TV and music.** Organize the folders you already have, pick up where you left off, and play video and audio with libmpv in a minimal, AMOLED-first Frame interface.

**[Download for Android][latest]** · [Release notes][releases]

![Frame Mobile showing Home with Continue Watching and the Library with movie posters and Quick Resume](docs/assets/readme/showcase/home-library.webp)

## Get started

1. Download the signed **ARM64 Standard APK** from the [latest release][latest]. Frame requires Android 8.0 or later and an ARM64 device.
2. From **Home**, use **Open file** to play a local video or **Stream URL** when you have a direct video link.
3. To build a library, grant access to your movie and TV folders during setup or in **Settings → Library → Video source folders**. Add audio folders separately under **Settings → Music → Source folders**.

Frame keeps your library, history and playback progress on the device. Playback from local files works offline. Online discovery, metadata, subtitles, AI subtitle translation and lyrics use their respective services when configured and available.

## Watch

Home puts unfinished titles within reach. Library groups episodes by show and separates movies, TV and history. Filter by category, sort your collection, or jump back into a title with Quick Resume.

![Frame's landscape libmpv video player with a minimal seekbar, Lucide controls, and MX-style right-edge side panels](docs/assets/readme/showcase/video-playback.webp)

In landscape playback, **Audio**, **Subtitles**, and **More** open as clean right-edge side panels without pausing playback. Choose tracks, adjust subtitle styling and timing, translate subtitles directly via **AI Subtitle Translation**, or keep video playing in picture-in-picture. The player supports hardware decoding, HDR on compatible displays, and configurable shaders.

## Listen

Browse the music folders you select by song, album, artist, playlist or folder. Choose which sections appear, save playlists and favorites, and follow synchronized lyrics in the full-screen player. Now Playing pairs a minimal AMOLED canvas (with optional dynamic album colors) with an interactive sculpted progress bar, clean transport controls, a Mini-Player adapted to your navigation style, gapless playback, crossfade and an equalizer.

![Frame's local music library, full-screen Now Playing controls, and synchronized lyrics view](docs/assets/readme/showcase/music.webp)

MusicBrainz and Cover Art Archive can enrich track information and fill in missing album art. Starting a video pauses active music and restores the queue and position when you leave the video player.

## Home-screen widgets

Frame provides four dedicated Android home-screen video widgets alongside its independent music widgets:

- **Continue Watching (4×2):** Resume your latest unfinished movie or episode directly at its saved position.
- **Continue Watching Collection (4×2):** Quick access to up to three unfinished titles at once.
- **Next Episode (2×2):** Jump into the next locally available episode of your current series.
- **Surprise Me (2×2):** Pick an unwatched local movie with one-tap shuffle and play.

## Explore

Radar surfaces trending films, digital releases and upcoming titles. Matched library titles open details with a synopsis, credits and recommendations, with links to IMDb, Letterboxd and Rotten Tomatoes where available.

![Radar's featured film carousel beside a movie detail screen with cast and external links](docs/assets/readme/showcase/radar-details.webp)

### Connect optional services

- **TMDB** adds video metadata, artwork and Radar browsing. In **Settings → Integrations → TMDB**, enter a v3 API key or a v4 Read Access Token. [TMDB API settings](https://www.themoviedb.org/settings/api)
- **OpenSubtitles** adds online subtitle search. In **Settings → Integrations → OpenSubtitles**, enter your consumer API key. You can also add your OpenSubtitles.com account for authenticated searches. [Manage OpenSubtitles API consumers](https://www.opensubtitles.com/en/consumers)
- **AI Subtitle Translation** configures your preferred AI provider and model in **Settings → Subtitles → AI subtitle translation** and lets you translate subtitle tracks directly inside the video player.

## Personalize

In **Settings → General → Appearance & navigation**, switch between **Frame Black** (true AMOLED black default) and **Material You** (dynamic system accents on AMOLED black), choose between the standard icon-only **Navigation Bar** and the floating **Navigation Island** with a live interactive preview, or enable optional **Scroll-aware navigation**. Use **Settings Search** to jump directly to any option. The Music and Radar tabs can each be shown or hidden independently.

![Frame Settings with 8-category architecture, General live appearance and navigation previews, and Settings Search](docs/assets/readme/showcase/settings.webp)

Check for compatible updates in **Settings → About Frame**.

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

Frame Mobile is built with Kotlin, Jetpack Compose, Room, Lucide Icons, Inter, and libmpv. It is derived from [mpvRx](https://github.com/Riteshp2001/mpvRx) and distributed under the [GNU Affero General Public License v3.0 or later](LICENSE). See [third-party and upstream notices](NOTICE.md).

This product uses the TMDB API but is not endorsed or certified by TMDB.

[latest]: https://github.com/A67med/Frame-Mobile/releases/latest
[releases]: https://github.com/A67med/Frame-Mobile/releases
