package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import com.pirasalbe.locationlivewallpaper.LiveWallpaperService
import com.pirasalbe.locationlivewallpaper.WallpaperBus
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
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
    private val exec = Executors.newSingleThreadExecutor()

    @Volatile private var running = false

    @Volatile private var lastFailure = 0L

    fun cached(c: Context): Data? {
        val p = Prefs.sp(c)
        if (!p.contains("weatherTime")) return null
        return Data(
            tempC = p.getFloat("weatherTemp", 0f).toDouble(),
            condition = Condition.entries[p.getInt("weatherCondition", 0).coerceIn(0, Condition.entries.size - 1)],
            time = p.getLong("weatherTime", 0L),
            lat = p.getFloat("weatherLat", 0f).toDouble(),
            lon = p.getFloat("weatherLon", 0f).toDouble(),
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

    /** Starts a background fetch when the cache is old or the location moved. Never blocks. */
    fun maybeRefresh(
        c: Context,
        fix: Fix,
        force: Boolean = false,
    ) {
        val s = Prefs.load(c)
        if (!s.weatherEnabled) return
        // Same rule as the location refresh: nothing to update when the wallpaper isn't applied,
        // unless the lock-screen-only override is enabled.
        if (!LiveWallpaperService.isSet(c) && !s.refreshWithoutWallpaper) return
        val missingKey =
            when (s.weatherProvider) {
                WeatherProvider.OPEN_METEO -> false
                WeatherProvider.OPEN_WEATHER_MAP -> s.openWeatherKey.isBlank()
                WeatherProvider.GOOGLE -> s.googleWeatherKey.isBlank()
            }
        if (missingKey) return
        val cached = cached(c)
        // By default the weather refreshes together with the location; a non-zero
        // weatherRefreshMin gives it its own rate. Both are capped in Battery Saver.
        val maxAgeMs = refreshMinutes(s, Prefs.isBatterySaver(c)) * 60_000L
        val fresh =
            cached != null &&
                System.currentTimeMillis() - cached.time < maxAgeMs &&
                abs(cached.lat - fix.lat) < MAX_DISTANCE_DEG && abs(cached.lon - fix.lon) < MAX_DISTANCE_DEG
        if (!force && fresh) return
        if (running) return
        if (!force && System.currentTimeMillis() - lastFailure < 60_000L) return
        running = true
        val app = c.applicationContext
        exec.execute {
            try {
                val data = fetch(s.weatherProvider, s.openWeatherKey, s.googleWeatherKey, fix)
                if (data != null) {
                    Prefs.sp(app).edit()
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
                    lastFailure = System.currentTimeMillis()
                }
            } catch (e: Exception) {
                lastFailure = System.currentTimeMillis()
                AppLog.w("Weather", "Could not fetch weather", e)
            } finally {
                running = false
            }
        }
    }

    private fun fetch(
        provider: WeatherProvider,
        key: String,
        googleKey: String,
        fix: Fix,
    ): Data? {
        val url =
            when (provider) {
                WeatherProvider.OPEN_METEO ->
                    "https://api.open-meteo.com/v1/forecast?latitude=${"%.4f".format(fix.lat)}" +
                        "&longitude=${"%.4f".format(fix.lon)}&current=temperature_2m,weather_code"
                WeatherProvider.OPEN_WEATHER_MAP ->
                    "https://api.openweathermap.org/data/2.5/weather?lat=${"%.4f".format(fix.lat)}" +
                        "&lon=${"%.4f".format(fix.lon)}&units=metric&appid=$key"
                WeatherProvider.GOOGLE ->
                    "https://weather.googleapis.com/v1/currentConditions:lookup?key=$googleKey" +
                        "&location.latitude=${"%.4f".format(fix.lat)}&location.longitude=${"%.4f".format(fix.lon)}"
            }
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
        val o = JSONObject(text)
        return when (provider) {
            WeatherProvider.OPEN_METEO -> {
                val current = o.getJSONObject("current")
                Data(
                    tempC = current.getDouble("temperature_2m"),
                    condition = fromWmo(current.optInt("weather_code", 0)),
                    time = System.currentTimeMillis(),
                    lat = fix.lat,
                    lon = fix.lon,
                )
            }
            WeatherProvider.OPEN_WEATHER_MAP -> {
                val weather = o.getJSONArray("weather").getJSONObject(0)
                Data(
                    tempC = o.getJSONObject("main").getDouble("temp"),
                    condition = fromOpenWeather(weather.optInt("id", 800)),
                    time = System.currentTimeMillis(),
                    lat = fix.lat,
                    lon = fix.lon,
                )
            }
            WeatherProvider.GOOGLE -> {
                // currentConditions:lookup returns temperature.degrees in metric by default and a
                // weatherCondition.type enum such as CLEAR, CLOUDY, RAIN, THUNDERSTORM.
                val temp = o.getJSONObject("temperature").getDouble("degrees")
                val type = o.optJSONObject("weatherCondition")?.optString("type", "") ?: ""
                Data(
                    tempC = temp,
                    condition = fromGoogle(type),
                    time = System.currentTimeMillis(),
                    lat = fix.lat,
                    lon = fix.lon,
                )
            }
        }
    }

    /** WMO weather interpretation codes used by Open-Meteo. */
    private fun fromWmo(code: Int): Condition =
        when (code) {
            0 -> Condition.CLEAR
            1, 2 -> Condition.PARTLY
            3 -> Condition.CLOUD
            45, 48 -> Condition.FOG
            in 51..57 -> Condition.RAIN
            in 61..67 -> Condition.RAIN
            in 71..77 -> Condition.SNOW
            in 80..82 -> Condition.RAIN
            85, 86 -> Condition.SNOW
            in 95..99 -> Condition.THUNDER
            else -> Condition.CLOUD
        }

    /** Google Weather condition type names (snake-case enum in the REST response). */
    private fun fromGoogle(type: String): Condition {
        val t = type.uppercase()
        return when {
            t.contains("THUNDER") -> Condition.THUNDER
            t.contains("SNOW") || t.contains("SLEET") || t.contains("HAIL") || t.contains("ICE") -> Condition.SNOW
            t.contains("RAIN") || t.contains("SHOWER") || t.contains("DRIZZLE") -> Condition.RAIN
            t.contains("FOG") || t.contains("HAZE") || t.contains("MIST") -> Condition.FOG
            t.contains("PARTLY") || t.contains("MOSTLY_CLEAR") -> Condition.PARTLY
            t.contains("CLOUD") -> Condition.CLOUD
            t.contains("CLEAR") || t.contains("SUN") -> Condition.CLEAR
            else -> Condition.CLOUD
        }
    }

    /** OpenWeatherMap condition ids. */
    private fun fromOpenWeather(id: Int): Condition =
        when (id) {
            in 200..232 -> Condition.THUNDER
            in 300..321 -> Condition.RAIN
            in 500..531 -> Condition.RAIN
            in 600..622 -> Condition.SNOW
            in 700..781 -> Condition.FOG
            800 -> Condition.CLEAR
            801, 802 -> Condition.PARTLY
            803, 804 -> Condition.CLOUD
            else -> Condition.CLOUD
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
