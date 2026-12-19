# Changelog

## 0.8.5

- **Smart Updates & Release Reliability:** Hardened differential APK updates and Full APK fallback across ABI-matched APK resolution, authenticated manifest SHA-256 verification on cached and fallback APKs, `minSdk` compatibility gating, captive-portal/HTTP-416 download recovery, deterministic vs. transient failed-patch tracking, `PackageInstaller` cancel/failure differentiation, persisted update-sheet dismissal state, and explicit `-SD-2m` step-memory bounds + header verification in release tooling and GitHub Actions.
- **Widgets & Visual Previews:** Fixed the oversized **Continue Watching** widget by defaulting it to a sleek 1-row (`4×1`) compact card that expands seamlessly into a `4×2` cinematic hero when resized taller. Normalized sizing, outline clipping, responsive resize layouts, and contrast across all 6 video and music widgets (including Light Mode album art legibility, compact pill button layout, deduplicated Next Episode badges, and live Room progress on tap), and added dedicated visual picker previews (`previewLayout` and `previewImage`) for every widget.
- **Movie & TV Viewing Polish:** Removed the post-ready black reveal delay in video-open animations, calmed bouncy HUD/speed indicator transitions, enforced reduced-motion preferences across player overlays, fixed subtitle typography `first()` crash and `"null"` font-size display, added proper header/back/empty state to Online Subtitle Search, aligned zoom/audio-delay units and player panel styling, and refined Movie & Series Details loading/error states, deterministic season ordering, Resume/Play episode selection, and Series cast keys.
- **Home Screen & Technical Health:** Eliminated cached artwork placeholder flashes on scroll with synchronous memory-cache peeks and level-aware memory trimming; cleaned up Home Screen duplicate scan bars, hero button layout jump, Continue Watching formatting/height consistency, and Recently Added progress/shared-element transitions; removed unused Media3 ExoPlayer/HLS/UI artifacts; reduced background crossfade wakeups; throttled redundant foreground SAF rescans; and hardened TMDB, OpenSubtitles, MusicBrainz, and Cover Art Archive caching and cancellation.

## 0.8.1

- Lowered the floating Navigation Island to sit 4 dp above the system safe-area inset so it rests cleanly near the bottom edge without colliding with gesture or 3-button navigation. Updated dependent scroll clearances, the Music Mini Player, and floating Resume/Shuffle controls in lockstep.
- Added a smooth spring-animated active tab pill highlight behind the selected Navigation Island icon (replacing the solid filled icon) with high-contrast theme-adapted surface shades across **Frame**, **Frame Black**, and **Material You**.
- Persisted **Later** dismissal snoozing (24 hours per release) and 10-minute startup update check throttling while keeping manual **Check for Updates** immediate.

## 0.8.0

- The optional Navigation Island now sits 16 dp above the system navigation area. A filled icon and a light spring mark the active tab. Content, Resume, Shuffle and the mini-player clear the taller island.
- Smart Updates require a known installed ABI, matching package and certificate, confirmed free space and at least 30% savings. If a patch download exhausts its retries, Frame asks before downloading the larger APK.
- Release automation checks the official signing key before building and compares every draft asset with its staged digest and size. This release uses the full APK for v0.7.5 and earlier.
- The new project gallery shows the real Android interface with an isolated demonstration library.

## 0.7.7

- Refined the video controls, panel typography, icons, spacing, sliders, menus and transitions across Frame Black and Material You.
- **Subtitles → Add file** now browses accessible folders inside the player. Start beside the movie when permitted, go up with **...**, or switch storage locations without leaving playback.
- Bundled the Regular weights of **Noto Sans Arabic**, **IBM Plex Sans Arabic** and **Tajawal**. Line Spacing now ranges from −20 to +20, with a safeguard for small text.

## 0.7.6

- Subtitles, Style, Audio, More and the other video player panels now share the same size, position and transitions. Switching sections keeps the panel in place.
- Added **Line Spacing** under **Subtitles → Style → Typography**. Adjust multi-line text live from −10 to +20, with 0 as the default. Frame remembers the setting independently of font size and subtitle position.

