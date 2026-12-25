package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import com.pirasalbe.locationlivewallpaper.data.weather.Weather
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/** Identity of a refresh surface; force targets and tick results use this type. */
enum class RefreshSurfaceId {
    WALLPAPER,
    WIDGETS,
}

/**
 * One refreshable thing (the wallpaper engine, all widgets): it reports when
 * it is next due, renders itself from a fetched fix, and decides for itself
 * which settings changes affect it. Surfaces never talk to each other or to
 * tick sources directly; the hub is the only meeting point.
 */
interface RefreshSurface {
    val surfaceId: RefreshSurfaceId

    /** Epoch millis of the next due refresh (0 = due now), or null when inactive. */
    fun nextDueAt(context: Context): Long?

    /** A due refresh happened: render from [fix], then move this surface's anchor. */
    fun onRefreshed(
        context: Context,
        fix: Fix,
        refreshAtMillis: Long,
    )

    /** A profile's settings changed (null = everything, e.g. after import). */
    fun onProfileSettingsChanged(
        context: Context,
        profileId: String?,
    ) {
    }

    /** Redraw from the last stored fix, without fetching (weather updates, profile switches). */
    fun onRedraw(context: Context) {}

    /** The backdrop photo changed; re-sample system colors if this surface has any. */
    fun onColorsChanged(context: Context) {}
}

/** Arms the next wake-up at a due time (engine handler, WorkManager). */
interface RefreshScheduler {
    fun arm(
        context: Context,
        wakeAtMillis: Long?,
    )
}

/**
 * The single meeting point for refreshes. Tick sources (the engine timer, the
 * WorkManager worker, explicit force requests) call [tick]; the hub asks every
 * registered surface when it is due, fetches the location once when anything
 * is due, and dispatches only to due surfaces. Settings edits, redraws and
 * color changes are forwarded the same way, so emitters never know which
 * surfaces exist. Surfaces and schedulers register themselves while active.
 */
object RefreshHub {
    /** Wall clock; tests move it. */
    internal var nowMillis: () -> Long = { System.currentTimeMillis() }

    /** The one location fetch of a tick; tests count it. */
    internal var fetchFix: (Context) -> Fix =
        { context -> Loc.get(context, true) ?: Loc.stored(context) ?: Loc.sample() }

    /** Where ticks run; tests swap in a direct executor. */
    internal var ioExec: Executor = Executors.newSingleThreadExecutor()

    /** Weather follow-up of a fetch; a completed fetch redraws through the hub. */
    internal var weatherRefresher: (Context, Fix) -> Unit =
        { context, fix ->
            Weather.maybeRefresh(context, fix, onUpdated = { redraw(context) })
        }

    data class TickResult(
        val refreshedSurfaceIds: Set<RefreshSurfaceId>,
        val nextWakeAt: Long?,
    )

    private val surfaces = mutableListOf<RefreshSurface>()
    private val schedulers = mutableListOf<RefreshScheduler>()
    private val tickLock = Any()

    fun register(surface: RefreshSurface) {
        synchronized(surfaces) {
            if (surface !in surfaces) surfaces.add(surface)
        }
    }

    fun unregister(surface: RefreshSurface) {
        synchronized(surfaces) { surfaces.remove(surface) }
    }

    fun registerScheduler(scheduler: RefreshScheduler) {
        synchronized(schedulers) {
            if (scheduler !in schedulers) schedulers.add(scheduler)
        }
    }

    /** Removes a scheduler after disarming it, so no stale wake-up survives. */
    fun unregisterScheduler(
        context: Context,
        scheduler: RefreshScheduler,
    ) {
        synchronized(schedulers) { schedulers.remove(scheduler) }
        runCatching { scheduler.arm(context.applicationContext, null) }
            .onFailure { error -> AppLog.w("RefreshHub", "Scheduler disarm failed", error) }
    }

    /** Earliest due time across registered surfaces, or null when none is scheduled. */
    fun nextWakeAt(context: Context): Long? {
        val now = nowMillis()
        val dueAts =
            surfaceSnapshot().mapNotNull { surface ->
                runCatching { surface.nextDueAt(context.applicationContext) }
                    .onFailure { error ->
                        AppLog.w("RefreshHub", "nextDueAt failed for ${surface.surfaceId}", error)
                    }.getOrNull()
            }
        return RefreshSchedule.nextWakeAt(dueAts, now)
    }

