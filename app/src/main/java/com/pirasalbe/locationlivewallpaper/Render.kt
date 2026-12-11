package com.pirasalbe.locationlivewallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import com.pirasalbe.locationlivewallpaper.data.Background
import com.pirasalbe.locationlivewallpaper.data.Fix
import com.pirasalbe.locationlivewallpaper.data.MapStyle
import com.pirasalbe.locationlivewallpaper.data.MapTheme
import com.pirasalbe.locationlivewallpaper.data.Net
import com.pirasalbe.locationlivewallpaper.data.OverlayDetails
import com.pirasalbe.locationlivewallpaper.data.OverlayPosition
import com.pirasalbe.locationlivewallpaper.data.OverlayStyle
import com.pirasalbe.locationlivewallpaper.data.Settings
import com.pirasalbe.locationlivewallpaper.data.weather.Weather
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

object Render {
    /** 1 = ~1x1 … 4 = 4x4+. Drives zoom level and how much text/detail is drawn. */
    fun sizeClass(
        widthDp: Int,
        heightDp: Int,
    ) = when (minOf(widthDp, heightDp)) {
        in 0..109 -> 1
        in 110..199 -> 2
        in 200..289 -> 3
        else -> 4
    }

    /** Rounded preview used by settings. Bitmap size is capped for memory friendliness. */
    fun draw(
        context: Context,
        settings: Settings,
        fix: Fix,
        widthDp: Int,
        heightDp: Int,
        backdrop: Bitmap? = null,
        ignoreStoredPhoto: Boolean = false,
    ): Bitmap {
        val density = context.resources.displayMetrics.density
        val scale = minOf(1f, 640f / (maxOf(widthDp, heightDp) * density))
        val densityUnit = density * scale
        val width = (widthDp * densityUnit).toInt().coerceAtLeast(64)
        val height = (heightDp * densityUnit).toInt().coerceAtLeast(64)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cornerRadius = 28 * densityUnit
        canvas.clipPath(
            Path().apply {
                addRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), cornerRadius, cornerRadius, Path.Direction.CW)
            },
        )
        paintScene(context, canvas, width, height, settings, fix, sizeClass(widthDp, heightDp), densityUnit, backdrop, ignoreStoredPhoto)
        return bitmap
    }

    /** Full-bleed wallpaper. Pixel dimensions are used as-is, so tiles stay sharp on high-density screens. */
    fun drawWallpaper(
        context: Context,
        settings: Settings,
        fix: Fix,
        width: Int,
        height: Int,
        backdrop: Bitmap? = null,
        ignoreStoredPhoto: Boolean = false,
    ): Bitmap {
        val densityUnit = context.resources.displayMetrics.density
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        paintScene(
            context, canvas, width, height, settings, fix,
            sizeClass(
                (width / densityUnit).toInt(),
                (height / densityUnit).toInt(),
            ),
            densityUnit, backdrop, ignoreStoredPhoto,
        )
        return bitmap
    }

    private fun paintScene(
        context: Context,
        canvas: Canvas,
        width: Int,
        height: Int,
        settings: Settings,
        fix: Fix,
        sizeClass: Int,
        densityUnit: Float,
        backdrop: Bitmap? = null,
        ignoreStoredPhoto: Boolean = false,
    ) {
        val mapStyle = settings.effectiveStyle(context)
        val dark =
            if (settings.earth) {
                true
            } else {
                when (settings.mapTheme) {
                    MapTheme.AUTO -> mapStyle.dark
                    MapTheme.LIGHT -> false
                    MapTheme.DARK -> true
                }
            }

        // A user photo is the backdrop. Map tiles are then blended over it so streets stay visible.
        // A Tasker preview may pass its own bitmap (or suppress the stored photo) without saving it.
        val hasPhoto = (backdrop != null || (!ignoreStoredPhoto && Background.has(context))) && (settings.earth || mapStyle != MapStyle.SAT)
        if (hasPhoto) {
            if (backdrop != null) {
                Background.composite(canvas, backdrop, width, height, settings.bgDim)
            } else {
                Background.draw(context, canvas, width, height, settings.bgDim)
            }
        }
        val blend =
            if (!hasPhoto) {
                null
            } else if (dark) {
                PorterDuff.Mode.SCREEN
            } else {
                PorterDuff.Mode.MULTIPLY
            }

        if (settings.earth) {
            Globe.draw(context, canvas, width, height, settings, fix)
        } else {
            MapTiles.draw(
                context, canvas, width, height, settings, fix, mapStyle, sizeClass, densityUnit, dark,
                fillBackground = !hasPhoto, blend = blend,
            )
        }
        Overlay.draw(context, canvas, width, height, densityUnit, sizeClass, fix, dark, settings, mapStyle)
    }
}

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
        val sn = sin(Math.toRadians(fix.lat)).coerceIn(-0.9999, 0.9999)
        val tx = (fix.lon + 180) / 360 * tileCount
        val ty = (0.5 - ln((1 + sn) / (1 - sn)) / (4 * PI)) * tileCount
        val tp = 256 * densityUnit // one tile = 256dp so map labels stay legible
        val x0 = floor(tx - width / 2 / tp).toInt()
        val x1 = floor(tx + width / 2 / tp).toInt()
        val y0 = floor(ty - height / 2 / tp).toInt()
        val y1 = floor(ty + height / 2 / tp).toInt()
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
                val dv = (channel(b) - channel(a)) / 255f
                return floatArrayOf(dv * .299f, dv * .587f, dv * .114f, 0f, channel(a).toFloat())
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
            val left = ((x - tx) * tp + width / 2).toFloat()
            val top = ((y - ty) * tp + height / 2).toFloat()
            canvas.drawBitmap(tile, null, RectF(left, top, left + tp, top + tp), paint)
        }
        pool.shutdown()
    }
}

