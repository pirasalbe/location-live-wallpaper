package com.pirasalbe.locationlivewallpaper.widget.provider

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.pirasalbe.locationlivewallpaper.data.RefreshHub

/**
 * WorkManager entry point for refreshes due while no in-process tick source
 * is running. Knows nothing about surfaces: the hub decides who is due.
 */
class WidgetRefreshWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : Worker(appContext, workerParams) {
    override fun doWork(): Result {
        RefreshHub.tickBlocking(applicationContext)
        return Result.success()
    }
}
