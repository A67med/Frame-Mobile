# Changelog

## 1.2.0

Frame Mobile v1.2.0 rebuilds Home, Library, Music, Search and the widgets around one shared design, adds movie collections and library insights, and makes subtitles and translation more dependable. Your library, history, playlists and settings are kept.

### Home
- The top of Home shows what fits best right now: something you stopped halfway, the next episode of a show, or a title you have not seen yet.
- **Continue Watching** covers movies and shows, offers the next episode when one is finished, and lets you take a title out and bring it back.
- Sections without content stay away, and no title appears twice on the page.
- **Home sections** in Settings changes the order of sections and hides them, with a live preview.

### Library
- Filters for genre, year, rating, length, dates, watch state, folder and quality work together with search, sorting and Hide watched.
- New pages list titles that were not identified, movies that exist twice and files that are missing. Frame never deletes anything there without asking.
- When several files hold the same movie, you choose the one to play.
- **Rating** sorts by the rating you see on the poster, whether it comes from IMDb or TMDB. Long lists have a bar at the edge that runs through them quickly.
- Scans skip files that did not change, show their progress and can be stopped. Frame now tells a folder it may no longer read from a drive that is not connected.
- **Collections** group the movies of a series, show which ones are missing, and can be made by hand and put in your own order.
- **Insights** shows what your library holds, how much space it takes and what you watched. All of it is worked out on the device.

### Music
- Albums and artists have pages of their own, with album artists, discs, track numbers and compilations. Songs without a picture use the cover in their folder.
- **Smart playlists** collect songs by rules such as genre, year, length, when they were added or whether you played them lately, and keep themselves up to date.
- The player shows the queue. Songs can be moved, removed and brought back, played next, or saved as a playlist. Frame keeps the queue and your place in it after a restart.
- The line being sung stands below the title. Lyrics open in place of the cover, can be shifted when they run early or late, and say which source they come from.
- Playlists can be renamed, reordered and restored after deleting them. Songs that exist twice have a page of their own.
- Opening Music no longer reads every file again. Lookups at MusicBrainz are cached, spaced out and can be cancelled.

### Search
- One search finds movies, shows, episodes, collections, people, songs, albums, artists, playlists and settings. The best match can be played at once.
- “show s2e5” and “show 2x05” find that episode, and accents, case and word order do not matter.
- Titles from TMDB are listed apart from yours. Recent searches stay on the device and can be turned off.

### Widgets
- All six widgets are new. They share one design, follow your theme, adapt to every size and stay up to date with what you play.
- **Home screen widgets** in Settings shows each of them with your own titles and adds it to the home screen.
- Tapping a title resumes it directly. Artwork is saved, so widgets also look right offline.

### Player and subtitles
- **Find subtitles** sorts results by how well they fit your file, shows language and release, and downloads the right episode of a show.
- Frame remembers the subtitles you chose for a video, including added files and having none, and restores them the next time.
- Translations show their progress, can be stopped and continued later, and keep formatting and timing. Finished ones are saved with the video.
- Subtitles in Arabic, Cyrillic and other older encodings are read correctly.
- Taking a subtitle off a video no longer deletes your own file.

### Settings
- A new installation starts with a page that helps you choose your folders and add keys for artwork and subtitles. You can skip it.
- Settings have clearer names and places, and the older pages look like the rest of Frame.
- **Storage** shows how much space artwork, details, lyrics, subtitles and unfinished translations take, and clears each of them separately.
- Clearing `mpv.conf` and `input.conf` now asks first.
- New settings are part of backup and restore. Backups from earlier versions still work.

### Look and feel
- Screens, sheets, chips and badges share one design and one set of animations, which follow Android's setting for less motion.
- Posters show one badge at a time: the one that matters most.

### Under the hood
- The library database moves to a new version. Upgrades keep every folder, title and position, and are tested from earlier versions.

## 1.1.1

Frame Mobile v1.1.1 makes the Library, Settings, updates and the player more dependable. It adds no new screens and keeps your library, history and settings.

### Library
- Scrolling down now slides the top row away smoothly and leaves the filter chips under the status bar. Scrolling up brings it back. Short lists stay still, and the blank band above the list is gone.
- The selected quick filter and the unmatched-only filter are remembered after Frame restarts, as sorting already was.

