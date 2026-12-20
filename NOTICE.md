# Third-Party & Upstream Notices

## Frame for Android

**Frame** (`com.a67med.frame`, repository `Frame-Mobile`) is a modified derivative work based on **mpvRx**, licensed under the **GNU Affero General Public License v3.0 or later (AGPL-3.0-or-later)**.

- **Modification Notice (AGPL-3.0 §5(a))**: Modified by A67med starting December 2026 to build Frame, a cinema-focused local-first + network movies and television application for Android.
- **License**: GNU Affero General Public License v3.0 (`LICENSE`).
- **Corresponding Source**: Whenever Frame binaries are distributed, complete Corresponding Source code is made available under the terms of the GNU AGPL-3.0.

## Upstream Foundation

- **Project**: [mpvRx](https://github.com/Riteshp2001/mpvRx)
- **Original Author & Contributors**: Ritesh Pandit (`Riteshp2001`) and the mpvRx / mpvKt / mpv-android contributors
- **Recorded Upstream Base Revision**: Tag `v3.2.0` (`5866ca52d2e29321ddb5875d13ce378238c2c875`, 2026-11-28)
- **License**: GNU AGPL-3.0-or-later

## Native Playback Engine & Bundled Assets

- **mpvlib Android** (`app.gyrolet.mpvlib`, built from `https://github.com/Riteshp2001/mpvlibAndroid`): Prebuilt `libmpv` and FFmpeg native libraries for Android. Subject to GPL-2.0+/LGPL-2.1+ and component licenses of mpv, FFmpeg, libass, dav1d, libplacebo, and Vulkan/OpenGL dependencies.
- **Anime4K Shaders** (`app/src/main/assets/shaders/anime4k/`): MIT License — bloc97 / Anime4K contributors.
- **hdr-toys Shaders** (`app/src/main/assets/shaders/hdr-toys/`): MIT License — hdr-toys contributors.
- **Media Format Logos** (`app/src/main/assets/media_format_logos/`): See bundled `LICENSE.txt`.
- **Audio Format Logos** (`app/src/main/assets/audio_format_logos/`): See bundled `NOTICE.txt`.
- **AutoEq Targets** (`app/src/main/assets/eq_targets/`): See bundled `LICENSE-AutoEq.txt` and `NOTICE.txt`.
- **MediaInfo Android** (`io.github.marlboro-advance:mediainfo-android`): BSD-2-Clause License.
- **HDiffPatch** (`app/src/main/cpp/hdiffpatch/`, `v5.1.3`): MIT License — Copyright (c) 2012–2026 HouSisong (`https://github.com/sisong/HDiffPatch`). Used for bounded-memory Smart Update differential APK reconstruction.

## Fonts & Icons

- **Inter** (`app/src/main/res/font/`): SIL Open Font License 1.1 — The Inter Project Authors.
- **Noto Sans Arabic**, **IBM Plex Sans Arabic** and **Tajawal** subtitle fonts (`app/src/main/assets/subtitle-fonts/`): SIL Open Font License 1.1 — see the bundled `*-OFL.txt` files and `SOURCES.txt`.
- **Lucide** icons (via `com.composables:icons-lucide-android`): ISC License — Lucide contributors.

## Major Open-Source Libraries

- AndroidX, Jetpack Compose, Material 3, Room, Navigation 3, WorkManager, Media3 — Apache-2.0
- Kotlin Standard Library, Coroutines, Serialization, Immutable Collections — Apache-2.0
- Koin — Apache-2.0
- OkHttp — Apache-2.0
- libarchive-android / TrueTypeParser / Haze / Kyant Backdrop & Shapes / Reorderable / Timber — Apache-2.0 / BSD / MIT

Earlier versions included SMBJ, DCERPC, JSch, Sardine-Android, Apache Commons Net, NanoHTTPD and Telephoto under their respective open-source licenses.

## Metadata & Subtitle Services

- **TMDB**: Metadata, imagery, discovery, and release information may be fetched from The Movie Database (TMDB). Frame is not endorsed or certified by TMDB.
- **OpenSubtitles / Wyzie / Subtitle Hub**: Optional online subtitle search providers used at the user's request with user-configurable credentials where required.

Frame’s Dracula preset adapts the [Dracula Theme palette](https://draculatheme.com/contribute) by Zeno Rocha and the Dracula contributors. [Original project and MIT license](https://github.com/dracula/dracula-theme/blob/main/LICENSE).
