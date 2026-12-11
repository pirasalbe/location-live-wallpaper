package com.pirasalbe.locationlivewallpaper.data.weather

import com.pirasalbe.locationlivewallpaper.data.Fix
import com.pirasalbe.locationlivewallpaper.data.MapStyle
import com.pirasalbe.locationlivewallpaper.data.MapTheme
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.data.Settings
import com.pirasalbe.locationlivewallpaper.data.StyleSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    private val now = 1_700_000_000_000L
    private val fix = Fix(48.8566, 2.3522, "Paris", 0)

    private fun cached(
        ageMs: Long,
        lat: Double = fix.lat,
        lon: Double = fix.lon,
    ) = Weather.Data(20.0, Weather.Condition.CLEAR, now - ageMs, lat, lon)

    @Test
    fun `a recent reading at the same place is fresh`() {
        assertTrue(Weather.isFresh(settings(60, 0), cached(30 * 60_000L), fix, now, batterySaver = false))
        assertFalse(Weather.isFresh(settings(60, 0), cached(61 * 60_000L), fix, now, batterySaver = false))
    }

    @Test
    fun `no reading is never fresh`() {
        assertFalse(Weather.isFresh(settings(60, 0), null, fix, now, batterySaver = false))
    }

    @Test
    fun `a reading from another place is not fresh`() {
        val moved = cached(60_000L, lat = 10.0)
        assertFalse(Weather.isFresh(settings(60, 0), moved, fix, now, batterySaver = false))
    }

    @Test
    fun `battery saver keeps a reading fresh for longer`() {
        val old = cached(90 * 60_000L)
        assertFalse(Weather.isFresh(settings(60, 0), old, fix, now, batterySaver = false))
        assertTrue(Weather.isFresh(settings(60, 0), old, fix, now, batterySaver = true))
    }
}
