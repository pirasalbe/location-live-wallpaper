package com.pirasalbe.locationlivewallpaper.widget.provider

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.pirasalbe.locationlivewallpaper.WallpaperBus

/**
 * WorkManager entry point for widget refreshes while the wallpaper engine is
 * not ticking. The wallpaper frame joins the pass only when a live engine has
 * registered its render-with-fix callback; otherwise only due widgets render.
 */
class WidgetRefreshWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : Worker(appContext, workerParams) {
    override fun doWork(): Result {
        WidgetRefresh.runDueRefreshBlocking(
            context = applicationContext,
            includeWallpaper = WallpaperBus.renderWithFix != null,
            renderWallpaperWithFix = WallpaperBus.renderWithFix,
        )
        return Result.success()
    }
}
