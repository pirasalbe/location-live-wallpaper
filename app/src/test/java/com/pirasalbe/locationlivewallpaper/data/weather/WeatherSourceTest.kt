package com.pirasalbe.locationlivewallpaper.data.weather

import com.pirasalbe.locationlivewallpaper.data.Fix
import com.pirasalbe.locationlivewallpaper.data.WeatherProvider
import org.json.JSONException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WeatherSourceTest {
    private val fix = Fix(48.8566, 2.3522, "Paris", 0)
    private val keys = WeatherKeys(openWeatherMap = "owm-key", google = "google-key")

    @Test
    fun `open-meteo parses current conditions`() {
        val reading =
            OpenMeteoSource.parse(JSONObject("""{"current":{"temperature_2m":12.5,"weather_code":3}}"""))
        assertEquals(12.5, reading.tempC, 0.001)
        assertEquals(Weather.Condition.CLOUD, reading.condition)
    }

    @Test
    fun `openweathermap parses current conditions`() {
        val reading =
            OpenWeatherMapSource.parse(JSONObject("""{"main":{"temp":20.1},"weather":[{"id":800}]}"""))
        assertEquals(20.1, reading.tempC, 0.001)
        assertEquals(Weather.Condition.CLEAR, reading.condition)
    }

    @Test
    fun `google parses current conditions`() {
        val reading =
            GoogleWeatherSource.parse(
                JSONObject("""{"temperature":{"degrees":7},"weatherCondition":{"type":"RAIN"}}"""),
            )
        assertEquals(7.0, reading.tempC, 0.001)
        assertEquals(Weather.Condition.RAIN, reading.condition)
    }

    @Test
    fun `malformed responses throw`() {
        assertThrows(JSONException::class.java) { OpenMeteoSource.parse(JSONObject("{}")) }
        assertThrows(JSONException::class.java) { OpenWeatherMapSource.parse(JSONObject("{}")) }
        assertThrows(JSONException::class.java) { GoogleWeatherSource.parse(JSONObject("{}")) }
    }

    @Test
    fun `urls carry the position and the provider key`() {
        val meteo = OpenMeteoSource.url(fix, keys)
        assertTrue(meteo, meteo.startsWith("https://api.open-meteo.com/"))
        assertTrue(meteo, meteo.contains("latitude=48.8566"))
        assertTrue(meteo, meteo.contains("longitude=2.3522"))

        assertTrue(OpenWeatherMapSource.url(fix, keys).contains("appid=owm-key"))

        val google = GoogleWeatherSource.url(fix, keys)
        assertTrue(google, google.contains("key=google-key"))
        assertTrue(google, google.contains("location.latitude=48.8566"))
    }

    @Test
    fun `key requirements match the provider`() {
        assertTrue(OpenMeteoSource.hasKey(WeatherKeys()))
        assertFalse(OpenWeatherMapSource.hasKey(WeatherKeys()))
        assertTrue(OpenWeatherMapSource.hasKey(WeatherKeys(openWeatherMap = "k")))
        assertFalse(GoogleWeatherSource.hasKey(WeatherKeys()))
        assertTrue(GoogleWeatherSource.hasKey(WeatherKeys(google = "k")))
    }

    @Test
    fun `the stored provider maps to its implementation`() {
        assertSame(OpenMeteoSource, weatherSource(WeatherProvider.OPEN_METEO))
        assertSame(OpenWeatherMapSource, weatherSource(WeatherProvider.OPEN_WEATHER_MAP))
        assertSame(GoogleWeatherSource, weatherSource(WeatherProvider.GOOGLE))
    }
}
