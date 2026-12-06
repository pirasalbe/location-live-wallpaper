package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import android.content.res.Configuration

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
        "Voyager (Google Maps-like)", "$C/rastertiles/voyager/{z}/{x}/{y}@2x.png?key={key}",
        false, keyProvider = KeyProvider.CARTO,
    ),
    LIGHT(
        "Light minimal", "$C/light_all/{z}/{x}/{y}@2x.png?key={key}",
        false, keyProvider = KeyProvider.CARTO,
    ),
    DARK(
        "Dark", "$C/dark_all/{z}/{x}/{y}@2x.png?key={key}",
        true, keyProvider = KeyProvider.CARTO,
    ),
    DUSK(
        "Dusk (duotone)", "$C/dark_all/{z}/{x}/{y}@2x.png?key={key}",
        true, 0xFF14123A.toInt() to 0xFFFF9EC4.toInt(), keyProvider = KeyProvider.CARTO,
    ),
    SAND(
        "Sand (duotone)", "$C/light_all/{z}/{x}/{y}@2x.png?key={key}",
        false, 0xFF5B4636.toInt() to 0xFFF7EEDD.toInt(), keyProvider = KeyProvider.CARTO,
    ),
    TOPO("Terrain", "https://a.tile.opentopomap.org/{z}/{x}/{y}.png", false),
    SAT("Satellite", "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}", true),
    MAPTILER_STREETS(
        "MapTiler Streets (API key)", "https://api.maptiler.com/maps/streets-v4/{z}/{x}/{y}@2x.png?key={key}",
        false, keyProvider = KeyProvider.MAPTILER,
    ),
    MAPTILER_OUTDOOR(
        "MapTiler Outdoor (API key)", "https://api.maptiler.com/maps/outdoor-v4/{z}/{x}/{y}@2x.png?key={key}",
        false, keyProvider = KeyProvider.MAPTILER,
    ),
    MAPTILER_WATERCOLOR(
        "MapTiler Watercolor (API key)", "https://api.maptiler.com/maps/aquarelle-v4/{z}/{x}/{y}@2x.png?key={key}",
        false, keyProvider = KeyProvider.MAPTILER,
    ),
}

data class Settings(
    val earth: Boolean, val style: MapStyle, val styleSelection: StyleSelection,
    val lightStyle: MapStyle, val darkStyle: MapStyle, val mapTheme: MapTheme,
    val zoom: Float, val tilt: Float, val spin: Float,
    val clouds: Boolean, val refreshMin: Int,
    val cartoKey: String = "", val maptilerKey: String = "",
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
) {
    fun key(provider: KeyProvider?): String = when (provider) {
        KeyProvider.CARTO -> cartoKey
        KeyProvider.MAPTILER -> maptilerKey
        null -> ""
    }

    /** Effective map style: manual always uses `style`; auto uses light/dark style based on system mode. */
    fun effectiveStyle(c: Context): MapStyle = when (styleSelection) {
        StyleSelection.MANUAL -> style
        StyleSelection.AUTO_SYSTEM -> if (Prefs.isSystemDark(c)) darkStyle else lightStyle
    }
}

object Prefs {
    const val REFRESH_MIN = 15
    const val REFRESH_MAX = 360
    const val REFRESH_STEP = 15
    const val BG_DIM_MAX = 80
    fun sp(c: Context) = c.getSharedPreferences("p", 0)