## 0.7.5

- **Smart Updates (Differential APK Updates):** Extended Frame's GitHub-distributed updater with bounded-memory differential APK patching powered by **HDiffPatch v5.1.3** (`SHDiff` + Android system `libz.so`, ~2 MB streaming cache). Cryptographically verifies detached RSA-4096 signatures (`update-manifest.json.sig`) against Frame's pinned release key, matches the exact installed base APK by SHA-256 and ABI/variant, supports direct patches from up to the five most recent eligible stable releases (`>= v0.7.5`) when savings meet at least 30%, reconstructs the signed APK byte-for-byte with strict pre-patch size/memory bounds and post-patch SHA-256 + `PackageManager` signing verification, and preserves user-confirmed Full APK fallback whenever a patch is unavailable or fails verification. Legacy versions (`<= v0.7.0`) upgrade to `v0.7.5` via the standard full APK and become eligible for Smart Updates in subsequent compatible releases.
- **Redesigned Update Sheet & Resilient Download Management:** Styled the in-app Update Sheet with Frame's native design system (**Frame**, **Frame Black**, and **Material You**), displaying `Smart Update` savings and real asset sizes alongside a direct option to download the full APK instead. Improved download resumption with HTTP `ETag`/`Last-Modified` (`If-Range`) validator sidecars, explicit stage feedback (`Checking`, `Downloading`, `Preparing`, `Verifying`, `Ready`), cancellation, expired-partial cleanup, and persistent failed-patch avoidance.
- **Unified Floating Action Buttons & Adaptive Mini-Player Spacing:** Extracted a shared `FrameFloatingActionButton` component and centralized bottom-end clearance calculator so Music **Shuffle** / **New playlist** and Library **Resume** share identical height (`52.dp`), corner radius, borders, elevation, typography, system insets, and smooth animated vertical spacing above both Navigation Bar / Navigation Island and the Music Mini Player.
- **Reversible Resume Morphing Animation:** Replaced the two-surface `AnimatedContent` transition with a single continuously-driven, interruptible container-transform morph between the floating Resume button and the Resume selection menu with synchronized backdrop scrim and consistent dismissal via Close button, outside tap, Android Back, and immediate playback resume.
- **Scroll-Aware Floating Buttons:** Both Music Shuffle and Library Resume now collapse smoothly into anchored `52.dp` circular icon buttons when scrolling down and restore to extended pills when scrolling up, using consumed-vertical-scroll hysteresis that never flickers on micro-movements or interferes with horizontal page swipes, while retaining full TalkBack labels.
- **Animated Segmented Tab Indicators & Refined Haptics:** Added a shared sliding capsule indicator (`FrameSegmentedTabsRow`) with pixel-accurate clipped contrast for Library (`Movies`, `TV Shows`, `History`) and Music (`Songs`, `Albums`, `Playlists`, plus optional sections) synchronized with Music swipe gestures, paired with subtle non-duplicated haptics across Shuffle, Resume open/dismiss/select, and tab switching.
- **Reduced Motion & Release Automation:** Added `scripts/smart_update_release.py`, `scripts/ManifestSigner.java`, and `.github/workflows/release.yml` for automated draft-staged release builds, historical APK verification, patch generation, byte-for-byte + `apksigner` validation, and manifest signing, while respecting Android reduced-motion and accessibility settings across all new transitions.

## 0.7.0

- **Library Management:** Added destructive **Delete from device** and **Hide from Library** actions (with Room v6 migration and **Settings → Library → Hidden Movies** restoration).
- **Smart Resume & Widgets:** Introduced the floating Smart Resume control, unified Continue Watching eligibility across Home/Library/widgets, and fixed the **Next Episode** widget.
- **Music Player & Appearance:** Added inline scrollable Music Queue inside the full-screen portrait Music Player and introduced the signature **Frame** branded theme (`#0C1217` cinema slate + `#F3AE69` warm amber) as the fresh-install default.

