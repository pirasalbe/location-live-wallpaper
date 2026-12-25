package com.pirasalbe.locationlivewallpaper.widget.provider

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.pirasalbe.locationlivewallpaper.data.Fix
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.widget.data.WidgetStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.Executor

/**
 * The shared refresh runner: one fetch serves every surface that is due, and
 * only those surfaces move. Clock, fetch, widget rendering, wallpaper rendering
 * and wake-up arming are seams, so due-ness is exact and no network happens.
 */
@RunWith(RobolectricTestRunner::class)
class WidgetRefreshRunnerTest {
    private lateinit var context: Context
    private lateinit var store: WidgetStore
    private lateinit var secondProfile: Prefs.Profile

    private val realNowMillis = WidgetRefresh.nowMillis
    private val realFetchFix = WidgetRefresh.fetchFix
    private val realIoExec = WidgetRefresh.ioExec
    private val realRenderWidget = WidgetRefresh.renderWidget
    private val realWeatherRefresher = WidgetRefresh.weatherRefresher
    private val realArmWakeUp = WidgetRefresh.armWakeUp

    private var nowMillis = 1_700_000_000_000L
    private var fetchCount = 0
    private val renderedWidgetIds = mutableListOf<Int>()
    private val wallpaperRenders = mutableListOf<Pair<Fix, Long>>()
    private val weatherAllowWithoutWallpaper = mutableListOf<Boolean>()
    private val armedWakeAts = mutableListOf<Long?>()
    private val testFix = Fix(48.8566, 2.3522, "Test place", 1_700_000_000_000L)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = WidgetStore(context)
        store.allAppWidgetIds().forEach { appWidgetId -> store.unbind(appWidgetId) }
        secondProfile = Prefs.createProfile(context, "Second")
        nowMillis = 1_700_000_000_000L
        fetchCount = 0
        renderedWidgetIds.clear()
        wallpaperRenders.clear()
        weatherAllowWithoutWallpaper.clear()
        armedWakeAts.clear()

