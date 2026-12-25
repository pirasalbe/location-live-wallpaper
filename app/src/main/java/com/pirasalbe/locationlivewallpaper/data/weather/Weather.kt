package com.pirasalbe.locationlivewallpaper.data.weather

import android.content.Context
import com.pirasalbe.locationlivewallpaper.LiveWallpaperService
import com.pirasalbe.locationlivewallpaper.WallpaperBus
import com.pirasalbe.locationlivewallpaper.data.AppLog
import com.pirasalbe.locationlivewallpaper.data.Fix
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.data.Settings
import com.pirasalbe.locationlivewallpaper.data.TempUnit
import com.pirasalbe.locationlivewallpaper.data.WeatherProvider
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Current weather for the wallpaper's second overlay.
 *
 * Fetches are asynchronous and cached in SharedPreferences: drawing only reads the cache, so the
 * wallpaper never blocks on the network. Open-Meteo needs no key; OpenWeatherMap uses the key the
 * user enters in the app.
 */
object Weather {
    /** Coarse condition used to choose an icon. */
    enum class Condition { CLEAR, PARTLY, CLOUD, RAIN, SNOW, THUNDER, FOG }

    data class Data(
        val tempC: Double,
        val condition: Condition,
        val time: Long,
        val lat: Double,
        val lon: Double,
    )

    private const val MAX_DISTANCE_DEG = 0.1

    /** Executor for fetches; tests replace it with a direct one. */
    internal var executor: Executor = Executors.newSingleThreadExecutor()

    /** Wall clock; tests can move it. */
    internal var clock: () -> Long = System::currentTimeMillis

    /** Network fetch; tests replace it instead of mocking HTTP. Null = real network. */
    internal var fetcher: ((WeatherProvider, WeatherKeys, Fix) -> Data?)? = null

    @Volatile private var running = false

    /** Internal so tests can reset it between cases. */
    @Volatile internal var lastFailure = 0L

    fun cached(context: Context): Data? {
        val prefs = Prefs.store(context)
        if (!prefs.contains("weatherTime")) return null
        return Data(
            tempC = prefs.getFloat("weatherTemp", 0f).toDouble(),
            condition = Condition.entries[prefs.getInt("weatherCondition", 0).coerceIn(0, Condition.entries.size - 1)],
            time = prefs.getLong("weatherTime", 0L),
            lat = prefs.getFloat("weatherLat", 0f).toDouble(),
            lon = prefs.getFloat("weatherLon", 0f).toDouble(),
        )
    }

    /**
     * Minutes between weather fetches: the provider's own rate when set, otherwise the
     * wallpaper interval (weather then refreshes together with the location). Battery Saver
     * caps the result at [Prefs.BATTERY_SAVER_REFRESH_MIN], like the wallpaper refresh.
     */
    fun refreshMinutes(
        s: Settings,
        batterySaver: Boolean,
    ): Int {
        val configured = if (s.weatherRefreshMin > 0) s.weatherRefreshMin else s.refreshMin
        return if (batterySaver) maxOf(configured, Prefs.BATTERY_SAVER_REFRESH_MIN) else configured
    }

    /**
     * True when the cached reading is recent enough and close enough to [fix].
     * [batterySaver] caps the interval (see [refreshMinutes]).
     */
    internal fun isFresh(
        s: Settings,
        cached: Data?,
        fix: Fix,
        now: Long,
        batterySaver: Boolean,
    ): Boolean {
        if (cached == null) return false
        val maxAgeMs = refreshMinutes(s, batterySaver) * 60_000L
        return now - cached.time < maxAgeMs &&
            abs(cached.lat - fix.lat) < MAX_DISTANCE_DEG && abs(cached.lon - fix.lon) < MAX_DISTANCE_DEG
    }

    /** Starts a background fetch when the cache is old or the location moved. Never blocks. */
    fun maybeRefresh(
        context: Context,
        fix: Fix,
        force: Boolean = false,
        allowWithoutWallpaper: Boolean = false,
    ) {
        val settings = Prefs.load(context)
        if (!settings.weatherEnabled) return
        // Same rule as the location refresh: nothing to update when the wallpaper isn't applied,
        // unless the lock-screen-only override is enabled or a widget surface is present.
        if (!LiveWallpaperService.isSet(context) && !settings.refreshWithoutWallpaper && !allowWithoutWallpaper) return
        val keys = WeatherKeys(settings.openWeatherKey, settings.googleWeatherKey)
        if (!weatherSource(settings.weatherProvider).hasKey(keys)) return
        val cached = cached(context)
        // By default the weather refreshes together with the location; a non-zero
        // weatherRefreshMin gives it its own rate. Both are capped in Battery Saver.
        val now = clock()
        if (!force && isFresh(settings, cached, fix, now, Prefs.isBatterySaver(context))) return
        if (running) return
        if (!force && now - lastFailure < 60_000L) return
        running = true
        val app = context.applicationContext
        executor.execute {
            try {
                val data = fetch(settings.weatherProvider, keys, fix)
                if (data != null) {
                    Prefs.store(app).edit()
                        .putFloat("weatherTemp", data.tempC.toFloat())
                        .putInt("weatherCondition", data.condition.ordinal)
                        .putLong("weatherTime", data.time)
                        .putFloat("weatherLat", data.lat.toFloat())
                        .putFloat("weatherLon", data.lon.toFloat())
                        .apply()
                    AppLog.d("Weather", "Updated: ${data.tempC}°C ${data.condition}")
                    // Redraw with the cached value; this does not fetch the location again.
                    WallpaperBus.redraw?.invoke()
                } else {
                    lastFailure = clock()
                }
            } catch (e: Exception) {
                lastFailure = clock()
                AppLog.w("Weather", "Could not fetch weather", e)
            } finally {
                running = false
            }
        }
    }

    private fun fetch(
        provider: WeatherProvider,
        keys: WeatherKeys,
        fix: Fix,
    ): Data? {
        fetcher?.let { return it(provider, keys, fix) }
        return fetchFromNetwork(provider, keys, fix)
    }

    private fun fetchFromNetwork(
        provider: WeatherProvider,
        keys: WeatherKeys,
        fix: Fix,
    ): Data? {
        val source = weatherSource(provider)
        val url = source.url(fix, keys)
        val conn =
            (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("User-Agent", "LocationLiveWallpaper")
            }
        val text =
            try {
                if (conn.responseCode !in 200..299) {
                    AppLog.w("Weather", "HTTP ${conn.responseCode} from $provider")
                    return null
                }
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
        val reading = source.parse(JSONObject(text))
        return Data(reading.tempC, reading.condition, clock(), fix.lat, fix.lon)
    }

    fun formatTemp(
        tempC: Double,
        unit: TempUnit,
    ): String =
        when (unit) {
            TempUnit.CELSIUS -> "${Math.round(tempC)}°"
            TempUnit.FAHRENHEIT -> "${Math.round(tempC * 9 / 5 + 32)}°"
        }
}
