package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.PowerManager
import androidx.annotation.StringRes
import com.pirasalbe.locationlivewallpaper.R
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val C = "https://a.basemaps.cartocdn.com"

enum class KeyProvider(
    @StringRes val labelRes: Int,
    @StringRes val hintRes: Int,
    @StringRes val buttonRes: Int,
    @StringRes val instructionsRes: Int,
    val keyUrl: String,
) {
    CARTO(
        R.string.key_provider_carto,
        R.string.key_carto_hint,
        R.string.key_carto_button,
        R.string.key_carto_instructions,
        "https://carto.com/basemaps/apikey/",
    ),
    MAPTILER(
        R.string.key_provider_maptiler,
        R.string.key_maptiler_hint,
        R.string.key_maptiler_button,
        R.string.key_maptiler_instructions,
        "https://cloud.maptiler.com/account/keys/",
    ),
}

/** Overlay theme. AUTO follows the effective map style. */
enum class MapTheme(
    @StringRes val labelRes: Int,
) {
    AUTO(R.string.map_theme_auto),
    LIGHT(R.string.map_theme_light),
    DARK(R.string.map_theme_dark),
}

/** Manual = always use `style`. AUTO_SYSTEM = use `lightStyle`/`darkStyle` based on Android system mode. */
enum class StyleSelection(
    @StringRes val labelRes: Int,
) {
    MANUAL(R.string.style_selection_manual),
    AUTO_SYSTEM(R.string.style_selection_auto),
}

/** When the location details box is drawn under/over the pin. AUTO follows the wallpaper size. */
enum class OverlayDetails(
    @StringRes val labelRes: Int,
) {
    AUTO(R.string.overlay_details_auto),
    ALWAYS(R.string.overlay_details_always),
    NEVER(R.string.overlay_details_never),
}

/** MATERIAL = translucent themed box. SOLID = fully opaque box. */
enum class OverlayStyle(
    @StringRes val labelRes: Int,
) {
    MATERIAL(R.string.overlay_style_material),
    SOLID(R.string.overlay_style_solid),
}

/** Where the details box is placed. The pin itself always stays centered. */
enum class OverlayPosition(
    @StringRes val labelRes: Int,
) {
    BOTTOM_CENTER(R.string.overlay_position_bottom_center),
    BOTTOM_START(R.string.overlay_position_bottom_start),
    BOTTOM_END(R.string.overlay_position_bottom_end),
    TOP_CENTER(R.string.overlay_position_top_center),
    TOP_START(R.string.overlay_position_top_start),
    TOP_END(R.string.overlay_position_top_end),
}

/** Source of the current temperature shown by the weather overlay. */
enum class WeatherProvider(
    @StringRes val labelRes: Int,
) {
    OPEN_METEO(R.string.weather_provider_open_meteo),
    OPEN_WEATHER_MAP(R.string.weather_provider_openweathermap),
    GOOGLE(R.string.weather_provider_google),
}

enum class TempUnit(
    @StringRes val labelRes: Int,
) {
    CELSIUS(R.string.temp_unit_celsius),
    FAHRENHEIT(R.string.temp_unit_fahrenheit),
}

