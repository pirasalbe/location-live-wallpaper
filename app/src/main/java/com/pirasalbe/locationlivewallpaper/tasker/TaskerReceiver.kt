package com.pirasalbe.locationlivewallpaper.tasker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.pirasalbe.locationlivewallpaper.data.AppLog
import com.pirasalbe.locationlivewallpaper.data.Background
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.data.RefreshHub
import com.pirasalbe.locationlivewallpaper.data.SettingsFields
import org.json.JSONObject

/**
 * Tasker/automation entry point. Tasker's "Send Intent" action can target:
 *
 *   Action: com.pirasalbe.locationlivewallpaper.ACTION_SET
 *   Package: com.pirasalbe.locationlivewallpaper
 *
 * Supported extras (all optional):
 *   settings      JSON object with profile settings, using the same field names as the
 *                 configuration export (e.g. {"style":"DARK","earth":true,"zoom":2.0})
 *   photo         content:// or file:// URI to import as the backdrop
 *   clear_photo   true/false
 *
 * API keys are deliberately not accepted here: they stay in the app.
 */
class TaskerReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != ACTION_SET) return
        // Photo import can take a moment; keep the broadcast alive off the main thread.
        val app = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                apply(app, intent)
            } finally {
                pending.finish()
            }
        }.apply { isDaemon = true }.start()
    }

    internal fun apply(
        context: Context,
        intent: Intent,
    ) {
        var settings = Prefs.load(context)
        val photoBefore = Background.sourceKey(context)

        intent.getStringExtra(EXTRA_SETTINGS)?.takeIf { it.isNotBlank() }?.let { text ->
            val json =
                runCatching { JSONObject(text) }
                    .onFailure { AppLog.w("TaskerReceiver", "Ignoring invalid settings JSON", it) }
                    .getOrNull()
            // Only profile settings: keys and other global settings stay out of automation.
            if (json != null) SettingsFields.PROFILE.forEach { settings = it.readJson(json, settings) }
        }

        if (intent.flag("clear_photo")) Background.clear(context)
        val photo = intent.getStringExtra("photo") ?: intent.getStringExtra("background")
        if (photo != null) {
            val imported =
                runCatching { Background.import(context, Uri.parse(photo)) }
                    .onFailure { AppLog.w("TaskerReceiver", "Could not import background photo", it) }
                    .getOrDefault(false)
            AppLog.d("TaskerReceiver", "Photo import from intent: ok=$imported")
            if (imported) Prefs.setTaskerPhoto(context, null)
        }

        Prefs.save(context, settings)
        RefreshHub.requestWallpaperRefresh(context)
        // Only re-sample Material You when the backdrop actually changed.
        if (Background.sourceKey(context) != photoBefore) RefreshHub.colorsChanged(context)
    }

    /** Reads a boolean extra sent either as a boolean or as the strings "true"/"1". */
    private fun Intent.flag(key: String): Boolean =
        getStringExtra(key)?.let { it.equals("true", ignoreCase = true) || it == "1" }
            ?: getBooleanExtra(key, false)

    companion object {
        const val ACTION_SET = "com.pirasalbe.locationlivewallpaper.ACTION_SET"
        const val EXTRA_SETTINGS = "settings"
    }
}
