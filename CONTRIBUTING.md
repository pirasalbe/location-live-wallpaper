# Contributing

Thanks for helping with Location Live Wallpaper. The project is GPL-3.0-or-later: by contributing
you agree that your changes are distributed under the same license.

## Setup

- JDK 17 and the Android SDK with platform 35.
- No signing keys are needed: without them the release build is simply unsigned.
- The Gradle wrapper is checked in; use it instead of a system Gradle.

## Build, test, lint

```bash
./gradlew assembleDebug assembleRelease lintDebug --no-daemon
./gradlew testDebugUnitTest --no-daemon
./gradlew koverHtmlReportDebug --no-daemon   # coverage report
```

Unit tests run on the JVM with Robolectric, so no emulator is required. A connected phone is only
for manual checks - never the sole proof that a change works.

## Code style

- Kotlin, 4-space indentation, the official style (`kotlin.code.style=official`).
- Descriptive names (`canvas`, `settings`, `fix`, `width`); short names only where conventional
  (tile `x/y/z`, loop `i`).
- Comments must describe the current code - update or delete them when behavior changes.
- User-visible text belongs in `res/values/strings.xml`.
- Keep the anti-feature list honest: the app talks to third-party map/weather services
  (`NonFreeNet`).

## How to add a setting

1. Add the field to `Settings` in `data/Prefs.kt` and a matching descriptor in the settings table
   (global or profile scope).
2. Add the UI control in the matching page under `ui/settings/`.
3. Add or update a round-trip test - the descriptor test iterates every field, so a forgotten
   mapping fails there.
4. Update the README and `fastlane/.../changelogs/<versionCode>.txt`.

## Commits and releases

- One logical change per commit, imperative subject (`Fix profile mixing`, not `fixed stuff`).
- Version tags are `v1.0.<n>`; the version code is derived from the tag or `-PbuildNumber`.
- F-Droid builds pass `-PbuildNumber=<n>`; keep `fdroid/` metadata in sync.
- Never commit keystores, `keys/`, API keys or the exported configuration.

## Reporting issues

Include the app version, Android version, device, steps to reproduce, and - for rendering or
profile problems - the exported log from **Settings → Advanced → Export logs**.
