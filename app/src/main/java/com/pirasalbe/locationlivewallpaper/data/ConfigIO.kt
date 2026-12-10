package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Plain-JSON backup of every profile and global setting the app stores, except photos.
 * API keys are included verbatim, so the exported file is a secret: treat it like a password.
 */
object ConfigIO {
    const val APP_ID = "location-live-wallpaper"
    const val FORMAT = 2

    /** Backup file name: location-live-wallpaper-config-2026-12-08-143000.json */
    fun exportFileName(): String =
        "location-live-wallpaper-config-" +
            java.text.SimpleDateFormat("yyyy-MM-dd-HHmmss", java.util.Locale.US).format(java.util.Date()) +
            ".json"

    data class ImportResult(val ok: Boolean, val message: String)

    /** Profile-specific settings only: everything that can differ between profiles. */
    private fun profileJson(s: Settings): JSONObject =
        JSONObject()
            .put("earth", s.earth)
            .put("style", s.style.name)
            .put("styleSelection", s.styleSelection.name)
            .put("lightStyle", s.lightStyle.name)
            .put("darkStyle", s.darkStyle.name)
            .put("mapTheme", s.mapTheme.name)
            .put("zoom", s.zoom.toDouble())
            .put("tilt", s.tilt.toDouble())
            .put("spin", s.spin.toDouble())
            .put("clouds", s.clouds)
            .put("refreshMin", s.refreshMin)
            .put("bgDim", s.bgDim)
            .put("overlayDetails", s.overlayDetails.name)
            .put("overlayStyle", s.overlayStyle.name)
            .put("overlayPosition", s.overlayPosition.name)
            .put("overlayName", s.overlayShowName)
            .put("overlayCoords", s.overlayShowCoords)
            .put("overlayUpdated", s.overlayShowUpdated)
            .put("overlayStyleLine", s.overlayShowStyle)
            .put("overlayOffsetX", s.overlayOffsetX)
            .put("overlayOffsetY", s.overlayOffsetY)
            .put("weatherEnabled", s.weatherEnabled)
            .put("weatherProvider", s.weatherProvider.name)
            .put("weatherUnit", s.weatherUnit.name)
            .put("weatherPosition", s.weatherPosition.name)
            .put("weatherOffsetX", s.weatherOffsetX)
            .put("weatherOffsetY", s.weatherOffsetY)
            .put("weatherRefreshMin", s.weatherRefreshMin)

    /** App-wide settings: shared by every profile and stored outside them. */
    private fun globalJson(s: Settings): JSONObject =
        JSONObject()
            .put("cartoKey", s.cartoKey)
            .put("maptilerKey", s.maptilerKey)
            .put("openWeatherKey", s.openWeatherKey)
            .put("googleWeatherKey", s.googleWeatherKey)
            .put("refreshWithoutWallpaper", s.refreshWithoutWallpaper)

    fun export(c: Context): String {
        val version =
            runCatching {
                c.packageManager.getPackageInfo(c.packageName, 0).versionName
            }.getOrNull() ?: "?"
        val profiles = JSONArray()
        Prefs.profiles(c).forEach { profile ->
            profiles.put(
                JSONObject()
                    .put("id", profile.id)
                    .put("name", profile.name)
                    .put("settings", profileJson(Prefs.loadFor(c, profile.id))),
            )
        }
        return JSONObject()
            .put("app", APP_ID)
            .put("format", FORMAT)
            .put("version", version)
            .put("activeProfile", Prefs.activeProfileId(c))
            .put("profiles", profiles)
            // App-wide settings only: per-profile values live inside each profile above.
            .put("settings", globalJson(Prefs.load(c)))
            .toString(2)
    }

    fun import(
        c: Context,
        text: String,
    ): ImportResult {
        val root =
            try {
                JSONObject(text)
            } catch (e: Exception) {
                return ImportResult(false, "Not a valid JSON file.")
            }
        val current = Prefs.load(c)
        val profiles = root.optJSONArray("profiles")
        if (profiles != null) return importProfiles(c, root, profiles, current)

        // Old single-profile backup: apply to the active profile, as before.
        val o = root.optJSONObject("settings") ?: root
        val parsed = settingsFrom(o, current)
        Prefs.save(c, parsed)
        Prefs.saveGlobals(c, parsed)
        return ImportResult(true, "Imported settings. Reopen the wallpaper to apply them everywhere.")
    }