    /** Arms every registered scheduler at the next wake-up. */
    fun schedule(context: Context) {
        val appContext = context.applicationContext
        val wakeAtMillis = nextWakeAt(appContext)
        schedulerSnapshot().forEach { scheduler ->
            runCatching { scheduler.arm(appContext, wakeAtMillis) }
                .onFailure { error -> AppLog.w("RefreshHub", "Scheduler arm failed", error) }
        }
    }

    /** Queues a tick on [ioExec] (callers on the main thread must not fetch inline). */
    fun tick(
        context: Context,
        forceSurfaceIds: Set<RefreshSurfaceId> = emptySet(),
        onCompleted: (() -> Unit)? = null,
    ) {
        val appContext = context.applicationContext
        ioExec.execute {
            tickBlocking(appContext, forceSurfaceIds, onCompleted)
        }
    }

    /** One tick on the current thread (the WorkManager worker, or the executor seam). */
    fun tickBlocking(
        context: Context,
        forceSurfaceIds: Set<RefreshSurfaceId> = emptySet(),
        onCompleted: (() -> Unit)? = null,
    ): TickResult =
        synchronized(tickLock) {
            val appContext = context.applicationContext
            val refreshAtMillis = nowMillis()
            val dueSurfaces =
                surfaceSnapshot().filter { surface ->
                    val dueAt =
                        runCatching { surface.nextDueAt(appContext) }
                            .onFailure { error ->
                                AppLog.w("RefreshHub", "nextDueAt failed for ${surface.surfaceId}", error)
                            }.getOrNull()
                    surface.surfaceId in forceSurfaceIds ||
                        (dueAt != null && RefreshSchedule.isDue(dueAt, refreshAtMillis))
                }
            if (dueSurfaces.isNotEmpty()) {
                val fix = fetchFix(appContext)
                weatherRefresher(appContext, fix)
                dueSurfaces.forEach { surface ->
                    runCatching { surface.onRefreshed(appContext, fix, refreshAtMillis) }
                        .onFailure { error ->
                            AppLog.w("RefreshHub", "Refresh failed for ${surface.surfaceId}", error)
                        }
                }
            }
            schedule(appContext)
            onCompleted?.invoke()
            TickResult(
                refreshedSurfaceIds = dueSurfaces.map { surface -> surface.surfaceId }.toSet(),
                nextWakeAt = nextWakeAt(appContext),
            )
        }

    /** Forwards a profile settings change (null = everything) and re-arms schedulers. */
    fun profileSettingsChanged(
        context: Context,
        profileId: String?,
    ) {
        val appContext = context.applicationContext
        surfaceSnapshot().forEach { surface ->
            runCatching { surface.onProfileSettingsChanged(appContext, profileId) }
                .onFailure { error ->
                    AppLog.w("RefreshHub", "Settings change failed for ${surface.surfaceId}", error)
                }
        }
        schedule(appContext)
    }

    /** Forwards a cheap redraw (last stored fix) to every surface. */
    fun redraw(context: Context) {
        val appContext = context.applicationContext
        surfaceSnapshot().forEach { surface ->
            runCatching { surface.onRedraw(appContext) }
                .onFailure { error -> AppLog.w("RefreshHub", "Redraw failed for ${surface.surfaceId}", error) }
        }
    }

    /** Forces a fresh wallpaper refresh (Tasker and settings notify paths). */
    fun requestWallpaperRefresh(context: Context) {
        tick(context, forceSurfaceIds = setOf(RefreshSurfaceId.WALLPAPER))
    }

    /** Forwards a backdrop color change to every surface. */
    fun colorsChanged(context: Context) {
        val appContext = context.applicationContext
        surfaceSnapshot().forEach { surface ->
            runCatching { surface.onColorsChanged(appContext) }
                .onFailure { error ->
                    AppLog.w("RefreshHub", "Colors change failed for ${surface.surfaceId}", error)
                }
        }
    }

    private fun surfaceSnapshot(): List<RefreshSurface> = synchronized(surfaces) { surfaces.toList() }

    private fun schedulerSnapshot(): List<RefreshScheduler> = synchronized(schedulers) { schedulers.toList() }
}
