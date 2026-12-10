package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.PowerManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val C = "https://a.basemaps.cartocdn.com"

enum class KeyProvider(
    val label: String,
    val hint: String,
    val button: String,
    val instructions: String,
    val keyUrl: String,
) {
    CARTO(
        "CARTO",
        "CARTO API key",
        "Request a free CARTO key",
        "CARTO raster basemaps require a free API key. Request one at carto.com/basemaps/apikey " +
            "(no account needed), then paste it here. Without a key CARTO tiles show an “API key required” watermark.",
        "https://carto.com/basemaps/apikey/",
    ),
    MAPTILER(
        "MapTiler",
        "MapTiler API key",
        "Open MapTiler API keys",
        "This style is hosted by MapTiler. Sign in (or create a free account) at MapTiler Cloud, open API keys, " +
            "create a key, then paste it here. Without a key the map stays blank.",
        "https://cloud.maptiler.com/account/keys/",
    ),
}

/** Overlay theme. AUTO follows the effective map style. */
enum class MapTheme(val label: String) {
    AUTO("Match style"),
    LIGHT("Light"),
    DARK("Dark"),
}

/** Manual = always use `style`. AUTO_SYSTEM = use `lightStyle`/`darkStyle` based on Android system mode. */
enum class StyleSelection(val label: String) {
    MANUAL("Manual"),
    AUTO_SYSTEM("Auto system"),
}

/** When the location details box is drawn under/over the pin. AUTO follows the wallpaper size. */
enum class OverlayDetails(val label: String) {
    AUTO("Auto (by screen size)"),
    ALWAYS("Always"),
    NEVER("Never"),
}

/** MATERIAL = translucent themed box. SOLID = fully opaque box. */
enum class OverlayStyle(val label: String) {
    MATERIAL("Material"),
    SOLID("Solid"),
}

/** Where the details box is placed. The pin itself always stays centered. */
enum class OverlayPosition(val label: String) {
    BOTTOM_CENTER("Bottom center"),
    BOTTOM_START("Bottom left"),
    BOTTOM_END("Bottom right"),
    TOP_CENTER("Top center"),
    TOP_START("Top left"),
    TOP_END("Top right"),
}

/** Source of the current temperature shown by the weather overlay. */
enum class WeatherProvider(val label: String) {
    OPEN_METEO("Open-Meteo (free)"),
    OPEN_WEATHER_MAP("OpenWeatherMap (API key)"),
    GOOGLE("Google Weather (API key)"),
}

enum class TempUnit(val label: String) {
    CELSIUS("°C"),
    FAHRENHEIT("°F"),
}

enum class MapStyle(
    val label: String,
    val url: String,
    val dark: Boolean,
    val duo: Pair<Int, Int>? = null,
    val keyProvider: KeyProvider? = null,
) {
    VOYAGER(
        "Voyager (Google Maps-like)",
        "$C/rastertiles/voyager/{z}/{x}/{y}@2x.png?key={key}",
        false,
        keyProvider = KeyProvider.CARTO,
    ),
    LIGHT(
        "Light minimal",
        "$C/light_all/{z}/{x}/{y}@2x.png?key={key}",
        false,
        keyProvider = KeyProvider.CARTO,
    ),
    DARK(
        "Dark",
        "$C/dark_all/{z}/{x}/{y}@2x.png?key={key}",
        true,
        keyProvider = KeyProvider.CARTO,
    ),
    DUSK(
        "Dusk (duotone)",
        "$C/dark_all/{z}/{x}/{y}@2x.png?key={key}",
        true,
        0xFF14123A.toInt() to 0xFFFF9EC4.toInt(),
        keyProvider = KeyProvider.CARTO,
    ),
    SAND(
        "Sand (duotone)",
        "$C/light_all/{z}/{x}/{y}@2x.png?key={key}",
        false,
        0xFF5B4636.toInt() to 0xFFF7EEDD.toInt(),
        keyProvider = KeyProvider.CARTO,
    ),
    TOPO("Terrain", "https://a.tile.opentopomap.org/{z}/{x}/{y}.png", false),
    SAT("Satellite", "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}", true),
    MAPTILER_STREETS(
        "MapTiler Streets (API key)",
        "https://api.maptiler.com/maps/streets-v4/{z}/{x}/{y}@2x.png?key={key}",
        false,
        keyProvider = KeyProvider.MAPTILER,
    ),
    MAPTILER_OUTDOOR(
        "MapTiler Outdoor (API key)",
        "https://api.maptiler.com/maps/outdoor-v4/{z}/{x}/{y}@2x.png?key={key}",
        false,
        keyProvider = KeyProvider.MAPTILER,
    ),
    MAPTILER_WATERCOLOR(
        "MapTiler Watercolor (API key)",
        "https://api.maptiler.com/maps/aquarelle-v4/{z}/{x}/{y}@2x.png?key={key}",
        false,
        keyProvider = KeyProvider.MAPTILER,
    ),
}

