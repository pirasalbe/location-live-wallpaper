package com.pirasalbe.locationlivewallpaper.widget.data

import android.appwidget.AppWidgetManager
import android.content.Context

/**
 * Device-local widget bindings: app widget id -> profile id.
 *
 * Bindings are deliberately not part of the configuration export: widget ids differ
 * per device and launcher. A binding whose profile was deleted is kept (so the
 * widget can show its placeholder until reconfigured) and reported as unresolved
 * until the widget is rebound or removed. Each binding also carries its own refresh
 * anchor, so every widget refreshes on its bound profile's cadence independently
 * of the wallpaper and of the other widgets.
 */
class WidgetStore(context: Context) {
    private val preferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun bind(
        appWidgetId: Int,
        profileId: String,
    ) {
        if (!isValid(appWidgetId)) return
        // A new binding has not refreshed yet: its anchor starts cleared, so the
        // next runner pass renders it. Rebinding never inherits the old cadence.
        preferences.edit()
            .putString(keyFor(appWidgetId), profileId)
            .remove(refreshKeyFor(appWidgetId))
            .apply()
    }

    fun profileIdFor(appWidgetId: Int): String? {
        if (!isValid(appWidgetId)) return null
        return preferences.getString(keyFor(appWidgetId), null)
    }

    fun unbind(appWidgetId: Int) {
        if (!isValid(appWidgetId)) return
        preferences.edit()
            .remove(keyFor(appWidgetId))
            .remove(refreshKeyFor(appWidgetId))
            .apply()
    }

    /**
     * This widget's own refresh anchor: when its last fetch-refresh render happened.
     * Zero means never refreshed (due at the next runner pass). Redraws that reuse
     * the last fix must not move this anchor.
     */
    fun lastRefreshAtFor(appWidgetId: Int): Long {
        if (!isBound(appWidgetId)) return 0L
        return preferences.getLong(refreshKeyFor(appWidgetId), 0L)
    }

    fun setLastRefreshAt(
        appWidgetId: Int,
        timeMillis: Long,
    ) {
        if (!isBound(appWidgetId)) return
        preferences.edit().putLong(refreshKeyFor(appWidgetId), timeMillis).apply()
    }

    /** True when this widget is bound to a profile that no longer exists. */
    fun hasUnresolvedBinding(
        appWidgetId: Int,
        existingProfileIds: Set<String>,
    ): Boolean {
        val profileId = profileIdFor(appWidgetId) ?: return false
        return profileId !in existingProfileIds
    }

    fun appWidgetIdsForProfile(profileId: String): List<Int> =
        allAppWidgetIds().filter { appWidgetId -> profileIdFor(appWidgetId) == profileId }

    fun allAppWidgetIds(): List<Int> =
        preferences.all.keys
            .mapNotNull { key -> key.removePrefix(KEY_PREFIX).toIntOrNull() }
            .filter { appWidgetId -> isValid(appWidgetId) }
            .sorted()

    private fun isValid(appWidgetId: Int): Boolean = appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID

    private fun isBound(appWidgetId: Int): Boolean = profileIdFor(appWidgetId) != null

    private fun keyFor(appWidgetId: Int): String = "$KEY_PREFIX$appWidgetId"

    private fun refreshKeyFor(appWidgetId: Int): String = "${keyFor(appWidgetId)}_last_refresh"

    private companion object {
        const val PREFERENCES_NAME = "widget_bindings"
        const val KEY_PREFIX = "widget_"
    }
}