    fun isSystemDark(c: Context): Boolean =
        (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    /** Bumped on every save; the wallpaper engine uses it to notice changes made off-screen. */
    fun stamp(c: Context): Long = sp(c).getLong("settingsStamp", 0)

    fun load(c: Context): Settings {
        val p = sp(c)
        // Older builds stored a single "apiKey" (used for MapTiler).
        val legacyKey = p.getString("apiKey", "") ?: ""
        fun styleAt(key: String, def: Int) = MapStyle.entries[p.getInt(key, def).coerceIn(0, MapStyle.entries.size - 1)]
        return Settings(
            earth = p.getBoolean("earth", false),
            style = styleAt("style", MapStyle.VOYAGER.ordinal),
            styleSelection = StyleSelection.entries[p.getInt("styleSelection", 0).coerceIn(0, StyleSelection.entries.size - 1)],
            lightStyle = styleAt("lightStyle", MapStyle.LIGHT.ordinal),
            darkStyle = styleAt("darkStyle", MapStyle.DARK.ordinal),
            mapTheme = MapTheme.entries[p.getInt("mapTheme", 0).coerceIn(0, MapTheme.entries.size - 1)],
            zoom = p.getFloat("zoom", 1.6f).coerceIn(1f, 3f),
            tilt = p.getFloat("tilt", 15f).coerceIn(0f, 50f),
            spin = p.getFloat("spin", 0f).coerceIn(-70f, 70f),
            clouds = p.getBoolean("clouds", true),
            refreshMin = p.getInt("refresh", 60).coerceIn(REFRESH_MIN, REFRESH_MAX),
            cartoKey = p.getString("cartoKey", "") ?: "",
            maptilerKey = p.getString("maptilerKey", legacyKey) ?: "",
            bgDim = p.getInt("bgDim", 35).coerceIn(0, BG_DIM_MAX),
            overlayDetails = OverlayDetails.entries[p.getInt("overlayDetails", 0).coerceIn(0, OverlayDetails.entries.size - 1)],
            overlayStyle = OverlayStyle.entries[p.getInt("overlayStyle", 0).coerceIn(0, OverlayStyle.entries.size - 1)],
            overlayPosition = OverlayPosition.entries[p.getInt("overlayPosition", 0).coerceIn(0, OverlayPosition.entries.size - 1)],
            overlayShowName = p.getBoolean("overlayName", true),
            overlayShowCoords = p.getBoolean("overlayCoords", true),
            overlayShowUpdated = p.getBoolean("overlayUpdated", true),
            overlayShowStyle = p.getBoolean("overlayStyleLine", true),
            overlayOffsetX = p.getInt("overlayOffsetX", 0),
            overlayOffsetY = p.getInt("overlayOffsetY", 0),
            weatherEnabled = p.getBoolean("weather", false),
            weatherProvider = WeatherProvider.entries[p.getInt("weatherProvider", 0).coerceIn(0, WeatherProvider.entries.size - 1)],
            weatherUnit = TempUnit.entries[p.getInt("weatherUnit", 0).coerceIn(0, TempUnit.entries.size - 1)],
            weatherPosition = OverlayPosition.entries[p.getInt("weatherPosition", 5).coerceIn(0, OverlayPosition.entries.size - 1)],
            weatherOffsetX = p.getInt("weatherOffsetX", 0),
            weatherOffsetY = p.getInt("weatherOffsetY", 0),
            weatherRefreshMin = p.getInt("weatherRefresh", 0).coerceIn(0, REFRESH_MAX),
            openWeatherKey = p.getString("openWeatherKey", "") ?: "",
            googleWeatherKey = p.getString("googleWeatherKey", "") ?: "",
        )
    }

    fun save(c: Context, s: Settings) = sp(c).edit()
        .putBoolean("earth", s.earth).putInt("style", s.style.ordinal)
        .putInt("styleSelection", s.styleSelection.ordinal)
        .putInt("lightStyle", s.lightStyle.ordinal).putInt("darkStyle", s.darkStyle.ordinal)
        .putInt("mapTheme", s.mapTheme.ordinal).putFloat("zoom", s.zoom)
        .putFloat("tilt", s.tilt).putFloat("spin", s.spin)
        .putBoolean("clouds", s.clouds).putInt("refresh", s.refreshMin)
        .putString("cartoKey", s.cartoKey).putString("maptilerKey", s.maptilerKey)
        .putInt("bgDim", s.bgDim)
        .putInt("overlayDetails", s.overlayDetails.ordinal)
        .putInt("overlayStyle", s.overlayStyle.ordinal)
        .putInt("overlayPosition", s.overlayPosition.ordinal)
        .putBoolean("overlayName", s.overlayShowName)
        .putBoolean("overlayCoords", s.overlayShowCoords)
        .putBoolean("overlayUpdated", s.overlayShowUpdated)
        .putBoolean("overlayStyleLine", s.overlayShowStyle)
        .putInt("overlayOffsetX", s.overlayOffsetX)
        .putInt("overlayOffsetY", s.overlayOffsetY)
        .putBoolean("weather", s.weatherEnabled)
        .putInt("weatherProvider", s.weatherProvider.ordinal)
        .putInt("weatherUnit", s.weatherUnit.ordinal)
        .putInt("weatherPosition", s.weatherPosition.ordinal)
        .putInt("weatherOffsetX", s.weatherOffsetX)
        .putInt("weatherOffsetY", s.weatherOffsetY)
        .putInt("weatherRefresh", s.weatherRefreshMin)
        .putString("openWeatherKey", s.openWeatherKey)
        .putString("googleWeatherKey", s.googleWeatherKey)
        .putLong("settingsStamp", stamp(c) + 1)
        .remove("apiKey").apply()

    /** Verbose logging switch (Info tab). Warnings and errors are always recorded. */
    fun debug(c: Context): Boolean = sp(c).getBoolean("debug", false)

    fun setDebug(c: Context, enabled: Boolean) {
        sp(c).edit().putBoolean("debug", enabled).apply()
        AppLog.setDebugEnabled(enabled)
    }

    /** URI of the last photo applied by a Tasker action, used to avoid re-importing it every run. */
    fun taskerPhoto(c: Context): String? = sp(c).getString("taskerPhoto", null)

    fun setTaskerPhoto(c: Context, uri: String?) {
        sp(c).edit().apply {
            if (uri == null) remove("taskerPhoto") else putString("taskerPhoto", uri)
        }.apply()
    }
}
