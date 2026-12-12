package com.pirasalbe.locationlivewallpaper.ui.settings

import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.materialswitch.MaterialSwitch
import com.pirasalbe.locationlivewallpaper.R
import com.pirasalbe.locationlivewallpaper.data.MapStyle
import com.pirasalbe.locationlivewallpaper.data.MapTheme
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.data.StyleSelection
import com.pirasalbe.locationlivewallpaper.ui.SettingsActivity
import com.pirasalbe.locationlivewallpaper.ui.widgets.SliderRow
import com.pirasalbe.locationlivewallpaper.ui.widgets.dp
import com.pirasalbe.locationlivewallpaper.ui.widgets.dropdownField
import java.util.Locale
import kotlin.math.roundToInt
import com.google.android.material.R as M

// ---------------------------------------------------------------- pages

internal fun SettingsActivity.buildConfigurationPage(): ScrollView {
    val content = pageContent()

    content.addView(title(getString(R.string.mode), top = 0))
    modeGroup =
        MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
    bMap = toggleButton(getString(R.string.map))
    bEarth = toggleButton(getString(R.string.earth))
    modeGroup.addView(bMap)
    modeGroup.addView(bEarth)
    modeGroup.check(if (earth) bEarth.id else bMap.id)
    content.addView(modeGroup, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })

    mapSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    mapSection.addView(title(getString(R.string.map_style)))
    mapSection.addView(
        body(getString(R.string.some_styles_need_a_free_api))
            .apply { setPadding(0, 0, 0, dp(4)) },
    )

    // Manual always uses one style; Auto system switches light/dark style with Android system mode.
    styleModeGroup =
        MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
    val modeManual = toggleButton(getString(R.string.manual))
    val modeAuto = toggleButton(getString(R.string.auto_system))
    styleModeGroup.addView(modeManual)
    styleModeGroup.addView(modeAuto)
    styleModeGroup.check(if (styleSelection == StyleSelection.AUTO_SYSTEM) modeAuto.id else modeManual.id)
    mapSection.addView(styleModeGroup, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
    styleModeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
        if (!isChecked) return@addOnButtonCheckedListener
        styleSelection = if (checkedId == modeAuto.id) StyleSelection.AUTO_SYSTEM else StyleSelection.MANUAL
        syncStyleMode()
        schedulePreview()
    }

    manualStyleSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    manualStyleSection.addView(
        dropdownField(this, getString(R.string.style), MapStyle.entries, { getString(it.labelRes) }, style) {
            style = it ?: style
            schedulePreview()
        },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) },
    )
    mapSection.addView(manualStyleSection)

    lightStyleSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    lightStyleSection.addView(title(getString(R.string.light_style)))
    lightStyleSection.addView(body(getString(R.string.used_in_android_light_mode)).apply { setPadding(0, 0, 0, dp(4)) })
    lightStyleSection.addView(
        dropdownField(this, getString(R.string.light_style), MapStyle.entries, { getString(it.labelRes) }, lightStyle) {
            lightStyle = it ?: lightStyle
            schedulePreview()
        },
    )
    mapSection.addView(lightStyleSection)

    darkStyleSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    darkStyleSection.addView(title(getString(R.string.dark_style)))
    darkStyleSection.addView(body(getString(R.string.used_in_android_dark_mode)).apply { setPadding(0, 0, 0, dp(4)) })
    darkStyleSection.addView(
        dropdownField(this, getString(R.string.dark_style), MapStyle.entries, { getString(it.labelRes) }, darkStyle) {
            darkStyle = it ?: darkStyle
            schedulePreview()
        },
    )
    mapSection.addView(darkStyleSection)

    // Shown when the selected style needs a key that is still blank. Tapping it jumps to the
    // key fields; the in-memory selection is kept (and saved) while switching tabs.
    keyWarning =
        MaterialCardView(this).apply {
            radius = dp(16).toFloat()
            cardElevation = 0f
            isClickable = true
            isFocusable = true
            visibility = View.GONE
            setCardBackgroundColor(MaterialColors.getColor(this@buildConfigurationPage, M.attr.colorErrorContainer, 0))
            setOnClickListener {
                persistSettings()
                bottomNav.selectedItemId = SettingsActivity.DEST_SETTINGS
            }
        }
    keyWarningText =
        TextView(this).apply {
            setTextAppearance(M.style.TextAppearance_Material3_BodyMedium)
            setTextColor(MaterialColors.getColor(this@buildConfigurationPage, M.attr.colorOnErrorContainer, 0))
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
    keyWarning.addView(keyWarningText)
    mapSection.addView(
        keyWarning,
        LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(12)
            bottomMargin = dp(4)
        },
    )

    mapSection.addView(title(getString(R.string.overlay_theme)))
    mapSection.addView(
        body(getString(R.string.choose_a_light_or_dark_pin))
            .apply { setPadding(0, 0, 0, dp(4)) },
    )
    val themeGroup =
        MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
    val themeAuto = toggleButton(getString(R.string.match_style))
    val themeLight = toggleButton(getString(R.string.light))
    val themeDark = toggleButton(getString(R.string.dark))
    themeGroup.addView(themeAuto)
    themeGroup.addView(themeLight)
    themeGroup.addView(themeDark)
    themeGroup.check(
        when (mapTheme) {
            MapTheme.AUTO -> themeAuto.id
            MapTheme.LIGHT -> themeLight.id
            MapTheme.DARK -> themeDark.id
        },
    )
    mapSection.addView(themeGroup, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
    themeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
        if (!isChecked) return@addOnButtonCheckedListener
        mapTheme =
            when (checkedId) {
                themeLight.id -> MapTheme.LIGHT
                themeDark.id -> MapTheme.DARK
                else -> MapTheme.AUTO
            }
        schedulePreview()
    }
    content.addView(mapSection)

    earthSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    earthSection.addView(title(getString(R.string.earth_view)))
    earthSection.addView(
        SliderRow(
            this,
            getString(R.string.zoom),
            1f,
            3f,
            0.1f,
            zoom,
            "×",
            format = { String.format(Locale.US, "%.1f", it) },
        ) {
            it?.let { value ->
                zoom = value
                schedulePreview()
            }
        },
    )
    earthSection.addView(
        SliderRow(
            this,
            getString(R.string.tilt_up_down),
            0f,
            50f,
            1f,
            tilt,
            "°",
            format = { it.roundToInt().toString() },
        ) {
            it?.let { value ->
                tilt = value
                schedulePreview()
            }
        },
    )
    earthSection.addView(
        SliderRow(
            this,
            getString(R.string.rotate_left_right),
            -70f,
            70f,
            1f,
            spin,
            "°",
            format = { it.roundToInt().toString() },
        ) {
            it?.let { value ->
                spin = value
                schedulePreview()
            }
        },
    )
    cloudsSwitch =
        MaterialSwitch(this).apply {
            text = getString(R.string.show_clouds_weather_imagery)
            isChecked = clouds
        }
    earthSection.addView(cloudsSwitch, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
    content.addView(earthSection)

    content.addView(
        SliderRow(
            this,
            getString(R.string.refresh_interval),
            Prefs.REFRESH_MIN.toFloat(),
            Prefs.REFRESH_MAX.toFloat(),
            Prefs.REFRESH_STEP.toFloat(),
            refreshMin.toFloat(),
            "min",
            format = { it.roundToInt().toString() },
        ) {
            it?.let { value ->
                refreshMin = value.roundToInt()
                schedulePreview()
            }
        },
    )
    content.addView(
        body(
            getString(R.string.configure_refresh_note),
        )
            .apply { setPadding(0, dp(4), 0, 0) },
    )

    content.addView(
        body(getString(R.string.configure_autosave_note))
            .apply {
                setPadding(0, dp(24), 0, 0)
                alpha = 0.6f
            },
    )

    return pageScroll(content)
}

internal fun SettingsActivity.syncSections() {
    mapSection.visibility = if (earth) View.GONE else View.VISIBLE
    earthSection.visibility = if (earth) View.VISIBLE else View.GONE
    updatePreviewThemeFab()
}

internal fun SettingsActivity.syncStyleMode() {
    val auto = styleSelection == StyleSelection.AUTO_SYSTEM
    manualStyleSection.visibility = if (auto) View.GONE else View.VISIBLE
    lightStyleSection.visibility = if (auto) View.VISIBLE else View.GONE
    darkStyleSection.visibility = if (auto) View.VISIBLE else View.GONE
    updatePreviewThemeFab()
}
