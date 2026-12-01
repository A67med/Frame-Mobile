# Frame (Android)

**Frame** is a local-first cinema application for Android focused on movies and television, built on top of the proven `libmpv` playback engine from [mpvRx](https://github.com/Riteshp2001/mpvRx) (`v3.2.0`) and inspired by the visual identity of [Frame Desktop](https://github.com/A67med/Frame).

- **Installed application name:** `Frame`
- **Package ID:** `com.a67med.frame`
- **Repository:** `Frame-Mobile` (private)
- **License:** [GNU Affero General Public License v3.0 (AGPL-3.0)](LICENSE) — see [NOTICE.md](NOTICE.md) for upstream and third-party attribution.

---

## Key Capabilities

### Playback Engine (Preserved `libmpv` Core)
- Native `libmpv` playback with hardware/software decoding, Vulkan/OpenGL (`gpu` / `gpu-next`) backends, HDR tone mapping (`hdr-toys`), Anime4K/GLSL shaders, dual subtitles, audio track selection, gestures, Picture-in-Picture, and local network protocols (SMB, WebDAV, SFTP, HTTP/HTTPS, direct URLs).
- Automatically synchronizes playback progress and watched state back to the active Frame profile (`FramePlaybackSync`).
- Passes matched TMDB/IMDb/season/episode metadata into the player for online subtitle lookup and intro/outro detection.

### Local-First Smart Library
- Android Storage Access Framework (`OpenDocumentTree`) folder selection with persistent URI permissions — no broad `MANAGE_EXTERNAL_STORAGE` requirement.
- Recursive incremental video indexing with movie/episode filename parsing (`S01E02`, `1x02`, `Season/Episode`, numeric titles like `1917`).
- Optional TMDB metadata matching (user-supplied API key or v4 Bearer token stored locally), manual match/rematch/unmatch, series season/episode grouping, and direct file/URL playback.
- Unavailable folders retain watch history without data loss.

### Discovery, Worldwide Digital Releases & Following
- **Radar:** Trending cinema, recent releases, upcoming calendar, and **Worldwide Global Digital Releases** aggregating TMDB digital release entries (`type == 4`) across all markets without region lock, distinguishing true digital releases from theatrical/physical/TV dates.
- **Cairo Timezone (`Africa/Cairo`):** Date-only release strings (including TMDB `T00:00:00.000Z` placeholders) are preserved strictly without day shifting or fabricated timestamps; real ISO timestamps convert accurately to `Africa/Cairo`.
- **Following:** Follow unlimited actors, directors, writers, and creators with Recent & Upcoming filmography timelines, cameo/archive/self/one-off TV guest filtering, and cross-person deduplication.
- **Offline Cache:** Cached Radar and Following feeds remain browsable when offline.

### Online Subtitles (OpenSubtitles + Multi-Provider)
- Integrated official **OpenSubtitles REST API v1** (user-configurable API key, optional account login, 64-bit `OpenSubtitlesHash`, TMDB/IMDb/query search) with public V3 IMDb fallback alongside Wyzie and SubtitleHub.
- Arabic (`ar`) and English (`en`) enabled by default with UTF-8/RTL rendering and in-player styling.

### Profiles, Collections & Theme Studio
- Multi-profile local support (separate Continue Watching, watch history, watchlist, and custom collections per profile).
- **Theme Studio:** 6 Frame cinematic presets (`Frame`, `Project Hail Mary`, `La La Land`, `Dune`, `Doomsday`, `Zodiac`), classic palettes, Material You, AMOLED pure black, live preview, custom color tokens, geometry/surface controls, undo/redo, and `.framestyle` import/export compatible with Frame Desktop.

---

## Installation

Download the signed release APK from the repository's **Releases** page:

- **`Frame-v0.1.0-arm64-v8a.apk`** — Recommended for modern 64-bit ARM Android devices (including Samsung Galaxy phones).
- **`Frame-v0.1.0-universal.apk`** — Universal APK supporting all ABIs (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`).
- **`Frame-v0.1.0-SHA256SUMS.txt`** — SHA-256 verification checksums.

### Optional API Configuration (In-App)
Frame ships with **no hardcoded personal API keys**. Inside **You → Services & API Keys**, you can optionally enter:
1. **TMDB API Key (v3) or Read Access Token (v4)** — unlocks rich library metadata matching, Radar, Worldwide Digital Releases, and Following.
2. **OpenSubtitles API Key** (and optional username/password) — unlocks official OpenSubtitles REST v1 hash/TMDB/IMDb subtitle search and download.

---

## Building from Source

### Prerequisites
- **JDK 21** (Temurin / Adoptium recommended)
- **Android SDK** with `platforms;android-37.2` and `build-tools;36.0.0`

### Build & Test Commands
```bash
# Run JVM unit tests
./gradlew testStandardDebugUnitTest

# Build arm64-v8a debug APK
./gradlew assembleStandardDebug -PtargetAbi=arm64-v8a

# Build signed release APKs (requires keystore.properties or FRAME_KEYSTORE_* env vars)
./gradlew assembleStandardRelease
```

Signing credentials are never committed to Git. Provide either a local `keystore.properties` file (gitignored) with `storeFile`, `storePassword`, `keyAlias`, `keyPassword`, or environment variables `FRAME_KEYSTORE_PATH`, `FRAME_KEYSTORE_PASSWORD`, `FRAME_KEY_ALIAS`, `FRAME_KEY_PASSWORD`.

---

## Verification & Known Hardware Scope (`v0.1.0`)

- **Verified:** Debug & signed Release builds (`arm64-v8a` + `universal`), 18/18 JVM unit tests (`CairoTimeTest`, `MediaFilenameParserTest`, `RadarAggregatorTest`, `OpenSubtitlesAndOrchestratorTest`, `FrameStyleFormatTest`), Android Lint, `apksigner` certificate/signature verification, and `aapt2` APK identity/manifest verification (`com.a67med.frame`, label `Frame`).
- **Not yet verified on physical hardware:** Live on-device testing on a physical Android phone (e.g., Samsung Galaxy A57 / One UI) has not been executed yet for `v0.1.0`, including MediaCodec hardware decoding, Vulkan vs OpenGL backend behavior, HDR/Dolby Vision output, One UI adaptive icon rendering, and sustained thermal behavior.

---

## License & Attribution

Frame for Android is licensed under the **GNU Affero General Public License v3.0 (AGPL-3.0)**.
Built upon [mpvRx](https://github.com/Riteshp2001/mpvRx) (`v3.2.0`, commit `5866ca52d2e29321ddb5875d13ce378238c2c875`). See [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md) for full licensing, modification notices, and third-party attributions.