data class Settings(
    val earth: Boolean,
    val style: MapStyle,
    val styleSelection: StyleSelection,
    val lightStyle: MapStyle,
    val darkStyle: MapStyle,
    val mapTheme: MapTheme,
    val zoom: Float,
    val tilt: Float,
    val spin: Float,
    val clouds: Boolean,
    val refreshMin: Int,
    val cartoKey: String = "",
    val maptilerKey: String = "",
    /** 0..80: how strongly the photo backdrop is dimmed under the map. */
    val bgDim: Int = 35,
    /** Location details box: when to show it, how it looks, where it sits and what it contains. */
    val overlayDetails: OverlayDetails = OverlayDetails.AUTO,
    val overlayStyle: OverlayStyle = OverlayStyle.MATERIAL,
    val overlayPosition: OverlayPosition = OverlayPosition.BOTTOM_CENTER,
    val overlayShowName: Boolean = true,
    val overlayShowCoords: Boolean = true,
    val overlayShowUpdated: Boolean = true,
    val overlayShowStyle: Boolean = true,
    /** Manual nudges (dp) applied on top of the preset anchor of each overlay. */
    val overlayOffsetX: Int = 0,
    val overlayOffsetY: Int = 0,
    /** Second overlay: current weather icon + temperature. */
    val weatherEnabled: Boolean = false,
    val weatherProvider: WeatherProvider = WeatherProvider.OPEN_METEO,
    val weatherUnit: TempUnit = TempUnit.CELSIUS,
    val weatherPosition: OverlayPosition = OverlayPosition.TOP_END,
    val weatherOffsetX: Int = 0,
    val weatherOffsetY: Int = 0,
    /** 0 = refresh weather together with the wallpaper; otherwise minutes between weather updates. */
    val weatherRefreshMin: Int = 0,
    val openWeatherKey: String = "",
    val googleWeatherKey: String = "",
    /** Allow Tasker location refreshes when the wallpaper isn't detected (lock-screen-only setups). */
    val refreshWithoutWallpaper: Boolean = false,
) {
    fun key(provider: KeyProvider?): String =
        when (provider) {
            KeyProvider.CARTO -> cartoKey
            KeyProvider.MAPTILER -> maptilerKey
            null -> ""
        }

    /** Effective map style: manual always uses `style`; auto uses light/dark style based on system mode. */
    fun effectiveStyle(c: Context): MapStyle =
        when (styleSelection) {
            StyleSelection.MANUAL -> style
            StyleSelection.AUTO_SYSTEM -> if (Prefs.isSystemDark(c)) darkStyle else lightStyle
        }
}

object Prefs {
    const val REFRESH_MIN = 15
    const val REFRESH_MAX = 360
    const val REFRESH_STEP = 15

    /** Battery Saver never refreshes more often than this (4 hours). */
    const val BATTERY_SAVER_REFRESH_MIN = 240
    const val BG_DIM_MAX = 80

