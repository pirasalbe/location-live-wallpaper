package com.pirasalbe.locationlivewallpaper.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.doOnLayout
import com.google.android.material.R as M
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.DynamicColors
import com.google.android.material.radiobutton.MaterialRadioButton
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.tabs.TabLayout
import java.util.Locale
import kotlin.math.roundToInt
import com.pirasalbe.locationlivewallpaper.*
import com.pirasalbe.locationlivewallpaper.data.*
import com.pirasalbe.locationlivewallpaper.tasker.*

/**
 * Tasker/Locale plug-in configuration screen. Tasker launches this with ACTION_EDIT_SETTING and
 * keeps the Bundle we return; when the task runs it sends the Bundle back to [TaskerFireReceiver].
 *
 * The layout mirrors the app settings (preview pinned on top, tabs below), but every field is
 * tri-state: “Unchanged” means this action leaves that setting alone.
 */
class TaskerEditActivity : AppCompatActivity() {
    private var earth: Boolean? = null
    private var styleSelection: StyleSelection? = null
    private var mapTheme: MapTheme? = null
    private var clouds: Boolean? = null
    private var photoUri: String? = null
    private var savedPhotoUri: String? = null
    private var clearPhoto = false
    private var syncingPhoto = false
    /** Decoded in memory for the preview only; the real import happens when the task fires. */
    private var previewBackdrop: Bitmap? = null

    private var styleChoice: MapStyle? = null
    private var lightStyleChoice: MapStyle? = null
    private var darkStyleChoice: MapStyle? = null
    private var overlayDetails: OverlayDetails? = null
    private var overlayStyle: OverlayStyle? = null
    private var overlayPosition: OverlayPosition? = null
    private var overlayShowName: Boolean? = null
    private var overlayShowCoords: Boolean? = null
    private var overlayShowUpdated: Boolean? = null
    private var overlayShowStyle: Boolean? = null
    private var weatherEnabled: Boolean? = null
    private var weatherProvider: WeatherProvider? = null
    private var weatherUnit: TempUnit? = null
    private var weatherPosition: OverlayPosition? = null
    private var overlayOffsetX: Int? = null
    private var overlayOffsetY: Int? = null
    private var weatherOffsetX: Int? = null
    private var weatherOffsetY: Int? = null
    private lateinit var overlayOffsetRX: SliderRow
    private lateinit var overlayOffsetRY: SliderRow
    private lateinit var weatherOffsetRX: SliderRow
    private lateinit var weatherOffsetRY: SliderRow

    private lateinit var refreshRow: SliderRow
    private lateinit var dimRow: SliderRow
    private lateinit var zoomRow: SliderRow
    private lateinit var tiltRow: SliderRow
    private lateinit var spinRow: SliderRow
    private lateinit var photoLabel: TextView
    private lateinit var keepPhoto: MaterialRadioButton
    private lateinit var replacePhoto: MaterialRadioButton
    private lateinit var clearPhotoChoice: MaterialRadioButton

