package com.pirasalbe.locationlivewallpaper.ui.settings

import android.widget.LinearLayout
import android.widget.ScrollView
import com.google.android.material.button.MaterialButton
import com.pirasalbe.locationlivewallpaper.R
import com.pirasalbe.locationlivewallpaper.ui.SettingsActivity
import com.pirasalbe.locationlivewallpaper.ui.widgets.dp
import com.google.android.material.R as M

internal fun SettingsActivity.buildInfoPage(): ScrollView {
    val content = pageContent()

    content.addView(title("Location Live Wallpaper", big = true))
    content.addView(body("A live wallpaper that shows your location on a map or the Earth, optionally over your own photo."))
    content.addView(
        body("Version ${appVersion()} · GPL-3.0-or-later")
            .apply { setPadding(0, dp(8), 0, 0) },
    )

    val github =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = "View on GitHub"
            setIconResource(R.drawable.ic_open_in_new)
            setOnClickListener { openUrl("https://github.com/pirasalbe/location-live-wallpaper") }
        }
    content.addView(github, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
    content.addView(
        body("https://github.com/pirasalbe/location-live-wallpaper")
            .apply {
                setPadding(0, dp(8), 0, 0)
                alpha = 0.6f
            },
    )

    content.addView(
        body(
            "Map imagery is provided by CARTO, MapTiler, Esri, OpenTopoMap and NASA GIBS. Check each provider's terms before" +
                "redistributing the app.",
        )
            .apply { setPadding(0, dp(16), 0, 0) },
    )

    return pageScroll(content)
}
