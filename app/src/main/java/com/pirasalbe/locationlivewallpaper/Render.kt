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
        wDp: Int,
        hDp: Int,
    ) = when (minOf(wDp, hDp)) {
        in 0..109 -> 1
        in 110..199 -> 2
        in 200..289 -> 3
        else -> 4
    }

    /** Rounded preview used by settings. Bitmap size is capped for memory friendliness. */
    fun draw(
        c: Context,
        s: Settings,
        f: Fix,
        wDp: Int,
        hDp: Int,
        backdrop: Bitmap? = null,
        ignoreStoredPhoto: Boolean = false,
    ): Bitmap {
        val d = c.resources.displayMetrics.density
        val k = minOf(1f, 640f / (maxOf(wDp, hDp) * d))
        val u = d * k
        val w = (wDp * u).toInt().coerceAtLeast(64)
        val h = (hDp * u).toInt().coerceAtLeast(64)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val r = 28 * u
        cv.clipPath(
            Path().apply {
                addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, Path.Direction.CW)
            },
        )
        paintScene(c, cv, w, h, s, f, sizeClass(wDp, hDp), u, backdrop, ignoreStoredPhoto)
        return bmp
    }

    /** Full-bleed wallpaper. Pixel dimensions are used as-is, so tiles stay sharp on high-density screens. */
    fun drawWallpaper(
        c: Context,
        s: Settings,
        f: Fix,
        w: Int,
        h: Int,
        backdrop: Bitmap? = null,
        ignoreStoredPhoto: Boolean = false,
    ): Bitmap {
        val u = c.resources.displayMetrics.density
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        paintScene(c, cv, w, h, s, f, sizeClass((w / u).toInt(), (h / u).toInt()), u, backdrop, ignoreStoredPhoto)
        return bmp
    }

    private fun paintScene(
        c: Context,
        cv: Canvas,
        w: Int,
        h: Int,
        s: Settings,
        f: Fix,
        cls: Int,
        u: Float,
        backdrop: Bitmap? = null,
        ignoreStoredPhoto: Boolean = false,
    ) {
        val st = s.effectiveStyle(c)
        val dark =
            if (s.earth) {
                true
            } else {
                when (s.mapTheme) {
                    MapTheme.AUTO -> st.dark
                    MapTheme.LIGHT -> false
                    MapTheme.DARK -> true
                }
            }

        // A user photo is the backdrop. Map tiles are then blended over it so streets stay visible.
        // A Tasker preview may pass its own bitmap (or suppress the stored photo) without saving it.
        val hasPhoto = (backdrop != null || (!ignoreStoredPhoto && Background.has(c))) && (s.earth || st != MapStyle.SAT)
        if (hasPhoto) {
            if (backdrop != null) {
                Background.composite(cv, backdrop, w, h, s.bgDim)
            } else {
                Background.draw(c, cv, w, h, s.bgDim)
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

        if (s.earth) {
            Globe.draw(c, cv, w, h, s, f)
        } else {
            MapTiles.draw(
                c, cv, w, h, s, f, st, cls, u, dark,
                fillBackground = !hasPhoto, blend = blend,
            )
        }
        Overlay.draw(c, cv, w, h, u, cls, f, dark, s, st)
    }
}

object MapTiles {
    fun draw(
        c: Context,
        cv: Canvas,
        w: Int,
        h: Int,
        s: Settings,
        f: Fix,
        st: MapStyle,
        cls: Int,
        u: Float,
        dark: Boolean,
        fillBackground: Boolean = true,
        blend: PorterDuff.Mode? = null,
    ) {
        if (fillBackground) cv.drawColor(if (dark) 0xFF202124.toInt() else 0xFFE8EAED.toInt())
        val z =
            when (cls) {
                1 -> 12
                2 -> 14
                else -> 15
            }
        val n = (1 shl z).toDouble()
        val sn = sin(Math.toRadians(f.lat)).coerceIn(-0.9999, 0.9999)
        val tx = (f.lon + 180) / 360 * n
        val ty = (0.5 - ln((1 + sn) / (1 - sn)) / (4 * PI)) * n
        val tp = 256 * u // one tile = 256dp so map labels stay legible
        val x0 = floor(tx - w / 2 / tp).toInt()
        val x1 = floor(tx + w / 2 / tp).toInt()
        val y0 = floor(ty - h / 2 / tp).toInt()
        val y1 = floor(ty + h / 2 / tp).toInt()
        val key = s.key(st.keyProvider).trim()
        val pool = Executors.newFixedThreadPool(6)
        val jobs = mutableListOf<Triple<Int, Int, Future<Bitmap?>>>()
        // Styles that need a key are left as the plain background until the user supplies one.
        if (st.keyProvider == null || key.isNotEmpty()) {
            for (x in x0..x1) for (y in y0..y1) {
                if (y < 0 || y >= n) continue
                val url =
                    st.url.replace("{z}", "$z").replace("{x}", "${Math.floorMod(x, n.toInt())}")
                        .replace("{y}", "$y").replace("{key}", key)
                jobs +=
                    Triple(
                        x, y,
                        pool.submit(
                            Callable<Bitmap?> {
                                Net.get(c, url, 7L * 24 * 3600 * 1000)?.let { BitmapFactory.decodeFile(it.path) }
                            },
                        ),
                    )
            }
        }
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        st.duo?.let { (a, b) ->
            fun row(g: (Int) -> Int): FloatArray {
                val dv = (g(b) - g(a)) / 255f
                return floatArrayOf(dv * .299f, dv * .587f, dv * .114f, 0f, g(a).toFloat())
            }
            paint.colorFilter =
                ColorMatrixColorFilter(
                    ColorMatrix(
                        row { Color.red(it) } + row { Color.green(it) } + row { Color.blue(it) } + floatArrayOf(0f, 0f, 0f, 1f, 0f),
                    ),
                )
        }
        // MULTIPLY lets a light basemap's white background fall away over a photo; SCREEN does the
        // same for dark basemaps. Satellite imagery is opaque and stays as-is.
        if (blend != null) paint.xfermode = PorterDuffXfermode(blend)
        for ((x, y, fut) in jobs) {
            val b = fut.get() ?: continue
            val l = ((x - tx) * tp + w / 2).toFloat()
            val t = ((y - ty) * tp + h / 2).toFloat()
            cv.drawBitmap(b, null, RectF(l, t, l + tp, t + tp), paint)
        }
        pool.shutdown()
    }
}

object Globe {
    private class Tex(val px: IntArray, val w: Int, val h: Int)

    private const val WMS =
        "https://gibs.earthdata.nasa.gov/wms/epsg4326/best/wms.cgi?SERVICE=WMS&REQUEST=GetMap&VERSION=1.1.1" +
            "&STYLES=&SRS=EPSG:4326&BBOX=-180,-90,180,90&WIDTH=2048&HEIGHT=1024&FORMAT=image/jpeg&LAYERS="

    private fun tex(
        c: Context,
        url: String,
        maxAge: Long,
    ): Tex? {
        val b = Net.get(c, url, maxAge)?.let { BitmapFactory.decodeFile(it.path) } ?: return null
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        return Tex(px, b.width, b.height).also { b.recycle() }
    }

    /** Orthographic globe, rendered per-pixel from an equirectangular texture. Transparent "space" so it blends into the wallpaper. */
    fun draw(
        c: Context,
        cv: Canvas,
        w: Int,
        h: Int,
        s: Settings,
        f: Fix,
    ) {
        val base = tex(c, WMS + "BlueMarble_NextGeneration", 30L * 24 * 3600 * 1000)
        val day = LocalDate.now(ZoneOffset.UTC).minusDays(1)
        // Daily true-colour satellite composite includes real clouds; black swath gaps fall back to the base map.
        val cloud = if (s.clouds) tex(c, WMS + "MODIS_Terra_CorrectedReflectance_TrueColor&TIME=$day", 6L * 3600 * 1000) else null
        val radius = minOf(w, h) / 2f * s.zoom * 0.92f
        val spin = Math.toRadians(s.spin.toDouble())
        val lam0 = Math.toRadians(f.lon) - spin
        val phi = Math.toRadians(f.lat)
        val phi0 = Math.toRadians((f.lat - s.tilt).coerceIn(-89.0, 89.0))
        val sP = sin(phi0).toFloat()
        val cP = cos(phi0).toFloat()
        // Offset the projection so the location stays centred while the globe is viewed from the side.
        val nxPin = cos(phi) * sin(spin)
        val nyPin = cos(phi0) * sin(phi) - sin(phi0) * cos(phi) * cos(spin)
        val cx = w / 2f - radius * nxPin.toFloat()
        val cy = h / 2f + radius * nyPin.toFloat()
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val nx = (x - cx) / radius
            val ny = (cy - y) / radius
            val r2 = nx * nx + ny * ny
            if (r2 > 1f) continue
            val z = sqrt(1f - r2)
            val lat = asin((z * sP + ny * cP).toDouble().coerceIn(-1.0, 1.0))
            val lon = lam0 + atan2(nx.toDouble(), (z * cP - ny * sP).toDouble())
            var u = lon / (2 * PI) + 0.5
            u -= floor(u)
            val v = (0.5 - lat / PI).coerceIn(0.0, 0.9999)
            var p = 0xFF0B1E3F.toInt()
            if (base != null) p = base.px[(v * base.h).toInt() * base.w + (u * base.w).toInt()]
            if (cloud != null) {
                val q = cloud.px[(v * cloud.h).toInt() * cloud.w + (u * cloud.w).toInt()]
                if ((q shr 16 and 255) + (q shr 8 and 255) + (q and 255) > 30) p = q
            }
            val sh = 0.6f + 0.4f * sqrt(z) // limb darkening
            val r = ((p shr 16 and 255) * sh).toInt()
            val g = ((p shr 8 and 255) * sh).toInt()
            val b = ((p and 255) * sh).toInt()
            out[y * w + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val bmp = Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
        cv.drawBitmap(bmp, 0f, 0f, null)
        bmp.recycle()
        val gp = Paint(Paint.ANTI_ALIAS_FLAG)
        gp.shader =
            RadialGradient(
                cx, cy, radius * 1.08f, intArrayOf(0, 0, 0x884FC3F7.toInt(), 0),
                floatArrayOf(0f, 0.92f, 0.955f, 1f), Shader.TileMode.CLAMP,
            )
        cv.drawCircle(cx, cy, radius * 1.08f, gp)
    }
}

object Overlay {
    fun draw(
        c: Context,
        cv: Canvas,
        w: Int,
        h: Int,
        u: Float,
        cls: Int,
        f: Fix,
        dark: Boolean,
        s: Settings,
        st: MapStyle,
    ) {
        val cx = w / 2f
        val cy = h / 2f
        val r = (if (cls == 1) 6f else 8f) * u
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val accent = if (dark) 0xFF8AB4F8.toInt() else 0xFF1A73E8.toInt()
        p.color = (accent and 0xFFFFFF) or 0x44000000
        cv.drawCircle(cx, cy, r * 2.6f, p)
        p.color = Color.WHITE
        cv.drawCircle(cx, cy, r + 2 * u, p)
        p.color = accent
        cv.drawCircle(cx, cy, r, p)

        drawDetails(cv, w, h, u, cls, f, dark, s, st, p)
        if (s.weatherEnabled) drawWeather(c, cv, w, h, u, dark, s, p)
    }

    private fun drawDetails(
        cv: Canvas,
        w: Int,
        h: Int,
        u: Float,
        cls: Int,
        f: Fix,
        dark: Boolean,
        s: Settings,
        st: MapStyle,
        p: Paint,
    ) {
        val provider = st.keyProvider
        val needsKey = !s.earth && provider != null && s.key(provider).isBlank()
        // A missing key is always called out, even when details are off or the screen is small.
        val showDetails =
            needsKey ||
                when (s.overlayDetails) {
                    OverlayDetails.ALWAYS -> true
                    OverlayDetails.NEVER -> false
                    OverlayDetails.AUTO -> cls >= 2
                }
        if (!showDetails) return

        val lines = mutableListOf<String>()
        if (needsKey) {
            lines += "Add ${st.keyProvider?.label ?: "an"} API key in settings"
        } else {
            if (s.overlayShowName && f.name.isNotBlank()) lines += f.name
            if (s.overlayShowCoords) {
                val latDir = if (f.lat >= 0) "N" else "S"
                val lonDir = if (f.lon >= 0) "E" else "W"
                lines += String.format(Locale.US, "%.3f°%s  %.3f°%s", abs(f.lat), latDir, abs(f.lon), lonDir)
            }
            // Time and style share one line but can be turned off independently.
            val updated =
                buildList {
                    if (s.overlayShowUpdated) {
                        add("Updated " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(f.time)))
                    }
                    if (s.overlayShowStyle) add(if (s.earth) "Earth" else st.label)
                }.joinToString(" · ")
            if (updated.isNotBlank()) lines += updated
        }
        if (lines.isEmpty()) return
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)

        fun style(i: Int) {
            tp.textSize = (if (i == 0) 14f else 11f) * u
            tp.isFakeBoldText = i == 0
        }
        val margin = 12 * u
        val maxW = w - 2 * margin - 12 * u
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
        val lh = 17f * u
        val boxW = (widths.max() + 24 * u).coerceAtMost(w - 2 * margin)
        val boxH = lh * shown.size + 14 * u
        val rect = anchored(w, h, boxW, boxH, s.overlayPosition, margin, s.overlayOffsetX * u, s.overlayOffsetY * u)
        p.style = Paint.Style.FILL
        p.color = boxColor(s.overlayStyle, dark)
        cv.drawRoundRect(rect, 16 * u, 16 * u, p)
        tp.color = textColor(dark)
        shown.forEachIndexed { i, txt ->
            style(i)
            cv.drawText(txt, rect.left + 12 * u, rect.top + 7 * u + lh * (i + 0.8f), tp)
        }
    }

    private fun drawWeather(
        c: Context,
        cv: Canvas,
        w: Int,
        h: Int,
        u: Float,
        dark: Boolean,
        s: Settings,
        p: Paint,
    ) {
        val data = Weather.cached(c) ?: return
        val temp = Weather.formatTemp(data.tempC, s.weatherUnit)
        val tp =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 14f * u
                isFakeBoldText = true
                color = textColor(dark)
            }
        val margin = 12 * u
        val padH = 12 * u
        val icon = 17f * u
        val gap = 7 * u
        val textW = tp.measureText(temp)
        val boxW = padH * 2 + icon + gap + textW
        val boxH = 30f * u
        val rect = anchored(w, h, boxW, boxH, s.weatherPosition, margin, s.weatherOffsetX * u, s.weatherOffsetY * u)
        p.style = Paint.Style.FILL
        p.color = boxColor(s.overlayStyle, dark)
        cv.drawRoundRect(rect, boxH / 2, boxH / 2, p)
        val iconCx = rect.left + padH + icon / 2
        val iconCy = rect.centerY()
        drawWeatherIcon(cv, iconCx, iconCy, icon, data.condition, tp.color, p)
        cv.drawText(temp, iconCx + icon / 2 + gap, rect.centerY() - (tp.descent() + tp.ascent()) / 2, tp)
    }

    /** Places a box at one of the six anchors, then applies the manual offset and clamps it. */
    private fun anchored(
        w: Int,
        h: Int,
        boxW: Float,
        boxH: Float,
        pos: OverlayPosition,
        margin: Float,
        offX: Float,
        offY: Float,
    ): RectF {
        val cx = w / 2f
        var l =
            when (pos) {
                OverlayPosition.BOTTOM_START, OverlayPosition.TOP_START -> margin
                OverlayPosition.BOTTOM_END, OverlayPosition.TOP_END -> w - boxW - margin
                else -> cx - boxW / 2
            }
        var t =
            when (pos) {
                OverlayPosition.TOP_CENTER, OverlayPosition.TOP_START, OverlayPosition.TOP_END -> margin
                else -> h - boxH - margin
            }
        l = (l + offX).coerceIn(margin, (w - boxW - margin).coerceAtLeast(margin))
        t = (t + offY).coerceIn(margin, (h - boxH - margin).coerceAtLeast(margin))
        return RectF(l, t, l + boxW, t + boxH)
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
        cv: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        cond: Weather.Condition,
        color: Int,
        p: Paint,
    ) {
        p.style = Paint.Style.FILL
        p.color = color
        p.strokeWidth = size * 0.09f
        val r = size * 0.2f

        fun cloud(dy: Float = 0f) {
            p.style = Paint.Style.FILL
            cv.drawCircle(cx - r * 0.9f, cy + dy + r * 0.4f, r * 0.85f, p)
            cv.drawCircle(cx, cy + dy, r * 1.15f, p)
            cv.drawCircle(cx + r * 1.1f, cy + dy + r * 0.35f, r * 0.8f, p)
            cv.drawRoundRect(RectF(cx - r * 1.7f, cy + dy + r * 0.25f, cx + r * 1.6f, cy + dy + r * 1.05f), r * 0.6f, r * 0.6f, p)
        }

        fun sun() {
            p.style = Paint.Style.STROKE
            cv.drawCircle(cx, cy, r, p)
            p.style = Paint.Style.FILL
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                val x0 = cx + cos(a).toFloat() * r * 1.35f
                val y0 = cy + sin(a).toFloat() * r * 1.35f
                val x1 = cx + cos(a).toFloat() * r * 1.75f
                val y1 = cy + sin(a).toFloat() * r * 1.75f
                cv.drawLine(x0, y0, x1, y1, p)
            }
        }
        when (cond) {
            Weather.Condition.CLEAR -> sun()
            Weather.Condition.PARTLY -> {
                p.style = Paint.Style.STROKE
                cv.drawCircle(cx - r * 0.7f, cy - r * 0.7f, r * 0.7f, p)
                cloud(dy = r * 0.3f)
            }
            Weather.Condition.CLOUD -> cloud()
            Weather.Condition.RAIN -> {
                cloud(dy = -r * 0.3f)
                p.style = Paint.Style.STROKE
                for (i in -1..1) cv.drawLine(cx + i * r, cy + r * 1.3f, cx + i * r - r * 0.3f, cy + r * 2.0f, p)
            }
            Weather.Condition.SNOW -> {
                cloud(dy = -r * 0.3f)
                p.style = Paint.Style.STROKE
                for (i in -1..1) {
                    val x = cx + i * r
                    val y = cy + r * 1.6f
                    cv.drawLine(x - r * 0.25f, y, x + r * 0.25f, y, p)
                    cv.drawLine(x, y - r * 0.25f, x, y + r * 0.25f, p)
                }
            }
            Weather.Condition.THUNDER -> {
                cloud(dy = -r * 0.3f)
                p.style = Paint.Style.FILL
                cv.drawPath(
                    Path().apply {
                        moveTo(cx + r * 0.2f, cy + r * 1.1f)
                        lineTo(cx - r * 0.5f, cy + r * 2.0f)
                        lineTo(cx + r * 0.05f, cy + r * 2.0f)
                        lineTo(cx - r * 0.25f, cy + r * 2.7f)
                        lineTo(cx + r * 0.7f, cy + r * 1.7f)
                        lineTo(cx + r * 0.15f, cy + r * 1.7f)
                        close()
                    },
                    p,
                )
            }
            Weather.Condition.FOG -> {
                p.style = Paint.Style.STROKE
                for (i in -1..1) cv.drawLine(cx - r * 1.6f, cy + i * r * 0.8f, cx + r * 1.6f, cy + i * r * 0.8f, p)
            }
        }
    }
}
