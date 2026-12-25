package com.pirasalbe.locationlivewallpaper.widget.provider

import com.pirasalbe.locationlivewallpaper.data.Prefs

/**
 * When surfaces are due, in plain interval terms. Every surface (the wallpaper
 * engine, each widget) keeps its own last-refresh anchor and follows its bound
 * profile's interval; this object only turns an anchor into a due time and
 * picks the next wake-up across surfaces. Zero anchors/due times mean "never
 * refreshed", which is due immediately.
 */
object RefreshSchedule {
    /** Epoch millis when a surface with this anchor and interval is next due (0 = due now). */
    fun dueAt(
        lastRefreshAt: Long,
        refreshMin: Int,
        batterySaver: Boolean,
    ): Long {
        if (lastRefreshAt <= 0) return 0L
        val intervalMillis = Prefs.effectiveRefreshMin(refreshMin, batterySaver) * 60_000L
        return lastRefreshAt + intervalMillis
    }

    fun isDue(
        dueAt: Long,
        nowMillis: Long,
    ): Boolean = dueAt <= nowMillis

    /**
     * When the scheduler should wake next: right away if any surface is already
     * due, otherwise at the earliest future due time, or never (null) when no
     * surface is scheduled.
     */
    fun nextWakeAt(
        dueAts: Collection<Long>,
        nowMillis: Long,
    ): Long? {
        if (dueAts.any { dueAt -> dueAt <= nowMillis }) return nowMillis
        return dueAts.minOrNull()
    }
}
