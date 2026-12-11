package com.pirasalbe.locationlivewallpaper.data.weather

import com.pirasalbe.locationlivewallpaper.data.Fix
import com.pirasalbe.locationlivewallpaper.data.WeatherProvider
import org.json.JSONObject

/** The API keys a weather request may need. */
data class WeatherKeys(
    val openWeatherMap: String = "",
    val google: String = "",
)

/** What a provider reports: the current temperature and a coarse condition. */
data class Reading(
    val tempC: Double,
    val condition: Weather.Condition,
)

/**
 * One weather provider: it builds its request URL and parses its response.
 *
 * Implementations are stateless objects, selected from the stored [WeatherProvider] by
 * [weatherSource]. Adding a provider means one implementation plus its enum entry.
 */
interface WeatherSource {
    /** Current-conditions endpoint for [fix]; [keys] carries the user's API keys. */
    fun url(
        fix: Fix,
        keys: WeatherKeys,
    ): String

    /** Reads the provider's response. Throws [org.json.JSONException] on an unexpected shape. */
    fun parse(json: JSONObject): Reading

    /** False when the provider needs a key that is not configured. */
    fun hasKey(keys: WeatherKeys): Boolean = true
}

/** The implementation backing a stored [WeatherProvider]. */
fun weatherSource(provider: WeatherProvider): WeatherSource =
    when (provider) {
        WeatherProvider.OPEN_METEO -> OpenMeteoSource
        WeatherProvider.OPEN_WEATHER_MAP -> OpenWeatherMapSource
        WeatherProvider.GOOGLE -> GoogleWeatherSource
    }
