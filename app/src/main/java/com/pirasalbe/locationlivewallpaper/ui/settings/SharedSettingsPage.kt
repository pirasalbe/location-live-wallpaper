package com.pirasalbe.locationlivewallpaper.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.tabs.TabLayout
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.pirasalbe.locationlivewallpaper.R
import com.pirasalbe.locationlivewallpaper.data.AppLog
import com.pirasalbe.locationlivewallpaper.data.ConfigIO
import com.pirasalbe.locationlivewallpaper.data.KeyProvider
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.data.StyleSelection
import com.pirasalbe.locationlivewallpaper.tasker.TaskerReceiver
import com.pirasalbe.locationlivewallpaper.ui.SettingsActivity
import com.pirasalbe.locationlivewallpaper.ui.widgets.codeBlock
import com.pirasalbe.locationlivewallpaper.ui.widgets.dp
import com.google.android.material.R as M

/** Shared (global) settings hosted by the Settings destination: API keys, location, backup, debug. */
internal fun SettingsActivity.buildSharedPage(): View {
    val root =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }
    val sharedTabs =
        TabLayout(this).apply {
            tabMode = TabLayout.MODE_FIXED
            tabGravity = TabLayout.GRAVITY_FILL
            addTab(newTab().setText(getString(R.string.settings)))
            addTab(newTab().setText(getString(R.string.advanced)))
        }
    root.addView(sharedTabs, LinearLayout.LayoutParams(-1, -2))

    val contentFrame = FrameLayout(this)
    val sharedPages = listOf(buildMapSettingsPage(), buildAdvancedPage())
    sharedPages.forEach { contentFrame.addView(it, FrameLayout.LayoutParams(-1, -1)) }
    sharedPages.forEachIndexed { index, page -> page.visibility = if (index == 0) View.VISIBLE else View.GONE }
    root.addView(contentFrame, LinearLayout.LayoutParams(-1, 0, 1f))

    sharedTabs.addOnTabSelectedListener(
        object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                sharedPages.forEachIndexed { index, page ->
                    page.visibility = if (index == tab.position) View.VISIBLE else View.GONE
                }
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit

            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        },
    )
    return root
}

internal fun SettingsActivity.buildMapSettingsPage(): ScrollView {
    val content = pageContent()

    content.addView(title(getString(R.string.location), top = 0))
    locationStatus = body(getString(R.string.text))
    content.addView(locationStatus.apply { setPadding(0, 0, 0, dp(4)) })
    grantLocation =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = getString(R.string.settings_grant_location)
            setOnClickListener {
                foregroundPermissions.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                )
            }
        }
    content.addView(grantLocation, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    content.addView(
        switchRow(
            getString(R.string.settings_allow_refresh_without_wallpaper),
            refreshWithoutWallpaper,
        ) {
            refreshWithoutWallpaper = it
            schedulePreview()
        },
    )
    content.addView(
        body(
            getString(R.string.settings_override_explanation),
        ),
    )
    syncLocationSection()

    content.addView(title(getString(R.string.api_keys)))
    keysStatus = body(getString(R.string.text))
    content.addView(keysStatus.apply { setPadding(0, 0, 0, dp(4)) })

    cartoKeySection =
        keyProviderSection(KeyProvider.CARTO, cartoKey) {
            cartoKey = it
            schedulePreview()
        }
    content.addView(cartoKeySection)
    maptilerKeySection =
        keyProviderSection(KeyProvider.MAPTILER, maptilerKey) {
            maptilerKey = it
            schedulePreview()
        }
    content.addView(maptilerKeySection)

    content.addView(
        weatherKeySection(
            getString(R.string.weather_api_key_openweathermap),
            getString(R.string.openweathermap_api_key),
            getString(R.string.create_a_free_openweathermap_key),
            "https://home.openweathermap.org/api_keys",
            getString(R.string.openweathermap_key_help),
            openWeatherKey,
        ) { openWeatherKey = it },
    )
    content.addView(
        weatherKeySection(
            getString(R.string.weather_api_key_google),
            getString(R.string.google_weather_api_key),
            getString(R.string.key_google_create_button),
            "https://console.cloud.google.com/google/maps-apis/credentials",
            getString(R.string.google_weather_key_help),
            googleWeatherKey,
        ) { googleWeatherKey = it },
    )

    return pageScroll(content).also { keysScroll = it }
}

internal fun SettingsActivity.buildAdvancedPage(): ScrollView {
    val content = pageContent()

    content.addView(title(getString(R.string.backup), top = 0))
    content.addView(
        body(
            getString(R.string.export_or_import_your_styles_api),
        )
            .apply { setPadding(0, 0, 0, dp(4)) },
    )
    val export =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = getString(R.string.export_configuration)
            setOnClickListener { createBackup.launch(ConfigIO.exportFileName()) }
        }
    content.addView(export, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    val importButton =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = getString(R.string.import_configuration)
            setOnClickListener { openBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        }
    content.addView(importButton, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

    content.addView(title(getString(R.string.tasker)))
    content.addView(
        body(
            getString(R.string.advanced_tasker_description),
        ),
    )

    content.addView(title(getString(R.string.manual_intent)))
    content.addView(body(getString(R.string.advanced_automation_can_send)))
    content.addView(
        codeBlock(
            this,
            getString(R.string.advanced_intent_example, TaskerReceiver.ACTION_SET),
        ),
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) },
    )

    content.addView(title(getString(R.string.debug)))
    val debugSwitch =
        MaterialSwitch(this).apply {
            text = getString(R.string.debug_logging)
            isChecked = Prefs.debug(this@buildAdvancedPage)
        }
    content.addView(debugSwitch)
    content.addView(
        body(
            getString(R.string.advanced_debug_description),
        ),
    )
    debugSwitch.setOnCheckedChangeListener { _, checked ->
        Prefs.setDebug(this@buildAdvancedPage, checked)
        AppLog.d("Settings", if (checked) "Debug logging enabled" else "Debug logging disabled")
    }
    val exportLogs =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = getString(R.string.export_logs)
            setOnClickListener { createLogs.launch("location-live-wallpaper-logs.txt") }
        }
    content.addView(exportLogs, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    content.addView(
        body(
            getString(R.string.advanced_log_export_description),
        ),
    )

    return pageScroll(content)
}

