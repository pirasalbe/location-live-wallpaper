package com.pirasalbe.locationlivewallpaper

import android.app.WallpaperColors
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.File
import kotlin.math.max

/**
 * The user's backdrop photo. It is copied into app storage (no long-lived SAF permission needed)
 * and drawn behind the map; [Render] then blends the tiles over it so streets stay visible.
 */
object Background {
    private const val MAX_SIDE = 2048
    private const val JPEG_QUALITY = 88

    @Volatile private var cache: Bitmap? = null
    @Volatile private var cacheStamp = 0L
    @Volatile private var colorsCache: WallpaperColors? = null
    @Volatile private var colorsStamp = 0L

    fun file(c: Context) = File(c.filesDir, "background.jpg")

    fun has(c: Context) = file(c).length() > 0

    /** Stable key that changes only when the backdrop photo itself changes. */
    fun sourceKey(c: Context): String =
        if (has(c)) "photo:${file(c).lastModified()}" else "default"

    /**
     * Dominant colors of the backdrop, used for Material You. Deliberately independent of the
     * map style: changing tiles/zoom/location must not recolor the system palette.
     */
    @RequiresApi(Build.VERSION_CODES.O_MR1)
    fun colors(c: Context): WallpaperColors? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
        val f = file(c)
        if (!f.exists()) return null
        val stamp = f.lastModified()
        colorsCache?.let { if (colorsStamp == stamp) return it }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 64 && bounds.outHeight / (sample * 2) >= 64) sample *= 2
        val small = runCatching {
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull() ?: return null
        val colors = try {
            WallpaperColors.fromBitmap(small)
        } catch (_: Exception) {
            null
        } finally {
            small.recycle()
        }
        if (colors != null) {
            colorsCache = colors
            colorsStamp = stamp
        }
        return colors
    }

    @Synchronized
    fun clear(c: Context) {
        file(c).delete()
        Prefs.setTaskerPhoto(c, null)
        invalidate()
    }

    fun invalidate() {
        // Do not recycle here: the preview/render threads may still be drawing the cached bitmap.
        // Dropping the reference is enough; the GC will reclaim it.
        cache = null
        cacheStamp = 0L
        colorsCache = null
        colorsStamp = 0L
    }

    /** Decodes, rotates by EXIF, downscales, and stores the photo. Returns true on success. */
    @Synchronized
    fun import(c: Context, uri: Uri): Boolean {
        val resolver = c.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } }
            .getOrNull() ?: return false
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = runCatching {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull() ?: return false

        val orientation = runCatching {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val bitmap = rotate(raw, orientation)

        val tmp = File(c.filesDir, "background.jpg.tmp")
        val ok = runCatching {
            tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            if (!bitmap.isRecycled) bitmap.recycle()
            val dest = file(c)
            dest.delete()
            tmp.renameTo(dest)
        }.isSuccess
        if (!ok) tmp.delete()
        invalidate()
        return file(c).length() > 0
    }

    fun draw(c: Context, cv: Canvas, w: Int, h: Int, dimPercent: Int) {
        val f = file(c)
        if (!f.exists()) return
        val bmp = decoded(f, w, h) ?: return
        val scale = max(w.toFloat() / bmp.width, h.toFloat() / bmp.height)
        val dw = bmp.width * scale
        val dh = bmp.height * scale
        val left = (w - dw) / 2f
        val top = (h - dh) / 2f
        cv.drawBitmap(bmp, null, RectF(left, top, left + dw, top + dh), Paint(Paint.FILTER_BITMAP_FLAG))
        val alpha = ((dimPercent.coerceIn(0, 100) / 100f) * 255).toInt()
        if (alpha > 0) cv.drawColor(Color.argb(alpha, 0, 0, 0))
    }

    @Synchronized
    private fun decoded(f: File, w: Int, h: Int): Bitmap? {
        val stamp = f.lastModified()
        cache?.let { if (cacheStamp == stamp) return it }
        // The old bitmap may still be in use by another draw; let the GC reclaim it.
        cache = null
        val target = max(w, h).coerceAtLeast(1)
        var sample = 1
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, opts)
        while (opts.outWidth > 0 && max(opts.outWidth, opts.outHeight) / (sample * 2) >= target) sample *= 2
        val bitmap = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }) ?: return null
        cache = bitmap
        cacheStamp = stamp
        return bitmap
    }

    private fun rotate(src: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            else -> return src
        }
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (out !== src) src.recycle()
        return out
    }
}
