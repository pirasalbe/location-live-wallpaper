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

    fun file(context: Context) = File(context.filesDir, "background.jpg")

    fun has(context: Context) = file(context).length() > 0

    /** Stable key that changes only when the backdrop photo itself changes. */
    fun sourceKey(context: Context): String = if (has(context)) "photo:${file(context).lastModified()}" else "default"

    /**
     * Dominant colors of the backdrop, used for Material You. Deliberately independent of the
     * map style: changing tiles/zoom/location must not recolor the system palette.
     */
    @RequiresApi(Build.VERSION_CODES.O_MR1)
    fun colors(context: Context): WallpaperColors? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
        val photoFile = file(context)
        if (!photoFile.exists()) return null
        val stamp = photoFile.lastModified()
        colorsCache?.let { if (colorsStamp == stamp) return it }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(photoFile.path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 64 && bounds.outHeight / (sample * 2) >= 64) sample *= 2
        val small =
            runCatching {
                BitmapFactory.decodeFile(photoFile.path, BitmapFactory.Options().apply { inSampleSize = sample })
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
    fun clear(context: Context) {
        file(context).delete()
        Prefs.setTaskerPhoto(context, null)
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
        context: Context,
        uri: Uri,
    ): Boolean {
        val resolver = context.contentResolver
        val mime = runCatching { resolver.getType(uri) }.getOrNull()
        AppLog.d("Background", "import: uri=$uri mime=${mime ?: "unknown"}")

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } }
            .onFailure { AppLog.w("Background", "Could not read image bounds", it) }
        AppLog.d("Background", "import: bounds=${bounds.outWidth}x${bounds.outHeight}")

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            // Some formats/providers cannot be probed with BitmapFactory. ImageDecoder (API 28+)
            // handles more cases (HEIF, some document providers), so try it before giving up.
            val fallback = decodeWithImageDecoder(context, uri)
            if (fallback == null) {
                AppLog.w("Background", "Unreadable image (${mime ?: "unknown type"})")
                return false
            }
            return store(context, fallback)
        }

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var rawBitmap =
            runCatching {
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            }.onFailure { AppLog.w("Background", "BitmapFactory decode failed", it) }.getOrNull()
        val decodedByImageDecoder = rawBitmap == null
        if (rawBitmap == null) rawBitmap = decodeWithImageDecoder(context, uri)
        if (rawBitmap == null) {
            AppLog.w("Background", "Could not decode image (${mime ?: "unknown type"})")
            return false
        }

        // ImageDecoder already applies EXIF orientation; BitmapFactory does not.
        val bitmap = if (decodedByImageDecoder) rawBitmap else rotate(rawBitmap, exifOrientation(context, uri))
        return store(context, bitmap)
    }

    /**
     * Decodes a photo pointer without storing it (unlike [import]): the caller owns
     * the returned bitmap. Used where a profile's photo must be drawn without
     * replacing the active profile's stored backdrop, e.g. home-screen widgets.
     */
    fun decode(
        context: Context,
        uri: Uri,
    ): Bitmap? {
        decodeWithImageDecoder(context, uri)?.let { decodedBitmap -> return decodedBitmap }
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } }
            .onFailure { AppLog.w("Background", "Widget photo bounds failed", it) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val rawBitmap =
            runCatching {
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            }.onFailure { AppLog.w("Background", "Widget photo decode failed", it) }
                .getOrNull() ?: return null
        return rotate(rawBitmap, exifOrientation(context, uri))
    }

    private fun exifOrientation(
        context: Context,
        uri: Uri,
    ): Int =
        runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.onFailure { AppLog.d("Background", "EXIF orientation unavailable: ${it.message}") }
            .getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

    private fun decodeWithImageDecoder(
        context: Context,
        uri: Uri,
    ): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                var sample = 1
                while (max(info.size.width, info.size.height) / (sample * 2) >= MAX_SIDE) sample *= 2
                decoder.setTargetSampleSize(sample)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.onFailure { AppLog.w("Background", "ImageDecoder decode failed", it) }.getOrNull()
    }

    private fun store(
        context: Context,
        bitmap: Bitmap,
    ): Boolean {
        val tempFile = File(context.filesDir, "background.jpg.tempFile")
        val stored =
            runCatching {
                tempFile.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
                if (!bitmap.isRecycled) bitmap.recycle()
                val dest = file(context)
                dest.delete()
                tempFile.renameTo(dest)
            }.onFailure { AppLog.w("Background", "Could not save photo", it) }.isSuccess
        if (!stored) tempFile.delete()
        invalidate()
        val saved = file(context).length() > 0
        AppLog.d("Background", "import: saved=$saved (${file(context).length()} bytes)")
        return saved
    }

    fun draw(
        context: Context,
        canvas: Canvas,
        width: Int,
        height: Int,
        dimPercent: Int,
    ) {
        val photoFile = file(context)
        if (!photoFile.exists()) return
        val photo = decoded(photoFile, width, height) ?: return
        composite(canvas, photo, width, height, dimPercent)
    }

    /** Center-crops [photo] over the canvas and dims it; also used for the in-memory backdrop of previews. */
    fun composite(
        canvas: Canvas,
        photo: Bitmap,
        width: Int,
        height: Int,
        dimPercent: Int,
    ) {
        val scale = max(width.toFloat() / photo.width, height.toFloat() / photo.height)
        val drawWidth = photo.width * scale
        val drawHeight = photo.height * scale
        val left = (width - drawWidth) / 2f
        val top = (height - drawHeight) / 2f
        canvas.drawBitmap(photo, null, RectF(left, top, left + drawWidth, top + drawHeight), Paint(Paint.FILTER_BITMAP_FLAG))
        val alpha = ((dimPercent.coerceIn(0, 100) / 100f) * 255).toInt()
        if (alpha > 0) canvas.drawColor(Color.argb(alpha, 0, 0, 0))
    }

    @Synchronized
    private fun decoded(
        photoFile: File,
        width: Int,
        height: Int,
    ): Bitmap? {
        val stamp = photoFile.lastModified()
        cache?.let { if (cacheStamp == stamp) return it }
        // The old bitmap may still be in use by another draw; let the GC reclaim it.
        cache = null
        val target = max(width, height).coerceAtLeast(1)
        var sample = 1
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(photoFile.path, opts)
        while (opts.outWidth > 0 && max(opts.outWidth, opts.outHeight) / (sample * 2) >= target) sample *= 2
        val bitmap =
            BitmapFactory.decodeFile(
                photoFile.path,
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
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return src
        }
        val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        if (rotated !== src) src.recycle()
        return rotated
    }
}