/** Password-style API key field with a link button, used by the weather providers. */
internal fun SettingsActivity.weatherKeySection(
    headingText: String,
    hintText: String,
    buttonText: String,
    url: String,
    instructions: String,
    initial: String,
    onChanged: (String) -> Unit,
): LinearLayout {
    val section = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    section.addView(title(headingText))
    val box =
        TextInputLayout(this).apply {
            hint = hintText
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
        }
    val input =
        TextInputEditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            imeOptions = EditorInfo.IME_ACTION_DONE
            setText(initial)
        }
    box.addView(input)
    section.addView(box)
    section.addView(body(instructions).apply { setPadding(0, dp(8), 0, 0) })
    val button =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = buttonText
            setOnClickListener { openUrl(url) }
        }
    section.addView(button, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    input.doAfterTextChanged {
        onChanged(it?.toString() ?: "")
        schedulePreview()
    }
    return section
}

internal fun SettingsActivity.keyProviderSection(
    provider: KeyProvider,
    initial: String,
    onChanged: (String) -> Unit,
): LinearLayout {
    val section = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    section.addView(title(getString(provider.labelRes)))
    val box =
        TextInputLayout(this).apply {
            hint = getString(provider.hintRes)
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
        }
    val input =
        TextInputEditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            imeOptions = EditorInfo.IME_ACTION_DONE
            setText(initial)
        }
    box.addView(input)
    section.addView(box)
    section.addView(body(getString(provider.instructionsRes)).apply { setPadding(0, dp(8), 0, 0) })
    val button =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = getString(provider.buttonRes)
            setOnClickListener { openUrl(provider.keyUrl) }
        }
    section.addView(button, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    input.doAfterTextChanged { onChanged(it?.toString() ?: "") }
    return section
}

internal fun SettingsActivity.syncKeysStatus() {
    val missing = missingKeyProviders()
    if (keyWarningReady()) {
        keyWarning.visibility = if (missing.isEmpty()) View.GONE else View.VISIBLE
        if (missing.isNotEmpty()) {
            val list = missing.joinToString(" and ") { getString(it.labelRes) }
            keyWarningText.text =
                if (missing.size == 1) {
                    getString(R.string.api_key_needed, list)
                } else {
                    getString(R.string.api_keys_needed, list)
                }
        }
    }
    if (!keysStatusReady()) return
    keysStatus.text =
        when {
            earth -> getString(R.string.keys_earth_needs_none)
            missing.isNotEmpty() ->
                getString(
                    R.string.keys_style_needs_key,
                    missing.joinToString(" and ") { getString(it.labelRes) },
                )
            else ->
                effectiveStyle().keyProvider?.let {
                    getString(R.string.keys_style_uses_key, getString(it.labelRes))
                } ?: getString(R.string.keys_style_needs_none)
        }
    keysStatus.alpha = if (missing.isNotEmpty()) 1f else 0.72f
}

internal fun SettingsActivity.scrollToFirstMissingKey() {
    if (!keysScrollReady()) return
    val target =
        when (missingKeyProviders().firstOrNull()) {
            KeyProvider.CARTO -> if (cartoKeySectionReady()) cartoKeySection else null
            KeyProvider.MAPTILER -> if (maptilerKeySectionReady()) maptilerKeySection else null
            null -> null
        } ?: return
    keysScroll.post {
        keysScroll.smoothScrollTo(0, (target.top - dp(8)).coerceAtLeast(0))
    }
}

internal fun SettingsActivity.hasLocationPermission(): Boolean {
    val fine =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    val background =
        Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    return fine && background
}

/** The grant button is only shown while something is missing; otherwise a short status is enough. */
internal fun SettingsActivity.syncLocationSection() {
    if (!locationStatusReady()) return
    if (hasLocationPermission()) {
        locationStatus.text = getString(R.string.location_access_granted)
        locationStatus.alpha = 0.72f
        grantLocation.visibility = View.GONE
    } else {
        locationStatus.text = getString(R.string.settings_location_explanation)
        locationStatus.alpha = 0.72f
        grantLocation.visibility = View.VISIBLE
    }
}

internal fun SettingsActivity.missingKeyProviders(): List<KeyProvider> {
    if (earth) return emptyList()
    val providers =
        if (styleSelection == StyleSelection.MANUAL) {
            listOfNotNull(style.keyProvider)
        } else {
            listOfNotNull(lightStyle.keyProvider, darkStyle.keyProvider)
        }
    return providers.distinct().filter { keyFor(it).isBlank() }
}
