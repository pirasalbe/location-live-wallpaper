package com.pirasalbe.locationlivewallpaper

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.pirasalbe.locationlivewallpaper.data.AppLog
import com.pirasalbe.locationlivewallpaper.data.Background
import com.pirasalbe.locationlivewallpaper.data.Loc
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.data.weather.Weather
import com.pirasalbe.locationlivewallpaper.render.Render
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Lets the settings screen and Tasker ask the live engine to re-render without restarting it.
 * The wallpaper service runs in this app's process, so a plain reference is enough.
 */
object WallpaperBus {
    @Volatile var refresh: (() -> Unit)? = null

    /** Cheap redraw with the current data, used when background work (weather) completes. */
    @Volatile var redraw: (() -> Unit)? = null

    @Volatile var colorsChanged: (() -> Unit)? = null

    fun request() = refresh?.invoke()
}

class LiveWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = RenderEngine()

    companion object {
        /** True when this live wallpaper is the one currently applied to the home screen. */
        fun isSet(context: Context): Boolean =
            try {
                WallpaperManager.getInstance(context).wallpaperInfo?.component ==
                    ComponentName(context, LiveWallpaperService::class.java)
            } catch (_: Exception) {
                false
            }
    }

    inner class RenderEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val worker = Executors.newSingleThreadExecutor()
        private val generation = AtomicInteger()

        @Volatile private var frame: Bitmap? = null

        @Volatile private var visible = false

        @Volatile private var destroyed = false

        @Volatile private var lastColorsKey = ""

        @Volatile private var configDirty = false

        /** Settings stamp of the last scheduled render; a newer save forces a redraw. */
        @Volatile private var lastRenderedStamp = -1L

        @Volatile private var width = 0

        @Volatile private var height = 0

        private val refreshAction: () -> Unit = { render(fresh = true) }
        private val redrawAction: () -> Unit = { render(fresh = false) }
        private val colorsAction: () -> Unit = {
            handler.post {
                // Record the key here too, so maybeNotifyColors() does not fire a redundant second
                // recompute after the next frame renders.
                lastColorsKey = Background.sourceKey(applicationContext)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) notifyColorsChanged()
            }
        }

        private val periodic =
            object : Runnable {
                override fun run() {
                    if (!visible) return
                    // Wall-clock due check, not "interval since last tick": the interval may have
                    // changed (settings, Battery Saver) since this tick was armed.
                    if (System.currentTimeMillis() >= Prefs.nextRefreshAt(applicationContext)) render(fresh = true)
                    scheduleNext()
                }
            }

        /**
         * Arms the next tick at the wall-clock due time. The countdown is derived from the last
         * refresh time, so screen off/on never restarts it and sleep time counts.
         */
        private fun scheduleNext() {
            handler.removeCallbacks(periodic)
            if (!visible || destroyed) return
            val interval = Prefs.effectiveRefreshMin(applicationContext) * 60_000L
            val due = Prefs.nextRefreshAt(applicationContext)
            val remaining = if (due <= 0) 0L else due - System.currentTimeMillis()
            val delay = remaining.coerceIn(1_000L, interval)
            AppLog.d("Wallpaper", "Next refresh in ${delay / 1000}s (interval ${interval / 60_000} min)")
            handler.postDelayed(periodic, delay)
        }

        /** Dark-mode / locale changes don't necessarily resize the surface, so listen for them. */
        private val configReceiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context,
                    intent: Intent,
                ) {
                    if (intent.action != Intent.ACTION_CONFIGURATION_CHANGED) return
                    configDirty = true
                    if (visible) render(fresh = false)
                }
            }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            lastColorsKey = Background.sourceKey(applicationContext)
            WallpaperBus.refresh = refreshAction
            WallpaperBus.redraw = redrawAction
            WallpaperBus.colorsChanged = colorsAction
            ContextCompat.registerReceiver(
                this@LiveWallpaperService,
                configReceiver,
                IntentFilter(Intent.ACTION_CONFIGURATION_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }

        override fun onDestroy() {
            destroyed = true
            // Don't clobber a newer engine that was created before this one was torn down.
            if (WallpaperBus.refresh === refreshAction) WallpaperBus.refresh = null
            if (WallpaperBus.redraw === redrawAction) WallpaperBus.redraw = null
            if (WallpaperBus.colorsChanged === colorsAction) WallpaperBus.colorsChanged = null
            runCatching { this@LiveWallpaperService.unregisterReceiver(configReceiver) }
            handler.removeCallbacksAndMessages(null)
            worker.shutdownNow()
            frame?.recycle()
            frame = null
            super.onDestroy()
        }

        override fun onSurfaceChanged(
            holder: SurfaceHolder,
            format: Int,
            surfaceWidth: Int,
            surfaceHeight: Int,
        ) {
            super.onSurfaceChanged(holder, format, surfaceWidth, surfaceHeight)
            width = surfaceWidth
            height = surfaceHeight
            render(fresh = false)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            handler.removeCallbacks(periodic)
            if (visible) {
                val due = Prefs.nextRefreshAt(applicationContext) <= System.currentTimeMillis()
                // Reuse the current frame when nothing meaningful changed; screen-on happens a lot.
                val needsRender =
                    frame == null || configDirty ||
                        Prefs.stamp(applicationContext) != lastRenderedStamp ||
                        Loc.stored(applicationContext) == null || due
                if (needsRender) {
                    render(fresh = Loc.stored(applicationContext) == null || due)
                } else {
                    draw()
                }
                configDirty = false
                scheduleNext()
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            handler.removeCallbacks(periodic)
            super.onSurfaceDestroyed(holder)
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            super.onSurfaceRedrawNeeded(holder)
            draw()
        }

        private fun render(fresh: Boolean) {
            if (destroyed || width <= 0 || height <= 0) return
            val renderGeneration = generation.incrementAndGet()
            val surfaceWidth = width
            val surfaceHeight = height
            val app = applicationContext
            // A fresh render is the refresh itself: anchor the cadence to wall-clock time.
            if (fresh) Prefs.setLastRefreshAt(app, System.currentTimeMillis())
            // Read the stamp before the settings: a save in between simply causes one extra redraw.
            val stamp = Prefs.stamp(app)
            val settings = Prefs.load(app)
            lastRenderedStamp = stamp
            // The interval may have changed with these settings (profile switch, slider,
            // Battery Saver): re-arm the next tick from the unchanged anchor.
            scheduleNext()
            worker.execute {
                if (destroyed || renderGeneration != generation.get()) return@execute
                val fix = Loc.get(app, fresh) ?: Loc.stored(app) ?: Loc.sample()
                // Weather follows the location refresh, not every redraw (style, profile, colors).
                if (fresh) Weather.maybeRefresh(app, fix)
                val bitmap =
                    runCatching { Render.drawWallpaper(app, settings, fix, surfaceWidth, surfaceHeight) }
                        .onFailure { AppLog.e("Wallpaper", "Render failed (${surfaceWidth}x$surfaceHeight)", it) }
                        .getOrNull() ?: return@execute
                if (destroyed || renderGeneration != generation.get()) {
                    bitmap.recycle()
                    return@execute
                }
                handler.post {
                    if (destroyed || renderGeneration != generation.get()) {
                        bitmap.recycle()
                        return@post
                    }
                    val previous = frame
                    frame = bitmap
                    draw()
                    if (previous != null && previous !== bitmap && !previous.isRecycled) previous.recycle()
                    maybeNotifyColors()
                }
            }
        }

        private fun draw() {
            if (!visible) return
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas() ?: return
                canvas.drawColor(Color.BLACK)
                frame?.let { canvas.drawBitmap(it, 0f, 0f, null) }
            } catch (_: Exception) {
                // Surface went away between the visibility change and this draw.
            } finally {
                if (canvas != null) runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }

        /**
         * Only a background change should re-sample the system palette. Map style, zoom, location,
         * and overlay changes must not recolor the system.
         */
        private fun maybeNotifyColors() {
            val key = Background.sourceKey(applicationContext)
            if (key == lastColorsKey) return
            lastColorsKey = key
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) notifyColorsChanged()
        }

        /**
         * Android 8.1+ calls this when it (re)computes the system palette. When a backdrop photo is
         * present, its dominant colors become the seed; otherwise a stable map-blue palette is used.
         */
        @RequiresApi(Build.VERSION_CODES.O_MR1)
        override fun onComputeColors(): WallpaperColors? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
            Background.colors(applicationContext)?.let { return it }
            return WallpaperColors(
                Color.valueOf(0xFF1A73E8.toInt()),
                Color.valueOf(0xFFF1F3F4.toInt()),
                Color.valueOf(0xFF0B1E3F.toInt()),
            )
        }
    }
}
