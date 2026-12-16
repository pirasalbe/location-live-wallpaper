# AGENTS.md

Instructions for AI agents working on Location Live Wallpaper (Android live wallpaper, Kotlin,
GPL-3.0-or-later). Read `CONTRIBUTING.md` for the human-facing version.

## Layout

- `app/src/main/java/com/pirasalbe/locationlivewallpaper/`
  - `data/` - `Prefs` (global settings at the root of the `p` preferences, `p_<id>_` per profile),
    `SettingsFields` (the single descriptor table for load/save/export/import - add a setting
    there and its round-trip test covers it), `Profiles` (activation), `ConfigIO`, weather.
  - `ui/` - `SettingsActivity` (profile header, drafts, autosave, preview) and `ui/settings/`
    pages, `ui/preview/` rendering, widgets.
  - `render/`, `tasker/`, `service/`.
- `app/src/test/java/...` - JVM tests with Robolectric; `lint/` is the custom lint module.
- `fastlane/` and `fdroid/` - release metadata.

## Build and validate

```bash
./gradlew assembleDebug assembleRelease lintDebug --no-daemon
./gradlew ktlintCheck --no-daemon        # required; fix with ktlintFormat
./gradlew testDebugUnitTest --no-daemon  # all tests
./gradlew testDebugUnitTest -PtestCategory=unit --no-daemon         # fast tests only
./gradlew testDebugUnitTest -PtestCategory=integration --no-daemon  # activity tests only
```

CI runs `ktlintCheck`, `lintDebug` and `testDebugUnitTest`: a change is only done when all three
pass. A connected device is for manual checks only, never the sole proof.

## Rules

- Write tests for every change, ideally first. Keep both levels: unit tests for contracts and
  parsing, `*BehaviorTest`/`*SmokeTest` Robolectric tests for activity wiring.
- Descriptive names everywhere (`canvas`, `settings`, `width`). Single letters only for loop
  indices `i`/`j`, tile coordinates `x`/`y`/`z`, RGB channels `r`/`g`/`b` and `e` in `catch`.
- Every user-visible string belongs in `app/src/main/res/values/strings.xml`; the custom
  `HardcodedUiString` lint check plus `HardcodedText`/`SetTextI18n` fail the build otherwise.
- Comments describe the code as it is now; update or delete them when behavior changes.
- Never print, log or commit API keys, signing passwords, `keys/`, keystores or exported configs.
- Versioning is manual (`appMajor/appMinor/appPatch` in `app/build.gradle.kts`); CI rejects a
  version that is not newer than the latest `v*` tag. Do not bump it unless the task is a release.
- Do not commit or push unless the task explicitly asks for it.
- Prefer editing sources over build outputs; `app/build/` and `.gradle/` are generated.

## Testing notes

- Robolectric builds real activities: `Robolectric.buildActivity(SettingsActivity::class.java).setup()`.
- `recreate()` may reuse the same activity instance in tests - re-fetch with `controller.get()`
  after it and do not rely on fields being fresh (e.g. reset flags in `onCreate`).
- Fake only at boundaries: `Net.download` for HTTP, `Weather.fetcher/clock/executor` for weather.
- Dialogs: `ShadowDialog.getLatestDialog()` then `dialog.listView.performItemClick(...)` or
  `dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()`.
- `ShadowPopupMenu.getLatestPopupMenu()` exists, but per-menu-item listeners are not reachable
  through it - call the extracted `internal` action functions instead.
- Idle the main looper for the debounced work: 250 ms preview render, 600 ms autosave.
