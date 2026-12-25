package com.pirasalbe.locationlivewallpaper.widget.provider

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.pirasalbe.locationlivewallpaper.data.AppLog
import com.pirasalbe.locationlivewallpaper.data.RefreshScheduler
import java.util.concurrent.TimeUnit

/**
 * The WorkManager side of hub scheduling: one unique one-shot wake-up at the
 * earliest due surface. Arming is defensive — a scheduling failure is logged
 * and retried on the next trigger, never allowed to break the caller (the
 * merged manifest registers WorkManagerInitializer for real devices).
 */
object WorkManagerRefreshScheduler : RefreshScheduler {
    override fun arm(
        context: Context,
        wakeAtMillis: Long?,
    ) {
        runCatching {
            val workManager = WorkManager.getInstance(context)
            if (wakeAtMillis == null) {
                workManager.cancelUniqueWork(WORK_NAME)
                return
            }
            val delayMillis = (wakeAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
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
