# Amply

Amply is an experimental third-party SoundCloud client for Android featuring a clean Material Design and released under the GPL-3.0 license.

## Status / Beta Notice

- Current version: `0.2.0-beta.1` (early public beta).
- Independent third-party project — not affiliated with or endorsed by SoundCloud.
- Because the app relies on unofficial endpoints and direct host access, network/DNS issues, temporary unavailability, and bugs may occur.

## Highlights

- **Material Design 3:** Clean edge-to-edge interface with dynamic Material You colors, theme presets, and Inter typography.
- **Dark & OLED UI:** Pure black OLED monochrome theme alongside neutral tonal surfaces with soft borders and dividers.
- **Playback & Library:** Background playback via Media3, crossfade and track delay controls, local playlists and albums, artist profiles, downloads, and caching with offline fallback.
- **Listening Stats:** Period switcher (Week, Month, Year, All time), verified listen tracking, top genres, and top artists.

## Official Sources

- **GitHub Releases:** [github.com/amphibiousx/amply-player](https://github.com/amphibiousx/amply-player)
- **Telegram:** [t.me/amplydev](https://t.me/amplydev)

## Installation & Build

For `0.2.0-beta.1`, Amply ships as a single **universal APK** (no ABI splitting):

- `Amply-0.2.0-beta.1-universal.apk` (release, unsigned until signed with your keystore)
- `Amply-0.2.0-beta.1-universal-debug.apk` (debug, ready for sideloading)

### Build from Source

Requires Android Studio (Android SDK 35, `minSdk 26`, JDK 17+) and Gradle:

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

On Windows PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleRelease
```

Output APKs are placed in `app/build/outputs/apk/debug/` and `app/build/outputs/apk/release/`.

## License

Released under the **GPL-3.0** license. See the `LICENSE` file for full license text.
