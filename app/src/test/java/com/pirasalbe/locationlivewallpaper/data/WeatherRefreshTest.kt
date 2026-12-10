package com.pirasalbe.locationlivewallpaper.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** Weather follows the location interval by default; Battery Saver caps the result at 4 h. */
class WeatherRefreshTest {
    private fun settings(
        refreshMin: Int,
        weatherMin: Int,
    ) = Settings(
        earth = false,
        style = MapStyle.VOYAGER,
        styleSelection = StyleSelection.MANUAL,
        lightStyle = MapStyle.LIGHT,
        darkStyle = MapStyle.DARK,
        mapTheme = MapTheme.AUTO,
        zoom = 1.6f,
        tilt = 15f,
        spin = 0f,
        clouds = true,
        refreshMin = refreshMin,
        weatherRefreshMin = weatherMin,
    )

    @Test
    fun `follows the wallpaper interval by default`() {
        assertEquals(60, Weather.refreshMinutes(settings(60, 0), batterySaver = false))
    }

    @Test
    fun `uses its own rate when set`() {
        assertEquals(30, Weather.refreshMinutes(settings(60, 30), batterySaver = false))
    }

    @Test
    fun `battery saver caps a frequent separate rate`() {
        assertEquals(
            Prefs.BATTERY_SAVER_REFRESH_MIN,
            Weather.refreshMinutes(settings(60, 15), batterySaver = true),
        )
    }

    @Test
    fun `battery saver caps the followed interval`() {
        assertEquals(
            Prefs.BATTERY_SAVER_REFRESH_MIN,
            Weather.refreshMinutes(settings(60, 0), batterySaver = true),
        )
    }

    @Test
    fun `battery saver keeps a longer rate`() {
        assertEquals(360, Weather.refreshMinutes(settings(60, 360), batterySaver = true))
    }
}