    private lateinit var previewImg: ImageView
    private lateinit var preview: WallpaperPreview
    private lateinit var root: LinearLayout
    private lateinit var previewFrame: FrameLayout
    private lateinit var previewCard: MaterialCardView
    private lateinit var previewToggle: FloatingActionButton
    private lateinit var tabs: TabLayout
    private lateinit var contentFrame: FrameLayout
    private lateinit var buttons: LinearLayout
    private var previewExpanded = false
    private var previewNormalHeight = 0

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode != RESULT_OK || uri == null) {
            // Canceled. If there was no previous photo, fall back to the action's saved state.
            if (photoUri == null) {
                photoUri = savedPhotoUri
                clearPhoto = false
                previewBackdrop = null
                syncingPhoto = true
                if (savedPhotoUri != null) replacePhoto.isChecked = true else keepPhoto.isChecked = true
                syncingPhoto = false
            }
            updatePhotoLabel()
            return@registerForActivityResult
        }

        runCatching {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }.onFailure {
            AppLog.w("TaskerEdit", "Could not persist access to $uri", it)
            Toast.makeText(
                this,
                "Could not keep access to that photo. The task may not be able to use it later.",
                Toast.LENGTH_LONG,
            ).show()
        }

        photoUri = uri.toString()
        clearPhoto = false
        previewBackdrop = decodePreview(uri)
        syncingPhoto = true
        replacePhoto.isChecked = true
        syncingPhoto = false
        updatePhotoLabel()
        schedulePreview()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)

        val existing = TaskerConfig.fromJson(
            intent.getBundleExtra(TaskerPlugin.EXTRA_BUNDLE)?.getString(TaskerPlugin.EXTRA_CONFIG)
        )
        earth = existing.earth
        styleSelection = existing.styleSelection
        mapTheme = existing.mapTheme
        clouds = existing.clouds
        photoUri = existing.photoUri
        savedPhotoUri = existing.photoUri
        clearPhoto = existing.clearPhoto
        overlayDetails = existing.overlayDetails
        overlayStyle = existing.overlayStyle
        overlayPosition = existing.overlayPosition
        overlayShowName = existing.overlayShowName
        overlayShowCoords = existing.overlayShowCoords
        overlayShowUpdated = existing.overlayShowUpdated
        overlayShowStyle = existing.overlayShowStyle
        weatherEnabled = existing.weatherEnabled
        weatherProvider = existing.weatherProvider
        weatherUnit = existing.weatherUnit
        weatherPosition = existing.weatherPosition
        overlayOffsetX = existing.overlayOffsetX
        overlayOffsetY = existing.overlayOffsetY
        weatherOffsetX = existing.weatherOffsetX
        weatherOffsetY = existing.weatherOffsetY

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(8))
        }
        previewNormalHeight = dp(130)

        // Pinned preview: it stays visible while the form below scrolls.
        previewImg = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Preview of this action"
        }
        preview = WallpaperPreview(previewImg)
        previewFrame = FrameLayout(this)
        previewCard = MaterialCardView(this).apply {
            radius = dp(16).toFloat()
            cardElevation = 0f
            setContentPadding(0, 0, 0, 0)
            addView(previewImg, FrameLayout.LayoutParams(-1, -1))
        }
        previewToggle = FloatingActionButton(this).apply {
            id = View.generateViewId()
            setImageResource(R.drawable.ic_fullscreen)
            contentDescription = "Show full-screen preview"
            size = FloatingActionButton.SIZE_MINI
            useCompatPadding = false
            setOnClickListener { setPreviewExpanded(!previewExpanded) }
        }
        previewFrame.addView(previewCard, FrameLayout.LayoutParams(-1, -1))
        previewFrame.addView(previewToggle, FrameLayout.LayoutParams(-2, -2, android.view.Gravity.TOP or android.view.Gravity.END).apply {
            topMargin = dp(8); rightMargin = dp(8)
        })
        root.addView(previewFrame, LinearLayout.LayoutParams(-1, previewNormalHeight).apply { bottomMargin = dp(8) })

        tabs = TabLayout(this).apply {
            tabMode = TabLayout.MODE_FIXED
            tabGravity = TabLayout.GRAVITY_FILL
            addTab(newTab().setText("Configure"))
            addTab(newTab().setText("Photo"))
            addTab(newTab().setText("Overlay"))
        }
        root.addView(tabs, LinearLayout.LayoutParams(-1, -2))

        val configurePage = page()
        val overlayPage = page()
        val photoPage = page()
        val pageScrolls = listOf(configurePage, photoPage, overlayPage).map {
            ScrollView(this).apply { addView(it) }
        }
        contentFrame = FrameLayout(this)
        pageScrolls.forEachIndexed { index, scroll ->
            contentFrame.addView(scroll, FrameLayout.LayoutParams(-1, -1))
            scroll.visibility = if (index == 0) View.VISIBLE else View.GONE
        }
        root.addView(contentFrame, LinearLayout.LayoutParams(-1, 0, 1f))
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                pageScrolls.forEachIndexed { index, scroll ->
                    scroll.visibility = if (index == tab.position) View.VISIBLE else View.GONE
                }
            }
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })

        // Save / Cancel pinned at the bottom.
        buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        val cancel = MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = "Cancel"
            setOnClickListener {
                setResult(RESULT_CANCELED)
                finish()
            }
        }
        val save = MaterialButton(this).apply {
            text = "Save"
            setOnClickListener { saveAndFinish() }
        }
        buttons.addView(cancel, LinearLayout.LayoutParams(0, -2, 1f))
        buttons.addView(save, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8) })
        root.addView(buttons)

        // ------------------------------------------------------------------ Configure tab
        val mapStyleSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val earthSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        configurePage.addView(heading("Type").apply { setPadding(0, 0, 0, dp(4)) })
        val keepType = radio("Unchanged")
        val mapType = radio("Map")
        val earthType = radio("Earth")
        val typeGroup = group(keepType, mapType, earthType)
        when (earth) {
            null -> typeGroup.check(keepType.id)
            false -> typeGroup.check(mapType.id)
            true -> typeGroup.check(earthType.id)
        }
        typeGroup.setOnCheckedChangeListener { _, id ->
            earth = when (id) {
                mapType.id -> false
                earthType.id -> true
                else -> null
            }
            syncTypeSections(mapStyleSection, earthSection)
            schedulePreview()
        }
        configurePage.addView(typeGroup)

        // Map-only controls, hidden when Earth is selected (like the app settings).
        mapStyleSection.addView(heading("Style"))
        mapStyleSection.addView(note("Manual always uses Style. Auto switches between Light style and Dark style with Android's light/dark mode."))

        val manualStyleSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val lightStyleSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val darkStyleSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val keepMode = radio("Unchanged")
        val manualMode = radio("Manual")
        val autoMode = radio("Auto")
        val modeGroup = group(keepMode, manualMode, autoMode)
        when (styleSelection) {
            null -> modeGroup.check(keepMode.id)
            StyleSelection.MANUAL -> modeGroup.check(manualMode.id)
            StyleSelection.AUTO_SYSTEM -> modeGroup.check(autoMode.id)
        }
        modeGroup.setOnCheckedChangeListener { _, id ->
            styleSelection = when (id) {
                manualMode.id -> StyleSelection.MANUAL
                autoMode.id -> StyleSelection.AUTO_SYSTEM
                else -> null
            }
            syncStyleSections(manualStyleSection, lightStyleSection, darkStyleSection)
            schedulePreview()
        }
        mapStyleSection.addView(label("Style mode"))
        mapStyleSection.addView(modeGroup)

        styleChoice = existing.style
        lightStyleChoice = existing.lightStyle
        darkStyleChoice = existing.darkStyle

        manualStyleSection.addView(label("Style (manual)"))
        manualStyleSection.addView(dropdownField(this, "Style", MapStyle.entries, { it.label }, styleChoice, unchangedLabel = "Unchanged") {
            styleChoice = it; schedulePreview()
        })
        mapStyleSection.addView(manualStyleSection)
        lightStyleSection.addView(label("Light style (auto)"))
        lightStyleSection.addView(dropdownField(this, "Light style", MapStyle.entries, { it.label }, lightStyleChoice, unchangedLabel = "Unchanged") {
            lightStyleChoice = it; schedulePreview()
        })
        mapStyleSection.addView(lightStyleSection)
        darkStyleSection.addView(label("Dark style (auto)"))
        darkStyleSection.addView(dropdownField(this, "Dark style", MapStyle.entries, { it.label }, darkStyleChoice, unchangedLabel = "Unchanged") {
            darkStyleChoice = it; schedulePreview()
        })
        mapStyleSection.addView(darkStyleSection)
        syncStyleSections(manualStyleSection, lightStyleSection, darkStyleSection)

        mapStyleSection.addView(heading("Overlay theme"))
        val keepTheme = radio("Unchanged")
        val autoTheme = radio("Match style")
        val lightTheme = radio("Light")
        val darkTheme = radio("Dark")
        val themeGroup = group(keepTheme, autoTheme, lightTheme, darkTheme, vertical = true)
        when (mapTheme) {
            null -> themeGroup.check(keepTheme.id)
            MapTheme.AUTO -> themeGroup.check(autoTheme.id)
            MapTheme.LIGHT -> themeGroup.check(lightTheme.id)
            MapTheme.DARK -> themeGroup.check(darkTheme.id)
        }
        themeGroup.setOnCheckedChangeListener { _, id ->
            mapTheme = when (id) {
                autoTheme.id -> MapTheme.AUTO
                lightTheme.id -> MapTheme.LIGHT
                darkTheme.id -> MapTheme.DARK
                else -> null
            }
            schedulePreview()
        }
        mapStyleSection.addView(themeGroup)
        configurePage.addView(mapStyleSection)

        // Earth-only controls.
        earthSection.addView(heading("Earth"))
        zoomRow = SliderRow(this, "Zoom", 1f, 3f, 0.1f, existing.zoom, "×",
            optional = true, showInput = false, default = 1.6f,
            format = { String.format(Locale.US, "%.1f×", it) }) { schedulePreview() }
        tiltRow = SliderRow(this, "Tilt", 0f, 50f, 1f, existing.tilt, "°",
            optional = true, showInput = false, default = 15f,
            format = { "${it.roundToInt()}°" }) { schedulePreview() }
        spinRow = SliderRow(this, "Spin", -70f, 70f, 1f, existing.spin, "°",
            optional = true, showInput = false, default = 0f,
            format = { "${it.roundToInt()}°" }) { schedulePreview() }
        earthSection.addView(zoomRow)
        earthSection.addView(tiltRow)
        earthSection.addView(spinRow)

        val keepClouds = radio("Unchanged")
        val onClouds = radio("On")
        val offClouds = radio("Off")
        val cloudsGroup = group(keepClouds, onClouds, offClouds)
        when (clouds) {
            null -> cloudsGroup.check(keepClouds.id)
            true -> cloudsGroup.check(onClouds.id)
            false -> cloudsGroup.check(offClouds.id)
        }
        cloudsGroup.setOnCheckedChangeListener { _, id ->
            clouds = when (id) {
                onClouds.id -> true
                offClouds.id -> false
                else -> null
            }
            schedulePreview()
        }
        earthSection.addView(label("Clouds / weather imagery"))
        earthSection.addView(cloudsGroup)
        configurePage.addView(earthSection)
        syncTypeSections(mapStyleSection, earthSection)

        configurePage.addView(heading("Refresh"))
        refreshRow = SliderRow(
            this, "Refresh interval", Prefs.REFRESH_MIN.toFloat(), Prefs.REFRESH_MAX.toFloat(),
            Prefs.REFRESH_STEP.toFloat(), existing.refreshMin?.toFloat(), "min",
            optional = true, showInput = false, default = 60f,
            format = { "${it.roundToInt()} min" },
        ) { schedulePreview() }
        configurePage.addView(refreshRow)
        configurePage.addView(note("The wallpaper also refreshes when it becomes visible."))

        // ------------------------------------------------------------------ Overlay tab
        overlayPage.addView(heading("Location details").apply { setPadding(0, 0, 0, dp(4)) })
        overlayPage.addView(note("Choose what the details box shows. “Unchanged” keeps the current value."))
        overlayPage.addView(label("When to show"))
        overlayPage.addView(dropdownField(this, "Details visibility", OverlayDetails.entries, { it.label }, overlayDetails, unchangedLabel = "Unchanged") {
            overlayDetails = it; schedulePreview()
        })
        overlayPage.addView(label("Style"))
        overlayPage.addView(dropdownField(this, "Details style", OverlayStyle.entries, { it.label }, overlayStyle, unchangedLabel = "Unchanged") {
            overlayStyle = it; schedulePreview()
        })
        overlayPage.addView(label("Position"))
        overlayPage.addView(dropdownField(this, "Details position", OverlayPosition.entries, { it.label }, overlayPosition, unchangedLabel = "Unchanged") {
            overlayPosition = it; schedulePreview()
        })
        overlayOffsetRX = offsetSlider("Details horizontal offset", existing.overlayOffsetX)
        overlayOffsetRY = offsetSlider("Details vertical offset", existing.overlayOffsetY)
        overlayPage.addView(overlayOffsetRX)
        overlayPage.addView(overlayOffsetRY)
        overlayPage.addView(triBool("Place name", overlayShowName) { overlayShowName = it })
        overlayPage.addView(triBool("Coordinates", overlayShowCoords) { overlayShowCoords = it })
        overlayPage.addView(triBool("Updated time", overlayShowUpdated) { overlayShowUpdated = it })
        overlayPage.addView(triBool("Map style", overlayShowStyle) { overlayShowStyle = it })

        overlayPage.addView(heading("Weather"))
        overlayPage.addView(triBool("Show weather", weatherEnabled) { weatherEnabled = it })
        overlayPage.addView(label("Provider"))
        overlayPage.addView(dropdownField(this, "Provider", WeatherProvider.entries, { it.label }, weatherProvider, unchangedLabel = "Unchanged") {
            weatherProvider = it; schedulePreview()
        })
        overlayPage.addView(label("Temperature unit"))
        overlayPage.addView(dropdownField(this, "Unit", TempUnit.entries, { it.label }, weatherUnit, unchangedLabel = "Unchanged") {
            weatherUnit = it; schedulePreview()
        })
        overlayPage.addView(label("Position"))
        overlayPage.addView(dropdownField(this, "Weather position", OverlayPosition.entries, { it.label }, weatherPosition, unchangedLabel = "Unchanged") {
            weatherPosition = it; schedulePreview()
        })
        weatherOffsetRX = offsetSlider("Weather horizontal offset", existing.weatherOffsetX)
        weatherOffsetRY = offsetSlider("Weather vertical offset", existing.weatherOffsetY)
        overlayPage.addView(weatherOffsetRX)
        overlayPage.addView(weatherOffsetRY)

        // ------------------------------------------------------------------ Photo tab
        photoPage.addView(heading("Background photo").apply { setPadding(0, 0, 0, dp(4)) })
        keepPhoto = radio("Unchanged")
        replacePhoto = radio("Replace photo")
        clearPhotoChoice = radio("Clear photo")
        val photoGroup = group(keepPhoto, replacePhoto, clearPhotoChoice, vertical = true)
        when {
            clearPhoto -> photoGroup.check(clearPhotoChoice.id)
            photoUri != null -> photoGroup.check(replacePhoto.id)
            else -> photoGroup.check(keepPhoto.id)
        }
        photoGroup.setOnCheckedChangeListener { _, id ->
            if (syncingPhoto) return@setOnCheckedChangeListener
            when (id) {
                replacePhoto.id -> {
                    clearPhoto = false
                    if (previewBackdrop == null && photoUri != null)
                        previewBackdrop = decodePreview(Uri.parse(photoUri))
                    updatePhotoLabel()
                }
                clearPhotoChoice.id -> {
                    clearPhoto = true
                    photoUri = null
                    previewBackdrop = null
                    updatePhotoLabel()
                }
                else -> {
                    clearPhoto = false
                    photoUri = savedPhotoUri
                    previewBackdrop = null
                    updatePhotoLabel()
                }
            }
            schedulePreview()
        }
        replacePhoto.setOnClickListener { choosePhoto() }
        photoPage.addView(photoGroup)
        photoLabel = note("")
        photoPage.addView(photoLabel)
        val choosePhotoButton = MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = "Choose photo…"
            setOnClickListener {
                syncingPhoto = true
                replacePhoto.isChecked = true
                syncingPhoto = false
                clearPhoto = false
                choosePhoto()
            }
        }
        photoPage.addView(choosePhotoButton, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        photoPage.addView(note("The photo is imported when the task runs. It must stay available to this app."))
        updatePhotoLabel()

        dimRow = SliderRow(this, "Photo dimming", 0f, Prefs.BG_DIM_MAX.toFloat(), 5f, existing.bgDim?.toFloat(), "%",
            optional = true, showInput = false, default = 35f,
            format = { "${it.roundToInt()}%" }) { schedulePreview() }
        photoPage.addView(dimRow)

        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (previewExpanded) {
                    setPreviewExpanded(false)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
        previewImg.doOnLayout { schedulePreview() }
        previewImg.post { schedulePreview() }

        // targetSdk 35 enforces edge-to-edge on Android 15; keep the form clear of the system bars
        // (and the keyboard) instead of drawing underneath them.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(dp(20), dp(16) + bars.top, dp(20), dp(8) + maxOf(bars.bottom, ime.bottom))
            insets
        }
    }

    /**
     * Map controls and Earth controls are mutually exclusive, like in the app settings.
     * “Unchanged” follows whatever the app is currently set to.
     */
    private fun syncTypeSections(mapStyleSection: LinearLayout, earthSection: LinearLayout) {
        val isEarth = earth ?: Prefs.load(this).earth
        mapStyleSection.visibility = if (isEarth) View.GONE else View.VISIBLE
        earthSection.visibility = if (isEarth) View.VISIBLE else View.GONE
    }

    /** Same idea for Manual vs Auto: “Unchanged” shows the sections of the app's current mode. */
    private fun syncStyleSections(manual: LinearLayout, light: LinearLayout, dark: LinearLayout) {
        val auto = (styleSelection ?: Prefs.load(this).styleSelection) == StyleSelection.AUTO_SYSTEM
        manual.visibility = if (auto) View.GONE else View.VISIBLE
        light.visibility = if (auto) View.VISIBLE else View.GONE
        dark.visibility = if (auto) View.VISIBLE else View.GONE
    }

    private fun setPreviewExpanded(expanded: Boolean) {
        if (previewExpanded == expanded) return
        previewExpanded = expanded
        tabs.visibility = if (expanded) View.GONE else View.VISIBLE
        contentFrame.visibility = if (expanded) View.GONE else View.VISIBLE
        buttons.visibility = if (expanded) View.GONE else View.VISIBLE
        previewFrame.layoutParams = if (expanded) {
            LinearLayout.LayoutParams(-1, 0, 1f)
        } else {
            LinearLayout.LayoutParams(-1, previewNormalHeight)
        }
        previewFrame.setPadding(0, 0, 0, if (expanded) 0 else dp(8))
        previewCard.radius = if (expanded) 0f else dp(16).toFloat()
        root.setPadding(
            if (expanded) 0 else dp(20),
            if (expanded) 0 else dp(16),
            if (expanded) 0 else dp(20),
            if (expanded) 0 else dp(8),
        )
        previewToggle.setImageResource(if (expanded) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen)
        previewToggle.contentDescription =
            if (expanded) "Exit full-screen preview" else "Show full-screen preview"
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (expanded) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        root.requestApplyInsets()
        schedulePreview()
    }

    /** Current app settings with this action's changes applied, used only for the preview. */
    private fun previewSettings(): Settings {
        var s = Prefs.load(this)
        earth?.let { s = s.copy(earth = it) }
        styleChoice?.let { s = s.copy(style = it) }
        styleSelection?.let { s = s.copy(styleSelection = it) }
        lightStyleChoice?.let { s = s.copy(lightStyle = it) }
        darkStyleChoice?.let { s = s.copy(darkStyle = it) }
        mapTheme?.let { s = s.copy(mapTheme = it) }
        clouds?.let { s = s.copy(clouds = it) }
        zoomRow.value()?.let { s = s.copy(zoom = it.coerceIn(1f, 3f)) }
        tiltRow.value()?.let { s = s.copy(tilt = it.coerceIn(0f, 50f)) }
        spinRow.value()?.let { s = s.copy(spin = it.coerceIn(-70f, 70f)) }
        refreshRow.value()?.let { s = s.copy(refreshMin = it.roundToInt()) }
        dimRow.value()?.let { s = s.copy(bgDim = it.roundToInt()) }
        overlayDetails?.let { s = s.copy(overlayDetails = it) }
        overlayStyle?.let { s = s.copy(overlayStyle = it) }
        overlayPosition?.let { s = s.copy(overlayPosition = it) }
        overlayShowName?.let { s = s.copy(overlayShowName = it) }
        overlayShowCoords?.let { s = s.copy(overlayShowCoords = it) }
        overlayShowUpdated?.let { s = s.copy(overlayShowUpdated = it) }
        overlayShowStyle?.let { s = s.copy(overlayShowStyle = it) }
        weatherEnabled?.let { s = s.copy(weatherEnabled = it) }
        weatherProvider?.let { s = s.copy(weatherProvider = it) }
        weatherUnit?.let { s = s.copy(weatherUnit = it) }
        weatherPosition?.let { s = s.copy(weatherPosition = it) }
        overlayOffsetRX.value()?.let { s = s.copy(overlayOffsetX = it.roundToInt()) }
        overlayOffsetRY.value()?.let { s = s.copy(overlayOffsetY = it.roundToInt()) }
        weatherOffsetRX.value()?.let { s = s.copy(weatherOffsetX = it.roundToInt()) }
        weatherOffsetRY.value()?.let { s = s.copy(weatherOffsetY = it.roundToInt()) }
        // A photo picked here is imported when the task runs, so the preview keeps the current one.
        return s
    }

    private fun schedulePreview() {
        if (!::preview.isInitialized) return
        val fullscreen = previewExpanded
        val backdrop = previewBackdrop
        val cleared = clearPhoto
        preview.schedule(
            fullscreen,
            backdropProvider = { backdrop },
            ignoreStoredPhoto = { cleared },
        ) { previewSettings() }
    }

    /** Small in-memory copy of the picked photo, used only to render the preview. */
    private fun decodePreview(uri: Uri): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 800 && bounds.outHeight / (sample * 2) >= 400) sample *= 2
        contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }.onFailure { AppLog.w("TaskerEdit", "Could not decode the photo for the preview", it) }.getOrNull()

    override fun onDestroy() {
        preview.destroy()
        super.onDestroy()
    }

    private fun saveAndFinish() {
        val config = TaskerConfig(
            earth = earth,
            style = styleChoice,
            styleSelection = styleSelection,
            lightStyle = lightStyleChoice,
            darkStyle = darkStyleChoice,
            mapTheme = mapTheme,
            clouds = clouds,
            zoom = zoomRow.value(),
            tilt = tiltRow.value(),
            spin = spinRow.value(),
            refreshMin = refreshRow.value()?.roundToInt(),
            bgDim = dimRow.value()?.roundToInt(),
            photoUri = photoUri.takeUnless { clearPhoto },
            clearPhoto = clearPhoto,
            overlayDetails = overlayDetails,
            overlayStyle = overlayStyle,
            overlayPosition = overlayPosition,
            overlayShowName = overlayShowName,
            overlayShowCoords = overlayShowCoords,
            overlayShowUpdated = overlayShowUpdated,
            overlayShowStyle = overlayShowStyle,
            weatherEnabled = weatherEnabled,
            weatherProvider = weatherProvider,
            weatherUnit = weatherUnit,
            weatherPosition = weatherPosition,
            overlayOffsetX = overlayOffsetRX.value()?.roundToInt(),
            overlayOffsetY = overlayOffsetRY.value()?.roundToInt(),
            weatherOffsetX = weatherOffsetRX.value()?.roundToInt(),
            weatherOffsetY = weatherOffsetRY.value()?.roundToInt(),
        )
        val result = Intent().apply {
            putExtra(
                TaskerPlugin.EXTRA_BUNDLE,
                Bundle().apply { putString(TaskerPlugin.EXTRA_CONFIG, config.toJson()) },
            )
            putExtra(TaskerPlugin.EXTRA_STRING_BLURB, config.blurb())
        }
        setResult(RESULT_OK, result)
        finish()
    }

    private fun choosePhoto() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        runCatching { pickPhoto.launch(intent) }.onFailure {
            AppLog.w("TaskerEdit", "Could not open photo picker", it)
            Toast.makeText(this, "No photo picker available", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updatePhotoLabel() {
        if (!::photoLabel.isInitialized) return
        photoLabel.text = when {
            clearPhoto -> "The photo will be removed when this action runs."
            photoUri != null -> "Photo: ${displayName(photoUri)}"
            else -> "No photo is configured for this action."
        }
    }

    private fun displayName(raw: String?): String {
        if (raw.isNullOrBlank()) return "none"
        val uri = Uri.parse(raw)
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "selected photo"
    }

    // ------------------------------------------------------------------ small builders

    private fun page() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(8), 0, dp(24))
    }

    private fun heading(text: String) = TextView(this).apply {
        this.text = text
        setTextAppearance(M.style.TextAppearance_Material3_TitleMedium)
        setPadding(0, dp(20), 0, dp(4))
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        setTextAppearance(M.style.TextAppearance_Material3_BodyMedium)
        setPadding(0, dp(12), 0, dp(2))
    }

    private fun note(text: String) = TextView(this).apply {
        this.text = text
        setTextAppearance(M.style.TextAppearance_Material3_BodyMedium)
        alpha = 0.72f
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun radio(text: String) = MaterialRadioButton(this).apply {
        id = View.generateViewId()
        this.text = text
    }

    private fun group(
        vararg buttons: MaterialRadioButton,
        vertical: Boolean = false,
    ) = RadioGroup(this).apply {
        orientation = if (vertical) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        buttons.forEach { addView(it) }
    }

    /** Optional -100..100 dp nudge slider for an overlay offset. */
    private fun offsetSlider(text: String, initial: Int?): SliderRow =
        SliderRow(this, text, -100f, 100f, 5f, initial?.toFloat(), "dp",
            optional = true, showInput = false, default = 0f,
            format = { "${it.roundToInt()}" }) { schedulePreview() }

    /** Unchanged / On / Off radio row for an optional boolean. */
    private fun triBool(text: String, initial: Boolean?, onChange: (Boolean?) -> Unit): LinearLayout {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        wrap.addView(label(text))
        val keep = radio("Unchanged")
        val on = radio("On")
        val off = radio("Off")
        val g = group(keep, on, off)
        when (initial) {
            null -> g.check(keep.id)
            true -> g.check(on.id)
            false -> g.check(off.id)
        }
        g.setOnCheckedChangeListener { _, id ->
            onChange(when (id) {
                on.id -> true
                off.id -> false
                else -> null
            })
            schedulePreview()
        }
        wrap.addView(g)
        return wrap
    }
}
