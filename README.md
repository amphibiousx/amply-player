# Amply

An unofficial SoundCloud client for Android built with Kotlin, Jetpack Compose, and Material 3 under GPL-3.0.

## Status

- Current version: `0.3.0-beta` (`versionCode = 14`).
- Independent project, not affiliated with SoundCloud.
- Connects directly to unofficial endpoints, so certain networks or DNS setups may hit connection errors or SoundCloud limits.

## Features

- **Background playback and Media3:** foreground service with `WakeLock`/`WifiLock`, lockscreen controls, auto-advance through queue and automix, crossfade, track delay, automatic `MediaController` reconnection, and stream recovery after temporary network drops.
- **Repeat (3 modes):** off, one extra replay (`ONCE`), and infinite loop (`INFINITE`, synced with `Player.REPEAT_MODE_ONE`).
- **Search and catalog:** parallel search across tracks, artists, and playlists/albums with `next_href` pagination, dimmed status rows for unavailable/geo-restricted tracks, and full pagination on artist profile tabs (Tracks, Playlists, Reposts, Likes).
- **Library and account:** listening history up to 200 tracks with clear action, LIFO ordering (`likedAt` / `addedAt`), per-screen `SortConfig`, shared `Shuffle` toggle between the player and collections, batch favorites download with cancel support, local playlists/albums, profile/avatar, and SoundCloud likes sync.
- **UI:** dark and true-black OLED themes, updated Home screen, floating dock with horizontal mini-player swipe, redesigned Account screen, segmented track lists, Android Media Player–style squiggly seek bar, and RU/EN localization.
- **Stats:** week, month, year, and all-time periods with top genres and artists.

## Links

- **GitHub Releases:** [github.com/amphibiousx/amply-player](https://github.com/amphibiousx/amply-player)
- **Telegram:** [t.me/amplydev](https://t.me/amplydev)

## Build and APKs

Releases ship as a single **universal APK** without ABI splits:

- `Amply-0.3.0-beta-universal.apk` (release with R8 and `shrinkResources`)
- `Amply-0.3.0-beta-universal-debug.apk` (debug)

Requirements: Android Studio (SDK 35, `minSdk 26`, JDK 17+) and Gradle.

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

On Windows (PowerShell):

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleRelease
```

Built APKs are written to `app/build/outputs/apk/debug/` and `app/build/outputs/apk/release/`.

## License

GPL-3.0.
