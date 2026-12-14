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
./gradlew ktlintCheck --no-daemon             # required formatting check
./gradlew ktlintFormat --no-daemon            # apply the formatting
./gradlew testDebugUnitTest --no-daemon                          # all tests
./gradlew testDebugUnitTest -PtestCategory=unit --no-daemon      # unit tests only
./gradlew testDebugUnitTest -PtestCategory=integration --no-daemon  # activity-level tests only
./gradlew koverHtmlReportDebug --no-daemon                       # coverage report
```

CI runs `ktlintCheck`, `lintDebug` and `testDebugUnitTest`, so a pull request must pass all three.

Unit tests run on the JVM with Robolectric, so no emulator is required. A connected phone is only
for manual checks - never the sole proof that a change works.

### Test levels

- **Unit tests** (`*Test`, e.g. `SettingsFieldsTest`, `WeatherSourceTest`): one class or rule at a
  time. Fast; use them for parsing, mappings, math and storage contracts.
- **Behavior/integration tests** (`*BehaviorTest`, `*SmokeTest`): Robolectric builds a real
  activity and checks its wiring end to end (`SettingsActivityBehaviorTest`). Slower but they
  cover use cases that unit tests cannot.

Keep both layers. Prefer a behavior test over a mock when the real component is cheap to build,
and fake only at a boundary (see `Net.download` or `Weather.fetcher`).

## Code style

- Kotlin, 4-space indentation, the official style (`kotlin.code.style=official`), enforced by
  ktlint (`./gradlew ktlintFormat` before committing).
- Descriptive names for classes, functions, parameters, locals and lambdas (`canvas`, `settings`,
  `fix`, `width`). Single letters only where conventional: loop indices `i`/`j`, tile coordinates
  `x`/`y`/`z`, RGB channels `r`/`g`/`b`, and `e` in `catch`. Rename rather than abbreviate.
- Comments must describe the current code - update or delete them when behavior changes.
- User-visible text belongs in `res/values/strings.xml`. The custom lint check
  `HardcodedUiString` (module `:lint`) flags literals passed to UI builders or assigned to
  `text`/`contentDescription`/`hint`, and lint's `HardcodedText`/`SetTextI18n` are enabled too;
  `./gradlew :app:lintDebug` shows the findings.
- Keep the anti-feature list honest: the app talks to third-party map/weather services
  (`NonFreeNet`).

## How to add a setting

1. Add the field to `Settings` in `data/Prefs.kt` and a matching descriptor in the settings table
   (global or profile scope).
2. Add the UI control in the matching page under `ui/settings/`.
3. Add or update a round-trip test - the descriptor test iterates every field, so a forgotten
   mapping fails there.
4. Update the README and `fastlane/.../changelogs/<versionCode>.txt`.

## Translations

- English is the source: `app/src/main/res/values/strings.xml`. Never hard-code UI text - lint
  (`HardcodedUiString`, `HardcodedText`, `SetTextI18n`) fails the build otherwise.
- Add a language with `app/src/main/res/values-<language>/strings.xml`, keeping the keys and the
  positional placeholders (`%1$s`) intact and escaping `'`, `"` and `&` correctly.
- The per-app language list is generated at build time (`generateLocaleConfig`), so a new
  `values-*` folder is enough for Android to offer the language.
- Weblate is used for translations: https://hosted.weblate.org/projects/location-live-wallpaper/
  (PRs with new languages are also accepted).

## Commits and releases

- One logical change per commit, imperative subject (`Fix profile mixing`, not `fixed stuff`).
- Bump the version in `app/build.gradle.kts` for every push to `main`: CI rejects a version that is not newer than the latest release tag, and the release workflow creates the `v<versionName>` tag.
- F-Droid builds pass `-PbuildNumber=<n>`; keep `fdroid/` metadata in sync.
- Never commit keystores, `keys/`, API keys or the exported configuration.

## Reporting issues

Include the app version, Android version, device, steps to reproduce, and - for rendering or
profile problems - the exported log from **Settings → Advanced → Export logs**.
