package com.pirasalbe.locationlivewallpaper.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.ImageView
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import com.pirasalbe.locationlivewallpaper.*
import com.pirasalbe.locationlivewallpaper.data.*
import com.pirasalbe.locationlivewallpaper.tasker.*

/**
 * Async wallpaper preview shared by the settings screen and the Tasker configuration screen.
 * Renders into [imageView] on a worker thread, drops stale frames and debounces rapid changes.
 */
class WallpaperPreview(private val imageView: ImageView) {
    private val context: Context = imageView.context
    private val exec = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val token = AtomicInteger()
    private var runnable: Runnable? = null

    /** Schedules a render 250 ms after the last call, so sliders and pickers do not flood it. */
    fun schedule(fullscreen: Boolean = false, settingsProvider: () -> Settings) {
        runnable?.let { main.removeCallbacks(it) }
        val next = Runnable { render(fullscreen, settingsProvider()) }
        runnable = next
        main.postDelayed(next, 250)
    }

    fun render(fullscreen: Boolean, settings: Settings) {
        val density = context.resources.displayMetrics.density
        val pxW = imageView.width
        val pxH = imageView.height
        val wDp = pxW.takeIf { it > 0 }?.let { (it / density).toInt() } ?: 240
        val hDp = pxH.takeIf { it > 0 }?.let { (it / density).toInt() } ?: 160
        val useWallpaperSize = fullscreen && pxW > 0 && pxH > 0

        val current = token.incrementAndGet()
        val fix = Loc.stored(context) ?: Loc.sample()
        exec.execute {
            val bitmap = runCatching {
                if (useWallpaperSize) {
                    // Slightly larger than the view: the ImageView crops the extra edge pixels.
                    Render.drawWallpaper(context, settings, fix, pxW + EDGE_OVERSCAN, pxH + EDGE_OVERSCAN)
                } else {
                    Render.draw(context, settings, fix, wDp.coerceAtLeast(64), hDp.coerceAtLeast(48))
                }
            }.onFailure { AppLog.w("Preview", "Render failed", it) }.getOrNull() ?: return@execute
            main.post {
                if (current == token.get()) imageView.setImageBitmap(bitmap)
            }
        }
    }

    fun destroy() {
        runnable?.let { main.removeCallbacks(it) }
        runnable = null
        token.incrementAndGet()
        exec.shutdownNow()
    }

    private companion object {
        const val EDGE_OVERSCAN = 4
    }
}