object Globe {
    private class Tex(val pixels: IntArray, val width: Int, val height: Int)

    private const val WMS =
        "https://gibs.earthdata.nasa.gov/wms/epsg4326/best/wms.cgi?SERVICE=WMS&REQUEST=GetMap&VERSION=1.1.1" +
            "&STYLES=&SRS=EPSG:4326&BBOX=-180,-90,180,90&WIDTH=2048&HEIGHT=1024&FORMAT=image/jpeg&LAYERS="

    private fun tex(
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
        val base = tex(context, WMS + "BlueMarble_NextGeneration", 30L * 24 * 3600 * 1000)
        val day = LocalDate.now(ZoneOffset.UTC).minusDays(1)
        // Daily true-colour satellite composite includes real clouds; black swath gaps fall back to the base map.
        val cloud =
            if (settings.clouds) {
                tex(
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
        val cx = width / 2f - radius * nxPin.toFloat()
        val cy = height / 2f + radius * nyPin.toFloat()
        val out = IntArray(width * height)
        for (y in 0 until height) for (x in 0 until width) {
            val nx = (x - cx) / radius
            val ny = (cy - y) / radius
            val r2 = nx * nx + ny * ny
            if (r2 > 1f) continue
            val z = sqrt(1f - r2)
            val lat = asin((z * sinPhi0 + ny * cosPhi0).toDouble().coerceIn(-1.0, 1.0))
            val lon = lambda0 + atan2(nx.toDouble(), (z * cosPhi0 - ny * sinPhi0).toDouble())
            var texU = lon / (2 * PI) + 0.5
            texU -= floor(texU)
            val texV = (0.5 - lat / PI).coerceIn(0.0, 0.9999)
            var pixel = 0xFF0B1E3F.toInt()
            if (base != null) pixel = base.pixels[(texV * base.height).toInt() * base.width + (texU * base.width).toInt()]
            if (cloud != null) {
                val cloudPixel = cloud.pixels[(texV * cloud.height).toInt() * cloud.width + (texU * cloud.width).toInt()]
                if ((cloudPixel shr 16 and 255) + (cloudPixel shr 8 and 255) + (cloudPixel and 255) > 30) pixel = cloudPixel
            }
            val sh = 0.6f + 0.4f * sqrt(z) // limb darkening
            val r = ((pixel shr 16 and 255) * sh).toInt()
            val g = ((pixel shr 8 and 255) * sh).toInt()
            val b = ((pixel and 255) * sh).toInt()
            out[y * width + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val bitmap = Bitmap.createBitmap(out, width, height, Bitmap.Config.ARGB_8888)
        canvas.drawBitmap(bitmap, 0f, 0f, null)
        bitmap.recycle()
        val gp = Paint(Paint.ANTI_ALIAS_FLAG)
        gp.shader =
            RadialGradient(
                cx, cy, radius * 1.08f, intArrayOf(0, 0, 0x884FC3F7.toInt(), 0),
                floatArrayOf(0f, 0.92f, 0.955f, 1f), Shader.TileMode.CLAMP,
            )
        canvas.drawCircle(cx, cy, radius * 1.08f, gp)
    }
}

object Overlay {
    fun draw(
        context: Context,
        canvas: Canvas,
        width: Int,
        height: Int,
        densityUnit: Float,
        sizeClass: Int,
        fix: Fix,
        dark: Boolean,
        settings: Settings,
        mapStyle: MapStyle,
    ) {
        val cx = width / 2f
        val cy = height / 2f
        val pinRadius = (if (sizeClass == 1) 6f else 8f) * densityUnit
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val accent = if (dark) 0xFF8AB4F8.toInt() else 0xFF1A73E8.toInt()
        paint.color = (accent and 0xFFFFFF) or 0x44000000
        canvas.drawCircle(cx, cy, pinRadius * 2.6f, paint)
        paint.color = Color.WHITE
        canvas.drawCircle(cx, cy, pinRadius + 2 * densityUnit, paint)
        paint.color = accent
        canvas.drawCircle(cx, cy, pinRadius, paint)

        drawDetails(canvas, width, height, densityUnit, sizeClass, fix, dark, settings, mapStyle, paint)
        if (settings.weatherEnabled) drawWeather(context, canvas, width, height, densityUnit, dark, settings, paint)
    }

    private fun drawDetails(
        canvas: Canvas,
        width: Int,
        height: Int,
        densityUnit: Float,
        sizeClass: Int,
        fix: Fix,
        dark: Boolean,
        settings: Settings,
        mapStyle: MapStyle,
        paint: Paint,
    ) {
        val provider = mapStyle.keyProvider
        val needsKey = !settings.earth && provider != null && settings.key(provider).isBlank()
        // A missing key is always called out, even when details are off or the screen is small.
        val showDetails =
            needsKey ||
                when (settings.overlayDetails) {
                    OverlayDetails.ALWAYS -> true
                    OverlayDetails.NEVER -> false
                    OverlayDetails.AUTO -> sizeClass >= 2
                }
        if (!showDetails) return

        val lines = mutableListOf<String>()
        if (needsKey) {
            lines += "Add ${mapStyle.keyProvider?.label ?: "an"} API key in settings"
        } else {
            if (settings.overlayShowName && fix.name.isNotBlank()) lines += fix.name
            if (settings.overlayShowCoords) {
                val latDir = if (fix.lat >= 0) "N" else "S"
                val lonDir = if (fix.lon >= 0) "E" else "W"
                lines += String.format(Locale.US, "%.3f°%settings  %.3f°%settings", abs(fix.lat), latDir, abs(fix.lon), lonDir)
            }
            // Time and style share one line but can be turned off independently.
            val updated =
                buildList {
                    if (settings.overlayShowUpdated) {
                        add("Updated " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(fix.time)))
                    }
                    if (settings.overlayShowStyle) add(if (settings.earth) "Earth" else mapStyle.label)
                }.joinToString(" · ")
            if (updated.isNotBlank()) lines += updated
        }
        if (lines.isEmpty()) return
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)

        fun style(lineIndex: Int) {
            tp.textSize = (if (lineIndex == 0) 14f else 11f) * densityUnit
            tp.isFakeBoldText = lineIndex == 0
        }
        val margin = 12 * densityUnit
        val maxW = width - 2 * margin - 12 * densityUnit
        val shown =
            lines.mapIndexed { i, t ->
                style(i)
                TextUtils.ellipsize(t, tp, maxW, TextUtils.TruncateAt.END).toString()
            }
        val widths =
            shown.mapIndexed { i, t ->
                style(i)
                tp.measureText(t)
            }
        val lh = 17f * densityUnit
        val boxW = (widths.max() + 24 * densityUnit).coerceAtMost(width - 2 * margin)
        val boxH = lh * shown.size + 14 * densityUnit
        val rect =
            anchored(
                width,
                height,
                boxW,
                boxH,
                settings.overlayPosition,
                margin,
                settings.overlayOffsetX * densityUnit,
                settings.overlayOffsetY * densityUnit,
            )
        paint.style = Paint.Style.FILL
        paint.color = boxColor(settings.overlayStyle, dark)
        canvas.drawRoundRect(rect, 16 * densityUnit, 16 * densityUnit, paint)
        tp.color = textColor(dark)
        shown.forEachIndexed { i, txt ->
            style(i)
            canvas.drawText(txt, rect.left + 12 * densityUnit, rect.top + 7 * densityUnit + lh * (i + 0.8f), tp)
        }
    }

    private fun drawWeather(
        context: Context,
        canvas: Canvas,
        width: Int,
        height: Int,
        densityUnit: Float,
        dark: Boolean,
        settings: Settings,
        paint: Paint,
    ) {
        val data = Weather.cached(context) ?: return
        val temp = Weather.formatTemp(data.tempC, settings.weatherUnit)
        val tp =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 14f * densityUnit
                isFakeBoldText = true
                color = textColor(dark)
            }
        val margin = 12 * densityUnit
        val padH = 12 * densityUnit
        val icon = 17f * densityUnit
        val gap = 7 * densityUnit
        val textW = tp.measureText(temp)
        val boxW = padH * 2 + icon + gap + textW
        val boxH = 30f * densityUnit
        val rect =
            anchored(
                width,
                height,
                boxW,
                boxH,
                settings.weatherPosition,
                margin,
                settings.weatherOffsetX * densityUnit,
                settings.weatherOffsetY * densityUnit,
            )
        paint.style = Paint.Style.FILL
        paint.color = boxColor(settings.overlayStyle, dark)
        canvas.drawRoundRect(rect, boxH / 2, boxH / 2, paint)
        val iconCx = rect.left + padH + icon / 2
        val iconCy = rect.centerY()
        drawWeatherIcon(canvas, iconCx, iconCy, icon, data.condition, tp.color, paint)
        canvas.drawText(temp, iconCx + icon / 2 + gap, rect.centerY() - (tp.descent() + tp.ascent()) / 2, tp)
    }

    /** Places a box at one of the six anchors, then applies the manual offset and clamps it. */
    private fun anchored(
        width: Int,
        height: Int,
        boxW: Float,
        boxH: Float,
        pos: OverlayPosition,
        margin: Float,
        offX: Float,
        offY: Float,
    ): RectF {
        val cx = width / 2f
        var left =
            when (pos) {
                OverlayPosition.BOTTOM_START, OverlayPosition.TOP_START -> margin
                OverlayPosition.BOTTOM_END, OverlayPosition.TOP_END -> width - boxW - margin
                else -> cx - boxW / 2
            }
        var top =
            when (pos) {
                OverlayPosition.TOP_CENTER, OverlayPosition.TOP_START, OverlayPosition.TOP_END -> margin
                else -> height - boxH - margin
            }
        left = (left + offX).coerceIn(margin, (width - boxW - margin).coerceAtLeast(margin))
        top = (top + offY).coerceIn(margin, (height - boxH - margin).coerceAtLeast(margin))
        return RectF(left, top, left + boxW, top + boxH)
    }

    private fun boxColor(
        style: OverlayStyle,
        dark: Boolean,
    ): Int =
        when {
            style == OverlayStyle.SOLID -> if (dark) 0xFF1C1B1F.toInt() else 0xFFFFFFFF.toInt()
            dark -> 0xCC1C1B1F.toInt()
            else -> 0xE6FFFFFF.toInt()
        }

    private fun textColor(dark: Boolean) = if (dark) Color.WHITE else 0xFF1C1B1F.toInt()

    /** Simple vector weather glyphs drawn with canvas primitives (no bitmap assets). */
    private fun drawWeatherIcon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        cond: Weather.Condition,
        color: Int,
        paint: Paint,
    ) {
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.strokeWidth = size * 0.09f
        val pinRadius = size * 0.2f

        fun cloud(dy: Float = 0f) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(cx - pinRadius * 0.9f, cy + dy + pinRadius * 0.4f, pinRadius * 0.85f, paint)
            canvas.drawCircle(cx, cy + dy, pinRadius * 1.15f, paint)
            canvas.drawCircle(cx + pinRadius * 1.1f, cy + dy + pinRadius * 0.35f, pinRadius * 0.8f, paint)
            canvas.drawRoundRect(
                RectF(cx - pinRadius * 1.7f, cy + dy + pinRadius * 0.25f, cx + pinRadius * 1.6f, cy + dy + pinRadius * 1.05f),
                pinRadius * 0.6f,
                pinRadius * 0.6f,
                paint,
            )
        }

