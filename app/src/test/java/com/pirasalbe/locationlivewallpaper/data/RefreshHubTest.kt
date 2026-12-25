package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.Executor

/**
 * The hub partitions surfaces by due time, fetches once for every due surface,
 * and forwards settings/redraw/colors events without knowing the surfaces.
 */
@RunWith(RobolectricTestRunner::class)
class RefreshHubTest {
    private lateinit var context: Context
    private lateinit var wallpaper: FakeSurface
    private lateinit var widgets: FakeSurface
    private lateinit var scheduler: FakeScheduler

    private val realNowMillis = RefreshHub.nowMillis
    private val realFetchFix = RefreshHub.fetchFix
    private val realIoExec = RefreshHub.ioExec
    private val realWeatherRefresher = RefreshHub.weatherRefresher

    private var nowMillis = 1_700_000_000_000L
    private var fetchCount = 0
    private var weatherCalls = 0
    private val testFix = Fix(48.8566, 2.3522, "Test place", 1_700_000_000_000L)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        nowMillis = 1_700_000_000_000L
        fetchCount = 0
        weatherCalls = 0
        wallpaper = FakeSurface(surfaceId = RefreshHub.WALLPAPER_SURFACE_ID)
        widgets = FakeSurface(surfaceId = RefreshHub.WIDGET_SURFACE_ID)
        scheduler = FakeScheduler()
        RefreshHub.register(wallpaper)
        RefreshHub.register(widgets)
        RefreshHub.registerScheduler(scheduler)

        RefreshHub.nowMillis = { nowMillis }
        RefreshHub.fetchFix = { _ ->
            fetchCount++
            testFix
        }
        RefreshHub.ioExec = Executor { work -> work.run() }
        RefreshHub.weatherRefresher = { _, _ -> weatherCalls++ }
    }

    @After
    fun tearDown() {
        RefreshHub.unregister(wallpaper)
        RefreshHub.unregister(widgets)
        RefreshHub.unregisterScheduler(context, scheduler)
        RefreshHub.nowMillis = realNowMillis
        RefreshHub.fetchFix = realFetchFix
        RefreshHub.ioExec = realIoExec
        RefreshHub.weatherRefresher = realWeatherRefresher
    }

    @Test
    fun `only the due surface is refreshed from the single fetch`() {
        wallpaper.dueAt = nowMillis - 1_000L
        wallpaper.onRefreshedHook = { wallpaper.dueAt = nowMillis + 60 * 60_000L }
        widgets.dueAt = nowMillis + 60_000L

        val result = RefreshHub.tickBlocking(context)

        assertEquals(1, fetchCount)
        assertEquals(1, weatherCalls)
        assertEquals(listOf(testFix), wallpaper.refreshedFixes)
        assertTrue(widgets.refreshedFixes.isEmpty())
        assertEquals(setOf(RefreshHub.WALLPAPER_SURFACE_ID), result.refreshedSurfaceIds)
        assertEquals(nowMillis + 60_000L, result.nextWakeAt)
        assertEquals(nowMillis + 60_000L, scheduler.armedWakeAts.last())
    }

    @Test
    fun `two due surfaces share one fetch`() {
        wallpaper.dueAt = nowMillis - 1_000L
        widgets.dueAt = nowMillis - 2_000L

        RefreshHub.tick(context)

        assertEquals(1, fetchCount)
        assertEquals(listOf(testFix), wallpaper.refreshedFixes)
        assertEquals(listOf(testFix), widgets.refreshedFixes)
        assertEquals(listOf(nowMillis), wallpaper.refreshedAts)
        assertEquals(listOf(nowMillis), widgets.refreshedAts)
    }

    @Test
    fun `forcing a surface refreshes it without refreshing the others early`() {
        wallpaper.dueAt = nowMillis + 3_600_000L
        widgets.dueAt = nowMillis + 60_000L

        val result = RefreshHub.tickBlocking(context, forceSurfaceIds = setOf(RefreshHub.WALLPAPER_SURFACE_ID))

        assertEquals(1, fetchCount)
        assertEquals(listOf(testFix), wallpaper.refreshedFixes)
        assertTrue(widgets.refreshedFixes.isEmpty())
        assertEquals(setOf(RefreshHub.WALLPAPER_SURFACE_ID), result.refreshedSurfaceIds)
    }

    @Test
    fun `nothing due means no fetch and the earliest due time is armed`() {
        wallpaper.dueAt = nowMillis + 3_600_000L
        widgets.dueAt = nowMillis + 600_000L

        val result = RefreshHub.tickBlocking(context)

        assertEquals(0, fetchCount)
        assertEquals(0, weatherCalls)
        assertTrue(result.refreshedSurfaceIds.isEmpty())
        assertEquals(nowMillis + 600_000L, result.nextWakeAt)
        assertEquals(nowMillis + 600_000L, scheduler.armedWakeAts.last())
    }

    @Test
    fun `no surfaces means no fetch and no wake-up`() {
        RefreshHub.unregister(wallpaper)
        RefreshHub.unregister(widgets)

        val result = RefreshHub.tickBlocking(context)

        assertEquals(0, fetchCount)
        assertEquals(0, weatherCalls)
        assertEquals(null, result.nextWakeAt)
        assertEquals(null, scheduler.armedWakeAts.last())
    }

    @Test
    fun `profile settings changes reach every surface and re-arm the schedulers`() {
        wallpaper.dueAt = nowMillis + 3_600_000L
        widgets.dueAt = nowMillis + 600_000L

        RefreshHub.profileSettingsChanged(context, profileId = "some-profile")

        assertEquals(listOf("some-profile"), wallpaper.settingsChanges)
        assertEquals(listOf("some-profile"), widgets.settingsChanges)
        assertEquals(nowMillis + 600_000L, scheduler.armedWakeAts.last())
    }

    @Test
    fun `redraw and colors events reach every surface`() {
        RefreshHub.redraw(context)
        RefreshHub.colorsChanged(context)

        assertEquals(1, wallpaper.redraws)
        assertEquals(1, widgets.redraws)
        assertEquals(1, wallpaper.colorsChanges)
        assertEquals(1, widgets.colorsChanges)
    }

    private class FakeSurface(
        override val surfaceId: String,
    ) : RefreshSurface {
        var dueAt: Long? = null
        var onRefreshedHook: (() -> Unit)? = null
        val refreshedFixes = mutableListOf<Fix>()
        val refreshedAts = mutableListOf<Long>()
        val settingsChanges = mutableListOf<String?>()
        var redraws = 0
        var colorsChanges = 0

        override fun nextDueAt(context: Context): Long? = dueAt

        override fun onRefreshed(
            context: Context,
            fix: Fix,
            refreshAtMillis: Long,
        ) {
            refreshedFixes.add(fix)
            refreshedAts.add(refreshAtMillis)
            onRefreshedHook?.invoke()
        }

        override fun onProfileSettingsChanged(
            context: Context,
            profileId: String?,
        ) {
            settingsChanges.add(profileId)
        }

        override fun onRedraw(context: Context) {
            redraws++
        }

        override fun onColorsChanged(context: Context) {
            colorsChanges++
        }
    }

    private class FakeScheduler : RefreshScheduler {
        val armedWakeAts = mutableListOf<Long?>()

        override fun arm(
            context: Context,
            wakeAtMillis: Long?,
        ) {
            armedWakeAts.add(wakeAtMillis)
        }
    }
}