    fun sp(c: Context) = c.getSharedPreferences("p", 0)

    /**
     * Refresh interval actually used: Battery Saver caps it at once every 4 hours, while a
     * profile that already refreshes less often keeps its own longer interval.
     */
    fun effectiveRefreshMin(c: Context): Int {
        val configured = load(c).refreshMin
        return if (isBatterySaver(c)) maxOf(configured, BATTERY_SAVER_REFRESH_MIN) else configured
    }

    fun isBatterySaver(c: Context): Boolean = (c.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true

    /** Wall-clock time of the last refresh attempt; the cadence is anchored to it. */
    fun lastRefreshAt(c: Context): Long = sp(c).getLong("lastRefreshAt", 0L)

    fun setLastRefreshAt(
        c: Context,
        time: Long,
    ) {
        sp(c).edit().putLong("lastRefreshAt", time).apply()
    }

    /** Epoch millis of the next due refresh (0 = never refreshed). */
    fun nextRefreshAt(c: Context): Long {
        val last = lastRefreshAt(c)
        return if (last <= 0) 0 else last + effectiveRefreshMin(c) * 60_000L
    }

    fun isSystemDark(c: Context): Boolean =
        (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    /** Bumped on every save; the wallpaper engine uses it to notice changes made off-screen. */
    fun stamp(c: Context): Long = sp(c).getLong("settingsStamp", 0)

    // ------------------------------------------------------------------ profiles

    const val DEFAULT_PROFILE_ID = "default"

    /**
     * One named configuration. [photoUri] is a pointer to a user document; [photoOwned] means the
     * backdrop currently in app storage belongs to this profile (used for the migrated photo,
     * which has no source URI).
     */
    data class Profile(
        val id: String,
        val name: String,
        val photoUri: String? = null,
        val photoOwned: Boolean = false,
    )

    /** The default profile keeps the historical unprefixed keys, so existing installs migrate. */
    private fun prefix(id: String) = if (id == DEFAULT_PROFILE_ID) "" else "p_${id}_"

    fun profiles(c: Context): List<Profile> {
        val raw = sp(c).getString("profiles", null) ?: return migrateProfile(c)
        val parsed =
            runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    Profile(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        photoUri = o.optString("photoUri", "").takeIf { it.isNotBlank() },
                        photoOwned = o.optBoolean("photoOwned", false),
                    )
                }
            }.getOrNull()
        return if (parsed.isNullOrEmpty()) migrateProfile(c) else parsed
    }

    private fun migrateProfile(c: Context): List<Profile> {
        val owned = File(c.filesDir, "background.jpg").length() > 0
        val profile = Profile(DEFAULT_PROFILE_ID, "Default", photoOwned = owned)
        writeProfiles(c, listOf(profile))
        sp(c).edit().putString("activeProfile", DEFAULT_PROFILE_ID).apply()
        return listOf(profile)
    }

    private fun writeProfiles(
        c: Context,
        list: List<Profile>,
    ) {
        val arr = JSONArray()
        list.forEach { prof ->
            arr.put(
                JSONObject()
                    .put("id", prof.id)
                    .put("name", prof.name)
                    .put("photoUri", prof.photoUri ?: "")
                    .put("photoOwned", prof.photoOwned),
            )
        }
        sp(c).edit().putString("profiles", arr.toString()).apply()
    }

    fun activeProfileId(c: Context): String {
        val list = profiles(c)
        val id = sp(c).getString("activeProfile", null)
        return if (id != null && list.any { it.id == id }) id else list.first().id
    }

    fun activeProfile(c: Context): Profile = profiles(c).first { it.id == activeProfileId(c) }

    fun setActiveProfile(
        c: Context,
        id: String,
    ) {
        if (profiles(c).none { it.id == id }) return
        // The stamp makes open screens and the wallpaper reload the newly active profile instead
        // of keeping (and later saving) the previous one's values.
        sp(c).edit()
            .putString("activeProfile", id)
            .putLong("settingsStamp", stamp(c) + 1)
            .apply()
    }

