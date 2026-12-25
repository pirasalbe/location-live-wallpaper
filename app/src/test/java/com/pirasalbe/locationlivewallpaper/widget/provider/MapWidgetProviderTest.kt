package com.pirasalbe.locationlivewallpaper.widget.provider

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.pirasalbe.locationlivewallpaper.R
import com.pirasalbe.locationlivewallpaper.data.Loc
import com.pirasalbe.locationlivewallpaper.data.Net
import com.pirasalbe.locationlivewallpaper.data.RefreshHub
import com.pirasalbe.locationlivewallpaper.data.RefreshScheduler
import com.pirasalbe.locationlivewallpaper.widget.data.WidgetStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowAppWidgetManager
import java.util.concurrent.Executor

/**
 * The provider renders off the main thread in production; here the executor seam
 * runs inline so updates are visible immediately, and Net.download is disabled so
 * no tile or texture traffic happens.
 */
@RunWith(RobolectricTestRunner::class)
class MapWidgetProviderTest {
    private lateinit var context: Context
    private lateinit var manager: AppWidgetManager
    private lateinit var shadowManager: ShadowAppWidgetManager
    private lateinit var provider: MapWidgetProvider
    private lateinit var store: WidgetStore
    private var previousDownload: (String, java.io.File) -> Boolean = Net.download

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        manager = AppWidgetManager.getInstance(context)
        shadowManager = Shadows.shadowOf(manager)
        shadowManager.setAlwaysRecreateViewsDuringUpdate(true)
        provider =
            MapWidgetProvider().apply {
                ioExec = Executor { work -> work.run() }
            }
        store = WidgetStore(context)
        store.allAppWidgetIds().forEach { appWidgetId -> store.unbind(appWidgetId) }
        previousDownload = Net.download
        Net.download = { _, _ -> false }
    }

    @After
    fun tearDown() {
        Net.download = previousDownload
        RefreshHub.unregister(WidgetSurface)
        RefreshHub.unregisterScheduler(context, WorkManagerRefreshScheduler)
    }

    @Test
    fun `onUpdate builds a map view for every bound widget`() {
        bindWidget(appWidgetId = 11, profileId = "default")
        bindWidget(appWidgetId = 12, profileId = "default")
        setWidgetOptions(appWidgetId = 11)
        setWidgetOptions(appWidgetId = 12)

        provider.onUpdate(context, manager, intArrayOf(11, 12))

        assertNotNull(renderedBitmap(appWidgetId = 11))
        assertNotNull(renderedBitmap(appWidgetId = 12))
        assertEquals(
            Loc.sample().name,
            widgetImageView(appWidgetId = 11).contentDescription,
        )
    }

    @Test
    fun `onAppWidgetOptionsChanged re-renders at the new size`() {
        bindWidget(appWidgetId = 11, profileId = "default")
        setWidgetOptions(
            appWidgetId = 11,
            minimumWidthDp = 110,
            maximumWidthDp = 110,
            minimumHeightDp = 110,
            maximumHeightDp = 110,
        )
        provider.onUpdate(context, manager, intArrayOf(11))
        val smallBitmap = renderedBitmap(appWidgetId = 11)

        val largeOptions = widgetOptionsBundle(180, 360, 110, 220)
        manager.updateAppWidgetOptions(11, largeOptions)
        provider.onAppWidgetOptionsChanged(context, manager, 11, largeOptions)

        val largeBitmap = renderedBitmap(appWidgetId = 11)
        assertTrue(largeBitmap.width > smallBitmap.width)
        assertTrue(largeBitmap.height > smallBitmap.height)
    }

    @Test
    fun `onAppWidgetOptionsChanged does not move the widget refresh anchor`() {
        bindWidget(appWidgetId = 11, profileId = "default")
        setWidgetOptions(appWidgetId = 11)
        store.setLastRefreshAt(appWidgetId = 11, timeMillis = 123_456L)

        provider.onAppWidgetOptionsChanged(
            context,
            manager,
            11,
            widgetOptionsBundle(200, 400, 120, 240),
        )

        assertEquals(123_456L, store.lastRefreshAtFor(appWidgetId = 11))
    }

    @Test
    fun `a widget bound to a deleted profile shows the placeholder and keeps its binding`() {
        bindWidget(appWidgetId = 11, profileId = "missing-profile")
        setWidgetOptions(appWidgetId = 11)

        provider.onUpdate(context, manager, intArrayOf(11))

        val widgetView: View = shadowManager.getViewFor(11)
        val placeholderText =
            widgetView.findViewById<TextView>(R.id.widget_placeholder_text)
        assertEquals(
            context.getString(R.string.widget_profile_deleted),
            placeholderText.text.toString(),
        )
        assertNull(widgetView.findViewById<ImageView>(R.id.widget_map_image))
        assertEquals("missing-profile", store.profileIdFor(appWidgetId = 11))
    }

    @Test
    fun `a widget with no binding shows the placeholder`() {
        shadowManager.bindAppWidgetId(
            11,
            ComponentName(context, MapWidgetProvider::class.java),
        )
        setWidgetOptions(appWidgetId = 11)

        provider.onUpdate(context, manager, intArrayOf(11))

        val widgetView: View = shadowManager.getViewFor(11)
        val placeholderText =
            widgetView.findViewById<TextView>(R.id.widget_placeholder_text)
        assertEquals(
            context.getString(R.string.widget_profile_deleted),
            placeholderText.text.toString(),
        )
        assertNull(store.profileIdFor(appWidgetId = 11))
    }

    @Test
    fun `onDeleted removes only the deleted widget bindings`() {
        bindWidget(appWidgetId = 11, profileId = "default")
        bindWidget(appWidgetId = 12, profileId = "default")

        provider.onDeleted(context, intArrayOf(11))

        assertNull(store.profileIdFor(appWidgetId = 11))
        assertEquals("default", store.profileIdFor(appWidgetId = 12))
    }

    @Test
    fun `onEnabled registers the widget surface and arms schedulers`() {
        val scheduler = RecordingScheduler()
        RefreshHub.registerScheduler(scheduler)
        try {
            store.bind(appWidgetId = 11, profileId = "default")

            provider.onEnabled(context)

            assertTrue(scheduler.armedWakeAts.last() != null)
            assertTrue(RefreshHub.nextWakeAt(context) != null)
        } finally {
            provider.onDisabled(context)
            RefreshHub.unregisterScheduler(context, scheduler)
        }
    }

    @Test
    fun `onDisabled unregisters the widget surface and disarms schedulers`() {
        val scheduler = RecordingScheduler()
        RefreshHub.registerScheduler(scheduler)
        try {
            store.bind(appWidgetId = 11, profileId = "default")
            provider.onEnabled(context)

            provider.onDisabled(context)

            assertEquals(null, scheduler.armedWakeAts.last())
            assertEquals(null, RefreshHub.nextWakeAt(context))
        } finally {
            RefreshHub.unregisterScheduler(context, scheduler)
        }
    }

    private fun bindWidget(
        appWidgetId: Int,
        profileId: String,
    ) {
        shadowManager.bindAppWidgetId(
            appWidgetId,
            ComponentName(context, MapWidgetProvider::class.java),
        )
        store.bind(appWidgetId = appWidgetId, profileId = profileId)
    }

    private fun setWidgetOptions(
        appWidgetId: Int,
        minimumWidthDp: Int = 180,
        maximumWidthDp: Int = 360,
        minimumHeightDp: Int = 110,
        maximumHeightDp: Int = 220,
    ) {
        manager.updateAppWidgetOptions(
            appWidgetId,
            widgetOptionsBundle(minimumWidthDp, maximumWidthDp, minimumHeightDp, maximumHeightDp),
        )
    }

    private fun widgetOptionsBundle(
        minimumWidthDp: Int,
        maximumWidthDp: Int,
        minimumHeightDp: Int,
        maximumHeightDp: Int,
    ): Bundle =
        Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, minimumWidthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, maximumWidthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, minimumHeightDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, maximumHeightDp)
        }

    private fun widgetImageView(appWidgetId: Int): ImageView {
        return shadowManager.getViewFor(appWidgetId).findViewById(R.id.widget_map_image)
    }

    private fun renderedBitmap(appWidgetId: Int): Bitmap {
        val imageView = widgetImageView(appWidgetId)
        return (imageView.drawable as BitmapDrawable).bitmap
    }
}

private class RecordingScheduler : RefreshScheduler {
    val armedWakeAts = mutableListOf<Long?>()

    override fun arm(
        context: Context,
        wakeAtMillis: Long?,
    ) {
        armedWakeAts.add(wakeAtMillis)
    }
}
