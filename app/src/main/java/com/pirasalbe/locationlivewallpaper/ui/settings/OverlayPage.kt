package com.pirasalbe.locationlivewallpaper.ui.settings

import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import com.google.android.material.button.MaterialButtonToggleGroup
import com.pirasalbe.locationlivewallpaper.R
import com.pirasalbe.locationlivewallpaper.data.OverlayDetails
import com.pirasalbe.locationlivewallpaper.data.OverlayPosition
import com.pirasalbe.locationlivewallpaper.data.OverlayStyle
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.data.TempUnit
import com.pirasalbe.locationlivewallpaper.data.WeatherProvider
import com.pirasalbe.locationlivewallpaper.ui.SettingsActivity
import com.pirasalbe.locationlivewallpaper.ui.widgets.SliderRow
import com.pirasalbe.locationlivewallpaper.ui.widgets.dp
import com.pirasalbe.locationlivewallpaper.ui.widgets.dropdownField
import kotlin.math.roundToInt

internal fun SettingsActivity.buildOverlayPage(): ScrollView {
    val content = pageContent()

    content.addView(title(getString(R.string.location_details), top = 0))
    content.addView(body(getString(R.string.overlay_pin_description)))

    content.addView(label(getString(R.string.overlay_details_when)))
    val detailsGroup =
        MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
    val dAuto = toggleButton(getString(R.string.auto))
    val dAlways = toggleButton(getString(R.string.always))
    val dNever = toggleButton(getString(R.string.never))
    detailsGroup.addView(dAuto)
    detailsGroup.addView(dAlways)
    detailsGroup.addView(dNever)
    detailsGroup.check(
        when (overlayDetails) {
            OverlayDetails.AUTO -> dAuto.id
            OverlayDetails.ALWAYS -> dAlways.id
            OverlayDetails.NEVER -> dNever.id
        },
    )
    // Options that only matter while the details box can be shown.
    val detailsOptions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    fun syncDetailsOptions() {
        detailsOptions.visibility = if (overlayDetails == OverlayDetails.NEVER) View.GONE else View.VISIBLE
    }

    detailsGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
        if (!isChecked) return@addOnButtonCheckedListener
        overlayDetails =
            when (checkedId) {
                dAlways.id -> OverlayDetails.ALWAYS
                dNever.id -> OverlayDetails.NEVER
                else -> OverlayDetails.AUTO
            }
        syncDetailsOptions()
        schedulePreview()
    }
    content.addView(detailsGroup, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
    content.addView(body(getString(R.string.auto_hides_the_box_on_small)))

    content.addView(detailsOptions)
    detailsOptions.addView(label(getString(R.string.style)))
    val styleGroup =
        MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
    val sMaterial = toggleButton(getString(R.string.material))
    val sSolid = toggleButton(getString(R.string.solid))
    styleGroup.addView(sMaterial)
    styleGroup.addView(sSolid)
    styleGroup.check(if (overlayStyle == OverlayStyle.SOLID) sSolid.id else sMaterial.id)
    styleGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
        if (!isChecked) return@addOnButtonCheckedListener
        overlayStyle = if (checkedId == sSolid.id) OverlayStyle.SOLID else OverlayStyle.MATERIAL
        schedulePreview()
    }
    detailsOptions.addView(styleGroup, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })

    detailsOptions.addView(label(getString(R.string.position)))
    detailsOptions.addView(
        dropdownField(this, getString(R.string.position), OverlayPosition.entries, { getString(it.labelRes) }, overlayPosition) {
            overlayPosition = it ?: overlayPosition
            schedulePreview()
        },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) },
    )

    detailsOptions.addView(label(getString(R.string.lines)))
    detailsOptions.addView(
        switchRow(getString(R.string.place_name), overlayShowName) {
            overlayShowName = it
            schedulePreview()
        },
    )
    detailsOptions.addView(
        switchRow(getString(R.string.coordinates), overlayShowCoords) {
            overlayShowCoords = it
            schedulePreview()
        },
    )
    detailsOptions.addView(
        switchRow(getString(R.string.updated_time), overlayShowUpdated) {
            overlayShowUpdated = it
            schedulePreview()
        },
    )
    detailsOptions.addView(
        switchRow(getString(R.string.map_style), overlayShowStyle) {
            overlayShowStyle = it
            schedulePreview()
        },
    )
    detailsOptions.addView(body(getString(R.string.updated_time_and_map_style_share)))

    detailsOptions.addView(label(getString(R.string.fine_position_details_box)))
    detailsOptions.addView(
        SliderRow(
            this,
            getString(R.string.horizontal_offset),
            -100f,
            100f,
            5f,
            overlayOffsetX.toFloat(),
            "dp",
            format = { it.roundToInt().toString() },
        ) {
            overlayOffsetX = it?.roundToInt() ?: 0
            schedulePreview()
        },
    )
    detailsOptions.addView(
        SliderRow(
            this,
            getString(R.string.vertical_offset),
            -100f,
            100f,
            5f,
            overlayOffsetY.toFloat(),
            "dp",
            format = { it.roundToInt().toString() },
        ) {
            overlayOffsetY = it?.roundToInt() ?: 0
            schedulePreview()
        },
    )

    content.addView(title(getString(R.string.weather)))
    content.addView(body(getString(R.string.overlay_weather_description)))
    val weatherOptions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    fun syncWeatherOptions() {
        weatherOptions.visibility = if (weatherEnabled) View.VISIBLE else View.GONE
    }
    content.addView(
        switchRow(getString(R.string.show_weather), weatherEnabled) {
            weatherEnabled = it
            syncWeatherOptions()
            schedulePreview()
        },
    )
    content.addView(weatherOptions)
    weatherOptions.addView(label(getString(R.string.provider)))
    weatherOptions.addView(
        dropdownField(this, getString(R.string.provider), WeatherProvider.entries, { getString(it.labelRes) }, weatherProvider) {
            weatherProvider = it ?: weatherProvider
            schedulePreview()
        },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) },
    )
    weatherOptions.addView(body(getString(R.string.open_meteo_is_free_and_needs)))
    weatherOptions.addView(label(getString(R.string.temperature_unit)))
    val unitGroup =
        MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
    val unitC = toggleButton(getString(R.string.temp_unit_celsius))
    val unitF = toggleButton(getString(R.string.temp_unit_fahrenheit))
    unitGroup.addView(unitC)
    unitGroup.addView(unitF)
    unitGroup.check(if (weatherUnit == TempUnit.FAHRENHEIT) unitF.id else unitC.id)
    unitGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
        if (!isChecked) return@addOnButtonCheckedListener
        weatherUnit = if (checkedId == unitF.id) TempUnit.FAHRENHEIT else TempUnit.CELSIUS
        schedulePreview()
    }
    weatherOptions.addView(unitGroup, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
    val weatherRefreshRow =
        SliderRow(
            this,
            getString(R.string.weather_refresh_interval),
            Prefs.REFRESH_MIN.toFloat(),
            Prefs.REFRESH_MAX.toFloat(),
            Prefs.REFRESH_STEP.toFloat(),
            (if (weatherRefreshMin > 0) weatherRefreshMin else refreshMin).toFloat(),
            "min",
            format = { it.roundToInt().toString() },
        ) {
            it?.let { value ->
                weatherRefreshMin = value.roundToInt()
                schedulePreview()
            }
        }
    weatherRefreshRow.visibility = if (weatherRefreshMin == 0) View.GONE else View.VISIBLE
    val followWeather =
        switchRow(getString(R.string.refresh_weather_with_location), weatherRefreshMin == 0) { follow ->
            weatherRefreshMin = if (follow) 0 else weatherRefreshRow.value()?.roundToInt() ?: Prefs.REFRESH_MIN
            weatherRefreshRow.visibility = if (follow) View.GONE else View.VISIBLE
            schedulePreview()
        }
    weatherOptions.addView(followWeather, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    weatherOptions.addView(weatherRefreshRow)
    weatherOptions.addView(
        body(
            getString(R.string.overlay_weather_follow_note),
        ),
    )
    weatherOptions.addView(label(getString(R.string.position)))
    weatherOptions.addView(
        dropdownField(this, getString(R.string.position), OverlayPosition.entries, { getString(it.labelRes) }, weatherPosition) {
            weatherPosition = it ?: weatherPosition
            schedulePreview()
        },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) },
    )
    weatherOptions.addView(
        SliderRow(
            this,
            getString(R.string.horizontal_offset),
            -100f,
            100f,
            5f,
            weatherOffsetX.toFloat(),
            "dp",
            format = { it.roundToInt().toString() },
        ) {
            weatherOffsetX = it?.roundToInt() ?: 0
            schedulePreview()
        },
    )
    weatherOptions.addView(
        SliderRow(
            this,
            getString(R.string.vertical_offset),
            -100f,
            100f,
            5f,
            weatherOffsetY.toFloat(),
            "dp",
            format = { it.roundToInt().toString() },
        ) {
            weatherOffsetY = it?.roundToInt() ?: 0
            schedulePreview()
        },
    )

    syncDetailsOptions()
    syncWeatherOptions()
    return pageScroll(content)
}
