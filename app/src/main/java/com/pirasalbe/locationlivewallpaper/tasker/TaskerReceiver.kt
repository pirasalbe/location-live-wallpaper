package com.pirasalbe.locationlivewallpaper.tasker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.pirasalbe.locationlivewallpaper.WallpaperBus
import com.pirasalbe.locationlivewallpaper.data.AppLog
import com.pirasalbe.locationlivewallpaper.data.Background
import com.pirasalbe.locationlivewallpaper.data.MapStyle
import com.pirasalbe.locationlivewallpaper.data.MapTheme
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.data.StyleSelection

/**
 * Minimal Tasker/automation entry point. Tasker's "Send Intent" action can target:
 *
 *   Action: com.pirasalbe.locationlivewallpaper.ACTION_SET
 *   Package: com.pirasalbe.locationlivewallpaper
 *
 * Supported extras (all optional):
 *   style / map_style     VOYAGER, LIGHT, DARK, TOPO, SAT, ... or the human label
 *   style_selection       MANUAL or AUTO_SYSTEM
 *   light_style, dark_style
 *   map_theme             AUTO, LIGHT, DARK
 *   earth                 true/false
 *   zoom, tilt, spin      floats
 *   refresh               minutes
 *   bg_dim                0..80
 *   photo                 content:// or file:// URI to import as the backdrop
 *   clear_photo           true/false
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

    private fun apply(
        context: Context,
        intent: Intent,
    ) {
        var settings = Prefs.load(context)
        val photoBefore = Background.sourceKey(context)

        fun string(vararg keys: String): String? =
            keys.firstNotNullOfOrNull { key -> intent.getStringExtra(key)?.takeIf { it.isNotBlank() } }

        fun bool(key: String): Boolean? {
            if (!intent.hasExtra(key)) return null
            intent.getStringExtra(key)?.let { return it.equals("true", true) || it == "1" }
            return runCatching { intent.getBooleanExtra(key, false) }.getOrNull()
        }

        fun float(key: String): Float? =
            intent.getStringExtra(key)?.toFloatOrNull()
                ?: runCatching { intent.getFloatExtra(key, Float.NaN) }.getOrNull()?.takeUnless { it.isNaN() }

        fun int(key: String): Int? =
            intent.getStringExtra(key)?.toIntOrNull()
                ?: runCatching { if (intent.hasExtra(key)) intent.getIntExtra(key, 0) else null }.getOrNull()

        fun styleName(name: String?): MapStyle? =
            name?.let { candidate ->
                MapStyle.entries.firstOrNull {
                    it.name.equals(candidate, true) || it.label.equals(candidate, true)
                }
            }

        styleName(string("style", "map_style"))?.let { settings = settings.copy(style = it) }
        styleName(string("light_style"))?.let { settings = settings.copy(lightStyle = it) }
        styleName(string("dark_style"))?.let { settings = settings.copy(darkStyle = it) }
        string("style_selection")?.let { value ->
            StyleSelection.entries.firstOrNull { it.name.equals(value, true) || it.label.equals(value, true) }
                ?.let { settings = settings.copy(styleSelection = it) }
        }
        string("map_theme")?.let { value ->
            MapTheme.entries.firstOrNull { it.name.equals(value, true) || it.label.equals(value, true) }
                ?.let { settings = settings.copy(mapTheme = it) }
        }
        bool("earth")?.let { settings = settings.copy(earth = it) }
        float("zoom")?.let { settings = settings.copy(zoom = it.coerceIn(1f, 3f)) }
        float("tilt")?.let { settings = settings.copy(tilt = it.coerceIn(0f, 50f)) }
        float("spin")?.let { settings = settings.copy(spin = it.coerceIn(-70f, 70f)) }
        int("refresh")?.let { settings = settings.copy(refreshMin = it.coerceIn(Prefs.REFRESH_MIN, Prefs.REFRESH_MAX)) }
        int("bg_dim")?.let { settings = settings.copy(bgDim = it.coerceIn(0, Prefs.BG_DIM_MAX)) }

        if (bool("clear_photo") == true) Background.clear(context)
        val photo = string("photo", "background")
        if (photo != null) {
            val imported =
                runCatching { Background.import(context, Uri.parse(photo)) }
                    .onFailure { AppLog.w("TaskerReceiver", "Could not import background photo", it) }
                    .getOrDefault(false)
            AppLog.d("TaskerReceiver", "Photo import from intent: ok=$imported")
            if (imported) Prefs.setTaskerPhoto(context, null)
        }

        Prefs.save(context, settings)
        WallpaperBus.request()
        // Only re-sample Material You when the backdrop actually changed.
        if (Background.sourceKey(context) != photoBefore) WallpaperBus.colorsChanged?.invoke()
    }

    companion object {
        const val ACTION_SET = "com.pirasalbe.locationlivewallpaper.ACTION_SET"
    }
}
