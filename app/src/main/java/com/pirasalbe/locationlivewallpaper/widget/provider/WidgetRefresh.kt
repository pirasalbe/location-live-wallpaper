package com.pirasalbe.locationlivewallpaper.widget.provider

import android.content.Context
import com.pirasalbe.locationlivewallpaper.data.AppLog

/**
 * Owns when widgets refresh next (the earliest due surface wins). The WorkManager
 * scheduling itself lands with the refresh slice; until then these are the seams
 * the provider already calls on enable/disable in both directions.
 */
object WidgetRefresh {
    /** Arms the next wake-up at the earliest due widget, if any widget remains. */
    @Suppress("UNUSED_PARAMETER")
    fun scheduleNext(context: Context) {
        AppLog.d("Widget", "Refresh scheduling not armed yet")
    }

    /** Cancels every pending widget wake-up (called when the last widget is removed). */
    @Suppress("UNUSED_PARAMETER")
    fun cancelSchedule(context: Context) {
        AppLog.d("Widget", "Refresh schedule cancelled")
    }
}
