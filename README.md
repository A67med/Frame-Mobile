# Frame Mobile

**A local-first Android cinema and music player built on libmpv.** Organize the folders you already have, pick up right where you left off, and enjoy movies, TV shows, and local music inside a minimal, AMOLED-first Frame interface.

**[Download for Android][latest]** · [Release notes][releases]

![Frame Mobile overview showing Home, Library, and Radar in Frame Black](docs/assets/readme/showcase/hero-overview.webp)

## Design language

Frame Mobile uses a custom **Frame Black** design system built for AMOLED displays (`#000000` background, restrained neutral charcoal panels, white primary text and icons) paired with **Inter** typography (with automatic Arabic and non-Latin fallback) and a unified **Lucide** icon system across every screen, dialog, player, notification, and widget.

- **Appearance modes:** **Frame Black** by default, plus optional **Material You** dynamic system accents that preserve the AMOLED black canvas and neutral dark surfaces.
- **Navigation styles:** Minimal icon-only **Navigation Bar** (`Home → Music → Library → Radar → Settings`) with a sliding active capsule and outline-to-filled icon transitions, an optional opaque floating **Navigation Island**, and optional **Scroll-aware navigation**.

## Get started

1. Download the signed **ARM64 Standard APK** from the [latest release][latest]. Frame requires Android 8.0 or later and an ARM64 device.
2. From **Home**, use **Open file** to play a local video immediately or **Stream URL** for a direct link.
3. Grant access to your movie and TV folders during setup or in **Settings → Library → Video source folders**. Add local audio folders separately in **Settings → Music → Source folders**.

Your library, watch history, playlists, and playback progress stay on your device. Local playback works completely offline; optional online services are used only when configured and available.

## Watch

Home surfaces unfinished titles and recently added media. Library groups TV episodes by show, separates Movies, TV Shows, and History, and provides a compact **Quick Resume** action.

![Frame Mobile landscape video player with minimal controls, thin seekbar, and MX-style right-edge AI Subtitle Translation side panel](docs/assets/readme/showcase/video-player.webp)

- **MX-style side panels:** In landscape playback, **Audio**, **Subtitles**, and **More** slide open as opaque right-edge panels without pausing playback (adapting cleanly to dark bottom drawers in portrait).
- **AI Subtitle Translation:** Translate subtitle tracks directly inside the video player's **Subtitles** side panel with source track selection, target language picker, cached translation reuse, and direct Settings configuration when unconfigured.
- **libmpv playback engine:** Hardware decoding, HDR support on compatible displays, configurable shaders (Anime4K, HDR Toys), dual subtitles, gestures, and picture-in-picture.

## Listen

Browse your selected music folders by Songs, Albums, Artists, Playlists, or Folders—each section toggleable independently.

![Frame Mobile local Music Library and redesigned AMOLED Now Playing screen with Arabic metadata and interactive progress bar](docs/assets/readme/showcase/music-experience.webp)

- **Redesigned Now Playing:** Minimal AMOLED layout (with optional dark **Dynamic album colors**), crisp square artwork, Arabic and RTL metadata support, an interactive sculpted progress bar, clean transport controls, synchronized and plain lyrics with manual-scroll yield, and drag-to-reorder Queue.
- **Adaptive Mini-Player & coordinated audio:** Integrates with both the Navigation Bar and Navigation Island. Starting a video pauses active music and restores the track, queue, and position after leaving the video player. Includes gapless playback, configurable crossfade (0–12s), equalizer, MusicBrainz enrichment, and Cover Art Archive fallback.

## Home-screen widgets

Frame ships four Android home-screen video widgets alongside its independent music widgets, all following your Frame Black or Material You appearance:

- **Continue Watching (4×2):** Resume your latest unfinished movie or episode directly at its saved timestamp.
- **Continue Watching Collection (4×2):** Quick access to up to three unfinished local titles.
- **Next Episode (2×2):** Jump straight into the next locally available episode of your current series.
- **Surprise Me (2×2):** Pick an unwatched local movie with one-tap shuffle and play.

## Explore

Radar surfaces trending films, worldwide digital releases, and upcoming titles. Title detail screens present overview metadata, cast and credits, recommendations, and direct links to IMDb, Letterboxd, and Rotten Tomatoes.

![Frame Mobile Radar discovery feed and Movie Details screen with cast and external links](docs/assets/readme/showcase/radar-details.webp)

### Optional integrations

- **TMDB:** Adds video metadata, posters, backdrops, and Radar browsing via **Settings → Integrations → TMDB** (v3 API key or v4 Read Access Token). [TMDB API settings](https://www.themoviedb.org/settings/api)
- **OpenSubtitles:** Adds online subtitle search via **Settings → Integrations → OpenSubtitles** (consumer API key and optional account login). [Manage OpenSubtitles API consumers](https://www.opensubtitles.com/en/consumers)
- **AI Subtitle Translation:** Configure your AI provider and model in **Settings → Subtitles → AI subtitle translation**.

## Settings & personalization

Settings are organized into eight focused categories—**General**, **Library**, **Video Player**, **Subtitles**, **Music**, **Integrations**, **Storage & Data**, and **About Frame**—with section-specific resets (preserving media, library, watch history, and API credentials) and fast **Settings Search**.

![Frame Mobile 8-category Settings and General screen comparing Frame Black Navigation Bar with Material You Navigation Island live previews](docs/assets/readme/showcase/settings-themes.webp)

In **Settings → General → Appearance & navigation**, switch between **Frame Black** and **Material You**, preview **Navigation Bar** vs **Navigation Island** interactively with the live component, toggle **Scroll-aware navigation**, adjust interface scale, or hide the Music and Radar tabs independently.

## Build from source

Use **JDK 21**, Android SDK platform **37.2**, and build tools **36.0.0**. Set `ANDROID_HOME` or `sdk.dir` in `local.properties` and run the Gradle wrapper from the repository root (`gradlew.bat` on Windows).

```sh
./gradlew :app:assembleStandardDebug -PtargetAbi=arm64-v8a
./gradlew :app:testStandardDebugUnitTest :app:lintStandardRelease
```

<details>
<summary>Device tests and release builds</summary>

Run `:app:connectedStandardDebugAndroidTest` with a connected device or emulator (`-PtargetAbi=x86_64` for x86_64 emulators).

For a signed release build, configure `storeFile`, `storePassword`, `keyAlias`, and `keyPassword` in local `keystore.properties`, or set `FRAME_KEYSTORE_PATH`, `FRAME_KEYSTORE_PASSWORD`, `FRAME_KEY_ALIAS`, and `FRAME_KEY_PASSWORD`:

```sh
./gradlew :app:assembleStandardRelease -PtargetAbi=arm64-v8a
```

APKs are written under `app/build/outputs/apk/standard/`. The in-app updater in **Settings → About Frame** matches signed `Frame-v<version>-<abi>.apk` assets to stable GitHub tags.

</details>

## License and credits

Frame Mobile is built with Kotlin, Jetpack Compose, Room, Lucide Icons, Inter, and libmpv. It is derived from [mpvRx](https://github.com/Riteshp2001/mpvRx) and distributed under the [GNU Affero General Public License v3.0 or later](LICENSE). See [third-party and upstream notices](NOTICE.md).

This product uses the TMDB API but is not endorsed or certified by TMDB.

[latest]: https://github.com/A67med/Frame-Mobile/releases/latest
[releases]: https://github.com/A67med/Frame-Mobile/releases
