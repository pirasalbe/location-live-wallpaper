package com.pirasalbe.locationlivewallpaper.data.weather

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.pirasalbe.locationlivewallpaper.data.Fix
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.data.WeatherProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.Executor

/**
 * The refresh guards of [Weather], tested through the injected fetcher/clock/executor instead of
 * mocking HTTP.
 */
@RunWith(RobolectricTestRunner::class)
class WeatherMaybeRefreshTest {
    private lateinit var context: Context
    private val fix = Fix(48.8566, 2.3522, "Paris", 0)
    private val realExecutor = Weather.executor
    private val realClock = Weather.clock

    private var now = 1_700_000_000_000L
    private var fetches = 0
    private var result: Weather.Data? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Prefs.store(context).edit().clear().commit()
        now = 1_700_000_000_000L
        fetches = 0
        Weather.lastFailure = 0L
        result = Weather.Data(21.0, Weather.Condition.CLEAR, now, fix.lat, fix.lon)
        Weather.executor = Executor { it.run() }
        Weather.clock = { now }
        Weather.fetcher = { _, _, _ ->
            fetches++
            result
        }
        // Weather on, lock-screen override on (no wallpaper in tests), Open-Meteo needs no key.
        Prefs.save(context, Prefs.load(context).copy(weatherEnabled = true))
        Prefs.saveGlobals(context, Prefs.load(context).copy(refreshWithoutWallpaper = true))
    }

    @After
    fun tearDown() {
        Weather.executor = realExecutor
        Weather.clock = realClock
        Weather.fetcher = null
    }

    private fun cacheReading(ageMs: Long) {
        Prefs.store(context).edit()
            .putFloat("weatherTemp", 19f)
            .putInt("weatherCondition", 0)
            .putLong("weatherTime", now - ageMs)
            .putFloat("weatherLat", fix.lat.toFloat())
            .putFloat("weatherLon", fix.lon.toFloat())
            .apply()
    }

    @Test
    fun `a fresh reading is not fetched again`() {
        cacheReading(5 * 60_000L)
        Weather.maybeRefresh(context, fix)
        assertEquals(0, fetches)
    }

    @Test
    fun `a stale reading is fetched and stored`() {
        cacheReading(2 * 60 * 60_000L)
        Weather.maybeRefresh(context, fix)
        assertEquals(1, fetches)
        assertEquals(21f, Prefs.store(context).getFloat("weatherTemp", 0f), 0.001f)
        assertEquals(now, Prefs.store(context).getLong("weatherTime", -1L))
    }

    @Test
    fun `a forced refresh ignores a fresh reading`() {
        cacheReading(5 * 60_000L)
        Weather.maybeRefresh(context, fix, force = true)
        assertEquals(1, fetches)
    }

    @Test
    fun `a failure backs off for a minute`() {
        result = null
        cacheReading(2 * 60 * 60_000L)
        Weather.maybeRefresh(context, fix)
        assertEquals(1, fetches)
        Weather.maybeRefresh(context, fix)
        assertEquals("retried before the backoff elapsed", 1, fetches)
        now += 61_000L
        Weather.maybeRefresh(context, fix)
        assertEquals(2, fetches)
    }

    @Test
    fun `a missing key skips the fetch`() {
        Prefs.save(
            context,
            Prefs.load(context).copy(
                weatherProvider = WeatherProvider.OPEN_WEATHER_MAP,
                openWeatherKey = "",
            ),
        )
        cacheReading(2 * 60 * 60_000L)
        Weather.maybeRefresh(context, fix)
        assertEquals(0, fetches)
    }

    @Test
    fun `no wallpaper means no refresh unless the override is on`() {
        Prefs.saveGlobals(context, Prefs.load(context).copy(refreshWithoutWallpaper = false))
        cacheReading(2 * 60 * 60_000L)
        Weather.maybeRefresh(context, fix)
        assertEquals(0, fetches)

        Prefs.saveGlobals(context, Prefs.load(context).copy(refreshWithoutWallpaper = true))
        Weather.maybeRefresh(context, fix)
        assertEquals(1, fetches)
    }

    @Test
    fun `an external surface allows a refresh while the override stays off`() {
        Prefs.saveGlobals(context, Prefs.load(context).copy(refreshWithoutWallpaper = false))
        cacheReading(2 * 60 * 60_000L)

        Weather.maybeRefresh(context, fix, allowWithoutWallpaper = true)

        assertEquals(1, fetches)
        assertFalse(Prefs.load(context).refreshWithoutWallpaper)
    }

    @Test
    fun `a fetch already running is not started twice`() {
        cacheReading(2 * 60 * 60_000L)
        Weather.fetcher = { _, _, _ ->
            fetches++
            // Re-entrant call while the first fetch is in flight: the running guard must win.
            Weather.maybeRefresh(context, fix)
            result
        }
        Weather.maybeRefresh(context, fix)
        assertEquals(1, fetches)
    }
}
