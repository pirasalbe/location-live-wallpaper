package com.pirasalbe.locationlivewallpaper.ui.preview

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.ImageView
import com.pirasalbe.locationlivewallpaper.data.AppLog
import com.pirasalbe.locationlivewallpaper.data.Loc
import com.pirasalbe.locationlivewallpaper.data.Settings
import com.pirasalbe.locationlivewallpaper.render.Render
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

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

    /**
     * Schedules a render 250 ms after the last call, so sliders and pickers do not flood it.
     * [backdropProvider] lets the Tasker screen preview a photo that has not been imported yet;
     * [ignoreStoredPhoto] previews “clear photo” without touching the saved backdrop.
     */
    fun schedule(
        fullscreen: Boolean = false,
        backdropProvider: () -> android.graphics.Bitmap? = { null },
        ignoreStoredPhoto: () -> Boolean = { false },
        settingsProvider: () -> Settings,
    ) {
        runnable?.let { main.removeCallbacks(it) }
        val next = Runnable { render(fullscreen, settingsProvider(), backdropProvider(), ignoreStoredPhoto()) }
        runnable = next
        main.postDelayed(next, 250)
    }

    fun render(
        fullscreen: Boolean,
        settings: Settings,
        backdrop: android.graphics.Bitmap? = null,
        ignoreStoredPhoto: Boolean = false,
    ) {
        val density = context.resources.displayMetrics.density
        val pxW = imageView.width
        val pxH = imageView.height
        val wDp = pxW.takeIf { it > 0 }?.let { (it / density).toInt() } ?: 240
        val hDp = pxH.takeIf { it > 0 }?.let { (it / density).toInt() } ?: 160
        val useWallpaperSize = fullscreen && pxW > 0 && pxH > 0

        val current = token.incrementAndGet()
        val fix = Loc.stored(context) ?: Loc.sample()
        submit {
            val bitmap =
                runCatching {
                    if (useWallpaperSize) {
                        // Slightly larger than the view: the ImageView crops the extra edge pixels.
                        Render.drawWallpaper(
                            context, settings, fix, pxW + EDGE_OVERSCAN, pxH + EDGE_OVERSCAN,
                            backdrop, ignoreStoredPhoto,
                        )
                    } else {
                        Render.draw(context, settings, fix, wDp.coerceAtLeast(64), hDp.coerceAtLeast(48), backdrop, ignoreStoredPhoto)
                    }
                }.onFailure { AppLog.w("Preview", "Render failed", it) }.getOrNull() ?: return@submit
            main.post {
                if (current == token.get()) imageView.setImageBitmap(bitmap)
            }
        }
    }

    /** Runs [task] unless the preview was destroyed in the meantime. */
    private fun submit(task: Runnable) {
        try {
            exec.execute(task)
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            // destroy() shut the executor down after the task was scheduled.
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
