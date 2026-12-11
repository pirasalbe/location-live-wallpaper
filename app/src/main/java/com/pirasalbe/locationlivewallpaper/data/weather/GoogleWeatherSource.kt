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
        val upper = type.uppercase()
        return when {
            upper.contains("THUNDER") -> Weather.Condition.THUNDER
            upper.contains("SNOW") || upper.contains("SLEET") || upper.contains("HAIL") || upper.contains("ICE") -> Weather.Condition.SNOW
            upper.contains("RAIN") || upper.contains("SHOWER") || upper.contains("DRIZZLE") -> Weather.Condition.RAIN
            upper.contains("FOG") || upper.contains("HAZE") || upper.contains("MIST") -> Weather.Condition.FOG
            upper.contains("PARTLY") || upper.contains("MOSTLY_CLEAR") -> Weather.Condition.PARTLY
            upper.contains("CLOUD") -> Weather.Condition.CLOUD
            upper.contains("CLEAR") || upper.contains("SUN") -> Weather.Condition.CLEAR
            else -> Weather.Condition.CLOUD
        }
    }
}
