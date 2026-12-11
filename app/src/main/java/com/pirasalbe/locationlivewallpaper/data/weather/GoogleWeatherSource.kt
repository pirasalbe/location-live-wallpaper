package com.pirasalbe.locationlivewallpaper.data.weather

import com.pirasalbe.locationlivewallpaper.data.Fix
import org.json.JSONObject

/** Google Weather API (https://developers.google.com/maps/documentation/weather). Needs a key. */
object GoogleWeatherSource : WeatherSource {
    override fun url(
        fix: Fix,
        keys: WeatherKeys,
    ): String =
        "https://weather.googleapis.com/v1/currentConditions:lookup?key=${keys.google}" +
            "&location.latitude=${"%.4f".format(fix.lat)}&location.longitude=${"%.4f".format(fix.lon)}"

    /**
     * `currentConditions:lookup` returns `temperature.degrees` in metric by default and a
     * `weatherCondition.type` enum such as CLEAR, CLOUDY, RAIN, THUNDERSTORM.
     */
    override fun parse(json: JSONObject): Reading {
        val type = json.optJSONObject("weatherCondition")?.optString("type", "") ?: ""
        return Reading(
            tempC = json.getJSONObject("temperature").getDouble("degrees"),
            condition = fromGoogle(type),
        )
    }

    override fun hasKey(keys: WeatherKeys): Boolean = keys.google.isNotBlank()

    /** Google Weather condition type names (snake-case enum in the REST response). */
    private fun fromGoogle(type: String): Weather.Condition {
        val t = type.uppercase()
        return when {
            t.contains("THUNDER") -> Weather.Condition.THUNDER
            t.contains("SNOW") || t.contains("SLEET") || t.contains("HAIL") || t.contains("ICE") -> Weather.Condition.SNOW
            t.contains("RAIN") || t.contains("SHOWER") || t.contains("DRIZZLE") -> Weather.Condition.RAIN
            t.contains("FOG") || t.contains("HAZE") || t.contains("MIST") -> Weather.Condition.FOG
            t.contains("PARTLY") || t.contains("MOSTLY_CLEAR") -> Weather.Condition.PARTLY
            t.contains("CLOUD") -> Weather.Condition.CLOUD
            t.contains("CLEAR") || t.contains("SUN") -> Weather.Condition.CLEAR
            else -> Weather.Condition.CLOUD
        }
    }
}