        WidgetRefresh.nowMillis = { nowMillis }
        WidgetRefresh.fetchFix = { _ ->
            fetchCount++
            testFix
        }
        WidgetRefresh.ioExec = Executor { work -> work.run() }
        WidgetRefresh.renderWidget = { _, appWidgetId -> renderedWidgetIds.add(appWidgetId) }
        WidgetRefresh.weatherRefresher = { _, _, allowWithoutWallpaper ->
            weatherAllowWithoutWallpaper.add(allowWithoutWallpaper)
        }
        WidgetRefresh.armWakeUp = { _, wakeAtMillis -> armedWakeAts.add(wakeAtMillis) }
    }

    @After
    fun tearDown() {
        WidgetRefresh.nowMillis = realNowMillis
        WidgetRefresh.fetchFix = realFetchFix
        WidgetRefresh.ioExec = realIoExec
        WidgetRefresh.renderWidget = realRenderWidget
        WidgetRefresh.weatherRefresher = realWeatherRefresher
        WidgetRefresh.armWakeUp = realArmWakeUp
    }

    @Test
    fun `a due widget refresh fetches once and updates only the due widgets`() {
        bindWidget(appWidgetId = 11, profileId = "default", refreshMin = 60, anchorMillis = nowMillis)
        bindWidget(appWidgetId = 12, profileId = secondProfile.id, refreshMin = 15, anchorMillis = nowMillis - 20 * 60_000L)
        Prefs.setLastRefreshAt(context, nowMillis - 10 * 60_000L)

        val plan =
            WidgetRefresh.runDueRefreshBlocking(
                context = context,
                includeWallpaper = true,
                renderWallpaperWithFix = { fix, refreshAt -> wallpaperRenders.add(fix to refreshAt) },
            )

        assertEquals(1, fetchCount)
        assertEquals(listOf(12), renderedWidgetIds)
        assertTrue(wallpaperRenders.isEmpty())
        assertFalse(plan.wallpaperDue)
        assertEquals(listOf(12), plan.dueWidgetIds)
        assertEquals(nowMillis, store.lastRefreshAtFor(appWidgetId = 12))
        assertEquals(nowMillis, store.lastRefreshAtFor(appWidgetId = 11))
        assertEquals(nowMillis - 10 * 60_000L, Prefs.lastRefreshAt(context))
    }

    @Test
    fun `widgets refresh without a wallpaper surface on their own cadence`() {
        bindWidget(appWidgetId = 12, profileId = secondProfile.id, refreshMin = 15, anchorMillis = nowMillis - 20 * 60_000L)
        Prefs.setLastRefreshAt(context, nowMillis - 10 * 60_000L)

        WidgetRefresh.runDueRefreshBlocking(context = context, includeWallpaper = false)

        assertEquals(1, fetchCount)
        assertEquals(listOf(12), renderedWidgetIds)
        assertEquals(listOf(true), weatherAllowWithoutWallpaper)
        assertFalse(Prefs.load(context).refreshWithoutWallpaper)
        assertEquals(nowMillis - 10 * 60_000L, Prefs.lastRefreshAt(context))
    }

    @Test
    fun `when the wallpaper and a widget are both due they share one fetch`() {
        bindWidget(appWidgetId = 11, profileId = "default", refreshMin = 60, anchorMillis = nowMillis)
        bindWidget(appWidgetId = 12, profileId = secondProfile.id, refreshMin = 15, anchorMillis = nowMillis - 20 * 60_000L)
        Prefs.setLastRefreshAt(context, nowMillis - 61 * 60_000L)

        WidgetRefresh.runDueRefresh(
            context = context,
            includeWallpaper = true,
            renderWallpaperWithFix = { fix, refreshAt -> wallpaperRenders.add(fix to refreshAt) },
        )

        assertEquals(1, fetchCount)
        assertEquals(listOf(testFix to nowMillis), wallpaperRenders)
        assertEquals(listOf(12), renderedWidgetIds)
        assertEquals(nowMillis, Prefs.lastRefreshAt(context))
        assertEquals(nowMillis, store.lastRefreshAtFor(appWidgetId = 12))
        assertEquals(nowMillis, store.lastRefreshAtFor(appWidgetId = 11))
    }

    @Test
    fun `when only the wallpaper is due no widget is refreshed early`() {
        bindWidget(appWidgetId = 11, profileId = "default", refreshMin = 60, anchorMillis = nowMillis)
        bindWidget(appWidgetId = 12, profileId = secondProfile.id, refreshMin = 15, anchorMillis = nowMillis)
        Prefs.setLastRefreshAt(context, nowMillis - 61 * 60_000L)

        WidgetRefresh.runDueRefreshBlocking(
            context = context,
            includeWallpaper = true,
            renderWallpaperWithFix = { fix, refreshAt -> wallpaperRenders.add(fix to refreshAt) },
        )

        assertEquals(1, fetchCount)
        assertEquals(listOf(testFix to nowMillis), wallpaperRenders)
        assertTrue(renderedWidgetIds.isEmpty())
        assertEquals(nowMillis, store.lastRefreshAtFor(appWidgetId = 11))
        assertEquals(nowMillis, store.lastRefreshAtFor(appWidgetId = 12))
    }

    @Test
    fun `when nothing is due nothing is fetched and the next wake-up is the earliest due time`() {
        bindWidget(appWidgetId = 11, profileId = "default", refreshMin = 60, anchorMillis = nowMillis)
        bindWidget(appWidgetId = 12, profileId = secondProfile.id, refreshMin = 15, anchorMillis = nowMillis - 5 * 60_000L)

        val plan = WidgetRefresh.runDueRefreshBlocking(context = context, includeWallpaper = false)

        assertEquals(0, fetchCount)
        assertTrue(renderedWidgetIds.isEmpty())
        assertEquals(nowMillis + 10 * 60_000L, plan.nextWakeAt)
        assertEquals(nowMillis + 10 * 60_000L, armedWakeAts.last())
    }

    @Test
    fun `removing the last widget stops widget-driven fetches and wake-ups`() {
        bindWidget(appWidgetId = 12, profileId = secondProfile.id, refreshMin = 15, anchorMillis = nowMillis - 20 * 60_000L)
        store.unbind(appWidgetId = 12)

        WidgetRefresh.runDueRefreshBlocking(context = context, includeWallpaper = false)

        assertEquals(0, fetchCount)
        assertTrue(renderedWidgetIds.isEmpty())
        assertNull(armedWakeAts.last())
    }

    @Test
    fun `due widgets follow their bound profile interval, not the active profile`() {
        bindWidget(appWidgetId = 11, profileId = "default", refreshMin = 60, anchorMillis = nowMillis - 20 * 60_000L)
        bindWidget(appWidgetId = 12, profileId = secondProfile.id, refreshMin = 15, anchorMillis = nowMillis - 20 * 60_000L)
        Prefs.setLastRefreshAt(context, nowMillis)
        Prefs.setActiveProfile(context, secondProfile.id)

        val plan =
            WidgetRefresh.planDueSurfaces(
                context = context,
                nowMillis = nowMillis,
                includeWallpaper = true,
            )

        assertEquals(listOf(12), plan.dueWidgetIds)
        assertFalse(plan.wallpaperDue)
    }

    @Test
    fun `a forced wallpaper refresh does not force widgets early`() {
        bindWidget(appWidgetId = 12, profileId = secondProfile.id, refreshMin = 15, anchorMillis = nowMillis)
        Prefs.setLastRefreshAt(context, nowMillis)

        val plan =
            WidgetRefresh.runDueRefreshBlocking(
                context = context,
                includeWallpaper = true,
                forceWallpaper = true,
                renderWallpaperWithFix = { fix, refreshAt -> wallpaperRenders.add(fix to refreshAt) },
            )

        assertEquals(1, fetchCount)
        assertEquals(listOf(testFix to nowMillis), wallpaperRenders)
        assertTrue(renderedWidgetIds.isEmpty())
        assertTrue(plan.wallpaperDue)
        assertEquals(nowMillis, store.lastRefreshAtFor(appWidgetId = 12))
    }

    private fun bindWidget(
        appWidgetId: Int,
        profileId: String,
        refreshMin: Int,
        anchorMillis: Long,
    ) {
        val profileSettings = Prefs.loadFor(context, profileId).copy(refreshMin = refreshMin)
        Prefs.saveFor(context, profileId, profileSettings)
        store.bind(appWidgetId = appWidgetId, profileId = profileId)
        store.setLastRefreshAt(appWidgetId = appWidgetId, timeMillis = anchorMillis)
    }
}
