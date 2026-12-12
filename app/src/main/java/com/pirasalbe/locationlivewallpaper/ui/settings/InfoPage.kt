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

    content.addView(title(getString(R.string.app_name), big = true))
    content.addView(body(getString(R.string.a_live_wallpaper_that_shows_your)))
    content.addView(
        body(getString(R.string.version_gpl_3_0_or_later, appVersion()))
            .apply { setPadding(0, dp(8), 0, 0) },
    )

    val github =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = getString(R.string.view_on_github)
            setIconResource(R.drawable.ic_open_in_new)
            setOnClickListener { openUrl("https://github.com/pirasalbe/location-live-wallpaper") }
        }
    content.addView(github, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
    content.addView(
        body(getString(R.string.https_github_com_pirasalbe_location_live))
            .apply {
                setPadding(0, dp(8), 0, 0)
                alpha = 0.6f
            },
    )

    content.addView(
        body(
            getString(R.string.map_imagery_is_provided_by_carto),
        )
            .apply { setPadding(0, dp(16), 0, 0) },
    )

    return pageScroll(content)
}
