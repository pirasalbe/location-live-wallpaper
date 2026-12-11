package com.pirasalbe.locationlivewallpaper.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.pirasalbe.locationlivewallpaper.data.Fix
import com.pirasalbe.locationlivewallpaper.data.Net
import com.pirasalbe.locationlivewallpaper.data.Settings
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

object Globe {
    private class Tex(val pixels: IntArray, val width: Int, val height: Int)

    private const val WMS =
        "https://gibs.earthdata.nasa.gov/wms/epsg4326/best/wms.cgi?SERVICE=WMS&REQUEST=GetMap&VERSION=1.1.1" +
            "&STYLES=&SRS=EPSG:4326&BBOX=-180,-90,180,90&WIDTH=2048&HEIGHT=1024&FORMAT=image/jpeg&LAYERS="

    private fun texture(
        context: Context,
        url: String,
        maxAge: Long,
    ): Tex? {
        val bitmap = Net.get(context, url, maxAge)?.let { BitmapFactory.decodeFile(it.path) } ?: return null
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return Tex(pixels, bitmap.width, bitmap.height).also { bitmap.recycle() }
    }

    /** Orthographic globe, rendered per-pixel from an equirectangular texture. Transparent "space" so it blends into the wallpaper. */
    fun draw(
        context: Context,
        canvas: Canvas,
        width: Int,
        height: Int,
        settings: Settings,
        fix: Fix,
    ) {
        val base = texture(context, WMS + "BlueMarble_NextGeneration", 30L * 24 * 3600 * 1000)
        val day = LocalDate.now(ZoneOffset.UTC).minusDays(1)
        // Daily true-colour satellite composite includes real clouds; black swath gaps fall back to the base map.
        val cloud =
            if (settings.clouds) {
                texture(
                    context,
                    WMS + "MODIS_Terra_CorrectedReflectance_TrueColor&TIME=$day",
                    6L * 3600 * 1000,
                )
            } else {
                null
            }
        val radius = minOf(width, height) / 2f * settings.zoom * 0.92f
        val spin = Math.toRadians(settings.spin.toDouble())
        val lambda0 = Math.toRadians(fix.lon) - spin
        val phi = Math.toRadians(fix.lat)
        val phi0 = Math.toRadians((fix.lat - settings.tilt).coerceIn(-89.0, 89.0))
        val sinPhi0 = sin(phi0).toFloat()
        val cosPhi0 = cos(phi0).toFloat()
        // Offset the projection so the location stays centred while the globe is viewed from the side.
        val nxPin = cos(phi) * sin(spin)
        val nyPin = cos(phi0) * sin(phi) - sin(phi0) * cos(phi) * cos(spin)
        val centerX = width / 2f - radius * nxPin.toFloat()
        val centerY = height / 2f + radius * nyPin.toFloat()
        val out = IntArray(width * height)
        for (y in 0 until height) for (x in 0 until width) {
            val normalizedX = (x - centerX) / radius
            val normalizedY = (centerY - y) / radius
            val r2 = normalizedX * normalizedX + normalizedY * normalizedY
            if (r2 > 1f) continue
            val z = sqrt(1f - r2)
            val lat = asin((z * sinPhi0 + normalizedY * cosPhi0).toDouble().coerceIn(-1.0, 1.0))
            val lon = lambda0 + atan2(normalizedX.toDouble(), (z * cosPhi0 - normalizedY * sinPhi0).toDouble())
            var texU = lon / (2 * PI) + 0.5
            texU -= floor(texU)
            val texV = (0.5 - lat / PI).coerceIn(0.0, 0.9999)
            var pixel = 0xFF0B1E3F.toInt()
            if (base != null) pixel = base.pixels[(texV * base.height).toInt() * base.width + (texU * base.width).toInt()]
            if (cloud != null) {
                val cloudPixel = cloud.pixels[(texV * cloud.height).toInt() * cloud.width + (texU * cloud.width).toInt()]
                if ((cloudPixel shr 16 and 255) + (cloudPixel shr 8 and 255) + (cloudPixel and 255) > 30) pixel = cloudPixel
            }
            val shade = 0.6f + 0.4f * sqrt(z) // limb darkening
            val r = ((pixel shr 16 and 255) * shade).toInt()
            val g = ((pixel shr 8 and 255) * shade).toInt()
            val b = ((pixel and 255) * shade).toInt()
            out[y * width + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val bitmap = Bitmap.createBitmap(out, width, height, Bitmap.Config.ARGB_8888)
        canvas.drawBitmap(bitmap, 0f, 0f, null)
        bitmap.recycle()
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        glowPaint.shader =
            RadialGradient(
                centerX, centerY, radius * 1.08f, intArrayOf(0, 0, 0x884FC3F7.toInt(), 0),
                floatArrayOf(0f, 0.92f, 0.955f, 1f), Shader.TileMode.CLAMP,
            )
        canvas.drawCircle(centerX, centerY, radius * 1.08f, glowPaint)
    }
}