## 0.6.0

- **Unified Frame Design System & Frame Black Default:** Replaced traditional Material Design and Liquid Glass surfaces with a custom, minimal, AMOLED-first design language (`#000000` background, `#101010` secondary surface, `#181818` panels, `#242424` selected capsules, `#929292` secondary text, `#FFFFFF` primary text/icons). Adopted **Inter** as the primary typeface (with automatic Arabic/non-Latin fallback) and unified the entire app, players, notifications, PiP actions, and widgets onto a single **Lucide** outline/filled icon family. Removed Liquid Glass, decorative wallpapers, animated backdrops, and retired theme presets.
- **Optional Material You Dynamic Accents:** Preserves the true AMOLED black canvas, neutral dark panels, and white inactive icons while applying system dynamic colors via one shared contrast-checked resolver to active icons, selected capsules, progress indicators, switches, and home-screen widgets.
- **Minimal Navigation & Adaptive Music Mini-Player:** Introduced a standard icon-only AMOLED black **Navigation Bar** (`Home → Music → Library → Radar → Settings`, with preserved accessibility labels) featuring a smooth sliding active capsule and outline-to-filled icon states. Retained an opaque dark floating **Navigation Island** as an optional style, added optional **Scroll-aware navigation** (off by default), and updated the **Music Mini-Player** to integrate seamlessly with both styles.
- **Four Android Home-Screen Video Widgets:** Added `Continue Watching` (4×2), `Continue Watching Collection` (4×2), `Next Episode` (2×2, locally available episodes only), and `Surprise Me` (2×2, unwatched local movies with refresh/play actions) with event-driven updates, offline-capable cached artwork rendering, Material You/Frame Black theme sync, and cold-start safe direct playback resume—while keeping existing music widgets independent.
- **Video Player Side Panels & AI Subtitle Translation:** Redesigned player sheets into **MX Player-inspired right-edge opaque dark side panels** in landscape (adaptive dark bottom drawers in portrait) that never auto-pause playback, paired with a minimal thin seekbar and unified Lucide controls. Exposed **AI Subtitle Translation** directly inside the Subtitles side panel with source track selection, target language picker, cached translation reuse, live progress/cancel, and direct Settings setup navigation when unconfigured.
- **Music Player Redesign & UI Polish:** Simplified Now Playing with a clean header + overflow menu, crisp artwork, refined title/artist/favorite row, balanced inline lyrics status teaser, custom organic sculpted progress bar (subtle animated wave while playing, pauses when paused/scrubbing/reduced-motion), Spotify/Apple Music transport hierarchy, optional **Dynamic album colors** (off by default; AMOLED black default), cleaner Lyrics (no blur haze, manual-scroll yield, Arabic/RTL support), and redesigned Queue rows. Aligned Music category pills, FAB capsules, Home quick-action cards, section headers, and Movie/Series detail headings into one consistent visual hierarchy.
- **Complete Settings Overhaul:** Removed Theme Studio and legacy theme/Liquid Glass/wallpaper screens; reorganized Settings into an 8-category structure (**General**, **Library**, **Video Player**, **Subtitles**, **Music**, **Integrations**, **Storage & Data**, **About Frame**) with interactive live previews for Appearance and Navigation styles, section-specific Reset to Default (preserving media, library, watch history, and API credentials), and a redesigned, bug-fixed **Settings Search**.

## 0.5.0

- **Controlled Music Source Folders & Section Visibility:** Scanned strictly user-selected music folders with readable folder paths and expired-access flags, added folder browsing, and allowed toggling individual Music sections.
- **Music UI & Mini-Player Refinements:** Refined the Music page branding, search motion, multi-select toolbar, artist avatars, Mini-Player dock integration, and full-screen Music Player layout.
- **Settings Architecture & Search:** Reorganized Settings by feature with dedicated Settings Search opening matching controls and dialogs directly.

## 0.4.0