    private fun importProfiles(
        c: Context,
        root: JSONObject,
        arr: JSONArray,
        current: Settings,
    ): ImportResult {
        val list = mutableListOf<Prefs.Profile>()
        val settingsById = LinkedHashMap<String, Settings>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
            val name = o.optString("name").takeIf { it.isNotBlank() } ?: "Profile ${i + 1}"
            // Photo pointers are deliberately not imported: they point at files on another device.
            list += Prefs.Profile(id, name)
            settingsById[id] = settingsFrom(o.optJSONObject("settings") ?: JSONObject(), current)
        }
        if (list.isEmpty()) return ImportResult(false, "The file does not contain any profile.")
        val active = root.optString("activeProfile").takeIf { id -> list.any { it.id == id } }
        // Globals live at the root of the file; a profile never carries them.
        root.optJSONObject("settings")?.let { Prefs.saveGlobals(c, settingsFrom(it, current)) }
        Prefs.replaceProfiles(c, list, active)
        settingsById.forEach { (id, settings) -> Prefs.saveFor(c, id, settings) }
        return ImportResult(true, "Imported ${list.size} profile(s). Reopen the wallpaper to apply them everywhere.")
    }

    /** Reads one settings object, keeping [current] for missing or invalid values. */
    private fun settingsFrom(
        o: JSONObject,
        current: Settings,
    ): Settings {
        fun <T : Enum<T>> enumOf(
            name: String?,
            values: Array<T>,
            fallback: T,
        ): T = name?.let { n -> values.firstOrNull { it.name.equals(n, ignoreCase = true) } } ?: fallback

        fun text(key: String): String? = if (o.has(key) && !o.isNull(key)) o.optString(key).takeIf { it.isNotBlank() } else null

        fun style(
            key: String,
            fallback: MapStyle,
        ): MapStyle = enumOf(text(key), MapStyle.entries.toTypedArray(), fallback)

        return current.copy(
            earth = o.optBoolean("earth", current.earth),
            style = style("style", current.style),
            styleSelection = enumOf(text("styleSelection"), StyleSelection.entries.toTypedArray(), current.styleSelection),
            lightStyle = style("lightStyle", current.lightStyle),
            darkStyle = style("darkStyle", current.darkStyle),
            mapTheme = enumOf(text("mapTheme"), MapTheme.entries.toTypedArray(), current.mapTheme),
            zoom = o.optDouble("zoom", current.zoom.toDouble()).toFloat().coerceIn(1f, 3f),
            tilt = o.optDouble("tilt", current.tilt.toDouble()).toFloat().coerceIn(0f, 50f),
            spin = o.optDouble("spin", current.spin.toDouble()).toFloat().coerceIn(-70f, 70f),
            clouds = o.optBoolean("clouds", current.clouds),
            refreshMin = o.optInt("refreshMin", current.refreshMin).coerceIn(Prefs.REFRESH_MIN, Prefs.REFRESH_MAX),
            cartoKey = o.optString("cartoKey", current.cartoKey),
            maptilerKey = o.optString("maptilerKey", current.maptilerKey),
            bgDim = o.optInt("bgDim", current.bgDim).coerceIn(0, Prefs.BG_DIM_MAX),
            overlayDetails = enumOf(text("overlayDetails"), OverlayDetails.entries.toTypedArray(), current.overlayDetails),
            overlayStyle = enumOf(text("overlayStyle"), OverlayStyle.entries.toTypedArray(), current.overlayStyle),
            overlayPosition = enumOf(text("overlayPosition"), OverlayPosition.entries.toTypedArray(), current.overlayPosition),
            overlayShowName = o.optBoolean("overlayName", current.overlayShowName),
            overlayShowCoords = o.optBoolean("overlayCoords", current.overlayShowCoords),
            overlayShowUpdated = o.optBoolean("overlayUpdated", current.overlayShowUpdated),
            overlayShowStyle = o.optBoolean("overlayStyleLine", current.overlayShowStyle),
            overlayOffsetX = o.optInt("overlayOffsetX", current.overlayOffsetX).coerceIn(-100, 100),
            overlayOffsetY = o.optInt("overlayOffsetY", current.overlayOffsetY).coerceIn(-100, 100),
            weatherEnabled = o.optBoolean("weatherEnabled", current.weatherEnabled),
            weatherProvider = enumOf(text("weatherProvider"), WeatherProvider.entries.toTypedArray(), current.weatherProvider),
            weatherUnit = enumOf(text("weatherUnit"), TempUnit.entries.toTypedArray(), current.weatherUnit),
            weatherPosition = enumOf(text("weatherPosition"), OverlayPosition.entries.toTypedArray(), current.weatherPosition),
            weatherOffsetX = o.optInt("weatherOffsetX", current.weatherOffsetX).coerceIn(-100, 100),
            weatherOffsetY = o.optInt("weatherOffsetY", current.weatherOffsetY).coerceIn(-100, 100),
            weatherRefreshMin = o.optInt("weatherRefreshMin", current.weatherRefreshMin).coerceIn(0, Prefs.REFRESH_MAX),
            openWeatherKey = o.optString("openWeatherKey", current.openWeatherKey),
            googleWeatherKey = o.optString("googleWeatherKey", current.googleWeatherKey),
            refreshWithoutWallpaper = o.optBoolean("refreshWithoutWallpaper", current.refreshWithoutWallpaper),
        )
    }

    /** True when the file looks like one of our exports (used only for nicer error messages). */
    fun looksLikeOurs(text: String): Boolean =
        runCatching {
            JSONObject(text).optString("app") == APP_ID
        }.getOrDefault(false)
}
