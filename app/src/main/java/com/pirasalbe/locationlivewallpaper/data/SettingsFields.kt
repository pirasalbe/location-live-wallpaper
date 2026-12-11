package com.pirasalbe.locationlivewallpaper.data

import android.content.SharedPreferences
import org.json.JSONObject

/** Where a setting lives: once for the whole app, or inside every profile. */
enum class SettingScope { GLOBAL, PROFILE }

/**
 * One field of [Settings], with everything needed to move it between the [Settings] object,
 * SharedPreferences and the exported JSON.
 *
 * [SettingsFields.ALL] is the single source of truth: a new setting is one descriptor (plus its
 * UI), and loading, saving, export and import all handle it automatically. Tests iterate every
 * descriptor to keep the mappings honest.
 */
sealed class Setting<T>(
    val key: String,
    val json: String,
    val scope: SettingScope,
    private val reader: (Settings) -> T,
    private val writer: (Settings, T) -> Settings,
) {
    internal fun readInto(
        s: Settings,
        p: SharedPreferences,
        prefix: String,
    ): Settings = writer(s, readPrefs(p, prefix))

    internal fun writeFrom(
        s: Settings,
        e: SharedPreferences.Editor,
        prefix: String,
    ) = writePrefs(e, prefix, reader(s))

    internal fun putJson(
        o: JSONObject,
        s: Settings,
    ) {
        o.put(json, toJson(reader(s)))
    }

    internal fun readJson(
        o: JSONObject,
        s: Settings,
    ): Settings = writer(s, fromJson(o, reader(s)))

    /** A different valid JSON value for this field, used by the round-trip tests. */
    internal abstract fun alternateJson(): Any?

    protected abstract fun readPrefs(
        p: SharedPreferences,
        prefix: String,
    ): T

    protected abstract fun writePrefs(
        e: SharedPreferences.Editor,
        prefix: String,
        value: T,
    )

    protected abstract fun toJson(value: T): Any

    protected abstract fun fromJson(
        o: JSONObject,
        fallback: T,
    ): T
}

private class BoolSetting(
    key: String,
    json: String,
    scope: SettingScope,
    get: (Settings) -> Boolean,
    set: (Settings, Boolean) -> Settings,
    private val default: Boolean,
) : Setting<Boolean>(key, json, scope, get, set) {
    override fun readPrefs(
        p: SharedPreferences,
        prefix: String,
    ): Boolean = p.getBoolean(prefix + key, default)

    override fun writePrefs(
        e: SharedPreferences.Editor,
        prefix: String,
        value: Boolean,
    ) {
        e.putBoolean(prefix + key, value)
    }

    override fun toJson(value: Boolean): Any = value

    override fun fromJson(
        o: JSONObject,
        fallback: Boolean,
    ): Boolean = o.optBoolean(json, fallback)

    override fun alternateJson(): Any = !default
}

private class IntSetting(
    key: String,
    json: String,
    scope: SettingScope,
    get: (Settings) -> Int,
    set: (Settings, Int) -> Settings,
    private val default: Int,
    private val min: Int,
    private val max: Int,
) : Setting<Int>(key, json, scope, get, set) {
    override fun readPrefs(
        p: SharedPreferences,
        prefix: String,
    ): Int = p.getInt(prefix + key, default).coerceIn(min, max)

    override fun writePrefs(
        e: SharedPreferences.Editor,
        prefix: String,
        value: Int,
    ) {
        e.putInt(prefix + key, value)
    }

    override fun toJson(value: Int): Any = value

    override fun fromJson(
        o: JSONObject,
        fallback: Int,
    ): Int = o.optInt(json, fallback).coerceIn(min, max)

    override fun alternateJson(): Any = if (default < max) default + 1 else default - 1
}

