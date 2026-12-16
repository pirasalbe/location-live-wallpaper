package com.pirasalbe.locationlivewallpaper.ui.settings

import android.widget.LinearLayout
import android.widget.ScrollView
import com.google.android.material.button.MaterialButton
import com.pirasalbe.locationlivewallpaper.R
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

    content.addView(title(getString(R.string.background_photo), top = 0))
    photoInfo = body(getString(R.string.text))
    content.addView(photoInfo)
    val choosePhoto =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = getString(R.string.choose_photo)
            setOnClickListener {
                photoTargetProfileId = selectedProfileId
                runCatching { pickPhoto.launch(arrayOf("image/*")) }
                    .onFailure { AppLog.w("Settings", "Could not open photo picker", it) }
            }
        }
    content.addView(choosePhoto, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    removePhoto =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = getString(R.string.remove_photo)
            setOnClickListener {
                val target = selectedProfileId
                Prefs.setProfilePhoto(this@buildPhotoPage, target, null)
                if (target == Prefs.activeProfileId(this@buildPhotoPage)) {
                    // Only the active profile owns the stored backdrop.
                    Background.clear(this@buildPhotoPage)
                    WallpaperBus.colorsChanged?.invoke()
                    refreshWallpaper()
                }
                // The preview shows the selected profile: drop its photo now.
                previewBackdrop = null
                previewOwnsStoredPhoto = false
                syncBackground()
                schedulePreview()
            }
        }
    content.addView(removePhoto, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    content.addView(
        SliderRow(
            this,
            getString(R.string.photo_dimming),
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
            getString(R.string.photo_blend_description),
        )
            .apply { setPadding(0, dp(4), 0, 0) },
    )

    return pageScroll(content)
}

internal fun SettingsActivity.syncBackground() {
    val selected = selectedProfile()
    // The stored backdrop belongs to the active profile; a draft only has its pointer.
    val has = selected.photoUri != null || (selected.id == Prefs.activeProfileId(this) && Background.has(this))
    photoInfo.text = if (has) getString(R.string.photo_used) else getString(R.string.photo_none)
    photoInfo.alpha = 0.72f
    removePhoto.isEnabled = has
}
