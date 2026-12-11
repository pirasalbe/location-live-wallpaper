package com.pirasalbe.locationlivewallpaper.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RectF
import com.pirasalbe.locationlivewallpaper.data.Background
import com.pirasalbe.locationlivewallpaper.data.Fix
import com.pirasalbe.locationlivewallpaper.data.MapStyle
import com.pirasalbe.locationlivewallpaper.data.MapTheme
import com.pirasalbe.locationlivewallpaper.data.Settings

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
