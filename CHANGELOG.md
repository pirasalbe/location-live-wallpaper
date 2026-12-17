# Changelog

All notable changes to Location Live Wallpaper. Versions follow `1.x`; the format is based on
[Keep a Changelog](https://keepachangelog.com/).

## Unreleased

## 1.1.3

### Added
- Tests that selecting a profile never activates it, that Apply does, and that the Tasker
  screen's selection never changes the active profile.
- Tests for draft editing: edits stay in the draft, menu actions and photo picks target the
  selection, and nested drafts do not leak into each other when one is deleted.
- One state holder for the active profile, the selected draft and a pending photo pick,
  covered by an exhaustive state-machine test over operation sequences (internal).
- A custom lint check that fails when a settings page reads the active profile instead of
  the selected one (internal).

### Changed
- Profile switching is explicit: pick a profile in the header, then press Apply (Material split
  button). Creating or duplicating a profile only selects it.
- The map description and the profile status share one header row: the status is capped and
  ellipsized, so a long profile name cannot overlap the map label.
- Material Components 1.14.0 and Android Gradle Plugin 8.7.3.

### Fixed
- A new profile started from another profile's settings instead of the ones on screen.
- Deleting a draft could overwrite the active profile's settings.
- A photo picked for a non-active profile did not refresh the preview.
- The preview could crash when it was rendered after the screen was closed.
- The Photo page showed the active profile's stored photo instead of the selected profile's:
  a draft with a photo showed "No photo", Remove stayed disabled, and removing a draft's photo
  did not clear the preview.
- Exported configurations dropped profile photos: export now writes the photo pointers and
  import keeps a pointer only when it still resolves, otherwise the profile is kept without it.
- The Set wallpaper button's shadow was clipped.

## 1.1.2

### Changed
- GitHub release notes come from `fastlane/.../changelogs/<versionCode>.txt`; CI fails when the
  changelog is missing or longer than 500 characters.

## 1.1.1

### Changed
- Incomplete translations are lint warnings instead of build errors; a translation for a string
  that no longer exists still fails the build.

## 1.1.0

### Added
- More unit tests across the data layer and widgets (internal).

### Changed
- Manual versioning: the version is bumped in `app/build.gradle.kts`, CI fails when it is not
  newer than the latest release tag, and releases are tagged with the version name.
- The manual automation intent takes one generic `settings` JSON extra (same field names as the
  configuration export) instead of individual extras; API keys are still excluded.

## 1.0.25

### Changed
- Link to the Weblate translation project in the README and CONTRIBUTING.

## 1.0.23

### Added
- Italian translation (contributed through Weblate).

## 1.0.21

### Added
- Custom lint check (`HardcodedUiString`) for hard-coded UI text in Kotlin, alongside lint's
  `HardcodedText` and `SetTextI18n`.

### Changed
- All user-visible text moved to `res/values/strings.xml`, ready for translation; per-app
  language selection is enabled. Lint now fails on hard-coded text.
- Enum labels (map styles, overlay positions, providers, key descriptions) are string resources
  resolved at display time; Tasker intents match enum names only. Text-derived string resource
  names were renamed semantically.

## 1.0.20

### Added
- Integration tests are tagged (`@Category(IntegrationTest)`) and can be run separately with
  `-PtestCategory=unit|integration`; the default task and CI still run every test.

### Fixed
- The page scrollbar no longer overlaps the settings content (it reserves its width).

## 1.0.19

### Changed
- Weather providers are separate classes behind a common interface; the selected provider is
  still stored per profile (internal, no visible change).
- Clearer variable and parameter names across the code base (internal, no visible change).
- UI and rendering code reorganized into subpackages (`render`, `ui/widgets`, `ui/preview`,
  `ui/settings`) - internal, no visible change.

### Added
- Behavior tests for the settings screen (page tabs, saved controls, destinations, full-screen
  chrome) before its pages are extracted.
- Tests for the weather refresh guards (fresh, stale, forced, failure backoff, single flight,
  missing key, lock-screen override) and for the network disk cache, using injectable fetch seams
  instead of mocked HTTP.

### Fixed
- Unit tests on CI: the Robolectric Android runtime is now resolved by Gradle instead of being
  downloaded during the test run.

### Removed
- The one-time migration of the old single MapTiler `apiKey` (the only device has been updated).

## 1.0.17

### Changed
- Settings loading, saving, export and import now share one descriptor table, so a setting cannot
  be added to one place and forgotten in another (no visible change).

## 1.0.16

### Added
- ktlint formatting check and Android lint in CI, alongside the unit tests.
- Unit test foundation (JUnit + Robolectric) covering profile storage isolation, configuration
  export/import, refresh cadence and Battery Saver caps, profile activation, Tasker intent
  handling, and a settings-screen launch/navigation smoke test.
- `CONTRIBUTING.md` and this changelog.
- F-Droid listing assets: app icon, feature graphic and phone screenshots.
- Draft fdroiddata metadata in `fdroid/`.

### Changed
- Weather refreshes together with the location instead of on every wallpaper redraw; the toggle
  is now "Refresh weather with location".
- Battery Saver caps a separately configured weather interval at 4 hours too.

### Fixed
- Map and weather API keys are no longer written inside each exported profile; they appear once
  in the root `settings` object.

## 1.0.15
### Changed
- Refreshes are anchored to wall-clock time instead of a countdown restarted on every screen
  on/off; a profile switch keeps the previous anchor and applies the new interval.
- Refresh interval is capped at 4 hours in Battery Saver.

### Fixed
- Keyboard layout while typing (the form no longer collapses behind the keyboard).

## 1.0.14
### Fixed
- Export settings scoping.

## 1.0.13
### Fixed
- Profile mixing, photo pointers and bottom bar insets.

## 1.0.12
### Added
- Bottom navigation (Profiles, Settings, Info).

### Fixed
- Crash logs.

## 1.0.11
### Changed
- Profiles, and a simplified Tasker plug-in.

## 1.0.10
### Added
- Google Weather provider and Tasker offset controls.

## 1.0.9
### Changed
- Tasker plug-in aligned with the settings screen.

## 1.0.8
### Added
- Weather overlay, Tasker tabs and a refresh action.

## 1.0.7
### Changed
- Shared UI components and reorganized packages.

## 1.0.6
### Fixed
- Wallpaper redraw when settings change off-screen.

## 1.0.5
### Added
- Overlay customization and F-Droid build setup.

## 1.0.4
### Added
- Debug logging with log export and photo import diagnostics.

## 1.0.3
### Changed
- Settings reworked into tabs with auto-save and API key warnings.

## 1.0.2
### Added
- Tasker plug-in.

### Fixed
- SHA-256 support in CI.