- **Local Music Player Restoration:** Selectively restored the original local Music library (Songs, Albums, Artists, Playlists, Favorites), full-screen Music Player, morphing in-app player sheet, global Mini-Player, queue reordering, shuffle/repeat, gapless playback, configurable **Crossfade** (0–12s, coordinated cleanly with gapless), Equalizer, lock-screen/notification controls, and both home-screen music widgets (standard and compact pill). Strictly local-only: supports multiple user-selected SAF folders alongside optional Android MediaStore scanning while preserving playlists and Favorites across rescans. Excluded Sleep Timer, Audio Visualizer, Floating Lyrics, Lyrics Translation/Editor, Music History, Audiobooks, remote servers/streaming, and Chromecast.
- **MusicBrainz, Cover Art Archive & Audited Lyrics:** Integrated official MusicBrainz WS/2 metadata enrichment (cached locally without overwriting audio tags) and Cover Art Archive album art fallback (preferring embedded artwork, disk-cached with negative-lookup TTL). Restored synchronized and plain in-player lyrics backed strictly by 6 audited, live, key-less providers (`lrc.red`, `BiniLyrics`, `LyricsPlus`, `Unison`, `KuGou`, `LRCLIB`); retired all credentialed, broken, or scraping providers.
- **Main Navigation & Coordinated Playback:** Updated the floating Navigation Island to `Home → Music → Library → Radar → Settings` with synchronized horizontal swipe navigation and independent Settings toggles to show or hide **Music** and **Radar**. Hiding Music cleanly stops active music playback and hides the Mini-Player while keeping user music settings intact. Starting a movie or TV episode pauses active music and resumes the exact track, queue, and position after video playback exits (only when music was actively playing before interruption).
- **Dedicated Music Settings:** Added **Settings → Music** covering source folders, rescanning, gapless/crossfade, equalizer/output, MusicBrainz/Cover Art Archive toggles & cache clearing, individual lyrics provider toggles, independent Light/Dark/Follow Frame music appearance, ambient glow, immersive artwork, and widget/notification preferences.
- **Headerless Library Redesign:** Removed the top app bar, title, and duplicate Library search bar in favor of scroll-aware floating category pills (`Movies`, `TV Shows`, `History`), a single compact circular Library Management button with a bottom sheet (source folders, rescan, unmatched-only filter), a compact count/sort row, watched indicators, restrained poster press-scale feedback, and a compact cinematic **Quick Resume** capsule coordinated above the Navigation Island and Mini-Player.
- **Immersive Cinematic Radar Redesign:** Replaced the traditional Radar header with an edge-to-edge swipeable Featured Carousel extending behind the status bar, Adaptive Glass floating category pills (`Trending`, `Digital`, `Upcoming`) and circular Filters button, contextual section headings (`Trending Now`, `New Digital Releases`, `Coming Soon`), and a subtle offline/saved-copy indicator shown only when offline or falling back to stale cache.
- **Movie Details & Visual Refinements:** Upgraded IMDb, Letterboxd, and Rotten Tomatoes links beneath the movie overview to circular 44dp full-color authentic brand buttons (48dp touch targets, zero monochrome tinting) alongside unified Adaptive Glass surfaces and smooth shared-element poster transitions.

## 0.3.0

