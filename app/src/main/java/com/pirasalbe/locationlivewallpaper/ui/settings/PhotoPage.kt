package com.pirasalbe.locationlivewallpaper.ui.settings

import android.widget.LinearLayout
import android.widget.ScrollView
import com.google.android.material.button.MaterialButton
import com.pirasalbe.locationlivewallpaper.WallpaperBus
import com.pirasalbe.locationlivewallpaper.data.AppLog
import com.pirasalbe.locationlivewallpaper.data.Background
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.ui.SettingsActivity
import com.pirasalbe.locationlivewallpaper.ui.widgets.SliderRow
import com.pirasalbe.locationlivewallpaper.ui.widgets.dp
import kotlin.math.roundToInt
import com.google.android.material.R as M

internal fun SettingsActivity.buildPhotoPage(): ScrollView {
    val content = pageContent()

    content.addView(title("Background photo", top = 0))
    photoInfo = body("")
    content.addView(photoInfo)
    val choosePhoto =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = "Choose photo"
            setOnClickListener {
                photoTargetProfileId = Prefs.activeProfileId(this@buildPhotoPage)
                runCatching { pickPhoto.launch(arrayOf("image/*")) }
                    .onFailure { AppLog.w("Settings", "Could not open photo picker", it) }
            }
        }
    content.addView(choosePhoto, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    removePhoto =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = "Remove photo"
            setOnClickListener {
                Background.clear(this@buildPhotoPage)
                previewBackdrop = null
                previewOwnsStoredPhoto = false
                Prefs.setProfilePhoto(this@buildPhotoPage, Prefs.activeProfileId(this@buildPhotoPage), null)
                WallpaperBus.colorsChanged?.invoke()
                syncBackground()
                schedulePreview()
                refreshWallpaper()
            }
        }
    content.addView(removePhoto, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    content.addView(
        SliderRow(
            this,
            "Photo dimming",
            0f,
            Prefs.BG_DIM_MAX.toFloat(),
            5f,
            bgDim.toFloat(),
            "%",
            format = { it.roundToInt().toString() },
        ) {
            it?.let { value ->
                bgDim = value.roundToInt()
                schedulePreview()
            }
        },
    )
    content.addView(
        body(
            "The photo is drawn first, then map tiles are blended over it: light styles use multiply, dark styles use screen." +
                "Satellite imagery stays opaque. Changing the photo also refreshes the system Material You colors; changing the map" +
                "style does not.",
        )
            .apply { setPadding(0, dp(4), 0, 0) },
    )

    return pageScroll(content)
}

internal fun SettingsActivity.syncBackground() {
    val has = Background.has(this)
    photoInfo.text = if (has) "A photo is used behind the map." else "No photo yet. Pick one to use it behind the map."
    photoInfo.alpha = 0.72f
    removePhoto.isEnabled = has
}