private class FloatSetting(
    key: String,
    json: String,
    scope: SettingScope,
    get: (Settings) -> Float,
    set: (Settings, Float) -> Settings,
    private val default: Float,
    private val min: Float,
    private val max: Float,
) : Setting<Float>(key, json, scope, get, set) {
    override fun readPrefs(
        p: SharedPreferences,
        prefix: String,
    ): Float = p.getFloat(prefix + key, default).coerceIn(min, max)

    override fun writePrefs(
        e: SharedPreferences.Editor,
        prefix: String,
        value: Float,
    ) {
        e.putFloat(prefix + key, value)
    }

    // JSON numbers are doubles, as in the original export format.
    override fun toJson(value: Float): Any = value.toDouble()

    override fun fromJson(
        o: JSONObject,
        fallback: Float,
    ): Float = o.optDouble(json, fallback.toDouble()).toFloat().coerceIn(min, max)

    override fun alternateJson(): Any = (if (default < max) default + 0.1f else default - 0.1f).toDouble()
}

private class StringSetting(
    key: String,
    json: String,
    scope: SettingScope,
    get: (Settings) -> String,
    set: (Settings, String) -> Settings,
    private val default: String = "",
) : Setting<String>(key, json, scope, get, set) {
    override fun readPrefs(
        p: SharedPreferences,
        prefix: String,
    ): String = p.getString(prefix + key, default) ?: default

    override fun writePrefs(
        e: SharedPreferences.Editor,
        prefix: String,
        value: String,
    ) {
        e.putString(prefix + key, value)
    }

    override fun toJson(value: String): Any = value

    // A blank value in a file means "keep the current one", as before.
    override fun fromJson(
        o: JSONObject,
        fallback: String,
    ): String = o.optString(json, "").takeIf { it.isNotBlank() } ?: fallback

    override fun alternateJson(): Any = "$default-changed"
}

private class EnumSetting<T : Enum<T>>(
    key: String,
    json: String,
    scope: SettingScope,
    get: (Settings) -> T,
    set: (Settings, T) -> Settings,
    private val values: List<T>,
    private val default: T,
) : Setting<T>(key, json, scope, get, set) {
    // Enums are stored by ordinal in preferences (the historical format)...
    override fun readPrefs(
        p: SharedPreferences,
        prefix: String,
    ): T = values[p.getInt(prefix + key, default.ordinal).coerceIn(0, values.size - 1)]

    override fun writePrefs(
        e: SharedPreferences.Editor,
        prefix: String,
        value: T,
    ) {
        e.putInt(prefix + key, value.ordinal)
    }

    // ...and by name in the exported JSON.
    override fun toJson(value: T): Any = value.name

    override fun fromJson(
        o: JSONObject,
        fallback: T,
    ): T {
        val name = if (o.has(json) && !o.isNull(json)) o.optString(json) else null
        return name?.let { candidate ->
            values.firstOrNull { it.name.equals(candidate, ignoreCase = true) }
        } ?: fallback
    }

    override fun alternateJson(): Any = values[(default.ordinal + 1) % values.size].name
}

/**
 * Every field of [Settings]. Profile-scoped entries are stored per profile, global ones once for
 * the app (API keys and the lock-screen override).
 */
object SettingsFields {
    private fun bool(
        key: String,
        scope: SettingScope = SettingScope.PROFILE,
        json: String = key,
        default: Boolean,
        get: (Settings) -> Boolean,
        set: (Settings, Boolean) -> Settings,
    ) = BoolSetting(key, json, scope, get, set, default)

    private fun int(
        key: String,
        min: Int,
        max: Int,
        default: Int,
        scope: SettingScope = SettingScope.PROFILE,
        json: String = key,
        get: (Settings) -> Int,
        set: (Settings, Int) -> Settings,
    ) = IntSetting(key, json, scope, get, set, default, min, max)

    private fun float(
        key: String,
        min: Float,
        max: Float,
        default: Float,
        scope: SettingScope = SettingScope.PROFILE,
        json: String = key,
        get: (Settings) -> Float,
        set: (Settings, Float) -> Settings,
    ) = FloatSetting(key, json, scope, get, set, default, min, max)

