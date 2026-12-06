package com.pirasalbe.locationlivewallpaper.tasker

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt
import com.pirasalbe.locationlivewallpaper.*
import com.pirasalbe.locationlivewallpaper.data.*

/** Constants from the Locale/Tasker plug-in API. */
object TaskerPlugin {
    const val ACTION_EDIT_SETTING = "com.twofortyfouram.locale.intent.action.EDIT_SETTING"
    const val ACTION_FIRE_SETTING = "com.twofortyfouram.locale.intent.action.FIRE_SETTING"
    const val EXTRA_BUNDLE = "com.twofortyfouram.locale.intent.extra.BUNDLE"
    const val EXTRA_STRING_BLURB = "com.twofortyfouram.locale.intent.extra.BLURB"
    const val EXTRA_CONFIG = "config"
}

/**
 * The subset of settings a Tasker action can change. Every field is nullable: null means
 * "leave this setting alone". The configuration activity stores this as JSON inside the
 * plug-in Bundle that Tasker keeps.
 */
data class TaskerConfig(
    val earth: Boolean? = null,
    val style: MapStyle? = null,
    val styleSelection: StyleSelection? = null,
    val lightStyle: MapStyle? = null,
    val darkStyle: MapStyle? = null,
    val mapTheme: MapTheme? = null,
    val clouds: Boolean? = null,
    val zoom: Float? = null,
    val tilt: Float? = null,
    val spin: Float? = null,
    val refreshMin: Int? = null,
    val bgDim: Int? = null,
    val photoUri: String? = null,
    val clearPhoto: Boolean = false,
    /** When true this action only asks the wallpaper to fetch a new location fix. */
    val refreshLocation: Boolean = false,
    // Overlay details box
    val overlayDetails: OverlayDetails? = null,
    val overlayStyle: OverlayStyle? = null,
    val overlayPosition: OverlayPosition? = null,
    val overlayShowName: Boolean? = null,
    val overlayShowCoords: Boolean? = null,
    val overlayShowUpdated: Boolean? = null,
    val overlayShowStyle: Boolean? = null,
    // Weather overlay
    val weatherEnabled: Boolean? = null,
    val weatherProvider: WeatherProvider? = null,
    val weatherUnit: TempUnit? = null,
    val weatherPosition: OverlayPosition? = null,
    // Manual position offsets (dp) for both overlays
    val overlayOffsetX: Int? = null,
    val overlayOffsetY: Int? = null,
    val weatherOffsetX: Int? = null,
    val weatherOffsetY: Int? = null,
) {
    fun toJson(): String {
        val o = JSONObject()
        earth?.let { o.put("earth", it) }
        style?.let { o.put("style", it.name) }
        styleSelection?.let { o.put("styleSelection", it.name) }
        lightStyle?.let { o.put("lightStyle", it.name) }
        darkStyle?.let { o.put("darkStyle", it.name) }
        mapTheme?.let { o.put("mapTheme", it.name) }
        clouds?.let { o.put("clouds", it) }
        zoom?.let { o.put("zoom", it.toDouble()) }
        tilt?.let { o.put("tilt", it.toDouble()) }
        spin?.let { o.put("spin", it.toDouble()) }
        refreshMin?.let { o.put("refreshMin", it) }
        bgDim?.let { o.put("bgDim", it) }
        photoUri?.let { o.put("photo", it) }
        if (clearPhoto) o.put("clearPhoto", true)
        if (refreshLocation) o.put("refresh", true)
        overlayDetails?.let { o.put("overlayDetails", it.name) }
        overlayStyle?.let { o.put("overlayStyle", it.name) }
        overlayPosition?.let { o.put("overlayPosition", it.name) }
        overlayShowName?.let { o.put("overlayName", it) }
        overlayShowCoords?.let { o.put("overlayCoords", it) }
        overlayShowUpdated?.let { o.put("overlayUpdated", it) }
        overlayShowStyle?.let { o.put("overlayStyleLine", it) }
        weatherEnabled?.let { o.put("weather", it) }
        weatherProvider?.let { o.put("weatherProvider", it.name) }
        weatherUnit?.let { o.put("weatherUnit", it.name) }
        weatherPosition?.let { o.put("weatherPosition", it.name) }
        overlayOffsetX?.let { o.put("overlayOffsetX", it) }
        overlayOffsetY?.let { o.put("overlayOffsetY", it) }
        weatherOffsetX?.let { o.put("weatherOffsetX", it) }
        weatherOffsetY?.let { o.put("weatherOffsetY", it) }
        return o.toString()
    }

    fun blurb(): String {
        if (refreshLocation) return "Refresh location"
        val parts = mutableListOf<String>()
        earth?.let { parts += if (it) "Earth" else "Map" }
        style?.let { parts += it.label }
        styleSelection?.let { parts += it.label }
        mapTheme?.let { parts += "theme: ${it.label}" }
        clouds?.let { parts += if (it) "clouds on" else "clouds off" }
        zoom?.let { parts += "zoom ${String.format(Locale.US, "%.1f", it)}×" }
        tilt?.let { parts += "tilt ${it.roundToInt()}°" }
        spin?.let { parts += "spin ${it.roundToInt()}°" }
        refreshMin?.let { parts += "refresh ${it} min" }
        bgDim?.let { parts += "dim ${it}%" }
        photoUri?.let { parts += "photo" }
        if (clearPhoto) parts += "clear photo"
        overlayDetails?.let { parts += "details ${it.name.lowercase()}" }
        weatherEnabled?.let { parts += if (it) "weather on" else "weather off" }
        val text = if (parts.isEmpty()) "No changes" else parts.joinToString(" · ")
        return if (text.length <= 120) text else text.take(117) + "…"
    }

    /**
     * Applies only the non-null fields, then asks a running wallpaper to redraw. Material You is
     * re-sampled only when the backdrop photo was actually changed/removed.
     */
    fun apply(c: Context) {
        if (refreshLocation) {
            // Fetch a new fix and let the running wallpaper redraw; no settings change.
            Loc.get(c, true)
            WallpaperBus.request()
            return
        }
        var s = Prefs.load(c)
        earth?.let { s = s.copy(earth = it) }
        style?.let { s = s.copy(style = it) }
        styleSelection?.let { s = s.copy(styleSelection = it) }
        lightStyle?.let { s = s.copy(lightStyle = it) }
        darkStyle?.let { s = s.copy(darkStyle = it) }
        mapTheme?.let { s = s.copy(mapTheme = it) }
        clouds?.let { s = s.copy(clouds = it) }
        zoom?.let { s = s.copy(zoom = it.coerceIn(1f, 3f)) }
        tilt?.let { s = s.copy(tilt = it.coerceIn(0f, 50f)) }
        spin?.let { s = s.copy(spin = it.coerceIn(-70f, 70f)) }
        refreshMin?.let { s = s.copy(refreshMin = it.coerceIn(Prefs.REFRESH_MIN, Prefs.REFRESH_MAX)) }
        bgDim?.let { s = s.copy(bgDim = it.coerceIn(0, Prefs.BG_DIM_MAX)) }
        overlayDetails?.let { s = s.copy(overlayDetails = it) }
        overlayStyle?.let { s = s.copy(overlayStyle = it) }
        overlayPosition?.let { s = s.copy(overlayPosition = it) }
        overlayShowName?.let { s = s.copy(overlayShowName = it) }
        overlayShowCoords?.let { s = s.copy(overlayShowCoords = it) }
        overlayShowUpdated?.let { s = s.copy(overlayShowUpdated = it) }
        overlayShowStyle?.let { s = s.copy(overlayShowStyle = it) }
        weatherEnabled?.let { s = s.copy(weatherEnabled = it) }
        weatherProvider?.let { s = s.copy(weatherProvider = it) }
        weatherUnit?.let { s = s.copy(weatherUnit = it) }
        weatherPosition?.let { s = s.copy(weatherPosition = it) }
        overlayOffsetX?.let { s = s.copy(overlayOffsetX = it.coerceIn(-100, 100)) }
        overlayOffsetY?.let { s = s.copy(overlayOffsetY = it.coerceIn(-100, 100)) }
        weatherOffsetX?.let { s = s.copy(weatherOffsetX = it.coerceIn(-100, 100)) }
        weatherOffsetY?.let { s = s.copy(weatherOffsetY = it.coerceIn(-100, 100)) }
        Prefs.save(c, s)

        var photoChanged = false
        if (clearPhoto) {
            val hadPhoto = Background.has(c)
            Background.clear(c)
            photoChanged = hadPhoto
        }
        photoUri?.let { raw ->
            // Don't rewrite/re-import the same photo on every task run: that would trigger a
            // Material You refresh and a JPEG encode each time. The marker is cleared whenever the
            // user changes the photo from the app or from the manual intent.
            val alreadyApplied = Prefs.taskerPhoto(c) == raw && Background.has(c)
            if (!alreadyApplied) {
                val ok = runCatching { Background.import(c, Uri.parse(raw)) }
                    .onFailure { AppLog.w("TaskerPlugin", "Could not import background photo", it) }
                    .getOrDefault(false)
                AppLog.d("TaskerPlugin", "Photo import from task: ok=$ok")
                if (ok) {
                    Prefs.setTaskerPhoto(c, raw)
                    photoChanged = true
                }
            }
        }

        WallpaperBus.request()
        if (photoChanged) WallpaperBus.colorsChanged?.invoke()
    }

    companion object {
        fun fromJson(text: String?): TaskerConfig {
            if (text.isNullOrBlank()) return TaskerConfig()
            return runCatching {
                val o = JSONObject(text)
                fun bool(key: String): Boolean? =
                    if (o.has(key) && !o.isNull(key)) o.optBoolean(key) else null
                fun float(key: String): Float? =
                    if (o.has(key) && !o.isNull(key)) o.optDouble(key).toFloat() else null
                fun int(key: String): Int? =
                    if (o.has(key) && !o.isNull(key)) o.optInt(key) else null

                fun <T : Enum<T>> enum(key: String, values: Array<T>): T? {
                    val name = o.optString(key, "").takeIf { it.isNotBlank() } ?: return null
                    return values.firstOrNull { it.name.equals(name, ignoreCase = true) }
                }

                fun boolOrNull(key: String): Boolean? =
                    if (o.has(key) && !o.isNull(key)) o.optBoolean(key) else null

                fun <T : Enum<T>> enumOrNull(key: String, values: List<T>): T? {
                    val name = o.optString(key, "").takeIf { it.isNotBlank() } ?: return null
                    return values.firstOrNull { it.name.equals(name, ignoreCase = true) }
                }

                TaskerConfig(
                    earth = bool("earth"),
                    style = enum("style", MapStyle.entries.toTypedArray()),
                    styleSelection = enum("styleSelection", StyleSelection.entries.toTypedArray()),
                    lightStyle = enum("lightStyle", MapStyle.entries.toTypedArray()),
                    darkStyle = enum("darkStyle", MapStyle.entries.toTypedArray()),
                    mapTheme = enum("mapTheme", MapTheme.entries.toTypedArray()),
                    clouds = bool("clouds"),
                    zoom = float("zoom")?.coerceIn(1f, 3f),
                    tilt = float("tilt")?.coerceIn(0f, 50f),
                    spin = float("spin")?.coerceIn(-70f, 70f),
                    refreshMin = int("refreshMin")?.coerceIn(Prefs.REFRESH_MIN, Prefs.REFRESH_MAX),
                    bgDim = int("bgDim")?.coerceIn(0, Prefs.BG_DIM_MAX),
                    photoUri = o.optString("photo", "").takeIf { it.isNotBlank() },
                    clearPhoto = o.optBoolean("clearPhoto", false),
                    refreshLocation = o.optBoolean("refresh", false),
                    overlayDetails = enumOrNull("overlayDetails", OverlayDetails.entries),
                    overlayStyle = enumOrNull("overlayStyle", OverlayStyle.entries),
                    overlayPosition = enumOrNull("overlayPosition", OverlayPosition.entries),
                    overlayShowName = boolOrNull("overlayName"),
                    overlayShowCoords = boolOrNull("overlayCoords"),
                    overlayShowUpdated = boolOrNull("overlayUpdated"),
                    overlayShowStyle = boolOrNull("overlayStyleLine"),
                    weatherEnabled = boolOrNull("weather"),
                    weatherProvider = enumOrNull("weatherProvider", WeatherProvider.entries),
                    weatherUnit = enumOrNull("weatherUnit", TempUnit.entries),
                    weatherPosition = enumOrNull("weatherPosition", OverlayPosition.entries),
                    overlayOffsetX = int("overlayOffsetX"),
                    overlayOffsetY = int("overlayOffsetY"),
                    weatherOffsetX = int("weatherOffsetX"),
                    weatherOffsetY = int("weatherOffsetY"),
                )
            }.getOrDefault(TaskerConfig())
        }
    }
}

/** Fired by Tasker/Locale when the task reaches this plug-in action. */
class TaskerFireReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TaskerPlugin.ACTION_FIRE_SETTING) return
        val raw = intent.getBundleExtra(TaskerPlugin.EXTRA_BUNDLE)
            ?.getString(TaskerPlugin.EXTRA_CONFIG)
        if (raw.isNullOrBlank()) return

        val pending = goAsync()
        val app = context.applicationContext
        Thread {
            try {
                TaskerConfig.fromJson(raw).apply(app)
                resultCode = Activity.RESULT_OK
            } catch (e: Exception) {
                Log.e("TaskerFireReceiver", "Failed to apply plug-in configuration", e)
                resultCode = Activity.RESULT_CANCELED
            } finally {
                pending.finish()
            }
        }.apply { isDaemon = true }.start()
    }
}
