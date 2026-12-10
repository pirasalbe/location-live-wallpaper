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
        c: Context,
        intent: Intent,
    ) {
        var s = Prefs.load(c)
        val photoBefore = Background.sourceKey(c)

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
            name?.let { n ->
                MapStyle.entries.firstOrNull { it.name.equals(n, true) || it.label.equals(n, true) }
            }

        styleName(string("style", "map_style"))?.let { s = s.copy(style = it) }
        styleName(string("light_style"))?.let { s = s.copy(lightStyle = it) }
        styleName(string("dark_style"))?.let { s = s.copy(darkStyle = it) }
        string("style_selection")?.let { n ->
            StyleSelection.entries.firstOrNull { it.name.equals(n, true) || it.label.equals(n, true) }
                ?.let { s = s.copy(styleSelection = it) }
        }
        string("map_theme")?.let { n ->
            MapTheme.entries.firstOrNull { it.name.equals(n, true) || it.label.equals(n, true) }
                ?.let { s = s.copy(mapTheme = it) }
        }
        bool("earth")?.let { s = s.copy(earth = it) }
        float("zoom")?.let { s = s.copy(zoom = it.coerceIn(1f, 3f)) }
        float("tilt")?.let { s = s.copy(tilt = it.coerceIn(0f, 50f)) }
        float("spin")?.let { s = s.copy(spin = it.coerceIn(-70f, 70f)) }
        int("refresh")?.let { s = s.copy(refreshMin = it.coerceIn(Prefs.REFRESH_MIN, Prefs.REFRESH_MAX)) }
        int("bg_dim")?.let { s = s.copy(bgDim = it.coerceIn(0, Prefs.BG_DIM_MAX)) }

        if (bool("clear_photo") == true) Background.clear(c)
        val photo = string("photo", "background")
        if (photo != null) {
            val imported =
                runCatching { Background.import(c, Uri.parse(photo)) }
                    .onFailure { AppLog.w("TaskerReceiver", "Could not import background photo", it) }
                    .getOrDefault(false)
            AppLog.d("TaskerReceiver", "Photo import from intent: ok=$imported")
            if (imported) Prefs.setTaskerPhoto(c, null)
        }

        Prefs.save(c, s)
        WallpaperBus.request()
        // Only re-sample Material You when the backdrop actually changed.
        if (Background.sourceKey(c) != photoBefore) WallpaperBus.colorsChanged?.invoke()
    }

    companion object {
        const val ACTION_SET = "com.pirasalbe.locationlivewallpaper.ACTION_SET"
    }
}