- Swipe between Home, Library, Radar and Settings or select a tab from the navigation island. The player includes a dedicated picture-in-picture action on supported devices.
- Theme Studio includes Default, La La Land, Dracula, Arctic Bloom and Verdant Atelier. Retired presets fall back to Default while preserving other appearance preferences.
- First-run setup can add a local media folder and configure TMDB and OpenSubtitles. Both service dialogs include links to the official API setup pages.
- Movie details can link to IMDb, Letterboxd and Rotten Tomatoes using known identifiers. Radar retains complete cached results when a refresh fails, and movie, series and season details can be reopened from cache.
- Settings reorganize Frame preferences and search, remove unused file-browser and legacy swipe controls, and can restore playback and appearance defaults while preserving library access, history, credentials and player configuration. Portable backups filter sensitive and device-specific settings on both export and restore.
- Legacy private media can be unlocked and recovered to a user-selected folder. Frame reads back each exported file before removing the corresponding private copy.
- Stable updates come from the Frame Mobile GitHub repository. The updater selects a compatible Standard APK, displays the published notes and requests Android installation approval.
- Removed Cast, Syncplay, remote-server browsers and playback proxies, the dedicated music player, lyrics, visualizer, audiobook playback, clip export, frame capture, the standalone media information screen, dedicated Android TV controls and the old Watch Statistics collector. Standard is the sole build flavor. The application UI uses English and retains subtitle language selection.
- Bounded subtitle downloads, narrowed diagnostic file sharing, filtered sensitive data from logs and limited OpenSubtitles authentication retries.


## 0.1.0 — Frame for Android (Stable)

Initial stable release of **Frame** (`com.a67med.frame`), an independent local-first Android cinema application built on the `libmpv` foundation of mpvRx `v3.2.0` (`5866ca52d2e29321ddb5875d13ce378238c2c875`).

### Highlights
- **Identity & Visual System:** Installed as **Frame** with the original Frame Desktop mark adapted for Android adaptive, legacy, monochrome, and splash icons. Dark cinematic Material 3 Expressive shell with five primary destinations (**Home**, **Library**, **Radar**, **Following**, **You**), responsive tablet navigation rail, and predictive back.
- **Focused Cinema Scope:** Preserved native `libmpv` playback, HDR shaders (`hdr-toys`), Anime4K, dual subtitles, gestures, Picture-in-Picture, and local network protocols (SMB/WebDAV/SFTP/HTTP). Removed music player, music visualizers, audiobooks, Navidrome, torrenting, yt-dlp/Python/QuickJS, Jellyfin browsing, Android TV surfaces, and broad `MANAGE_EXTERNAL_STORAGE` permissions.
- **Local-First Smart Library:** SAF (`OpenDocumentTree`) folder scanning, movie/episode filename parser, optional TMDB auto-matching and manual rematch/unmatch, season/episode grouping, direct file/URL playback, and automatic per-profile playback progress sync (`FramePlaybackSync`).
- **Radar & Worldwide Digital Releases:** Trending, recent, and upcoming discovery plus **Worldwide Global Digital Releases** aggregating TMDB digital (`type == 4`) dates globally without region lock, using `Africa/Cairo` timezone conversion without shifting date-only values.
- **Following:** Follow unlimited cast and crew members with filtered Recent & Upcoming filmographies (excluding cameos, archive footage, self appearances, and one-off TV guest roles) and cross-person deduplication.
- **Online Subtitles:** Added official **OpenSubtitles REST API v1** (user-configurable API key, optional login, 64-bit `OpenSubtitlesHash`, TMDB/IMDb/query search, public V3 fallback) alongside Wyzie and SubtitleHub, defaulting to Arabic (`ar`) and English (`en`).
- **Profiles, Watchlist, Collections & Theme Studio:** Multi-profile Room persistence (`frame_cinema.db`), per-profile Continue Watching/history/watchlist/collections, 6 Frame cinematic presets (`Frame`, `Project Hail Mary`, `La La Land`, `Dune`, `Doomsday`, `Zodiac`), live preview, custom color/geometry editing, undo/redo, and Frame Desktop-compatible `.framestyle` import/export.

### Unverified Physical-Device Scope
- This release passed 18 JVM tests and APK signing checks. Hardware decoding, HDR output and sustained thermal behavior still needed on-device validation at release time.

---

## Upstream history

Frame for Android is based on [mpvRx](https://github.com/Riteshp2001/mpvRx) `v3.2.0` (`5866ca52d2e29321ddb5875d13ce378238c2c875`). Release notes for mpvRx up to that version are in the [mpvRx changelog](https://github.com/Riteshp2001/mpvRx/blob/v3.2.0/CHANGELOG.md) and in this repository's Git history.
