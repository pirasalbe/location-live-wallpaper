package com.pirasalbe.locationlivewallpaper.widget.provider

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.pirasalbe.locationlivewallpaper.data.AppLog
import com.pirasalbe.locationlivewallpaper.data.Fix
import com.pirasalbe.locationlivewallpaper.data.Loc
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.data.weather.Weather
import com.pirasalbe.locationlivewallpaper.widget.data.WidgetStore
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The shared refresh runner. The wallpaper engine tick and the WorkManager
 * wake-up both land here; the runner partitions surfaces by their own due
 * times, fetches the location once when anything is due, renders only the due
 * surfaces, and re-anchors only those. Widget presence counts as a surface for
 * refresh eligibility even when the wallpaper is not applied, without changing
 * the stored refresh-without-wallpaper setting.
 */
object WidgetRefresh {
    /** Wall clock; tests move it. */
    internal var nowMillis: () -> Long = { System.currentTimeMillis() }

    /** The one location fetch of a refresh pass; tests count it. */
    internal var fetchFix: (Context) -> Fix =
        { context -> Loc.get(context, true) ?: Loc.stored(context) ?: Loc.sample() }

    /** Where refresh passes run; tests swap in a direct executor. */
    internal var ioExec: Executor = Executors.newSingleThreadExecutor()

    /** Renders one widget into the widget manager; tests substitute a recorder. */
    internal var renderWidget: (Context, Int) -> Unit =
        { context, appWidgetId ->
            AppWidgetManager.getInstance(context).updateAppWidget(
                appWidgetId,
                WidgetRenderer.remoteViewsFor(context, appWidgetId),
            )
        }

    /** Weather follow-up of a fetch; the flag lets widgets act as a surface. */
    internal var weatherRefresher: (Context, Fix, Boolean) -> Unit =
        { context, fix, allowWithoutWallpaper ->
            Weather.maybeRefresh(context, fix, allowWithoutWallpaper = allowWithoutWallpaper)
        }

    /** Arms (or, with null, cancels) the WorkManager wake-up; tests record it. */
    internal var armWakeUp: (Context, Long?) -> Unit =
        { context, wakeAtMillis -> armWorkManager(context, wakeAtMillis) }

    data class DuePlan(
        val wallpaperDue: Boolean,
        val dueWidgetIds: List<Int>,
        val nextWakeAt: Long?,
    )

    /** Due time of every widget bound to a profile that still exists. */
    fun widgetDueAts(context: Context): List<Long> = widgetDues(context).map { (_, dueAt) -> dueAt }

    fun planDueSurfaces(
        context: Context,
        nowMillis: Long,
        includeWallpaper: Boolean,
        forceWallpaper: Boolean = false,
    ): DuePlan {
        val dues = widgetDues(context)
        val wallpaperDueAt = Prefs.nextRefreshAt(context)
        val wallpaperDue =
            includeWallpaper &&
                (forceWallpaper || RefreshSchedule.isDue(wallpaperDueAt, nowMillis))
        val consideredDueAts =
            dues.map { (_, dueAt) -> dueAt } +
                if (includeWallpaper) {
                    listOf(if (forceWallpaper) nowMillis else wallpaperDueAt)
                } else {
                    emptyList()
                }
        return DuePlan(
            wallpaperDue = wallpaperDue,
            dueWidgetIds =
                dues
                    .filter { (_, dueAt) -> RefreshSchedule.isDue(dueAt, nowMillis) }
                    .map { (appWidgetId, _) -> appWidgetId },
            nextWakeAt = RefreshSchedule.nextWakeAt(consideredDueAts, nowMillis),
        )
    }

