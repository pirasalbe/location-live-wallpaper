package com.pirasalbe.locationlivewallpaper.data

import android.app.WallpaperColors
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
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
 * The user's backdrop photo. It is copied into app storage and drawn behind the map; [Render]
 * then blends the tiles over it so streets stay visible. Profiles keep a pointer to the original
 * document (with a persisted read permission) and re-import it when activated.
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
    fun sourceKey(c: Context): String = if (has(c)) "photo:${file(c).lastModified()}" else "default"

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
        val small =
            runCatching {
                BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull() ?: return null
        val colors =
            try {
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
    fun import(
        c: Context,
        uri: Uri,
    ): Boolean {
        val resolver = c.contentResolver
        val mime = runCatching { resolver.getType(uri) }.getOrNull()
        AppLog.d("Background", "import: uri=$uri mime=${mime ?: "unknown"}")

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } }
            .onFailure { AppLog.w("Background", "Could not read image bounds", it) }
        AppLog.d("Background", "import: bounds=${bounds.outWidth}x${bounds.outHeight}")

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            // Some formats/providers cannot be probed with BitmapFactory. ImageDecoder (API 28+)
            // handles more cases (HEIF, some document providers), so try it before giving up.
            val fallback = decodeWithImageDecoder(c, uri)
            if (fallback == null) {
                AppLog.w("Background", "Unreadable image (${mime ?: "unknown type"})")
                return false
            }
            return store(c, fallback)
        }

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var raw =
            runCatching {
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            }.onFailure { AppLog.w("Background", "BitmapFactory decode failed", it) }.getOrNull()
        val decodedByImageDecoder = raw == null
        if (raw == null) raw = decodeWithImageDecoder(c, uri)
        if (raw == null) {
            AppLog.w("Background", "Could not decode image (${mime ?: "unknown type"})")
            return false
        }

        // ImageDecoder already applies EXIF orientation; BitmapFactory does not.
        val bitmap = if (decodedByImageDecoder) raw else rotate(raw, exifOrientation(c, uri))
        return store(c, bitmap)
    }

    private fun exifOrientation(
        c: Context,
        uri: Uri,
    ): Int =
        runCatching {
            c.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.onFailure { AppLog.d("Background", "EXIF orientation unavailable: ${it.message}") }
            .getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

    private fun decodeWithImageDecoder(
        c: Context,
        uri: Uri,
    ): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) { decoder, info, _ ->
                var sample = 1
                while (max(info.size.width, info.size.height) / (sample * 2) >= MAX_SIDE) sample *= 2
                decoder.setTargetSampleSize(sample)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.onFailure { AppLog.w("Background", "ImageDecoder decode failed", it) }.getOrNull()
    }

    private fun store(
        c: Context,
        bitmap: Bitmap,
    ): Boolean {
        val tmp = File(c.filesDir, "background.jpg.tmp")
        val ok =
            runCatching {
                tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
                if (!bitmap.isRecycled) bitmap.recycle()
                val dest = file(c)
                dest.delete()
                tmp.renameTo(dest)
            }.onFailure { AppLog.w("Background", "Could not save photo", it) }.isSuccess
        if (!ok) tmp.delete()
        invalidate()
        val saved = file(c).length() > 0
        AppLog.d("Background", "import: saved=$saved (${file(c).length()} bytes)")
        return saved
    }

    fun draw(
        c: Context,
        cv: Canvas,
        w: Int,
        h: Int,
        dimPercent: Int,
    ) {
        val f = file(c)
        if (!f.exists()) return
        val bmp = decoded(f, w, h) ?: return
        composite(cv, bmp, w, h, dimPercent)
    }

    /** Center-crops [bmp] over the canvas and dims it; also used for the in-memory backdrop of previews. */
    fun composite(
        cv: Canvas,
        bmp: Bitmap,
        w: Int,
        h: Int,
        dimPercent: Int,
    ) {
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
    private fun decoded(
        f: File,
        w: Int,
        h: Int,
    ): Bitmap? {
        val stamp = f.lastModified()
        cache?.let { if (cacheStamp == stamp) return it }
        // The old bitmap may still be in use by another draw; let the GC reclaim it.
        cache = null
        val target = max(w, h).coerceAtLeast(1)
        var sample = 1
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, opts)
        while (opts.outWidth > 0 && max(opts.outWidth, opts.outHeight) / (sample * 2) >= target) sample *= 2
        val bitmap =
            BitmapFactory.decodeFile(
                f.path,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            ) ?: return null
        cache = bitmap
        cacheStamp = stamp
        return bitmap
    }

    private fun rotate(
        src: Bitmap,
        orientation: Int,
    ): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                m.postRotate(90f)
                m.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                m.postRotate(270f)
                m.postScale(-1f, 1f)
            }
            else -> return src
        }
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (out !== src) src.recycle()
        return out
    }
}