    private fun str(
        key: String,
        scope: SettingScope = SettingScope.PROFILE,
        json: String = key,
        get: (Settings) -> String,
        set: (Settings, String) -> Settings,
    ) = StringSetting(key, json, scope, get, set)

    private fun <T : Enum<T>> enumOf(
        key: String,
        values: List<T>,
        default: T,
        scope: SettingScope = SettingScope.PROFILE,
        json: String = key,
        get: (Settings) -> T,
        set: (Settings, T) -> Settings,
    ) = EnumSetting(key, json, scope, get, set, values, default)

    val ALL: List<Setting<*>> =
        listOf(
            // ---------------------------------------------------------------- profile
            bool("earth", default = false, get = { it.earth }, set = { s, v -> s.copy(earth = v) }),
            enumOf("style", MapStyle.entries, MapStyle.VOYAGER, get = { it.style }, set = { s, v -> s.copy(style = v) }),
            enumOf(
                "styleSelection",
                StyleSelection.entries,
                StyleSelection.MANUAL,
                get = { it.styleSelection },
                set = { s, v -> s.copy(styleSelection = v) },
            ),
            enumOf(
                "lightStyle",
                MapStyle.entries,
                MapStyle.LIGHT,
                get = { it.lightStyle },
                set = { s, v -> s.copy(lightStyle = v) },
            ),
            enumOf(
                "darkStyle",
                MapStyle.entries,
                MapStyle.DARK,
                get = { it.darkStyle },
                set = { s, v -> s.copy(darkStyle = v) },
            ),
            enumOf(
                "mapTheme",
                MapTheme.entries,
                MapTheme.AUTO,
                get = { it.mapTheme },
                set = { s, v -> s.copy(mapTheme = v) },
            ),
            float("zoom", 1f, 3f, 1.6f, get = { it.zoom }, set = { s, v -> s.copy(zoom = v) }),
            float("tilt", 0f, 50f, 15f, get = { it.tilt }, set = { s, v -> s.copy(tilt = v) }),
            float("spin", -70f, 70f, 0f, get = { it.spin }, set = { s, v -> s.copy(spin = v) }),
            bool("clouds", default = true, get = { it.clouds }, set = { s, v -> s.copy(clouds = v) }),
            int(
                "refresh",
                min = Prefs.REFRESH_MIN,
                max = Prefs.REFRESH_MAX,
                default = 60,
                json = "refreshMin",
                get = { it.refreshMin },
                set = { s, v -> s.copy(refreshMin = v) },
            ),
            int(
                "bgDim",
                min = 0,
                max = Prefs.BG_DIM_MAX,
                default = 35,
                get = { it.bgDim },
                set = { s, v -> s.copy(bgDim = v) },
            ),
            enumOf(
                "overlayDetails",
                OverlayDetails.entries,
                OverlayDetails.AUTO,
                get = { it.overlayDetails },
                set = { s, v -> s.copy(overlayDetails = v) },
            ),
            enumOf(
                "overlayStyle",
                OverlayStyle.entries,
                OverlayStyle.MATERIAL,
                get = { it.overlayStyle },
                set = { s, v -> s.copy(overlayStyle = v) },
            ),
            enumOf(
                "overlayPosition",
                OverlayPosition.entries,
                OverlayPosition.BOTTOM_CENTER,
                get = { it.overlayPosition },
                set = { s, v -> s.copy(overlayPosition = v) },
            ),
            bool(
                "overlayName",
                json = "overlayName",
                default = true,
                get = { it.overlayShowName },
                set = { s, v -> s.copy(overlayShowName = v) },
            ),
            bool(
                "overlayCoords",
                json = "overlayCoords",
                default = true,
                get = { it.overlayShowCoords },
                set = { s, v -> s.copy(overlayShowCoords = v) },
            ),
            bool(
                "overlayUpdated",
                json = "overlayUpdated",
                default = true,
                get = { it.overlayShowUpdated },
                set = { s, v -> s.copy(overlayShowUpdated = v) },
            ),
            bool(
                "overlayStyleLine",
                json = "overlayStyleLine",
                default = true,
                get = { it.overlayShowStyle },
                set = { s, v -> s.copy(overlayShowStyle = v) },
            ),
            int(
                "overlayOffsetX",
                min = -100,
                max = 100,
                default = 0,
                get = { it.overlayOffsetX },
                set = { s, v -> s.copy(overlayOffsetX = v) },
            ),
            int(
                "overlayOffsetY",
                min = -100,
                max = 100,
                default = 0,
                get = { it.overlayOffsetY },
                set = { s, v -> s.copy(overlayOffsetY = v) },
            ),
            bool(
                "weather",
                json = "weatherEnabled",
                default = false,
                get = { it.weatherEnabled },
                set = { s, v -> s.copy(weatherEnabled = v) },
            ),
            enumOf(
                "weatherProvider",
                WeatherProvider.entries,
                WeatherProvider.OPEN_METEO,
                get = { it.weatherProvider },
                set = { s, v -> s.copy(weatherProvider = v) },
            ),
            enumOf(
                "weatherUnit",
                TempUnit.entries,
                TempUnit.CELSIUS,
                get = { it.weatherUnit },
                set = { s, v -> s.copy(weatherUnit = v) },
            ),
            enumOf(
                "weatherPosition",
                OverlayPosition.entries,
                OverlayPosition.TOP_END,
                get = { it.weatherPosition },
                set = { s, v -> s.copy(weatherPosition = v) },
            ),
            int(
                "weatherOffsetX",
                min = -100,
                max = 100,
                default = 0,
                get = { it.weatherOffsetX },
                set = { s, v -> s.copy(weatherOffsetX = v) },
            ),
            int(
                "weatherOffsetY",
                min = -100,
                max = 100,
                default = 0,
                get = { it.weatherOffsetY },
                set = { s, v -> s.copy(weatherOffsetY = v) },
            ),
            int(
                "weatherRefresh",
                min = 0,
                max = Prefs.REFRESH_MAX,
                default = 0,
                json = "weatherRefreshMin",
                get = { it.weatherRefreshMin },
                set = { s, v -> s.copy(weatherRefreshMin = v) },
            ),
            // ---------------------------------------------------------------- global
            str(
                "cartoKey",
                scope = SettingScope.GLOBAL,
                get = { it.cartoKey },
                set = { s, v -> s.copy(cartoKey = v) },
            ),
            str(
                "maptilerKey",
                scope = SettingScope.GLOBAL,
                get = { it.maptilerKey },
                set = { s, v -> s.copy(maptilerKey = v) },
            ),
            str(
                "openWeatherKey",
                scope = SettingScope.GLOBAL,
                get = { it.openWeatherKey },
                set = { s, v -> s.copy(openWeatherKey = v) },
            ),
            str(
                "googleWeatherKey",
                scope = SettingScope.GLOBAL,
                get = { it.googleWeatherKey },
                set = { s, v -> s.copy(googleWeatherKey = v) },
            ),
            bool(
                "refreshWithoutWallpaper",
                scope = SettingScope.GLOBAL,
                default = false,
                get = { it.refreshWithoutWallpaper },
                set = { s, v -> s.copy(refreshWithoutWallpaper = v) },
            ),
        )

    val PROFILE: List<Setting<*>> = ALL.filter { it.scope == SettingScope.PROFILE }
    val GLOBAL: List<Setting<*>> = ALL.filter { it.scope == SettingScope.GLOBAL }

    /**
     * Starting point for loading. Every field is covered by a descriptor, so none of these seed
     * values survive a full load.
     */
    internal fun seed(): Settings =
        Settings(
            earth = false,
            style = MapStyle.VOYAGER,
            styleSelection = StyleSelection.MANUAL,
            lightStyle = MapStyle.LIGHT,
            darkStyle = MapStyle.DARK,
            mapTheme = MapTheme.AUTO,
            zoom = 1.6f,
            tilt = 15f,
            spin = 0f,
            clouds = true,
            refreshMin = 60,
        )
}
