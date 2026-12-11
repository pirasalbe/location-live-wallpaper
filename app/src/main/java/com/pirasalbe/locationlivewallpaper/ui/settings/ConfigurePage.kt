package com.pirasalbe.locationlivewallpaper.ui.settings

import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.materialswitch.MaterialSwitch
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

    content.addView(title("Mode", top = 0))
    modeGroup =
        MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
    bMap = toggleButton("Map")
    bEarth = toggleButton("Earth")
    modeGroup.addView(bMap)
    modeGroup.addView(bEarth)
    modeGroup.check(if (earth) bEarth.id else bMap.id)
    content.addView(modeGroup, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })

    mapSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    mapSection.addView(title("Map style"))
    mapSection.addView(
        body("Some styles need a free API key. Add keys in Keys & backup.")
            .apply { setPadding(0, 0, 0, dp(4)) },
    )

    // Manual always uses one style; Auto system switches light/dark style with Android system mode.
    styleModeGroup =
        MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
    val modeManual = toggleButton("Manual")
    val modeAuto = toggleButton("Auto system")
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
        dropdownField(this, "Style", MapStyle.entries, { it.label }, style) {
            style = it ?: style
            schedulePreview()
        },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) },
    )
    mapSection.addView(manualStyleSection)

    lightStyleSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    lightStyleSection.addView(title("Light style"))
    lightStyleSection.addView(body("Used in Android light mode.").apply { setPadding(0, 0, 0, dp(4)) })
    lightStyleSection.addView(
        dropdownField(this, "Light style", MapStyle.entries, { it.label }, lightStyle) {
            lightStyle = it ?: lightStyle
            schedulePreview()
        },
    )
    mapSection.addView(lightStyleSection)

    darkStyleSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    darkStyleSection.addView(title("Dark style"))
    darkStyleSection.addView(body("Used in Android dark mode.").apply { setPadding(0, 0, 0, dp(4)) })
    darkStyleSection.addView(
        dropdownField(this, "Dark style", MapStyle.entries, { it.label }, darkStyle) {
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

    mapSection.addView(title("Overlay theme"))
    mapSection.addView(
        body("Choose a light or dark pin/label overlay. “Match style” follows the effective map.")
            .apply { setPadding(0, 0, 0, dp(4)) },
    )
    val themeGroup =
        MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
    val themeAuto = toggleButton("Match style")
    val themeLight = toggleButton("Light")
    val themeDark = toggleButton("Dark")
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
    earthSection.addView(title("Earth view"))
    earthSection.addView(
        SliderRow(
            this,
            "Zoom",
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
            "Tilt (up / down)",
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
            "Rotate (left / right)",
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
            text = "Show clouds / weather imagery"
            isChecked = clouds
        }
    earthSection.addView(cloudsSwitch, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
    content.addView(earthSection)

    content.addView(
        SliderRow(
            this,
            "Refresh interval",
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
            "The wallpaper re-renders when it becomes visible and on this interval while visible. On Battery Saver, refreshes are" +
                "limited to at most once every 4 hours. Longer intervals use less battery.",
        )
            .apply { setPadding(0, dp(4), 0, 0) },
    )

    content.addView(
        body("Changes are saved automatically. Use Set wallpaper to choose this live wallpaper.")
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