        fun sun() {
            paint.style = Paint.Style.STROKE
            canvas.drawCircle(cx, cy, pinRadius, paint)
            paint.style = Paint.Style.FILL
            for (i in 0 until 8) {
                val angle = Math.toRadians(i * 45.0)
                val x0 = cx + cos(angle).toFloat() * pinRadius * 1.35f
                val y0 = cy + sin(angle).toFloat() * pinRadius * 1.35f
                val x1 = cx + cos(angle).toFloat() * pinRadius * 1.75f
                val y1 = cy + sin(angle).toFloat() * pinRadius * 1.75f
                canvas.drawLine(x0, y0, x1, y1, paint)
            }
        }
        when (cond) {
            Weather.Condition.CLEAR -> sun()
            Weather.Condition.PARTLY -> {
                paint.style = Paint.Style.STROKE
                canvas.drawCircle(cx - pinRadius * 0.7f, cy - pinRadius * 0.7f, pinRadius * 0.7f, paint)
                cloud(dy = pinRadius * 0.3f)
            }
            Weather.Condition.CLOUD -> cloud()
            Weather.Condition.RAIN -> {
                cloud(dy = -pinRadius * 0.3f)
                paint.style = Paint.Style.STROKE
                for (i in -1..1) canvas.drawLine(
                    cx + i * pinRadius,
                    cy + pinRadius * 1.3f,
                    cx + i * pinRadius - pinRadius * 0.3f,
                    cy + pinRadius * 2.0f,
                    paint,
                )
            }
            Weather.Condition.SNOW -> {
                cloud(dy = -pinRadius * 0.3f)
                paint.style = Paint.Style.STROKE
                for (i in -1..1) {
                    val x = cx + i * pinRadius
                    val y = cy + pinRadius * 1.6f
                    canvas.drawLine(x - pinRadius * 0.25f, y, x + pinRadius * 0.25f, y, paint)
                    canvas.drawLine(x, y - pinRadius * 0.25f, x, y + pinRadius * 0.25f, paint)
                }
            }
            Weather.Condition.THUNDER -> {
                cloud(dy = -pinRadius * 0.3f)
                paint.style = Paint.Style.FILL
                canvas.drawPath(
                    Path().apply {
                        moveTo(cx + pinRadius * 0.2f, cy + pinRadius * 1.1f)
                        lineTo(cx - pinRadius * 0.5f, cy + pinRadius * 2.0f)
                        lineTo(cx + pinRadius * 0.05f, cy + pinRadius * 2.0f)
                        lineTo(cx - pinRadius * 0.25f, cy + pinRadius * 2.7f)
                        lineTo(cx + pinRadius * 0.7f, cy + pinRadius * 1.7f)
                        lineTo(cx + pinRadius * 0.15f, cy + pinRadius * 1.7f)
                        close()
                    },
                    paint,
                )
            }
            Weather.Condition.FOG -> {
                paint.style = Paint.Style.STROKE
                for (i in -1..1) canvas.drawLine(
                    cx - pinRadius * 1.6f,
                    cy + i * pinRadius * 0.8f,
                    cx + pinRadius * 1.6f,
                    cy + i * pinRadius * 0.8f,
                    paint,
                )
            }
        }
    }
}