enum class MapStyle(
    @StringRes val labelRes: Int,
    val url: String,
    val dark: Boolean,
    val duo: Pair<Int, Int>? = null,
    val keyProvider: KeyProvider? = null,
) {
    VOYAGER(
        R.string.map_style_voyager,
        "$C/rastertiles/voyager/{z}/{x}/{y}@2x.png?key={key}",
        false,
        keyProvider = KeyProvider.CARTO,
    ),
    LIGHT(
        R.string.map_style_light,
        "$C/light_all/{z}/{x}/{y}@2x.png?key={key}",
        false,
        keyProvider = KeyProvider.CARTO,
    ),
    DARK(
        R.string.map_style_dark,
        "$C/dark_all/{z}/{x}/{y}@2x.png?key={key}",
        true,
        keyProvider = KeyProvider.CARTO,
    ),
    DUSK(
        R.string.map_style_dusk,
        "$C/dark_all/{z}/{x}/{y}@2x.png?key={key}",
        true,
        0xFF14123A.toInt() to 0xFFFF9EC4.toInt(),
        keyProvider = KeyProvider.CARTO,
    ),
    SAND(
        R.string.map_style_sand,
        "$C/light_all/{z}/{x}/{y}@2x.png?key={key}",
        false,
        0xFF5B4636.toInt() to 0xFFF7EEDD.toInt(),
        keyProvider = KeyProvider.CARTO,
    ),
    TOPO(R.string.map_style_terrain, "https://a.tile.opentopomap.org/{z}/{x}/{y}.png", false),
    SAT(
        R.string.map_style_satellite,
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
        true,
    ),
    MAPTILER_STREETS(
        R.string.map_style_maptiler_streets,
        "https://api.maptiler.com/maps/streets-v4/{z}/{x}/{y}@2x.png?key={key}",
        false,
        keyProvider = KeyProvider.MAPTILER,
    ),
    MAPTILER_OUTDOOR(
        R.string.map_style_maptiler_outdoor,
        "https://api.maptiler.com/maps/outdoor-v4/{z}/{x}/{y}@2x.png?key={key}",
        false,
        keyProvider = KeyProvider.MAPTILER,
    ),
    MAPTILER_WATERCOLOR(
        R.string.map_style_maptiler_watercolor,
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
    fun effectiveStyle(context: Context): MapStyle =
        when (styleSelection) {
            StyleSelection.MANUAL -> style
            StyleSelection.AUTO_SYSTEM -> if (Prefs.isSystemDark(context)) darkStyle else lightStyle
        }
}

object Prefs {
    const val REFRESH_MIN = 15
    const val REFRESH_MAX = 360
    const val REFRESH_STEP = 15

    /** Battery Saver never refreshes more often than this (4 hours). */
    const val BATTERY_SAVER_REFRESH_MIN = 240
    const val BG_DIM_MAX = 80

    fun store(context: Context) = context.getSharedPreferences("p", 0)

    /**
     * Refresh interval actually used: Battery Saver caps it at once every 4 hours, while a
     * profile that already refreshes less often keeps its own longer interval.
     */
    fun effectiveRefreshMin(context: Context): Int =
        effectiveRefreshMin(
            refreshMin = load(context).refreshMin,
            batterySaver = isBatterySaver(context),
        )

    /** [refreshMin] as actually used: Battery Saver lifts it to the 4 h cap. */
    fun effectiveRefreshMin(
        refreshMin: Int,
        batterySaver: Boolean,
    ): Int = if (batterySaver) maxOf(refreshMin, BATTERY_SAVER_REFRESH_MIN) else refreshMin

    fun isBatterySaver(context: Context): Boolean =
        (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true

    /** Wall-clock time of the last refresh attempt; the cadence is anchored to it. */
    fun lastRefreshAt(context: Context): Long = store(context).getLong("lastRefreshAt", 0L)

    fun setLastRefreshAt(
        context: Context,
        time: Long,
    ) {
        store(context).edit().putLong("lastRefreshAt", time).apply()
    }

    /** Epoch millis of the next due refresh (0 = never refreshed). */
    fun nextRefreshAt(context: Context): Long {
        val last = lastRefreshAt(context)
        return if (last <= 0) 0 else last + effectiveRefreshMin(context) * 60_000L
    }

    fun isSystemDark(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    /** Bumped on every save; the wallpaper engine uses it to notice changes made off-screen. */
    fun stamp(context: Context): Long = store(context).getLong("settingsStamp", 0)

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

    fun profiles(context: Context): List<Profile> {
        val rawProfiles = store(context).getString("profiles", null) ?: return migrateProfile(context)
        val parsed =
            runCatching {
                val profilesJson = JSONArray(rawProfiles)
                (0 until profilesJson.length()).map { i ->
                    val entry = profilesJson.getJSONObject(i)
                    Profile(
                        id = entry.getString("id"),
                        name = entry.getString("name"),
                        photoUri = entry.optString("photoUri", "").takeIf { it.isNotBlank() },
                        photoOwned = entry.optBoolean("photoOwned", false),
                    )
                }
            }.getOrNull()
        return if (parsed.isNullOrEmpty()) migrateProfile(context) else parsed
    }

    private fun migrateProfile(context: Context): List<Profile> {
        val owned = File(context.filesDir, "background.jpg").length() > 0
        val profile = Profile(DEFAULT_PROFILE_ID, "Default", photoOwned = owned)
        writeProfiles(context, listOf(profile))
        store(context).edit().putString("activeProfile", DEFAULT_PROFILE_ID).apply()
        return listOf(profile)
    }

    private fun writeProfiles(
        context: Context,
        list: List<Profile>,
    ) {
        val profilesJson = JSONArray()
        list.forEach { prof ->
            profilesJson.put(
                JSONObject()
                    .put("id", prof.id)
                    .put("name", prof.name)
                    .put("photoUri", prof.photoUri ?: "")
                    .put("photoOwned", prof.photoOwned),
            )
        }
        store(context).edit().putString("profiles", profilesJson.toString()).apply()
    }

    fun activeProfileId(context: Context): String {
        val list = profiles(context)
        val id = store(context).getString("activeProfile", null)
        return if (id != null && list.any { it.id == id }) id else list.first().id
    }

    fun activeProfile(context: Context): Profile = profiles(context).first { it.id == activeProfileId(context) }

    fun setActiveProfile(
        context: Context,
        id: String,
    ) {
        if (profiles(context).none { it.id == id }) return
        // The stamp makes open screens and the wallpaper reload the newly active profile instead
        // of keeping (and later saving) the previous one's values.
        store(context).edit()
            .putString("activeProfile", id)
            .putLong("settingsStamp", stamp(context) + 1)
            .apply()
    }

    fun updateProfile(
        context: Context,
        updated: Profile,
    ) {
        writeProfiles(context, profiles(context).map { if (it.id == updated.id) updated else it })
    }

    /**
     * Stores (or clears) a profile's photo pointer. [owned] means the backdrop currently in app
     * storage is this profile's photo; it is only true for the profile that is active.
     */
    fun setProfilePhoto(
        context: Context,
        id: String,
        uri: String?,
        owned: Boolean = false,
    ) {
        val prof = profiles(context).firstOrNull { it.id == id } ?: return
        updateProfile(context, prof.copy(photoUri = uri, photoOwned = owned && uri != null))
    }

    /** Makes [id] the only profile that owns the stored backdrop. */
    fun ownPhoto(
        context: Context,
        id: String,
    ) {
        writeProfiles(context, profiles(context).map { it.copy(photoOwned = it.id == id) })
    }

    fun createProfile(
        context: Context,
        name: String,
    ): Profile {
        val list = profiles(context).toMutableList()
        val prof = Profile("p" + System.currentTimeMillis().toString(36), uniqueName(list, name))
        // A new profile starts from the defaults, not from the profile being edited.
        saveFor(context, prof.id, SettingsFields.seed())
        list.add(prof)
        writeProfiles(context, list)
        return prof
    }

    fun duplicateProfile(
        context: Context,
        id: String,
    ): Profile? {
        val list = profiles(context).toMutableList()
        val src = list.firstOrNull { it.id == id } ?: return null
        val copy =
            Profile(
                id = "p" + System.currentTimeMillis().toString(36),
                name = uniqueName(list, src.name + " copy"),
                photoUri = src.photoUri,
                photoOwned = src.photoOwned,
            )
        saveFor(context, copy.id, loadFor(context, id))
        list.add(copy)
        writeProfiles(context, list)
        return copy
    }

    fun renameProfile(
        context: Context,
        id: String,
        name: String,
    ) {
        val list = profiles(context)
        val prof = list.firstOrNull { it.id == id } ?: return
        updateProfile(context, prof.copy(name = uniqueName(list.filter { it.id != id }, name.trim().ifBlank { prof.name })))
    }

    fun deleteProfile(
        context: Context,
        id: String,
    ): Boolean {
        val list = profiles(context)
        if (list.size <= 1) return false
        val prof = list.firstOrNull { it.id == id } ?: return false
        val remaining = list.filter { it.id != id }
        writeProfiles(context, remaining)
        if (id == activeProfileId(context)) setActiveProfile(context, remaining.first().id)
        // Remove this profile's stored settings; global keys stay.
        val keyPrefix = prefix(id)
        if (keyPrefix.isNotEmpty()) {
            val editor = store(context).edit()
            store(context).all.keys.filter { it.startsWith(keyPrefix) }.forEach { editor.remove(it) }
            editor.apply()
        }
        // Release the photo permission only when no other profile still points at it.
        val uri = prof.photoUri
        if (uri != null && remaining.none { it.photoUri == uri }) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        return true
    }

    /** Replaces the whole profile list (used by configuration import). */
    fun replaceProfiles(
        context: Context,
        list: List<Profile>,
        activeId: String?,
    ) {
        if (list.isEmpty()) return
        val editor = store(context).edit()
        store(context).all.keys.filter { it.startsWith("p_") }.forEach { editor.remove(it) }
        editor.apply()
        writeProfiles(context, list)
        setActiveProfile(context, activeId ?: list.first().id)
    }

    private fun uniqueName(
        existing: List<Profile>,
        wanted: String,
    ): String {
        val base = wanted.trim().ifBlank { "Profile" }
        if (existing.none { it.name == base }) return base
        var suffix = 2
        while (existing.any { it.name == "$base $suffix" }) suffix++
        return "$base $suffix"
    }

    // ------------------------------------------------------------------ settings

    fun load(context: Context): Settings = loadFor(context, activeProfileId(context))

    /** Reads one profile: its own fields, plus the global ones from the root namespace. */
    fun loadFor(
        context: Context,
        profileId: String,
    ): Settings {
        val prefs = store(context)
        var settings = SettingsFields.seed()
        SettingsFields.PROFILE.forEach { settings = it.readInto(settings, prefs, prefix(profileId)) }
        SettingsFields.GLOBAL.forEach { settings = it.readInto(settings, prefs, "") }
        return settings
    }

    fun save(
        context: Context,
        settings: Settings,
    ) = saveFor(context, activeProfileId(context), settings)

    /** Writes one profile. Global settings are written by [saveGlobals]. */
    fun saveFor(
        context: Context,
        profileId: String,
        settings: Settings,
    ) {
        val editor = store(context).edit()
        val keyPrefix = prefix(profileId)
        SettingsFields.PROFILE.forEach { it.writeFrom(settings, editor, keyPrefix) }
        editor.putLong("settingsStamp", stamp(context) + 1).apply()
    }

    /**
     * Writes the app-wide settings (API keys, lock-screen override) to the root namespace.
     * They are shared by every profile and are never stored inside one.
     */
    fun saveGlobals(
        context: Context,
        settings: Settings,
    ) {
        val editor = store(context).edit()
        SettingsFields.GLOBAL.forEach { it.writeFrom(settings, editor, "") }
        editor.putLong("settingsStamp", stamp(context) + 1).apply()
    }

    /** Verbose logging switch (Advanced tab). Warnings and errors are always recorded. */
    fun debug(context: Context): Boolean = store(context).getBoolean("debug", false)

    fun setDebug(
        context: Context,
        enabled: Boolean,
    ) {
        store(context).edit().putBoolean("debug", enabled).apply()
        AppLog.setDebugEnabled(enabled)
    }

    /** URI of the last photo applied by a Tasker action, used to avoid re-importing it every run. */
    fun taskerPhoto(context: Context): String? = store(context).getString("taskerPhoto", null)

    fun setTaskerPhoto(
        context: Context,
        uri: String?,
    ) {
        store(context).edit().apply {
            if (uri == null) remove("taskerPhoto") else putString("taskerPhoto", uri)
        }.apply()
    }
}
