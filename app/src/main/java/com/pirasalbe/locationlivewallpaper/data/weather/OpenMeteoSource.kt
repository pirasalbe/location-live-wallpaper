package com.pirasalbe.locationlivewallpaper.data.weather

import com.pirasalbe.locationlivewallpaper.data.Fix
import org.json.JSONObject

/** Open-Meteo: free current conditions, no API key needed (https://open-meteo.com). */
object OpenMeteoSource : WeatherSource {
    override fun url(
        fix: Fix,
        keys: WeatherKeys,
    ): String =
        "https://api.open-meteo.com/v1/forecast?latitude=${"%.4f".format(fix.lat)}" +
            "&longitude=${"%.4f".format(fix.lon)}&current=temperature_2m,weather_code"

    override fun parse(json: JSONObject): Reading {
        val current = json.getJSONObject("current")
        return Reading(
            tempC = current.getDouble("temperature_2m"),
            condition = fromWmo(current.optInt("weather_code", 0)),
        )
    }

    /** WMO weather interpretation codes. */
    private fun fromWmo(code: Int): Weather.Condition =
        when (code) {
            0 -> Weather.Condition.CLEAR
            1, 2 -> Weather.Condition.PARTLY
            3 -> Weather.Condition.CLOUD
            45, 48 -> Weather.Condition.FOG
            in 51..57 -> Weather.Condition.RAIN
            in 61..67 -> Weather.Condition.RAIN
            in 71..77 -> Weather.Condition.SNOW
            in 80..82 -> Weather.Condition.RAIN
            85, 86 -> Weather.Condition.SNOW
            in 95..99 -> Weather.Condition.THUNDER
            else -> Weather.Condition.CLOUD
        }
}
