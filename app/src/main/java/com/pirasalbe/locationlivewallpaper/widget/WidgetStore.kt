package com.pirasalbe.locationlivewallpaper.widget

import android.appwidget.AppWidgetManager
import android.content.Context

/**
 * Device-local widget bindings: app widget id -> profile id.
 *
 * Bindings are deliberately not part of the configuration export: widget ids differ
 * per device and launcher. A binding whose profile was deleted is kept (so the
 * widget can show its placeholder until reconfigured) and reported as unresolved
 * until the widget is rebound or removed.
 */
class WidgetStore(context: Context) {
    private val preferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun bind(
        appWidgetId: Int,
        profileId: String,
    ) {
        if (!isValid(appWidgetId)) return
        preferences.edit().putString(keyFor(appWidgetId), profileId).apply()
    }

    fun profileIdFor(appWidgetId: Int): String? {
        if (!isValid(appWidgetId)) return null
        return preferences.getString(keyFor(appWidgetId), null)
    }

    fun unbind(appWidgetId: Int) {
        if (!isValid(appWidgetId)) return
        preferences.edit().remove(keyFor(appWidgetId)).apply()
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

    private fun keyFor(appWidgetId: Int): String = "$KEY_PREFIX$appWidgetId"

    private companion object {
        const val PREFERENCES_NAME = "widget_bindings"
        const val KEY_PREFIX = "widget_"
    }
}
