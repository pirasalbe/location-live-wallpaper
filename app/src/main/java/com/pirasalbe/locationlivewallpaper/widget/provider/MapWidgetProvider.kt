package com.pirasalbe.locationlivewallpaper.widget.provider

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import com.pirasalbe.locationlivewallpaper.data.AppLog
import com.pirasalbe.locationlivewallpaper.data.RefreshHub
import com.pirasalbe.locationlivewallpaper.widget.data.WidgetStore
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * Home- and lock-screen widgets, one per bound profile. Rendering touches
 * tiles, textures and photo decoding, so [onUpdate] and resize work runs on
 * [ioExec] and only the finished RemoteViews reaches the widget manager.
 */
class MapWidgetProvider : AppWidgetProvider() {
    /** Background rendering work; tests swap in a direct executor. */
    internal var ioExec: Executor = Executors.newSingleThreadExecutor()

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { appWidgetId -> updateWidget(context, appWidgetManager, appWidgetId) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        updateWidget(context, appWidgetManager, appWidgetId)
    }

    override fun onDeleted(
        context: Context,
        appWidgetIds: IntArray,
    ) {
        val store = WidgetStore(context)
        appWidgetIds.forEach { appWidgetId -> store.unbind(appWidgetId) }
    }

    override fun onEnabled(context: Context) {
        RefreshHub.register(WidgetSurface)
        RefreshHub.registerScheduler(WorkManagerRefreshScheduler)
        RefreshHub.schedule(context)
    }

    override fun onDisabled(context: Context) {
        RefreshHub.unregister(WidgetSurface)
        RefreshHub.unregisterScheduler(context, WorkManagerRefreshScheduler)
        RefreshHub.schedule(context)
    }

    private fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
    ) {
        ioExec.execute {
            runCatching {
                appWidgetManager.updateAppWidget(
                    appWidgetId,
                    WidgetRenderer.remoteViewsFor(context, appWidgetId),
                )
            }.onFailure { error ->
                AppLog.w("Widget", "Update for widget $appWidgetId failed", error)
            }
        }
    }
}