    fun updateProfile(
        c: Context,
        updated: Profile,
    ) {
        writeProfiles(c, profiles(c).map { if (it.id == updated.id) updated else it })
    }

    /**
     * Stores (or clears) a profile's photo pointer. [owned] means the backdrop currently in app
     * storage is this profile's photo; it is only true for the profile that is active.
     */
    fun setProfilePhoto(
        c: Context,
        id: String,
        uri: String?,
        owned: Boolean = false,
    ) {
        val prof = profiles(c).firstOrNull { it.id == id } ?: return
        updateProfile(c, prof.copy(photoUri = uri, photoOwned = owned && uri != null))
    }

    /** Makes [id] the only profile that owns the stored backdrop. */
    fun ownPhoto(
        c: Context,
        id: String,
    ) {
        writeProfiles(c, profiles(c).map { it.copy(photoOwned = it.id == id) })
    }

    fun createProfile(
        c: Context,
        name: String,
    ): Profile {
        val list = profiles(c).toMutableList()
        val prof = Profile("p" + System.currentTimeMillis().toString(36), uniqueName(list, name))
        // Start from the current profile so the new one is immediately usable.
        saveFor(c, prof.id, load(c))
        list.add(prof)
        writeProfiles(c, list)
        return prof
    }

    fun duplicateProfile(
        c: Context,
        id: String,
    ): Profile? {
        val list = profiles(c).toMutableList()
        val src = list.firstOrNull { it.id == id } ?: return null
        val copy =
            Profile(
                id = "p" + System.currentTimeMillis().toString(36),
                name = uniqueName(list, src.name + " copy"),
                photoUri = src.photoUri,
                photoOwned = src.photoOwned,
            )
        saveFor(c, copy.id, loadFor(c, id))
        list.add(copy)
        writeProfiles(c, list)
        return copy
    }

    fun renameProfile(
        c: Context,
        id: String,
        name: String,
    ) {
        val list = profiles(c)
        val prof = list.firstOrNull { it.id == id } ?: return
        updateProfile(c, prof.copy(name = uniqueName(list.filter { it.id != id }, name.trim().ifBlank { prof.name })))
    }

