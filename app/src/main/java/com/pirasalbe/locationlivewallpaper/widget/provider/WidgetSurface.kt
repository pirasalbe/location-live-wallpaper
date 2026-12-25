package com.pirasalbe.locationlivewallpaper.widget.provider

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import com.pirasalbe.locationlivewallpaper.data.AppLog
import com.pirasalbe.locationlivewallpaper.data.Fix
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.data.RefreshSchedule
import com.pirasalbe.locationlivewallpaper.data.RefreshSurface
import com.pirasalbe.locationlivewallpaper.data.RefreshSurfaceId
import com.pirasalbe.locationlivewallpaper.widget.data.WidgetStore

/**
 * All widgets seen by the hub as one surface. Due-ness is per widget (own
 * anchor + bound profile interval); a hub refresh renders only the due
 * widgets from the hub's fix and moves only their anchors. Profile settings
 * changes redraw bound widgets through the provider (last fix, no fetch).
 */
object WidgetSurface : RefreshSurface {
    override val surfaceId: RefreshSurfaceId = RefreshSurfaceId.WIDGETS

    /** Renders one due widget from the hub fix; tests substitute a recorder. */
    internal var renderWidget: (Context, Int, Fix) -> Unit =
        { context, appWidgetId, fix ->
            AppWidgetManager.getInstance(context).updateAppWidget(
                appWidgetId,
                WidgetRenderer.remoteViewsFor(context, appWidgetId, fix),
            )
        }

    override fun nextDueAt(context: Context): Long? = widgetDues(context).map { (_, dueAt) -> dueAt }.minOrNull()

    override fun onRefreshed(
        context: Context,
        fix: Fix,
        refreshAtMillis: Long,
    ) {
        val store = WidgetStore(context)
        widgetDues(context)
            .filter { (_, dueAt) -> RefreshSchedule.isDue(dueAt, refreshAtMillis) }
            .forEach { (appWidgetId, _) ->
                runCatching { renderWidget(context, appWidgetId, fix) }
                    .onFailure { error ->
                        AppLog.w("Widget", "Refresh render failed for widget $appWidgetId", error)
                    }
                store.setLastRefreshAt(appWidgetId, refreshAtMillis)
            }
    }

    override fun onProfileSettingsChanged(
        context: Context,
        profileId: String?,
    ) {
        val store = WidgetStore(context)
        val appWidgetIds =
            if (profileId == null) {
                store.allAppWidgetIds()
            } else {
                store.appWidgetIdsForProfile(profileId)
            }
        if (appWidgetIds.isEmpty()) return
        context.sendBroadcast(
            Intent(context, MapWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, appWidgetIds.toIntArray())
            },
        )
    }

    private fun widgetDues(context: Context): List<Pair<Int, Long>> {
        val store = WidgetStore(context)
        val profilesById = Prefs.profiles(context).associateBy { profile -> profile.id }
        val batterySaver = Prefs.isBatterySaver(context)
        return store.allAppWidgetIds().mapNotNull { appWidgetId ->
            val profile = profilesById[store.profileIdFor(appWidgetId)] ?: return@mapNotNull null
            val dueAt =
                RefreshSchedule.dueAt(
                    lastRefreshAt = store.lastRefreshAtFor(appWidgetId),
                    refreshMin = Prefs.loadFor(context, profile.id).refreshMin,
                    batterySaver = batterySaver,
                )
            appWidgetId to dueAt
        }
    }
}