### Settings
- Settings are grouped into General, Library, Playback, Subtitles, Storage & backup and About. **Software updates** has its own row, and search covers the same list.
- Backup, restore and reset now include Frame's theme, navigation, Home and Library choices and newer player and music options. API keys and folders are still left out of backups.
- Restore recognizes Frame's own `frame_settings_*` backup files.
- Removed a Vulkan import option that no longer did anything and two search results that led nowhere.

### Updating Frame
- The update sheet shows Download, Patch, Verify and Install as separate steps with real patching progress, and can be hidden while the work continues.
- Losing the network no longer shows as a cancelled download, and low storage is reported instead of leaving the update waiting.
- Cancelling now stops a download at once even when the server has stopped responding. Before, it waited for the network timeout.
- Patches stored without compression are accepted.
- A shortage of memory or storage while patching no longer marks a good patch as broken.
- Releases are staged in an empty folder and checked again as a whole before upload. A patch is published only when it is at least 30% smaller than the full APK.

### Player
- After Android closes Frame in the background, the player reopens the episode you had reached instead of the first one in the queue.
- Playback no longer resumes on the speaker after a call if headphones were unplugged or you paused during it.

### Reliability
- The app and its tests share one list of database migrations, and upgrades are tested with filled databases from earlier schema versions.
- CI reports database and settings tests separately from interface, player and updater tests.

## 1.1.0

Frame Mobile v1.1.0 introduces customizable Navigation Active Indicators, Hide Watched for completed movies, Quick Library Filters, Clear Filters, inline Library search, faster poster loading and offline caching, improved empty states, and a root-cause fix for Library sorting.

### What's New
- **Customizable Navigation Active Indicators:** Choose between **Moving Capsule**, **Icon Highlight**, **Dot Indicator**, **Underline Indicator**, and **Minimal** under **Settings → Appearance & navigation → Navigation**, applied consistently to both Navigation Bar and Navigation Island with live previews across **Frame**, **Frame Black**, and **Material You**.
- **Hide Watched (Movies Only):** Toggle **Hide Watched** in Library or Library management to hide fully watched movies while keeping partially watched movies, unwatched movies, all TV shows, and watch history untouched.
- **Quick Library Filters:** Filter Library directly with **All**, **Unwatched**, **Recently Added** (based on library-added timestamp), and **Continue Watching** chips.

### Library Improvements
- **Remember Sort Preference:** Persist the selected sorting criterion and direction across navigation, Grid/List switches, and app restarts independently of temporary filters and search.
- **Clear Filters:** Reset active Library filters in one tap without resetting your sort preference, search query, or Hide Watched toggle.
- **Improved Library filtering and sorting behavior:** Added collapsible inline Library search across Movies, TV Shows, and History, kept available sort criteria stable while filtering, and reset scroll position to the top when changing sort order.

### Performance Improvements
- **Improved poster loading and caching:** Decoupled local disk cache decoding from network download concurrency so cached posters render immediately during fast scrolling, and added ahead-of-scroll prefetching in Library.
- **Improved offline poster handling:** Added cross-size TMDB cache fallback so already-cached posters remain available offline across views using different sizes, plus bounded failure cooldowns to prevent repeated failed fetches.
- **Improved scrolling and image stability:** Eliminated unnecessary placeholder-to-image fade flashes on fast cache hits and applied bounded decode dimensions per card size.

### UI & UX
- **Improved Empty States:** Upgraded empty states across Library, Search, Filters, Unwatched, Continue Watching, History, Hidden Movies, Source Folders, and Radar with contextual icons, clear guidance, and direct actions.
- **Better navigation indicator customization and previews:** Added mini visual previews for each indicator style alongside the live interactive Navigation Bar / Island preview and Settings Search indexing.

### Bug Fixes
- **Fixed the Library sorting issue:** Resolved a stale Compose snapshot capture in `FrameLibraryTab` that kept the Library collection locked to its initial sort order despite updating sort preferences.
- **Deterministic tie-breaking and unsorted Added Date handling:** Removed the pre-sorted shortcut for descending Added Date and added deterministic tie-breaking by title and item identity across all sort criteria.
- **Prevented bitmap reset on offline-mode toggle:** Preserved already-loaded poster bitmaps in `FrameAsyncImage` when toggling offline mode.

