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
import com.pirasalbe.locationlivewallpaper.data.Fix
import com.pirasalbe.locationlivewallpaper.data.Loc
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.data.RefreshHub
import com.pirasalbe.locationlivewallpaper.data.RefreshScheduler
import com.pirasalbe.locationlivewallpaper.data.RefreshSurface
import com.pirasalbe.locationlivewallpaper.data.RefreshSurfaceId
import com.pirasalbe.locationlivewallpaper.render.Render
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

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

    inner class RenderEngine : Engine(), RefreshSurface, RefreshScheduler {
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

        override val surfaceId: RefreshSurfaceId = RefreshSurfaceId.WALLPAPER

        // RefreshSurface: settings events redraw the frame from the last fix
        // (no fetch, anchor untouched) when they affect the active profile;
        // forced fresh fetches stay on hub ticks (activation, Tasker, notify paths).

        override fun nextDueAt(context: Context): Long? = if (visible && !destroyed) Prefs.nextRefreshAt(context) else null

        override fun onRefreshed(
            context: Context,
            fix: Fix,
            refreshAtMillis: Long,
        ) {
            Prefs.setLastRefreshAt(context, refreshAtMillis)
            renderFrame(fix)
        }

        override fun onProfileSettingsChanged(
            context: Context,
            profileId: String?,
        ) {
            if (profileId == null || profileId == Prefs.activeProfileId(context)) {
                renderFrame(null)
            }
        }

        override fun onRedraw(context: Context) {
            renderFrame(null)
        }

        override fun onColorsChanged(context: Context) {
            handler.post {
                // Record the key here too, so maybeNotifyColors() does not fire a redundant second
                // recompute after the next frame renders.
                lastColorsKey = Background.sourceKey(applicationContext)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) notifyColorsChanged()
            }
        }

        override fun arm(
            context: Context,
            wakeAtMillis: Long?,
        ) {
            handler.removeCallbacks(periodic)
            if (!visible || destroyed || wakeAtMillis == null) return
            val interval = Prefs.effectiveRefreshMin(context) * 60_000L
            val delay = (wakeAtMillis - System.currentTimeMillis()).coerceIn(1_000L, interval)
            AppLog.d("Wallpaper", "Next refresh in ${delay / 1000}s (interval ${interval / 60_000} min)")
            handler.postDelayed(periodic, delay)
        }

        private val periodic =
            object : Runnable {
                override fun run() {
                    if (!visible) return
                    RefreshHub.tick(applicationContext)
                }
            }

        /** Re-arms every hub scheduler (this engine's handler and WorkManager). */
        private fun scheduleNext() {
            RefreshHub.schedule(applicationContext)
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
                    if (visible) renderFrame(null)
                }
            }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            lastColorsKey = Background.sourceKey(applicationContext)
            RefreshHub.register(this)
            RefreshHub.registerScheduler(this)
            ContextCompat.registerReceiver(
                this@LiveWallpaperService,
                configReceiver,
                IntentFilter(Intent.ACTION_CONFIGURATION_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }

        override fun onDestroy() {
            destroyed = true
            RefreshHub.unregister(this)
            RefreshHub.unregisterScheduler(applicationContext, this)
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
            renderFrame(null)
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
                    if (Loc.stored(applicationContext) == null || due) {
                        RefreshHub.tick(
                            context = applicationContext,
                            forceSurfaceIds = setOf(RefreshSurfaceId.WALLPAPER),
                        )
                    } else {
                        renderFrame(null)
                    }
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

        /**
         * Draws one frame. A null [freshFix] redraws from the last stored fix;
         * a provided fix is drawn as-is (the refresh runner fetched it, moved
         * the anchors and already refreshed the weather).
         */
        private fun renderFrame(freshFix: Fix?) {
            if (destroyed || width <= 0 || height <= 0) return
            val renderGeneration = generation.incrementAndGet()
            val surfaceWidth = width
            val surfaceHeight = height
            val app = applicationContext
            // Read the stamp before the settings: a save in between simply causes one extra redraw.
            val stamp = Prefs.stamp(app)
            val settings = Prefs.load(app)
            lastRenderedStamp = stamp
            // The interval may have changed with these settings (profile switch, slider,
            // Battery Saver): re-arm the next tick from the unchanged anchors.
            scheduleNext()
            worker.execute {
                if (destroyed || renderGeneration != generation.get()) return@execute
                val fix = freshFix ?: Loc.get(app, false) ?: Loc.stored(app) ?: Loc.sample()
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
