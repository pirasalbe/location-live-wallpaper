package com.pirasalbe.locationlivewallpaper.ui.settings

import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import com.google.android.material.button.MaterialButtonToggleGroup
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

    content.addView(title("Location details", top = 0))
    content.addView(body("The pin always stays in the center. These options control the details box next to it."))

    content.addView(label("When to show"))
    val detailsGroup =
        MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
    val dAuto = toggleButton("Auto")
    val dAlways = toggleButton("Always")
    val dNever = toggleButton("Never")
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
    content.addView(body("Auto hides the box on small screens. A missing API key is always shown."))

    content.addView(detailsOptions)
    detailsOptions.addView(label("Style"))
    val styleGroup =
        MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
    val sMaterial = toggleButton("Material")
    val sSolid = toggleButton("Solid")
    styleGroup.addView(sMaterial)
    styleGroup.addView(sSolid)
    styleGroup.check(if (overlayStyle == OverlayStyle.SOLID) sSolid.id else sMaterial.id)
    styleGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
        if (!isChecked) return@addOnButtonCheckedListener
        overlayStyle = if (checkedId == sSolid.id) OverlayStyle.SOLID else OverlayStyle.MATERIAL
        schedulePreview()
    }
    detailsOptions.addView(styleGroup, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })

    detailsOptions.addView(label("Position"))
    detailsOptions.addView(
        dropdownField(this, "Position", OverlayPosition.entries, { it.label }, overlayPosition) {
            overlayPosition = it ?: overlayPosition
            schedulePreview()
        },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) },
    )

    detailsOptions.addView(label("Lines"))
    detailsOptions.addView(
        switchRow("Place name", overlayShowName) {
            overlayShowName = it
            schedulePreview()
        },
    )
    detailsOptions.addView(
        switchRow("Coordinates", overlayShowCoords) {
            overlayShowCoords = it
            schedulePreview()
        },
    )
    detailsOptions.addView(
        switchRow("Updated time", overlayShowUpdated) {
            overlayShowUpdated = it
            schedulePreview()
        },
    )
    detailsOptions.addView(
        switchRow("Map style", overlayShowStyle) {
            overlayShowStyle = it
            schedulePreview()
        },
    )
    detailsOptions.addView(body("Updated time and map style share one line; each can be turned off on its own."))

    detailsOptions.addView(label("Fine position (details box)"))
    detailsOptions.addView(
        SliderRow(
            this,
            "Horizontal offset",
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
            "Vertical offset",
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

    content.addView(title("Weather"))
    content.addView(body("A second overlay with the current weather icon and temperature, placed independently from the details box."))
    val weatherOptions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    fun syncWeatherOptions() {
        weatherOptions.visibility = if (weatherEnabled) View.VISIBLE else View.GONE
    }
    content.addView(
        switchRow("Show weather", weatherEnabled) {
            weatherEnabled = it
            syncWeatherOptions()
            schedulePreview()
        },
    )
    content.addView(weatherOptions)
    weatherOptions.addView(label("Provider"))
    weatherOptions.addView(
        dropdownField(this, "Provider", WeatherProvider.entries, { it.label }, weatherProvider) {
            weatherProvider = it ?: weatherProvider
            schedulePreview()
        },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) },
    )
    weatherOptions.addView(body("Open-Meteo is free and needs no key. OpenWeatherMap needs an API key in Map & Location."))
    weatherOptions.addView(label("Temperature unit"))
    val unitGroup =
        MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
    val unitC = toggleButton("°C")
    val unitF = toggleButton("°F")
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
            "Weather refresh interval",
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
        switchRow("Refresh weather with location", weatherRefreshMin == 0) { follow ->
            weatherRefreshMin = if (follow) 0 else weatherRefreshRow.value()?.roundToInt() ?: Prefs.REFRESH_MIN
            weatherRefreshRow.visibility = if (follow) View.GONE else View.VISIBLE
            schedulePreview()
        }
    weatherOptions.addView(followWeather, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    weatherOptions.addView(weatherRefreshRow)
    weatherOptions.addView(
        body(
            "When following, weather updates together with the location refresh. Turn the switch off to set a separate rate. Battery" +
                "Saver limits both to once every 4 hours.",
        ),
    )
    weatherOptions.addView(label("Position"))
    weatherOptions.addView(
        dropdownField(this, "Position", OverlayPosition.entries, { it.label }, weatherPosition) {
            weatherPosition = it ?: weatherPosition
            schedulePreview()
        },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) },
    )
    weatherOptions.addView(
        SliderRow(
            this,
            "Horizontal offset",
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
            "Vertical offset",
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