    fun deleteProfile(
        c: Context,
        id: String,
    ): Boolean {
        val list = profiles(c)
        if (list.size <= 1) return false
        val prof = list.firstOrNull { it.id == id } ?: return false
        val remaining = list.filter { it.id != id }
        writeProfiles(c, remaining)
        if (id == activeProfileId(c)) setActiveProfile(c, remaining.first().id)
        // Remove this profile's stored settings; global keys stay.
        val pre = prefix(id)
        if (pre.isNotEmpty()) {
            val e = sp(c).edit()
            sp(c).all.keys.filter { it.startsWith(pre) }.forEach { e.remove(it) }
            e.apply()
        }
        // Release the photo permission only when no other profile still points at it.
        val uri = prof.photoUri
        if (uri != null && remaining.none { it.photoUri == uri }) {
            runCatching {
                c.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        return true
    }

    /** Replaces the whole profile list (used by configuration import). */
    fun replaceProfiles(
        c: Context,
        list: List<Profile>,
        activeId: String?,
    ) {
        if (list.isEmpty()) return
        val e = sp(c).edit()
        sp(c).all.keys.filter { it.startsWith("p_") }.forEach { e.remove(it) }
        e.apply()
        writeProfiles(c, list)
        setActiveProfile(c, activeId ?: list.first().id)
    }

    private fun uniqueName(
        existing: List<Profile>,
        wanted: String,
    ): String {
        val base = wanted.trim().ifBlank { "Profile" }
        if (existing.none { it.name == base }) return base
        var i = 2
        while (existing.any { it.name == "$base $i" }) i++
        return "$base $i"
    }

    // ------------------------------------------------------------------ settings

    fun load(c: Context): Settings = loadFor(c, activeProfileId(c))

    /** Reads one profile. API keys are global and always read from the root namespace. */
    fun loadFor(
        c: Context,
        profileId: String,
    ): Settings {
        val p = sp(c)
        val pre = prefix(profileId)
        // Older builds stored a single "apiKey" (used for MapTiler).
        val legacyKey = p.getString("apiKey", "") ?: ""

        fun styleAt(
            key: String,
            def: Int,
        ) = MapStyle.entries[p.getInt(pre + key, def).coerceIn(0, MapStyle.entries.size - 1)]
        return Settings(
            earth = p.getBoolean(pre + "earth", false),
            style = styleAt("style", MapStyle.VOYAGER.ordinal),
            styleSelection = StyleSelection.entries[p.getInt(pre + "styleSelection", 0).coerceIn(0, StyleSelection.entries.size - 1)],
            lightStyle = styleAt("lightStyle", MapStyle.LIGHT.ordinal),
            darkStyle = styleAt("darkStyle", MapStyle.DARK.ordinal),
            mapTheme = MapTheme.entries[p.getInt(pre + "mapTheme", 0).coerceIn(0, MapTheme.entries.size - 1)],
            zoom = p.getFloat(pre + "zoom", 1.6f).coerceIn(1f, 3f),
            tilt = p.getFloat(pre + "tilt", 15f).coerceIn(0f, 50f),
            spin = p.getFloat(pre + "spin", 0f).coerceIn(-70f, 70f),
            clouds = p.getBoolean(pre + "clouds", true),
            refreshMin = p.getInt(pre + "refresh", 60).coerceIn(REFRESH_MIN, REFRESH_MAX),
            cartoKey = p.getString("cartoKey", "") ?: "",
            maptilerKey = p.getString("maptilerKey", legacyKey) ?: "",
            bgDim = p.getInt(pre + "bgDim", 35).coerceIn(0, BG_DIM_MAX),
            overlayDetails = OverlayDetails.entries[p.getInt(pre + "overlayDetails", 0).coerceIn(0, OverlayDetails.entries.size - 1)],
            overlayStyle = OverlayStyle.entries[p.getInt(pre + "overlayStyle", 0).coerceIn(0, OverlayStyle.entries.size - 1)],
            overlayPosition = OverlayPosition.entries[p.getInt(pre + "overlayPosition", 0).coerceIn(0, OverlayPosition.entries.size - 1)],
            overlayShowName = p.getBoolean(pre + "overlayName", true),
            overlayShowCoords = p.getBoolean(pre + "overlayCoords", true),
            overlayShowUpdated = p.getBoolean(pre + "overlayUpdated", true),
            overlayShowStyle = p.getBoolean(pre + "overlayStyleLine", true),
            overlayOffsetX = p.getInt(pre + "overlayOffsetX", 0),
            overlayOffsetY = p.getInt(pre + "overlayOffsetY", 0),
            weatherEnabled = p.getBoolean(pre + "weather", false),
            weatherProvider = WeatherProvider.entries[p.getInt(pre + "weatherProvider", 0).coerceIn(0, WeatherProvider.entries.size - 1)],
            weatherUnit = TempUnit.entries[p.getInt(pre + "weatherUnit", 0).coerceIn(0, TempUnit.entries.size - 1)],
            weatherPosition = OverlayPosition.entries[p.getInt(pre + "weatherPosition", 5).coerceIn(0, OverlayPosition.entries.size - 1)],
            weatherOffsetX = p.getInt(pre + "weatherOffsetX", 0),
            weatherOffsetY = p.getInt(pre + "weatherOffsetY", 0),
            weatherRefreshMin = p.getInt(pre + "weatherRefresh", 0).coerceIn(0, REFRESH_MAX),
            openWeatherKey = p.getString("openWeatherKey", "") ?: "",
            googleWeatherKey = p.getString("googleWeatherKey", "") ?: "",
            refreshWithoutWallpaper = p.getBoolean("refreshWithoutWallpaper", false),
        )
    }

    fun save(
        c: Context,
        s: Settings,
    ) = saveFor(c, activeProfileId(c), s)

    /** Writes one profile. API keys are global and always written to the root namespace. */
    fun saveFor(
        c: Context,
        profileId: String,
        s: Settings,
    ) {
        val pre = prefix(profileId)
        sp(c).edit()
            .putBoolean(pre + "earth", s.earth).putInt(pre + "style", s.style.ordinal)
            .putInt(pre + "styleSelection", s.styleSelection.ordinal)
            .putInt(pre + "lightStyle", s.lightStyle.ordinal).putInt(pre + "darkStyle", s.darkStyle.ordinal)
            .putInt(pre + "mapTheme", s.mapTheme.ordinal).putFloat(pre + "zoom", s.zoom)
            .putFloat(pre + "tilt", s.tilt).putFloat(pre + "spin", s.spin)
            .putBoolean(pre + "clouds", s.clouds).putInt(pre + "refresh", s.refreshMin)
            .putInt(pre + "bgDim", s.bgDim)
            .putInt(pre + "overlayDetails", s.overlayDetails.ordinal)
            .putInt(pre + "overlayStyle", s.overlayStyle.ordinal)
            .putInt(pre + "overlayPosition", s.overlayPosition.ordinal)
            .putBoolean(pre + "overlayName", s.overlayShowName)
            .putBoolean(pre + "overlayCoords", s.overlayShowCoords)
            .putBoolean(pre + "overlayUpdated", s.overlayShowUpdated)
            .putBoolean(pre + "overlayStyleLine", s.overlayShowStyle)
            .putInt(pre + "overlayOffsetX", s.overlayOffsetX)
            .putInt(pre + "overlayOffsetY", s.overlayOffsetY)
            .putBoolean(pre + "weather", s.weatherEnabled)
            .putInt(pre + "weatherProvider", s.weatherProvider.ordinal)
            .putInt(pre + "weatherUnit", s.weatherUnit.ordinal)
            .putInt(pre + "weatherPosition", s.weatherPosition.ordinal)
            .putInt(pre + "weatherOffsetX", s.weatherOffsetX)
            .putInt(pre + "weatherOffsetY", s.weatherOffsetY)
            .putInt(pre + "weatherRefresh", s.weatherRefreshMin)
            .putLong("settingsStamp", stamp(c) + 1)
            .remove("apiKey").apply()
    }

    /**
     * Writes the app-wide settings (API keys, lock-screen override) to the root namespace.
     * They are shared by every profile and are never stored inside one.
     */
    fun saveGlobals(
        c: Context,
        s: Settings,
    ) {
        sp(c).edit()
            .putString("cartoKey", s.cartoKey)
            .putString("maptilerKey", s.maptilerKey)
            .putString("openWeatherKey", s.openWeatherKey)
            .putString("googleWeatherKey", s.googleWeatherKey)
            .putBoolean("refreshWithoutWallpaper", s.refreshWithoutWallpaper)
            .putLong("settingsStamp", stamp(c) + 1)
            .apply()
    }

    /** Verbose logging switch (Advanced tab). Warnings and errors are always recorded. */
    fun debug(c: Context): Boolean = sp(c).getBoolean("debug", false)

    fun setDebug(
        c: Context,
        enabled: Boolean,
    ) {
        sp(c).edit().putBoolean("debug", enabled).apply()
        AppLog.setDebugEnabled(enabled)
    }

    /** URI of the last photo applied by a Tasker action, used to avoid re-importing it every run. */
    fun taskerPhoto(c: Context): String? = sp(c).getString("taskerPhoto", null)

    fun setTaskerPhoto(
        c: Context,
        uri: String?,
    ) {
        sp(c).edit().apply {
            if (uri == null) remove("taskerPhoto") else putString("taskerPhoto", uri)
        }.apply()
    }
}
