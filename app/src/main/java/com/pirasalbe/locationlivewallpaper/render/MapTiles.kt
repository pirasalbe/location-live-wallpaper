package com.pirasalbe.locationlivewallpaper.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import com.pirasalbe.locationlivewallpaper.data.Fix
import com.pirasalbe.locationlivewallpaper.data.MapStyle
import com.pirasalbe.locationlivewallpaper.data.Net
import com.pirasalbe.locationlivewallpaper.data.Settings
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sin

object MapTiles {
    fun draw(
        context: Context,
        canvas: Canvas,
        width: Int,
        height: Int,
        settings: Settings,
        fix: Fix,
        mapStyle: MapStyle,
        sizeClass: Int,
        densityUnit: Float,
        dark: Boolean,
        fillBackground: Boolean = true,
        blend: PorterDuff.Mode? = null,
    ) {
        if (fillBackground) canvas.drawColor(if (dark) 0xFF202124.toInt() else 0xFFE8EAED.toInt())
        val zoomLevel =
            when (sizeClass) {
                1 -> 12
                2 -> 14
                else -> 15
            }
        val tileCount = (1 shl zoomLevel).toDouble()
        val sinLat = sin(Math.toRadians(fix.lat)).coerceIn(-0.9999, 0.9999)
        val tileX = (fix.lon + 180) / 360 * tileCount
        val tileY = (0.5 - ln((1 + sinLat) / (1 - sinLat)) / (4 * PI)) * tileCount
        val tileSize = 256 * densityUnit // one tile = 256dp so map labels stay legible
        val x0 = floor(tileX - width / 2 / tileSize).toInt()
        val x1 = floor(tileX + width / 2 / tileSize).toInt()
        val y0 = floor(tileY - height / 2 / tileSize).toInt()
        val y1 = floor(tileY + height / 2 / tileSize).toInt()
        val key = settings.key(mapStyle.keyProvider).trim()
        val pool = Executors.newFixedThreadPool(6)
        val jobs = mutableListOf<Triple<Int, Int, Future<Bitmap?>>>()
        // Styles that need a key are left as the plain background until the user supplies one.
        if (mapStyle.keyProvider == null || key.isNotEmpty()) {
            for (x in x0..x1) for (y in y0..y1) {
                if (y < 0 || y >= tileCount) continue
                val url =
                    mapStyle.url.replace("{z}", "$zoomLevel").replace("{x}", "${Math.floorMod(x, tileCount.toInt())}")
                        .replace("{y}", "$y").replace("{key}", key)
                jobs +=
                    Triple(
                        x, y,
                        pool.submit(
                            Callable<Bitmap?> {
                                Net.get(context, url, 7L * 24 * 3600 * 1000)?.let { BitmapFactory.decodeFile(it.path) }
                            },
                        ),
                    )
            }
        }
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        mapStyle.duo?.let { (a, b) ->
            fun row(channel: (Int) -> Int): FloatArray {
                val channelDelta = (channel(b) - channel(a)) / 255f
                return floatArrayOf(channelDelta * .299f, channelDelta * .587f, channelDelta * .114f, 0f, channel(a).toFloat())
            }
            paint.colorFilter =
                ColorMatrixColorFilter(
                    ColorMatrix(
                        row { Color.red(it) } + row { Color.green(it) } + row { Color.blue(it) } + floatArrayOf(0f, 0f, 0f, 1f, 0f),
                    ),
                )
        }
        // MULTIPLY lets a light basemap'settings white background fall away over a photo; SCREEN does the
        // same for dark basemaps. Satellite imagery is opaque and stays as-is.
        if (blend != null) paint.xfermode = PorterDuffXfermode(blend)
        for ((x, y, fut) in jobs) {
            val tile = fut.get() ?: continue
            val left = ((x - tileX) * tileSize + width / 2).toFloat()
            val top = ((y - tileY) * tileSize + height / 2).toFloat()
            canvas.drawBitmap(tile, null, RectF(left, top, left + tileSize, top + tileSize), paint)
        }
        pool.shutdown()
    }
}
