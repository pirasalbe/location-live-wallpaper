package com.pirasalbe.locationlivewallpaper.data.weather

import com.pirasalbe.locationlivewallpaper.data.Fix
import com.pirasalbe.locationlivewallpaper.data.WeatherProvider
import com.pirasalbe.locationlivewallpaper.data.weather.Weather.Condition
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

    @Test
    fun `open-meteo maps every WMO family`() {
        val cases =
            mapOf(
                0 to Condition.CLEAR, 1 to Condition.PARTLY, 3 to Condition.CLOUD, 45 to Condition.FOG,
                51 to Condition.RAIN, 61 to Condition.RAIN, 71 to Condition.SNOW, 80 to Condition.RAIN,
                85 to Condition.SNOW, 95 to Condition.THUNDER, 100 to Condition.CLOUD,
            )
        for ((code, expected) in cases) {
            val reading =
                OpenMeteoSource.parse(
                    JSONObject("""{"current":{"temperature_2m":1,"weather_code":$code}}"""),
                )
            assertEquals("code $code", expected, reading.condition)
        }
    }

    @Test
    fun `openweathermap maps every condition family`() {
        val cases =
            mapOf(
                200 to Condition.THUNDER, 300 to Condition.RAIN, 500 to Condition.RAIN,
                600 to Condition.SNOW, 700 to Condition.FOG, 800 to Condition.CLEAR,
                801 to Condition.PARTLY, 803 to Condition.CLOUD, 999 to Condition.CLOUD,
            )
        for ((id, expected) in cases) {
            val reading =
                OpenWeatherMapSource.parse(
                    JSONObject("""{"main":{"temp":1},"weather":[{"id":$id}]}"""),
                )
            assertEquals("id $id", expected, reading.condition)
        }
    }

    @Test
    fun `google maps every condition family`() {
        val cases =
            mapOf(
                "THUNDERSTORM" to Condition.THUNDER,
                "SNOW" to Condition.SNOW,
                "RAIN" to Condition.RAIN,
                "FOG" to Condition.FOG,
                "PARTLY_CLOUDY" to Condition.PARTLY,
                "CLOUDY" to Condition.CLOUD,
                "CLEAR" to Condition.CLEAR,
                "SOMETHING_NEW" to Condition.CLOUD,
            )
        for ((type, expected) in cases) {
            val reading =
                GoogleWeatherSource.parse(
                    JSONObject("""{"temperature":{"degrees":1},"weatherCondition":{"type":"$type"}}"""),
                )
            assertEquals(type, expected, reading.condition)
        }
    }
}
