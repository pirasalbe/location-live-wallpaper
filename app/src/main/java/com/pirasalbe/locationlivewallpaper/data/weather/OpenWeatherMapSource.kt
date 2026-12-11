package com.pirasalbe.locationlivewallpaper.data.weather

import com.pirasalbe.locationlivewallpaper.data.Fix
import org.json.JSONObject

/** OpenWeatherMap current weather (https://openweathermap.org). Needs an API key. */
object OpenWeatherMapSource : WeatherSource {
    override fun url(
        fix: Fix,
        keys: WeatherKeys,
    ): String =
        "https://api.openweathermap.org/data/2.5/weather?lat=${"%.4f".format(fix.lat)}" +
            "&lon=${"%.4f".format(fix.lon)}&units=metric&appid=${keys.openWeatherMap}"

    override fun parse(json: JSONObject): Reading {
        val weather = json.getJSONArray("weather").getJSONObject(0)
        return Reading(
            tempC = json.getJSONObject("main").getDouble("temp"),
            condition = fromOpenWeather(weather.optInt("id", 800)),
        )
    }

    override fun hasKey(keys: WeatherKeys): Boolean = keys.openWeatherMap.isNotBlank()

    /** OpenWeatherMap condition ids. */
    private fun fromOpenWeather(id: Int): Weather.Condition =
        when (id) {
            in 200..232 -> Weather.Condition.THUNDER
            in 300..321 -> Weather.Condition.RAIN
            in 500..531 -> Weather.Condition.RAIN
            in 600..622 -> Weather.Condition.SNOW
            in 700..781 -> Weather.Condition.FOG
            800 -> Weather.Condition.CLEAR
            801, 802 -> Weather.Condition.PARTLY
            803, 804 -> Weather.Condition.CLOUD
            else -> Weather.Condition.CLOUD
        }
}
