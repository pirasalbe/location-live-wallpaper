# Location Live Wallpaper

A live wallpaper for Android that shows your current location on a map — or as a 3D Earth — and can place
the map over your own photo background.

It is the live-wallpaper sibling of
[Location Widget](https://github.com/pirasalbe/location-widget): same map rendering, styles, API key
handling, and versioning, but rendered by a `WallpaperService` instead of an app widget.

- Package: `com.pirasalbe.locationlivewallpaper`
- License: GPL-3.0-or-later
- Min SDK 26 (Android 8.0), target SDK 34

## Features

- Live wallpaper that renders your location at native screen resolution.
- Two modes: **Map** (raster tiles) and **Earth** (orthographic globe from NASA GIBS imagery).
- **Custom background photo**: pick any image; the map is composited over it.
  - Light map styles use `MULTIPLY`, so white basemap areas drop away and only streets/labels remain.
  - Dark map styles use `SCREEN`, so the dark basemap drops away and roads stay visible.
  - Satellite imagery stays opaque (there is nothing to key out).
  - Adjustable photo dimming for legibility.
- **Map styles**: Voyager, Light minimal, Dark, Dusk/Sand duotones, Terrain, Satellite, and MapTiler
  Streets/Outdoor/Watercolor.
- **Manual or auto-system style mode**:
  - Manual always uses the selected style.
  - Auto system uses a separate light style and dark style, switched by Android's light/dark mode.
  - The wallpaper re-renders on configuration changes.
- **Overlay theme**: Match style / Light / Dark for the pin and label chrome.
- **Overlay details**: choose when the location box is shown (auto/always/never), its style
  (Material or solid), its position (six anchors), manual X/Y offsets and which lines it contains
  (name, coordinates, updated time, map style). Updated time and map style share one line but can be
  disabled individually. The pin itself always stays centered.
- **Weather overlay**: a second box with a condition icon and the current temperature.
  - Providers: Open-Meteo (free, default), OpenWeatherMap and Google Weather (API keys).
  - Independent position, manual X/Y offsets and °C/°F.
  - Refreshes with the location by default, with an optional separate rate.
- **Auto refresh** when the wallpaper becomes visible, plus a configurable interval while visible.
  Battery Saver limits refreshes to at most once every 4 hours.
- **No tap gestures on the wallpaper**: open the app or the system wallpaper settings to change options.
- **Export / import configuration** as JSON, including API keys.
- **Material You color refresh**: changing or removing the background photo tells the system to
  re-sample the wallpaper palette (`onComputeColors` / `notifyColorsChanged`, Android 8.1+).
  Changing the map style, zoom, overlay, or location deliberately does **not** recolor the system.
- **Profiles**: named configurations with their own map, overlays, weather, refresh interval and
  background photo. Create, rename, duplicate or delete them from the profile header.
- **Tasker/Locale plug-in** with two actions: apply a profile, or just refresh the location. The
  plug-in screen has a live preview (also full screen), plus a manual broadcast receiver.
- **Bottom navigation** (Profiles, Settings, Info): the profile header has a split button
  (Apply + profile picker), a new-profile button and an overflow menu (rename/duplicate/delete).
  Picking a profile edits it as a draft - the preview and every control follow it, and changes
  save into it - until Apply activates it. Per-profile tabs
  (Configure, Photo, Overlay) sit under a pinned preview with a full-screen toggle; changes save
  automatically. Settings hosts the shared options (API keys, location, backup, Tasker, debug).
- **Debug logging** (info icon next to the tabs) with one-tap log export for troubleshooting. Warnings, errors, and the
  last crash are always recorded; the switch adds verbose diagnostics.
- No Play Services dependency: location uses the platform `LocationManager`.

## Install and set the wallpaper

1. Install the APK.
2. Open **Location Live Wallpaper**.
3. Optionally grant location access and pick a background photo.
4. Tap **Set as live wallpaper** and confirm in the system picker.

You can also set it from **Settings → Wallpaper & style → Live wallpaper**. The system settings button
for the wallpaper opens this app's settings screen.

## Background photo

- The photo is copied into app storage and downscaled to at most 2048 px, so the app does not need a
  long-lived storage permission.
- EXIF rotation is applied on import.
- Rendering order: photo → dimming → map tiles (with blend) → pin/labels.
- Changing the photo triggers the Material You palette recompute. Map content changes do not.

## Export / import

**Advanced → Export configuration** writes a JSON file with every profile and the global API keys,
named `location-live-wallpaper-config-{yyyy-MM-dd-HHmmss}.json`:

```json
{
  "app": "location-live-wallpaper",
  "format": 2,
  "version": "1.0.12",
  "activeProfile": "default",
  "profiles": [
    {
      "id": "default",
      "name": "Default",
      "settings": {
        "earth": false,
        "style": "VOYAGER",
        "styleSelection": "MANUAL",
        "mapTheme": "AUTO",
        "refreshMin": 60,
        "overlayDetails": "AUTO",
        "overlayPosition": "BOTTOM_CENTER",
        "overlayOffsetX": 0,
        "weatherEnabled": true,
        "weatherProvider": "OPEN_METEO",
        "weatherPosition": "TOP_END",
        "weatherRefreshMin": 0
      }
    }
  ],
  "settings": {
    "cartoKey": "...",
    "maptilerKey": "...",
    "openWeatherKey": "...",
    "googleWeatherKey": "...",
    "refreshWithoutWallpaper": false
  }
}
```

Each entry in `profiles` only carries its profile-specific settings (map/Earth style, overlays,
refresh interval...). The root `settings` object only holds what every profile shares: API keys and
the lock-screen refresh override. Older single-profile files are still accepted on import.

- The file contains API keys in plain text. Treat it like a password.
- Background photos are **not** exported (they are user documents, not configuration values); profiles
  keep their photo pointers locally.
- Import restores all profiles and the exported active profile; invalid values fall back to the current
  settings, and photos have to be picked again on a new device.

## Tasker and automation

The app registers **two Tasker/Locale plug-in actions**. In Tasker:

1. Create a task → **+** → **Plugin** → **Location Live Wallpaper**.
2. Pick a **profile** from the list, and optionally enable **Force location refresh**. The screen
   shows a live preview of the chosen profile (tap its expand button for full screen).
3. **Location Live Wallpaper: Refresh location** is a second action that only fetches a new location
   fix and redraws the wallpaper.

Applying a profile also loads that profile's background photo and refreshes the system colors when the
photo changes. Profiles are managed in the app; the gear next to the profile picker opens the shared
settings (API keys, location permission, backup, Tasker/debug info).

API keys stay in the app and are deliberately not exposed to Tasker.

A manual **Send Intent** action is still available for advanced use:

- Action: `com.pirasalbe.locationlivewallpaper.ACTION_SET`
- Package: `com.pirasalbe.locationlivewallpaper`

Optional extras:

| Extra         | Values                                                                                                                                      |
| ------------- | ------------------------------------------------------------------------------------------------------------------------------------------- |
| `settings`    | JSON object with profile settings, using the same field names as the configuration export (e.g. `{"style":"DARK","earth":true,"zoom":2.0}`) |
| `photo`       | `content://` or `file://` URI to import as the backdrop                                                                                     |
| `clear_photo` | `true` / `false`                                                                                                                            |

API keys are not accepted through the intent; they stay in the app.

The plug-in and receiver apply changes immediately if the wallpaper is running; otherwise the new
settings are used the next time it becomes visible.

Tasker variables (`%…`) are not resolved by the plug-in in this version; use fixed values.

## Map tiles and API keys

Some styles require a free key:

- **CARTO** (Voyager, Light minimal, Dark, duotones): request a key at
  <https://carto.com/basemaps/apikey/>.
- **MapTiler** (Streets, Outdoor, Watercolor): create a key at
  <https://cloud.maptiler.com/account/keys/> (guide:
  <https://docs.maptiler.com/guides/developer/credentials/api-key/>).

Weather providers can also use keys (see the weather overlay):

- **OpenWeatherMap**: create a key at <https://home.openweathermap.org/api_keys>.
- **Google Weather** (Google Maps Platform): enable the Weather API in Google Cloud and create a key
  at <https://console.cloud.google.com/google/maps-apis/credentials>. Open-Meteo needs no key.

Keys are stored in the app's private `SharedPreferences`, are included in exported configuration files,
and are never committed to git.

Other sources: OpenTopoMap (Terrain), Esri World Imagery (Satellite), NASA GIBS (Earth),
Open-Meteo / OpenWeatherMap / Google Weather (temperature and conditions). Check each provider's
usage terms before redistributing the app.

## Versioning

The version is set by hand in `app/build.gradle.kts` (`appMajor`, `appMinor`, `appPatch`):

- `versionName = "1.1.0"`
- `versionCode = 1 * 10_000_000 + 1 * 100_000 + 0`

Bump it for every release. CI fails a push whose `versionCode` is not newer than the latest `v*`
tag, and the release workflow tags the build with the `versionName` (`v1.1.0`), so a released
version can never be reused. For F-Droid, set the same `versionName`/`versionCode` in the
fdroiddata metadata - the build no longer needs `gradleprops`.

## Signing and CI

`.github/workflows/build.yml`:

1. If all four signing secrets exist, decode the keystore and build a signed release:
   `SIGNING_KEY_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`.
2. Otherwise build a debug APK.
3. Upload the APK as an artifact.
4. On `main`, publish a GitHub release tagged `v1.0.<run_number>`.

Local signing is optional. Put a gitignored `keys/keystore.properties` next to the project:

```properties
storeFile=keys/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

The build requires either all four values or none. `keys/` and keystores are gitignored.

## Build locally

Requirements: JDK 17 and Android SDK 35 (the Gradle wrapper pins Gradle 8.10).

```bash
./gradlew assembleDebug
# or, with a local keystore configured:
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/`.

## Architecture

```
app/src/main/java/com/pirasalbe/locationlivewallpaper/
  App.kt                  Application entry point (logging init)
  LiveWallpaperService.kt WallpaperService, refresh loop, color computation
  Render.kt               Map/globe/overlay rendering into a Bitmap
  data/                   Prefs (settings + profiles), Profiles (activation),
                          ConfigIO, Loc, Net, Background, AppLog, Weather
  tasker/                 TaskerPlugin (API constants, config model, fire receiver),
                          TaskerReceiver (manual broadcast-intent entry point)
  ui/                     SettingsActivity, TaskerEditActivity, TaskerRefreshActivity,
                          Widgets (SliderRow, dropdownField), EdgeToEdge, WallpaperPreview
```

## Known limitations

- Street legibility over a busy photo depends on the photo and dimming; there is no per-style contrast
  control yet.
- Live-wallpaper color extraction is system-dependent. `onComputeColors` is honored from Android 8.1
  onward; the launcher/OEM can still cache or override palettes.
- Satellite mode ignores the background photo because the imagery is opaque.
- The Tasker plug-in selects a profile; it cannot edit individual settings (do that in the app).
- The weather overlay needs network access; without it the last cached value stays (or nothing is shown).
- Home and lock screen cannot use separate settings: the live-wallpaper engine does not expose which
  surface it is drawing.
- A profile's photo is a pointer to a document on the device; if the document is deleted or its
  permission is lost, the profile keeps the last loaded backdrop and asks for a new photo.

## F-Droid

The app avoids proprietary dependencies (no Google Play Services) and builds with the checked-in
Gradle wrapper. For a submission:

- **AntiFeatures: `NonFreeNet`**: map tiles come from CARTO, MapTiler, Esri and OpenTopoMap, and some
  styles require a commercial API key. Declare this in the fdroiddata metadata when submitting.
- **Fastlane metadata**: text, icon, feature graphic and phone screenshots are in
  `fastlane/metadata/android/en-US/`. A draft of the fdroiddata metadata is in
  `fdroid/com.pirasalbe.locationlivewallpaper.yml`.
- **Versioning**: F-Droid builds should pass `-PbuildNumber=<n>` (see Versioning above).
- **Signing**: F-Droid uses its own key, so an F-Droid install cannot update the GitHub-signed APK
  (and vice versa) without uninstalling first.

## Contributing

Build, test and style instructions are in [CONTRIBUTING.md](CONTRIBUTING.md); the release
history is in [CHANGELOG.md](CHANGELOG.md).

## Translating

Every user-visible string lives in `app/src/main/res/values/strings.xml`. Translations go into
`app/src/main/res/values-<language>/strings.xml` and are selectable per app in the system settings.
Translation contributions are managed through
[Weblate](https://hosted.weblate.org/projects/location-live-wallpaper/); pull requests adding a
`values-<language>` folder are welcome too.

## License

Copyright (C) 2026 pirasalbe.

This program is free software: you can redistribute it and/or modify it under the terms of the **GNU
General Public License as published by the Free Software Foundation, either version 3 of the License, or
(at your option) any later version**. (`GPL-3.0-or-later`.)

This program is distributed in the hope that it will be useful, but **WITHOUT ANY WARRANTY**; without
even the implied warranty of **MERCHANTABILITY** or **FITNESS FOR A PARTICULAR PURPOSE**. See the
`LICENSE` file for details.
