# Changelog

## 0.2.0-beta.1

### Added
- New app icon on a pure black background (`#000000`)
- History clearing in *Recently played* via a trash icon and confirmation dialog (listening stats are preserved)
- Material 3 `ModalBottomSheet` sorting in Likes, playlists, and albums: by date added, title, artist, and duration with direction toggling
- Batch downloading of all liked tracks with a progress bar and cancellation
- Removed track counters and extra text chips across Home, Likes, Recently played, playlists, albums, search, track menus, and artist profiles
- Moved minimalist download, shuffle, and sort icons into the Likes top bar (removing the "Added date ↓" row); added a round shuffle button next to "Play" in playlists and albums
- Simplified the empty state in *Recently played* to only a history icon and short copy without a search shortcut
- Cleaned up Russian localization: "Перемешать" instead of "Shuffle", "Без пауз" without an English suffix, and translated `contentDescription` and tooltip labels

### Player, Library & Logic
- LIFO ordering: stores `likedAt` timestamps for likes and `addedAt` for playlists and albums so new tracks stay on top without overwriting timestamps when toggling direction
- Per-screen `SortConfig` (likes, history, playlists, albums) persisted across restarts in `SharedPreferences` (`AmplyStorage`)
- Full shuffle toggle: toggling off restores the original queue tail order without interrupting playback, synced across the queue and full-screen player
- Batch download cancellation takes effect immediately during stream downloads (with race protection on quick restarts)
- Misc: migration for legacy entries without timestamps and alignment fixes in empty states and cards

### Performance & Build
- Cold start and persistence: single `amply_state.json` read instead of triple parsing, cached backup size estimation, and 150 ms debounced background writes
- Fewer redundant sorts and recompositions: stable `remember` keys for likes and collections, skipping default re-sorting, `applicationContext` and `allowHardware(true)` in Coil, and early exit for empty artwork
- Releasing the previous `MediaController` on reconnect and clearing references in `onCleared()`
- Enabled R8 (`isMinifyEnabled = true`) and `isShrinkResources = true` for release builds with targeted keep rules — universal release APK reduced to 2.94 MB
- Version `0.2.0-beta.1` (`versionCode = 13`), `android:roundIcon` bound to `@mipmap/ic_launcher_round`, single universal APK (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`)

This is still a beta, so minor rough edges are expected — please test the R8 build on real devices and report bugs. Next up: playback stability, small polish, and preparing for the first stable release.
