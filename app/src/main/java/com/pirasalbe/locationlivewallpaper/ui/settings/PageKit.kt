package com.pirasalbe.locationlivewallpaper.ui.settings

import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.pirasalbe.locationlivewallpaper.ui.SettingsActivity
import com.pirasalbe.locationlivewallpaper.ui.widgets.dp
import com.google.android.material.R as M

internal fun SettingsActivity.pageContent() =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(8), 0, dp(96))
    }

internal fun SettingsActivity.pageScroll(content: LinearLayout) =
    ScrollView(this).apply {
        isFillViewport = true
        clipToPadding = false
        // Reserve the scrollbar's width instead of painting it over the page content.
        scrollBarStyle = View.SCROLLBARS_INSIDE_INSET
        addView(content)
    }

internal fun SettingsActivity.title(
    t: String,
    big: Boolean = false,
    top: Int = 20,
) = TextView(this).apply {
    text = t
    setTextAppearance(if (big) M.style.TextAppearance_Material3_HeadlineMedium else M.style.TextAppearance_Material3_TitleMedium)
    setPadding(0, dp(if (big) 0 else top), 0, dp(4))
}

internal fun SettingsActivity.body(content: String) =
    TextView(this).apply {
        text = content
        setTextAppearance(M.style.TextAppearance_Material3_BodyMedium)
        alpha = 0.72f
    }

internal fun SettingsActivity.toggleButton(content: String) =
    MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
        id = View.generateViewId()
        text = content
    }

internal fun SettingsActivity.label(content: String) =
    TextView(this).apply {
        text = content
        setTextAppearance(M.style.TextAppearance_Material3_TitleSmall)
        setPadding(0, dp(16), 0, dp(4))
    }

internal fun SettingsActivity.switchRow(
    text: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) = MaterialSwitch(this).apply {
    this.text = text
    isChecked = checked
    setOnCheckedChangeListener { _, value -> onChange(value) }
}
