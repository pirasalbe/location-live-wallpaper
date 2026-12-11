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
            addTab(newTab().setText("Settings"))
            addTab(newTab().setText("Advanced"))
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

    content.addView(title("Location", top = 0))
    locationStatus = body("")
    content.addView(locationStatus.apply { setPadding(0, 0, 0, dp(4)) })
    grantLocation =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = "Grant location access (incl. background)"
            setOnClickListener {
                foregroundPermissions.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                )
            }
        }
    content.addView(grantLocation, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    content.addView(
        switchRow(
            "Allow refresh when wallpaper isn't detected",
            refreshWithoutWallpaper,
        ) {
            refreshWithoutWallpaper = it
            schedulePreview()
        },
    )
    content.addView(
        body(
            "Required for lock-screen-only setups: the system doesn't report the live wallpaper there, so Tasker refreshes would" +
                "otherwise be skipped. Leave off to avoid needless location updates when the wallpaper isn't applied.",
        ),
    )
    syncLocationSection()

    content.addView(title("API keys"))
    keysStatus = body("")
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
            "Weather API key (OpenWeatherMap)",
            "OpenWeatherMap API key",
            "Create a free OpenWeatherMap key",
            "https://home.openweathermap.org/api_keys",
            "Only needed when the weather overlay uses OpenWeatherMap. Create a free account and key at openweathermap.org, then" +
                "paste it here. Open-Meteo needs no key.",
            openWeatherKey,
        ) { openWeatherKey = it },
    )
    content.addView(
        weatherKeySection(
            "Weather API key (Google)",
            "Google Weather API key",
            "Create a Google Maps Platform key",
            "https://console.cloud.google.com/google/maps-apis/credentials",
            "Only needed when the weather overlay uses Google Weather. In Google Cloud, enable the Weather API, create an API key," +
                "restrict it to this app, then paste it here.",
            googleWeatherKey,
        ) { googleWeatherKey = it },
    )

    return pageScroll(content).also { keysScroll = it }
}

internal fun SettingsActivity.buildAdvancedPage(): ScrollView {
    val content = pageContent()

    content.addView(title("Backup", top = 0))
    content.addView(
        body(
            "Export or import your styles, API keys, and options. The file contains your API keys in plain text, so keep it private." +
                "The background photo is not included.",
        )
            .apply { setPadding(0, 0, 0, dp(4)) },
    )
    val export =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = "Export configuration"
            setOnClickListener { createBackup.launch(ConfigIO.exportFileName()) }
        }
    content.addView(export, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    val importButton =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = "Import configuration"
            setOnClickListener { openBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        }
    content.addView(importButton, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

    content.addView(title("Tasker"))
    content.addView(
        body(
            "Tasker can switch the wallpaper to any saved profile with the Location Live Wallpaper plug-in action. In Tasker, add" +
                "Plugin → Location Live Wallpaper, then pick a profile (and optionally force a location refresh). A second action," +
                "Refresh location, only updates the position. API keys stay in the app.",
        ),
    )

    content.addView(title("Manual intent"))
    content.addView(body("Advanced automation can send:"))
    content.addView(
        codeBlock(
            this,
            "Action: ${TaskerReceiver.ACTION_SET}\n" +
                "Package: com.pirasalbe.locationlivewallpaper\n" +
                "Extras: style, earth, map_theme, bg_dim,\n" +
                "photo, clear_photo, refresh, …",
        ),
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) },
    )

    content.addView(title("Debug"))
    val debugSwitch =
        MaterialSwitch(this).apply {
            text = "Debug logging"
            isChecked = Prefs.debug(this@buildAdvancedPage)
        }
    content.addView(debugSwitch)
    content.addView(
        body(
            "Records detailed diagnostics for photo import, rendering and Tasker. Warnings, errors and crashes are always recorded," +
                "even with this off.",
        ),
    )
    debugSwitch.setOnCheckedChangeListener { _, checked ->
        Prefs.setDebug(this@buildAdvancedPage, checked)
        AppLog.d("Settings", if (checked) "Debug logging enabled" else "Debug logging disabled")
    }
    val exportLogs =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = "Export logs"
            setOnClickListener { createLogs.launch("location-live-wallpaper-logs.txt") }
        }
    content.addView(exportLogs, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    content.addView(
        body(
            "The file contains device info, the current settings (API keys only as set/not set) and the log, including the previous" +
                "crash if the app stopped unexpectedly.",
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
    section.addView(title(provider.label))
    val box =
        TextInputLayout(this).apply {
            hint = provider.hint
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
    section.addView(body(provider.instructions).apply { setPadding(0, dp(8), 0, 0) })
    val button =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = provider.button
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
            val list = missing.joinToString(" and ") { it.label }
            keyWarningText.text =
                if (missing.size == 1) {
                    "API key needed. This style needs a $list key. Tap to open Keys & backup."
                } else {
                    "API keys needed. The selected styles need $list keys. Tap to open Keys & backup."
                }
        }
    }
    if (!keysStatusReady()) return
    keysStatus.text =
        when {
            earth -> "Earth mode does not need an API key."
            missing.isNotEmpty() -> "The selected style needs a ${missing.joinToString(" and ") { it.label }} key."
            else ->
                effectiveStyle().keyProvider?.let { "The selected style uses the ${it.label} key." }
                    ?: "The selected style does not need an API key."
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
        locationStatus.text = "Location access granted."
        locationStatus.alpha = 0.72f
        grantLocation.visibility = View.GONE
    } else {
        locationStatus.text = "The wallpaper needs location access to show your position. Background access lets it refresh while" +
            "the wallpaper is visible."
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
