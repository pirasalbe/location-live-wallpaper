package com.pirasalbe.locationlivewallpaper.widget.provider

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.pirasalbe.locationlivewallpaper.data.Fix
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.widget.data.WidgetStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows

/**
 * The widget surface as seen by the refresh hub: due-ness from each binding's
 * own anchor and profile interval, rendering only its due widgets, and
 * profile-settings redraws routed by binding.
 */
@RunWith(RobolectricTestRunner::class)
class WidgetSurfaceTest {
    private lateinit var context: Context
    private lateinit var store: WidgetStore
    private lateinit var secondProfile: Prefs.Profile

    private val realRenderWidget = WidgetSurface.renderWidget
    private val renderedWidgets = mutableListOf<Pair<Int, Fix>>()
    private val testFix = Fix(48.8566, 2.3522, "Test place", 1_700_000_000_000L)
    private val nowMillis = 1_700_000_000_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = WidgetStore(context)
        store.allAppWidgetIds().forEach { appWidgetId -> store.unbind(appWidgetId) }
        secondProfile = Prefs.createProfile(context, "Second")
        renderedWidgets.clear()
        WidgetSurface.renderWidget = { _, appWidgetId, fix -> renderedWidgets.add(appWidgetId to fix) }
        Shadows.shadowOf(context.applicationContext as Application).clearBroadcastIntents()
    }

    @After
    fun tearDown() {
        WidgetSurface.renderWidget = realRenderWidget
    }

    @Test
    fun `nextDueAt is the earliest due time across resolved widgets`() {
        bindWidget(appWidgetId = 11, profileId = "default", refreshMin = 60, anchorMillis = nowMillis)
        bindWidget(appWidgetId = 12, profileId = secondProfile.id, refreshMin = 15, anchorMillis = nowMillis - 5 * 60_000L)
        bindWidget(appWidgetId = 13, profileId = "missing-profile", refreshMin = 15, anchorMillis = 0L)

        assertEquals(
            nowMillis + 10 * 60_000L,
            WidgetSurface.nextDueAt(context),
        )
    }

    @Test
    fun `nextDueAt is null when no resolved widget remains`() {
        bindWidget(appWidgetId = 13, profileId = "missing-profile", refreshMin = 15, anchorMillis = 0L)

        assertEquals(null, WidgetSurface.nextDueAt(context))
    }

    @Test
    fun `onRefreshed renders only the due widgets with the hub fix and moves only their anchors`() {
        bindWidget(appWidgetId = 11, profileId = "default", refreshMin = 60, anchorMillis = nowMillis)
        bindWidget(appWidgetId = 12, profileId = secondProfile.id, refreshMin = 15, anchorMillis = nowMillis - 20 * 60_000L)

        WidgetSurface.onRefreshed(context, testFix, nowMillis)

        assertEquals(listOf(12 to testFix), renderedWidgets)
        assertEquals(nowMillis, store.lastRefreshAtFor(appWidgetId = 12))
        assertEquals(nowMillis, store.lastRefreshAtFor(appWidgetId = 11))
    }

    @Test
    fun `profile settings changes broadcast an update for bound widgets only`() {
        bindWidget(appWidgetId = 11, profileId = "default", refreshMin = 60, anchorMillis = nowMillis)
        bindWidget(appWidgetId = 12, profileId = secondProfile.id, refreshMin = 15, anchorMillis = nowMillis)

        WidgetSurface.onProfileSettingsChanged(context, profileId = secondProfile.id)

        val updateIntents =
            Shadows.shadowOf(context.applicationContext as Application).broadcastIntents
                .filter { broadcastIntent -> broadcastIntent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE }
        assertEquals(1, updateIntents.size)
        assertEquals(
            ComponentName(context, MapWidgetProvider::class.java),
            updateIntents.single().component,
        )
        assertEquals(
            listOf(12),
            updateIntents.single().getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)?.toList(),
        )
        assertTrue(renderedWidgets.isEmpty())
    }

    @Test
    fun `profile settings changes for an unbound profile broadcast nothing`() {
        bindWidget(appWidgetId = 11, profileId = "default", refreshMin = 60, anchorMillis = nowMillis)

        WidgetSurface.onProfileSettingsChanged(context, profileId = secondProfile.id)

        val updateIntents =
            Shadows.shadowOf(context.applicationContext as Application).broadcastIntents
                .filter { broadcastIntent -> broadcastIntent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE }
        assertTrue(updateIntents.isEmpty())
    }

    private fun bindWidget(
        appWidgetId: Int,
        profileId: String,
        refreshMin: Int,
        anchorMillis: Long,
    ) {
        if (Prefs.profiles(context).any { profile -> profile.id == profileId }) {
            val profileSettings = Prefs.loadFor(context, profileId).copy(refreshMin = refreshMin)
            Prefs.saveFor(context, profileId, profileSettings)
        }
        store.bind(appWidgetId = appWidgetId, profileId = profileId)
        store.setLastRefreshAt(appWidgetId = appWidgetId, timeMillis = anchorMillis)
    }
}
