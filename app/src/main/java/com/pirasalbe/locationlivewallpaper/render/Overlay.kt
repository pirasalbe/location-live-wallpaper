package com.pirasalbe.locationlivewallpaper.render

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import com.pirasalbe.locationlivewallpaper.R
import com.pirasalbe.locationlivewallpaper.data.Fix
import com.pirasalbe.locationlivewallpaper.data.MapStyle
import com.pirasalbe.locationlivewallpaper.data.OverlayDetails
import com.pirasalbe.locationlivewallpaper.data.OverlayPosition
import com.pirasalbe.locationlivewallpaper.data.OverlayStyle
import com.pirasalbe.locationlivewallpaper.data.Settings
import com.pirasalbe.locationlivewallpaper.data.weather.Weather
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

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
        val centerX = width / 2f
        val centerY = height / 2f
        val pinRadius = (if (sizeClass == 1) 6f else 8f) * densityUnit
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val accent = if (dark) 0xFF8AB4F8.toInt() else 0xFF1A73E8.toInt()
        paint.color = (accent and 0xFFFFFF) or 0x44000000
        canvas.drawCircle(centerX, centerY, pinRadius * 2.6f, paint)
        paint.color = Color.WHITE
        canvas.drawCircle(centerX, centerY, pinRadius + 2 * densityUnit, paint)
        paint.color = accent
        canvas.drawCircle(centerX, centerY, pinRadius, paint)

        drawDetails(context, canvas, width, height, densityUnit, sizeClass, fix, dark, settings, mapStyle, paint)
        if (settings.weatherEnabled) drawWeather(context, canvas, width, height, densityUnit, dark, settings, paint)
    }

    private fun drawDetails(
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
            lines +=
                context.getString(
                    R.string.add_api_key_in_settings,
                    mapStyle.keyProvider?.let { context.getString(it.labelRes) }.orEmpty(),
                )
        } else {
            if (settings.overlayShowName && fix.name.isNotBlank()) lines += fix.name
            if (settings.overlayShowCoords) {
                val latDir = if (fix.lat >= 0) "N" else "S"
                val lonDir = if (fix.lon >= 0) "E" else "W"
                lines += String.format(Locale.US, "%.3f°%s  %.3f°%s", abs(fix.lat), latDir, abs(fix.lon), lonDir)
            }
            // Time and style share one line but can be turned off independently.
            val updated =
                buildList {
                    if (settings.overlayShowUpdated) {
                        add(
                            context.getString(
                                R.string.updated_at,
                                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(fix.time)),
                            ),
                        )
                    }
                    if (settings.overlayShowStyle) {
                        add(if (settings.earth) context.getString(R.string.earth) else context.getString(mapStyle.labelRes))
                    }
                }.joinToString(" · ")
            if (updated.isNotBlank()) lines += updated
        }
        if (lines.isEmpty()) return
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)

        fun style(lineIndex: Int) {
            textPaint.textSize = (if (lineIndex == 0) 14f else 11f) * densityUnit
            textPaint.isFakeBoldText = lineIndex == 0
        }
        val margin = 12 * densityUnit
        val maxW = width - 2 * margin - 12 * densityUnit
        val shown =
            lines.mapIndexed { i, t ->
                style(i)
                TextUtils.ellipsize(t, textPaint, maxW, TextUtils.TruncateAt.END).toString()
            }
        val widths =
            shown.mapIndexed { i, t ->
                style(i)
                textPaint.measureText(t)
            }
        val lineHeight = 17f * densityUnit
        val boxW = (widths.max() + 24 * densityUnit).coerceAtMost(width - 2 * margin)
        val boxH = lineHeight * shown.size + 14 * densityUnit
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
        textPaint.color = textColor(dark)
        shown.forEachIndexed { i, txt ->
            style(i)
            canvas.drawText(txt, rect.left + 12 * densityUnit, rect.top + 7 * densityUnit + lineHeight * (i + 0.8f), textPaint)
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
        val textPaint =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 14f * densityUnit
                isFakeBoldText = true
                color = textColor(dark)
            }
        val margin = 12 * densityUnit
        val padH = 12 * densityUnit
        val icon = 17f * densityUnit
        val gap = 7 * densityUnit
        val textW = textPaint.measureText(temp)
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
        drawWeatherIcon(canvas, iconCx, iconCy, icon, data.condition, textPaint.color, paint)
        canvas.drawText(temp, iconCx + icon / 2 + gap, rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2, textPaint)
    }

    /** Places a box at one of the six anchors, then applies the manual offset and clamps it. */
    internal fun anchored(
        width: Int,
        height: Int,
        boxW: Float,
        boxH: Float,
        pos: OverlayPosition,
        margin: Float,
        offX: Float,
        offY: Float,
    ): RectF {
        val centerX = width / 2f
        var left =
            when (pos) {
                OverlayPosition.BOTTOM_START, OverlayPosition.TOP_START -> margin
                OverlayPosition.BOTTOM_END, OverlayPosition.TOP_END -> width - boxW - margin
                else -> centerX - boxW / 2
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
        centerX: Float,
        centerY: Float,
        size: Float,
        cond: Weather.Condition,
        color: Int,
        paint: Paint,
    ) {
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.strokeWidth = size * 0.09f
        val pinRadius = size * 0.2f

        fun cloud(yOffset: Float = 0f) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(centerX - pinRadius * 0.9f, centerY + yOffset + pinRadius * 0.4f, pinRadius * 0.85f, paint)
            canvas.drawCircle(centerX, centerY + yOffset, pinRadius * 1.15f, paint)
            canvas.drawCircle(centerX + pinRadius * 1.1f, centerY + yOffset + pinRadius * 0.35f, pinRadius * 0.8f, paint)
            canvas.drawRoundRect(
                RectF(
                    centerX - pinRadius * 1.7f,
                    centerY + yOffset + pinRadius * 0.25f,
                    centerX + pinRadius * 1.6f,
                    centerY + yOffset + pinRadius * 1.05f,
                ),
                pinRadius * 0.6f,
                pinRadius * 0.6f,
                paint,
            )
        }

        fun sun() {
            paint.style = Paint.Style.STROKE
            canvas.drawCircle(centerX, centerY, pinRadius, paint)
            paint.style = Paint.Style.FILL
            for (i in 0 until 8) {
                val angle = Math.toRadians(i * 45.0)
                val x0 = centerX + cos(angle).toFloat() * pinRadius * 1.35f
                val y0 = centerY + sin(angle).toFloat() * pinRadius * 1.35f
                val x1 = centerX + cos(angle).toFloat() * pinRadius * 1.75f
                val y1 = centerY + sin(angle).toFloat() * pinRadius * 1.75f
                canvas.drawLine(x0, y0, x1, y1, paint)
            }
        }
        when (cond) {
            Weather.Condition.CLEAR -> sun()
            Weather.Condition.PARTLY -> {
                paint.style = Paint.Style.STROKE
                canvas.drawCircle(centerX - pinRadius * 0.7f, centerY - pinRadius * 0.7f, pinRadius * 0.7f, paint)
                cloud(yOffset = pinRadius * 0.3f)
            }
            Weather.Condition.CLOUD -> cloud()
            Weather.Condition.RAIN -> {
                cloud(yOffset = -pinRadius * 0.3f)
                paint.style = Paint.Style.STROKE
                for (i in -1..1) canvas.drawLine(
                    centerX + i * pinRadius,
                    centerY + pinRadius * 1.3f,
                    centerX + i * pinRadius - pinRadius * 0.3f,
                    centerY + pinRadius * 2.0f,
                    paint,
                )
            }
            Weather.Condition.SNOW -> {
                cloud(yOffset = -pinRadius * 0.3f)
                paint.style = Paint.Style.STROKE
                for (i in -1..1) {
                    val x = centerX + i * pinRadius
                    val y = centerY + pinRadius * 1.6f
                    canvas.drawLine(x - pinRadius * 0.25f, y, x + pinRadius * 0.25f, y, paint)
                    canvas.drawLine(x, y - pinRadius * 0.25f, x, y + pinRadius * 0.25f, paint)
                }
            }
            Weather.Condition.THUNDER -> {
                cloud(yOffset = -pinRadius * 0.3f)
                paint.style = Paint.Style.FILL
                canvas.drawPath(
                    Path().apply {
                        moveTo(centerX + pinRadius * 0.2f, centerY + pinRadius * 1.1f)
                        lineTo(centerX - pinRadius * 0.5f, centerY + pinRadius * 2.0f)
                        lineTo(centerX + pinRadius * 0.05f, centerY + pinRadius * 2.0f)
                        lineTo(centerX - pinRadius * 0.25f, centerY + pinRadius * 2.7f)
                        lineTo(centerX + pinRadius * 0.7f, centerY + pinRadius * 1.7f)
                        lineTo(centerX + pinRadius * 0.15f, centerY + pinRadius * 1.7f)
                        close()
                    },
                    paint,
                )
            }
            Weather.Condition.FOG -> {
                paint.style = Paint.Style.STROKE
                for (i in -1..1) canvas.drawLine(
                    centerX - pinRadius * 1.6f,
                    centerY + i * pinRadius * 0.8f,
                    centerX + pinRadius * 1.6f,
                    centerY + i * pinRadius * 0.8f,
                    paint,
                )
            }
        }
    }
}