## 1.0.0

Frame Mobile 1.0.0 is a stability and polish release. It focuses on smoother playback, a more dependable music player, faster libraries and safer updates rather than new screens.

### Highlights

- **More reliable video playback.** Fixes a rare freeze when opening or closing videos, saves your position before stopping, skipping or leaving picture-in-picture, and automatically loads subtitle files stored next to a video on Android 11 and later.
- **Better music playback.** Crossfade, gapless playback and volume ducking no longer leave the volume too low, Repeat One works as expected, the queue keeps its shuffle order when reordered, and `.lrc` lyrics files next to your songs are picked up.
- **Faster, steadier libraries.** The Library stays responsive during large scans, watch-progress lookups are indexed for large collections, and posters recover after you come back online.
- **Safer Smart Updates.** Update downloads refuse insecure redirects, cancel immediately, clean up after installation and handle a full disk gracefully.
- **Interface polish.** Fewer unnecessary redraws on Home, Radar and navigation, scrollable sheets and dialogs in landscape, correct spacing above the system navigation bar, and fixes across all six home-screen widgets.

### Install and upgrade

- Download `Frame-v1.0.0-arm64-v8a.apk` (33.9 MB) from the [v1.0.0 release](https://github.com/A67med/Frame-Mobile/releases/tag/v1.0.0). Requires Android 8.0 or later on a 64-bit ARM (`arm64-v8a`) device.
- From v0.7.7, v0.8.0, v0.8.1, v0.8.5 or v0.9.1, **Settings → About Frame** offers a Smart Update of 6.4–7.6 MB. Older versions update with the full APK.
- Install over your current copy. Do not uninstall first: uninstalling erases your library, history and settings.
- The database moves to schema version 8 on first launch; existing libraries, progress and playlists are kept.

### Technical changes

- **Video Player Stability & Lifecycle:** Eliminated the 3-thread lock-order deadlock (`nativeLock` vs `ownershipLock`) and background-thread surface race in `PlayerObserver`; synchronized `MPVLib.commandNode` under `nativeLock`; eliminated main-thread native blocking in `MediaPlaybackService` position publishing; ensured forced playback-state saves run before stop, track skip, and Picture-in-Picture dismissal; fixed `MediaPlaybackService` re-arming across consecutive video launches; added SAF sidecar subtitle auto-loading on Android 11–16; closed detached `fd://` descriptors on rejected/cancelled loads; scoped external subtitles by load generation with thread-safe locking; eliminated main-thread JNI polling in `SubtitlesSheet` and `HwPlusGuard`; fixed stale intent extras leaking across queue episodes and Continue Watching resume override conflicts; clamped ultrawide/vertical PiP aspect ratios; and fixed subtitle delay/blend reset edge cases.
- **Music Experience, Crossfade & Lyrics:** Centralized audio-focus ducking and crossfade gains in `PlaybackSession` so volume never leaks or corrupts; preserved crossfade fade-in across natural EOF transitions and fixed `RepeatMode.ONE` behavior; removed the 180ms transition mute guard on clean sequential audio loads to preserve gapless playback; hardened video/music coordination on PiP dismissal and restore failure; preserved shuffle order during queue drag-reorder and prevented frozen drag previews; moved MusicBrainz/Cover Art Archive cache lookups off the main thread, fixed enriched artwork cache misses, added 429/503 backoff, and used collision-resistant 64-bit song/album keys; added SAF sidecar `.lrc` support, stopped caching transient offline lyrics failures, respected enabled lyrics providers in cache and picker, and reported malformed provider responses as retryable failures.
- **Library Intelligence & Integrations:** Kept interactive library actions responsive during large scans by releasing `scanMutex` across SAF/TMDB I/O while preserving concurrent user edits; added Room v8 migration indexing `frame_watch_progress.documentUri` and chunked `VideoMetadataCacheRepository` batch queries under SQLite's 999-bind limit; fixed OpenSubtitles REST API v1 canonical query sorting and allowlisted VIP `base_url` redirects; made Radar cache keys language-aware for non-default TMDB locales while preserving default cache compatibility and atomic digital-refresh fallback; hardened TMDB token validation and 429 connection release; fixed `FrameAsyncImage` retrying remote posters after temporary offline local-still fallbacks; and hardened SAF folder scanning and ancestor write-grant deletion.
- **Smart Updates 2.0:** Fixed post-update completion notification and APK cache cleanup after package replacement; prevented disk-full crashes and main-thread synchronous commits in `UpdateWork`; blocked HTTPS-to-HTTP redirect downgrades (`githubusercontent.com` + `followSslRedirects(false)`); made stalled download cancellation abort immediately; stopped retrying deterministic package-verification failures; added 64-bit bounds validation in `frame_hpatch_jni.c`; and cleared stale terminal UI state/notifications on sheet dismiss.
- **UI/UX, Compose Performance, Architecture & Widgets:** Fixed `PermissionUtils` activity leak and cancellation deadlock; added R8 keep rules for all Navigation3 `NavKey` routes; deferred cold-start Vulkan IPC and legacy preference cleanup off startup; fixed `SmartResumeMorphingSurface` tight-height `Constraints` crash, `FrameMovieDetailScreen` cast/recommendation keys, `FrameSourceFoldersScreen` un-remembered Room flow, and `ThemeTransitionOverlay` per-frame root recomposition/disposal leak; optimized `FrameBottomNavigation`, `FeaturedHeroCarousel`, `RadarFeaturedCarousel`, `FrameSegmentedTabs`, and Home/Library Room subscriptions; made bottom sheets and dialogs scrollable in landscape and fixed bottom system-bar insets; and fixed sibling widget generation cancellation, Frame Black widget backgrounds, dark-default Music widget layouts, off-main-thread pill artwork rendering, and RGB_565 video widget bitmaps.

## 0.9.1

- **Smart Updates Reliability:** Added safe non-semver release tag guarding during update checks, defense-in-depth package and official signer verification prior to native differential patching, clear insufficient-storage error reporting in the Update Sheet, and stale task cleanup when a newer release becomes available.
- **Home 2.0 Redesign:** Redesigned Home into a personalized cinematic dashboard featuring a tighter, higher-hierarchy **Featured Hero** with smart unfinished/rotation selection and smooth reduced-motion-aware carousel transitions, compact **Quick Access** shortcuts (**Open file** and **Stream URL**), refined **Continue Watching** cards with episode badges and clear Resume indicators, **Your Next Watch** local unwatched movie recommendations with **Shuffle** and one-tap play, **Recently Added** with Movies / TV Shows switching and counts, **Recently Watched** deduplicated completed history, **Your Library** real database collection stats, **Surprise Me** inline unwatched movie picker with reroll, and **Customize Home** section visibility & reordering persisted across restarts.
- **Library Expandable Sorting & Grid/List Views:** Added a persisted Grid / List view toggle with information-rich horizontal rows for Movies and TV Shows (poster, rating, runtime/episode counts, genres, short overview, watch progress, and full long-press actions). Replaced the 4-option sort menu with a directional **Sort by** system supporting Added Date, Title, Release Date, Duration, IMDb Rating (when available), Popularity (when available, backed by Room v7 migration), Last Played, Watch Progress, and File Size with one-tap Ascending/Descending reversal and consistent missing-metadata placement.
- **Settings Color Consistency:** Fixed dark, low-contrast descriptions and secondary text across 16 Settings screens by replacing misused `outline` colors with semantic `onSurfaceVariant` tokens, unified connected preference card surfaces across **Frame**, **Frame Black**, and **Material You**, themed `IconSwitch` and single-choice radio dialogs to match the active palette, and improved disabled-state readability.
- **Widgets & Playback Polish:** Centered the compact 1-row **Continue Watching** widget and preview at `72dp` height to match the compact Music widget without stretching on tall launcher grids, added pre-Android 12 Resume button tint parity, calmed default player control transitions, and fixed low-contrast metadata colors in Online Subtitle Search.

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