    /** Queues a refresh pass on [ioExec] (the engine tick must not fetch inline). */
    fun runDueRefresh(
        context: Context,
        includeWallpaper: Boolean,
        forceWallpaper: Boolean = false,
        renderWallpaperWithFix: ((Fix, Long) -> Unit)? = null,
        onCompleted: (() -> Unit)? = null,
    ) {
        val appContext = context.applicationContext
        ioExec.execute {
            runDueRefreshBlocking(
                context = appContext,
                includeWallpaper = includeWallpaper,
                forceWallpaper = forceWallpaper,
                renderWallpaperWithFix = renderWallpaperWithFix,
                onCompleted = onCompleted,
            )
        }
    }

    /**
     * One refresh pass on the current thread (the WorkManager worker, or the
     * executor seam). Fetches at most once, renders only due surfaces, moves
     * only their anchors, then re-arms the next wake-up.
     */
    fun runDueRefreshBlocking(
        context: Context,
        includeWallpaper: Boolean,
        forceWallpaper: Boolean = false,
        renderWallpaperWithFix: ((Fix, Long) -> Unit)? = null,
        onCompleted: (() -> Unit)? = null,
    ): DuePlan {
        val refreshAtMillis = nowMillis()
        val plan =
            planDueSurfaces(
                context = context,
                nowMillis = refreshAtMillis,
                includeWallpaper = includeWallpaper,
                forceWallpaper = forceWallpaper,
            )
        if (plan.wallpaperDue || plan.dueWidgetIds.isNotEmpty()) {
            val fix = fetchFix(context)
            val store = WidgetStore(context)
            weatherRefresher(context, fix, store.allAppWidgetIds().isNotEmpty())
            if (plan.wallpaperDue) {
                Prefs.setLastRefreshAt(context, refreshAtMillis)
                renderWallpaperWithFix?.invoke(fix, refreshAtMillis)
            }
            plan.dueWidgetIds.forEach { appWidgetId ->
                runCatching { renderWidget(context, appWidgetId) }
                    .onFailure { error ->
                        AppLog.w("Widget", "Refresh render failed for widget $appWidgetId", error)
                    }
                store.setLastRefreshAt(appWidgetId, refreshAtMillis)
            }
        }
        scheduleNext(context)
        onCompleted?.invoke()
        return plan
    }

    /** Arms the WorkManager wake-up at the earliest due widget, or cancels it. */
    fun scheduleNext(context: Context) {
        armWakeUp(
            context.applicationContext,
            RefreshSchedule.nextWakeAt(widgetDueAts(context), nowMillis()),
        )
    }

    /** Cancels every pending widget wake-up (called when the last widget is removed). */
    fun cancelSchedule(context: Context) {
        armWakeUp(context.applicationContext, null)
    }

    /** Re-renders the widgets bound to one profile from the last fix (no fetch). */
    fun updateWidgetsForProfile(
        context: Context,
        profileId: String,
    ) {
        broadcastWidgetUpdate(context, WidgetStore(context).appWidgetIdsForProfile(profileId))
    }

    /** Re-renders every bound widget from the last fix (no fetch). */
    fun updateAllWidgets(context: Context) {
        broadcastWidgetUpdate(context, WidgetStore(context).allAppWidgetIds())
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

    private fun broadcastWidgetUpdate(
        context: Context,
        appWidgetIds: List<Int>,
    ) {
        if (appWidgetIds.isEmpty()) return
        context.sendBroadcast(
            Intent(context, MapWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, appWidgetIds.toIntArray())
            },
        )
    }

    private fun armWorkManager(
        context: Context,
        wakeAtMillis: Long?,
    ) {
        // Scheduling must never break the flow that asked for it (binding a
        // widget, finishing a refresh pass): log and let the next trigger retry.
        runCatching {
            val workManager = WorkManager.getInstance(context)
            if (wakeAtMillis == null) {
                workManager.cancelUniqueWork(WORK_NAME)
                return
            }
            val delayMillis = (wakeAtMillis - nowMillis()).coerceAtLeast(0L)
            val request =
                OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
                    .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                    .build()
            workManager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }.onFailure { error ->
            AppLog.w("Widget", "Refresh wake-up could not be armed", error)
        }
    }

    private const val WORK_NAME = "widget_refresh"
}
