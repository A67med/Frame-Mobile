# Changelog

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
