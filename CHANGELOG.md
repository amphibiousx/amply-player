# Changelog

## 0.3.0-beta

### UI and animations
- Added the `AmplyExpressiveSeekBar` squiggly scrubber styled after the Android system media player: thin line (`2.2 dp` / `2.0 dp`), `2.2 dp` amplitude, `22 dp` wavelength, steady right-to-left wave motion anchored to the thumb, and a short taper so the wave reads from the first seconds.
- Refreshed Home: clean section headers without badges, `26 dp` rounded cards, fixed `48×48 dp` artwork (`12 dp` radius, exact square decode, `clipToBounds`), thin OLED dividers, and removed nested `amplyPressScale` inside `LazyColumn`.
- Lightened the bottom dock: `Dp.Hairline` border, translucent OLED surfaces, and a subtler progress bar; kept horizontal swipe on the mini-player and removed cover swipe from `PlayerScreen`.
- Rebuilt the Account screen: compact header with a `64 dp` avatar, inline stats instead of two large cards, compact Share button, single grouped actions card with dividers, muted beta note, and tap-to-copy `ID`.
- Softened screen and icon transitions (no rotations or harsh bounce); moved seekbar, `PlayerScreen` scale, and dock drag animations to the draw phase (`Canvas` / `graphicsLayer`), cached `RoundedCornerShape` and `BorderStroke`, and skipped extra `Animatable` instances in `amplyIconImpulse` when no nudge is used.

### Player and background
- Hardened background and lockscreen playback: `stopWithTask="false"`, `START_STICKY`, foreground retention in `onUpdateNotification` during transitions, crossfades, and track delays, extended transition lock (`90 s`), and `DefaultLoadErrorHandlingPolicy(5)`.
- Kept `WakeLock`/`WifiLock` across transient audio focus loss and `STATE_IDLE`/`STATE_BUFFERING`; added CPU wake-lock renewal and fallback from `WIFI_MODE_FULL_LOW_LATENCY` to `WIFI_MODE_FULL_HIGH_PERF`.
- Switched repeat to 3 modes without the "All" label: `OFF` → `ONCE` (one extra play) → `INFINITE` (`Player.REPEAT_MODE_ONE`, centered `∞`), with settings migration and RU/EN localization.
- Synced `Shuffle` state across `MediaSession`, the player, and collection headers.
- Added OkHttp `pingInterval` and `retryOnConnectionFailure`, separated timeout from DNS/offline errors, added stream recovery with retries, auto-resume via `NetworkCallback`, and retries for `429`/`502`/`503`/`504`.
- Added custom `AmplyArtworkBitmapLoader` for `MediaSession`: `-t500x500` / `-t300x300` / `-large` fallback variants, `http→https` upgrade, `Origin`/`Referer` headers, downscaled decoding up to `512 px`, and `LruCache(16)` without caching failed loads.

### Lists and navigation
- Removed hard page limits in search and artist profiles, wired automatic `next_href` pagination with retry on failure, and raised fetch limits for likes, playlists, albums, and following.
- Added a 4th Likes tab to artist profiles with lazy loading, pagination, caching, and a quiet empty state when likes are hidden.
- Kept unavailable, geo-restricted, and preview-only tracks visible with a dimmed status instead of silently dropping them.
- Expanded listening history from ~25 to 200 tracks with `/me/play-history/tracks` merging.
- Hid like buttons in rows on Favorites, Recently played, and Downloads (leaving only the `⋮` menu), restored segmented cards with dividers, tightened the Favorites header actions (download, `Shuffle`, sort) into a `30×30 dp` cluster with `2 dp` spacing, and removed genre and `• SoundCloud` from track subtitles.

### Bug fixes
- Fixed track and artwork desync in the system media shade: `replaceMediaItem` when reusing a preloaded player, `refreshSessionNotification` on track/player switches, `currentTrack` and like-state reconciliation in `onMediaItemTransition`, and removed `CacheBitmapLoader` so failed artwork fetches do not stick.
- Fixed a crossfade race where the current track hit `STATE_ENDED` while the next track was still buffering (the next track now starts immediately instead of stopping silently), kept `volumeWatchdogJob` running across transient `playbackSuppressionReason`, cleared failed `preloadedPlayer` instances, deduplicated `STATE_ENDED`, and added automatic `MediaController` reconnection.
- Fixed `Shuffle` resetting on track changes and `401`/`403` handling in SoundCloud without falsely marking likes as hidden.
- Removed the old easter egg overlay and assets; cleaned up the redundant `state.isSearching` check in `SearchScreen` and the `UnstableApi` opt-in error in `AmplyPlaybackService`.

Build `0.3.0-beta` (`versionCode = 14`, universal APK). Background playback, search, and UI are in much better shape, though quirks may still turn up on specific OEM firmware or networks — please report bugs with logs and your device model.

## 0.2.0-beta.1

### New
- New app icon (adaptive, Android 13+ monochrome, round, and legacy mipmaps) on a `#000000` background.
- Clear history button (trash icon) and confirmation dialog on Recently played (listening stats are preserved).
- Sorting via Material 3 `ModalBottomSheet` on Favorites, playlists, and albums: date added, title, artist, and duration with direction toggle.
- Batch download for all favorites with a progress bar and cancel support.
- Removed all track count badges and extra text pills across Home, Favorites, Recently played, playlists, albums, search, track menu, and artist profile.
- Replaced Favorites top bar pills with compact download, Shuffle, and sort icons (without the "Date added ↓" subtitle line); added a circular shuffle button next to Play on playlists and albums.
- Kept only the history icon and short message in the Recently played empty state (no search button).
- Cleaned up Russian localization: localized Shuffle and Gapless labels, `contentDescription`, and tooltips.

### Player, library, and logic
- LIFO ordering: persisted `likedAt` timestamps for favorites and `addedAt` for playlists and albums so newly added tracks stay on top, without overwriting timestamps when flipping sort direction.
- Per-screen `SortConfig` (favorites, history, playlists, albums) persisted across restarts in `SharedPreferences` (`AmplyStorage`).
- Proper Shuffle toggle: tapping again disables shuffle and restores the original tail order without interrupting playback; synced with the queue and full-screen player.
- Immediate cancellation during batch downloads with race protection on fast restarts.
- Minor fixes: migrated legacy entries without timestamps and aligned empty states and cards.

### Performance and build
- Faster cold start and saving: single read of `amply_state.json` instead of triple parsing, cached backup estimation, and 150 ms debounce for background state writes.
- Fewer redundant sorts and recompositions: stable `remember` keys for favorites and collections, skipped default re-sorting, `applicationContext` and `allowHardware(true)` in Coil, and early exit for empty artwork URLs.
- Released previous `MediaController` on reconnect and cleared references in `onCleared()`.
- Enabled R8 (`isMinifyEnabled = true`) and `isShrinkResources = true` for release with targeted keep rules — shrinking the universal release APK from ~15.5 MB to ~3.1 MB.
- Version `0.2.0-beta.1` (`versionCode = 13`), wired `android:roundIcon` to `@mipmap/ic_launcher_round`, single universal APK (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`).

This is still a beta, so minor rough edges may remain — please test the R8 build on real devices and report any issues. Next focus is playback stability, small polish, and preparing for the first stable release.
