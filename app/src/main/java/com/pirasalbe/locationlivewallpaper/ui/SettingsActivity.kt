package com.pirasalbe.locationlivewallpaper.ui

import android.Manifest
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.doOnLayout
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.tabs.TabLayout
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.pirasalbe.locationlivewallpaper.LiveWallpaperService
import com.pirasalbe.locationlivewallpaper.R
import com.pirasalbe.locationlivewallpaper.WallpaperBus
import com.pirasalbe.locationlivewallpaper.data.AppLog
import com.pirasalbe.locationlivewallpaper.data.Background
import com.pirasalbe.locationlivewallpaper.data.ConfigIO
import com.pirasalbe.locationlivewallpaper.data.KeyProvider
import com.pirasalbe.locationlivewallpaper.data.MapStyle
import com.pirasalbe.locationlivewallpaper.data.MapTheme
import com.pirasalbe.locationlivewallpaper.data.OverlayDetails
import com.pirasalbe.locationlivewallpaper.data.OverlayPosition
import com.pirasalbe.locationlivewallpaper.data.OverlayStyle
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.data.Profiles
import com.pirasalbe.locationlivewallpaper.data.Settings
import com.pirasalbe.locationlivewallpaper.data.StyleSelection
import com.pirasalbe.locationlivewallpaper.data.TempUnit
import com.pirasalbe.locationlivewallpaper.data.WeatherProvider
import com.pirasalbe.locationlivewallpaper.tasker.TaskerReceiver
import com.pirasalbe.locationlivewallpaper.ui.preview.WallpaperPreview
import com.pirasalbe.locationlivewallpaper.ui.widgets.SliderRow
import com.pirasalbe.locationlivewallpaper.ui.widgets.codeBlock
import com.pirasalbe.locationlivewallpaper.ui.widgets.dp
import com.pirasalbe.locationlivewallpaper.ui.widgets.dropdownField
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import com.google.android.material.R as M

class SettingsActivity : AppCompatActivity() {
    private val backgroundPermission =
        registerForActivityResult(RequestPermission()) {
            syncLocationSection()
            refreshWallpaper()
        }
    private val foregroundPermissions =
        registerForActivityResult(RequestMultiplePermissions()) {
            // Android 10+: background location must be requested separately, after foreground.
            if (Build.VERSION.SDK_INT >= 29) {
                backgroundPermission.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            } else {
                syncLocationSection()
                refreshWallpaper()
            }
        }
    private val pickPhoto = registerForActivityResult(OpenDocument()) { uri -> uri?.let { importPhoto(it) } }
    private val createBackup = registerForActivityResult(CreateDocument("application/json")) { uri -> uri?.let { writeBackup(it) } }
    private val openBackup = registerForActivityResult(OpenDocument()) { uri -> uri?.let { readBackup(it) } }
    private val createLogs = registerForActivityResult(CreateDocument("text/plain")) { uri -> uri?.let { writeLogs(it) } }

    private var earth = false
    private var style = MapStyle.VOYAGER
    private var styleSelection = StyleSelection.MANUAL
    private var lightStyle = MapStyle.LIGHT
    private var darkStyle = MapStyle.DARK
    private var mapTheme = MapTheme.AUTO
    private var cartoKey = ""
    private var maptilerKey = ""
    private var zoom = 1.6f
    private var tilt = 15f
    private var spin = 0f
    private var clouds = true
    private var refreshMin = 60
    private var bgDim = 35
    private var overlayDetails = OverlayDetails.AUTO
    private var overlayStyle = OverlayStyle.MATERIAL
    private var overlayPosition = OverlayPosition.BOTTOM_CENTER
    private var overlayShowName = true
    private var overlayShowCoords = true
    private var overlayShowUpdated = true
    private var overlayShowStyle = true
    private var overlayOffsetX = 0
    private var overlayOffsetY = 0
    private var weatherEnabled = false
    private var weatherProvider = WeatherProvider.OPEN_METEO
    private var weatherUnit = TempUnit.CELSIUS
    private var weatherPosition = OverlayPosition.TOP_END
    private var weatherOffsetX = 0
    private var weatherOffsetY = 0
    private var weatherRefreshMin = 0
    private var openWeatherKey = ""
    private var googleWeatherKey = ""
    private var refreshWithoutWallpaper = false

    private lateinit var rootLayout: LinearLayout
    private lateinit var previewFrame: FrameLayout
    private lateinit var previewCard: MaterialCardView
    private lateinit var previewToggle: FloatingActionButton
    private lateinit var previewImg: ImageView
    private lateinit var previewLabel: TextView
    private lateinit var bodyFrame: FrameLayout
    private lateinit var setWallpaperFab: ExtendedFloatingActionButton
    private lateinit var previewThemeFab: FloatingActionButton

    /** Preview-only light/dark override for Auto system mode; null follows the system. */
    private var previewDark: Boolean? = null
    private lateinit var tabs: TabLayout
    private lateinit var pages: List<View>
    private lateinit var bottomNav: BottomNavigationView
    private lateinit var pagesHost: FrameLayout
    private lateinit var profilesPage: LinearLayout
    private lateinit var settingsPage: View
    private lateinit var infoPage: View
    private var currentDestination = DEST_PROFILES
    private lateinit var keysStatus: TextView
    private lateinit var keysScroll: ScrollView
    private lateinit var keyWarning: MaterialCardView
    private lateinit var keyWarningText: TextView
    private lateinit var cartoKeySection: LinearLayout
    private lateinit var maptilerKeySection: LinearLayout
    private lateinit var locationStatus: TextView
    private lateinit var grantLocation: MaterialButton
    private var previewNormalHeight = 0
    private var previewExpanded = false

    /** In-memory copy of the active profile's photo, so the preview shows it before import. */
    private var previewBackdrop: Bitmap? = null
    private var previewOwnsStoredPhoto = false
    private lateinit var profileHeaderView: LinearLayout

    private lateinit var modeGroup: MaterialButtonToggleGroup
    private lateinit var bMap: MaterialButton
    private lateinit var bEarth: MaterialButton
    private lateinit var styleModeGroup: MaterialButtonToggleGroup
    private lateinit var manualStyleSection: LinearLayout
    private lateinit var lightStyleSection: LinearLayout
    private lateinit var darkStyleSection: LinearLayout
    private lateinit var mapSection: LinearLayout
    private lateinit var earthSection: LinearLayout
    private lateinit var cloudsSwitch: MaterialSwitch
    private lateinit var photoInfo: TextView
    private lateinit var removePhoto: MaterialButton

    private lateinit var preview: WallpaperPreview
    private val ioExec = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var saveRunnable: Runnable? = null
    private var suppressAutoSave = false
    private var loadedStamp = 0L

    /** Profile that was active when the photo picker was opened; the callback may arrive later. */
    private var photoTargetProfileId: String? = null

    /** Last keyboard visibility reported by the inset listener, used to log transitions only. */
    private var imeVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)
        loadedStamp = Prefs.stamp(this)
        val settings = Prefs.load(this)
        earth = settings.earth
        style = settings.style
        styleSelection = settings.styleSelection
        lightStyle = settings.lightStyle
        darkStyle = settings.darkStyle
        mapTheme = settings.mapTheme
        zoom = settings.zoom
        tilt = settings.tilt
        spin = settings.spin
        clouds = settings.clouds
        refreshMin = settings.refreshMin
        cartoKey = settings.cartoKey
        maptilerKey = settings.maptilerKey
        bgDim = settings.bgDim
        overlayDetails = settings.overlayDetails
        overlayStyle = settings.overlayStyle
        overlayPosition = settings.overlayPosition
        overlayShowName = settings.overlayShowName
        overlayShowCoords = settings.overlayShowCoords
        overlayShowUpdated = settings.overlayShowUpdated
        overlayShowStyle = settings.overlayShowStyle
        overlayOffsetX = settings.overlayOffsetX
        overlayOffsetY = settings.overlayOffsetY
        weatherEnabled = settings.weatherEnabled
        weatherProvider = settings.weatherProvider
        weatherUnit = settings.weatherUnit
        weatherPosition = settings.weatherPosition
        weatherOffsetX = settings.weatherOffsetX
        weatherOffsetY = settings.weatherOffsetY
        weatherRefreshMin = settings.weatherRefreshMin
        openWeatherKey = settings.openWeatherKey
        googleWeatherKey = settings.googleWeatherKey
        refreshWithoutWallpaper = settings.refreshWithoutWallpaper

        rootLayout =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(16), dp(20), 0)
            }
        pagesHost = FrameLayout(this)
        profilesPage = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Keep the live preview pinned to the top third; only the settings scroll below it.
        val screenH = resources.displayMetrics.heightPixels / resources.displayMetrics.density
        previewNormalHeight = dp((screenH / 3).roundToInt().coerceIn(160, 260))

        previewFrame = FrameLayout(this).apply { setPadding(0, 0, 0, dp(8)) }
        previewCard =
            MaterialCardView(this).apply {
                radius = dp(24).toFloat()
                cardElevation = dp(2).toFloat()
                strokeWidth = 0
                setContentPadding(0, 0, 0, 0)
            }
        previewImg =
            ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                contentDescription = "Live wallpaper preview"
            }
        preview = WallpaperPreview(previewImg)
        previewCard.addView(previewImg, FrameLayout.LayoutParams(-1, -1))
        previewToggle =
            FloatingActionButton(this).apply {
                id = View.generateViewId()
                setImageResource(R.drawable.ic_fullscreen)
                contentDescription = "Show full-screen preview"
                size = FloatingActionButton.SIZE_MINI
                useCompatPadding = false
                setOnClickListener { setPreviewExpanded(!previewExpanded) }
            }
        previewFrame.addView(previewCard, FrameLayout.LayoutParams(-1, -1))
        previewFrame.addView(
            previewToggle,
            FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
                topMargin = dp(10)
                rightMargin = dp(10)
            },
        )
        profilesPage.addView(previewFrame, LinearLayout.LayoutParams(-1, previewNormalHeight))

        previewLabel =
            TextView(this).apply {
                setTextAppearance(M.style.TextAppearance_Material3_TitleSmall)
                setPadding(0, dp(2), 0, dp(6))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
        profilesPage.addView(previewLabel, LinearLayout.LayoutParams(-1, -2))
        profileHeaderView = profileHeader()
        profilesPage.addView(profileHeaderView, LinearLayout.LayoutParams(-1, -2))

        bodyFrame = FrameLayout(this)
        val bodyColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tabs =
            TabLayout(this).apply {
                tabMode = TabLayout.MODE_SCROLLABLE
                tabGravity = TabLayout.GRAVITY_FILL
                addTab(newTab().setText("Configure"))
                addTab(newTab().setText("Photo"))
                addTab(newTab().setText("Overlay"))
            }
        val tabRow =
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
        tabRow.addView(tabs, LinearLayout.LayoutParams(0, -2, 1f))
        bodyColumn.addView(tabRow, LinearLayout.LayoutParams(-1, -2))

        val contentFrame = FrameLayout(this)
        bodyColumn.addView(contentFrame, LinearLayout.LayoutParams(-1, 0, 1f))
        pages =
            listOf(
                buildConfigurationPage(),
                buildPhotoPage(),
                buildOverlayPage(),
            )
        pages.forEach { contentFrame.addView(it, FrameLayout.LayoutParams(-1, -1)) }
        pages.forEachIndexed { index, page -> page.visibility = if (index == 0) View.VISIBLE else View.GONE }

        bodyFrame.addView(bodyColumn, FrameLayout.LayoutParams(-1, -1))
        val fabRow =
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                clipChildren = false
            }
        setWallpaperFab =
            ExtendedFloatingActionButton(this).apply {
                text = "Set wallpaper"
                setIconResource(R.drawable.ic_wallpaper)
                setOnClickListener { setAsWallpaper() }
            }
        previewThemeFab =
            FloatingActionButton(this).apply {
                id = View.generateViewId()
                size = FloatingActionButton.SIZE_MINI
                visibility = View.GONE
                setOnClickListener {
                    previewDark = !(previewDark ?: Prefs.isSystemDark(this@SettingsActivity))
                    updatePreviewThemeFab()
                    schedulePreview()
                }
            }
        fabRow.addView(previewThemeFab, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(12) })
        fabRow.addView(setWallpaperFab)
        bodyFrame.addView(
            fabRow,
            FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply {
                // Room for the FAB shadow, which the parent must not clip.
                bottomMargin = dp(24)
                rightMargin = dp(8)
            },
        )
        profilesPage.addView(bodyFrame, LinearLayout.LayoutParams(-1, 0, 1f))

        pagesHost.addView(profilesPage, FrameLayout.LayoutParams(-1, -1))
        settingsPage = buildSharedPage()
        pagesHost.addView(settingsPage, FrameLayout.LayoutParams(-1, -1))
        infoPage = buildInfoPage()
        pagesHost.addView(infoPage, FrameLayout.LayoutParams(-1, -1))
        settingsPage.visibility = View.GONE
        infoPage.visibility = View.GONE

        bottomNav =
            BottomNavigationView(this).apply {
                // M3 navigation bar: surface container background, no elevation (flat bar).
                elevation = 0f
                setBackgroundColor(MaterialColors.getColor(this@SettingsActivity, M.attr.colorSurfaceContainer, 0))
                menu.add(0, DEST_PROFILES, 0, "Profiles").setIcon(R.drawable.ic_wallpaper)
                menu.add(0, DEST_SETTINGS, 1, "Settings").setIcon(R.drawable.ic_settings)
                menu.add(0, DEST_INFO, 2, "Info").setIcon(R.drawable.ic_info)
                setOnItemSelectedListener { item ->
                    val target = item.itemId
                    // Leaving the profile pages is the moment to persist their edits.
                    if (currentDestination == DEST_PROFILES && target != DEST_PROFILES) persistSettings()
                    // Coming back after an import/keys change in Settings: reload, don't overwrite.
                    if (target == DEST_PROFILES && Prefs.stamp(this@SettingsActivity) != loadedStamp) {
                        suppressAutoSave = true
                        recreate()
                        return@setOnItemSelectedListener true
                    }
                    showDestination(target)
                    true
                }
            }
        rootLayout.addView(pagesHost, LinearLayout.LayoutParams(-1, 0, 1f))

        // The bottom bar spans the full width and handles its own system-bar inset; only the page
        // content above it keeps the margins.
        val screenLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        screenLayout.addView(rootLayout, LinearLayout.LayoutParams(-1, 0, 1f))
        screenLayout.addView(bottomNav, LinearLayout.LayoutParams(-1, -2))
        setContentView(screenLayout)

        // Edge-to-edge: targetSdk 35 enforces it on Android 15 anyway, so handle insets ourselves.
        applyEdgeToEdge(
            screenLayout,
            bottomBar = bottomNav,
            onIme = { visible ->
                if (visible != imeVisible) {
                    imeVisible = visible
                    // While typing, the preview only crowds the form (and a cramped editor can
                    // make the keyboard switch to its black "extract" layout): give it the space.
                    if (!previewExpanded) {
                        previewFrame.visibility = if (visible) View.GONE else View.VISIBLE
                        previewLabel.visibility = if (visible) View.GONE else View.VISIBLE
                    }
                    // Keep the sizes in the log so layout problems can be diagnosed from an
                    // exported log without a device.
                    rootLayout.post {
                        AppLog.d(
                            "Settings",
                            "IME visible=$visible: screen=${screenLayout.width}x${screenLayout.height} " +
                                "content=${rootLayout.width}x${rootLayout.height} " +
                                "preview=${previewFrame.width}x${previewFrame.height} " +
                                "body=${bodyFrame.width}x${bodyFrame.height} nav=${bottomNav.height}",
                        )
                    }
                }
            },
        ) { !previewExpanded }
        syncSystemBarAppearance()

        tabs.addOnTabSelectedListener(
            object : TabLayout.OnTabSelectedListener {
                override fun onTabSelected(tab: TabLayout.Tab) {
                    pages.forEachIndexed { index, page ->
                        page.visibility = if (index == tab.position) View.VISIBLE else View.GONE
                    }
                    updatePreviewThemeFab()
                }

                override fun onTabUnselected(tab: TabLayout.Tab) = Unit

                override fun onTabReselected(tab: TabLayout.Tab) = Unit
            },
        )

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    when {
                        previewExpanded -> setPreviewExpanded(false)
                        currentDestination != DEST_PROFILES -> bottomNav.selectedItemId = DEST_PROFILES
                        else -> {
                            isEnabled = false
                            onBackPressedDispatcher.onBackPressed()
                        }
                    }
                }
            },
        )

        modeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                earth = checkedId == bEarth.id
                syncSections()
                schedulePreview()
            }
        }
        cloudsSwitch.setOnCheckedChangeListener { _, checked ->
            clouds = checked
            schedulePreview()
        }

        loadProfilePhoto()
        syncSections()
        syncStyleMode()
        syncBackground()
        schedulePreview()
        updatePreviewLabel()
        previewImg.doOnLayout { schedulePreview() }
        previewImg.post { schedulePreview() }

        if (savedInstanceState?.getBoolean(KEY_PREVIEW_EXPANDED) == true) {
            previewFrame.post { setPreviewExpanded(true) }
        }
    }

    override fun onResume() {
        super.onResume()
        // A configuration import changed the stored profile: reload instead of later
        // overwriting it with this screen's stale in-memory values.
        if (Prefs.stamp(this) != loadedStamp) {
            suppressAutoSave = true
            recreate()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(KEY_PREVIEW_EXPANDED, previewExpanded)
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
        saveRunnable?.let { main.removeCallbacks(it) }
        saveRunnable = null
        persistSettings(notifyWallpaper = true)
        super.onStop()
    }

    override fun onDestroy() {
        saveRunnable?.let { main.removeCallbacks(it) }
        if (::preview.isInitialized) preview.destroy()
        ioExec.shutdownNow()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- pages

    private fun buildConfigurationPage(): ScrollView {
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
                setCardBackgroundColor(MaterialColors.getColor(this@SettingsActivity, M.attr.colorErrorContainer, 0))
                setOnClickListener {
                    persistSettings()
                    bottomNav.selectedItemId = DEST_SETTINGS
                }
            }
        keyWarningText =
            TextView(this).apply {
                setTextAppearance(M.style.TextAppearance_Material3_BodyMedium)
                setTextColor(MaterialColors.getColor(this@SettingsActivity, M.attr.colorOnErrorContainer, 0))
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

    private fun buildPhotoPage(): ScrollView {
        val content = pageContent()

        content.addView(title("Background photo", top = 0))
        photoInfo = body("")
        content.addView(photoInfo)
        val choosePhoto =
            MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
                text = "Choose photo"
                setOnClickListener {
                    photoTargetProfileId = Prefs.activeProfileId(this@SettingsActivity)
                    runCatching { pickPhoto.launch(arrayOf("image/*")) }
                        .onFailure { AppLog.w("Settings", "Could not open photo picker", it) }
                }
            }
        content.addView(choosePhoto, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        removePhoto =
            MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
                text = "Remove photo"
                setOnClickListener {
                    Background.clear(this@SettingsActivity)
                    previewBackdrop = null
                    previewOwnsStoredPhoto = false
                    Prefs.setProfilePhoto(this@SettingsActivity, Prefs.activeProfileId(this@SettingsActivity), null)
                    WallpaperBus.colorsChanged?.invoke()
                    syncBackground()
                    schedulePreview()
                    refreshWallpaper()
                }
            }
        content.addView(removePhoto, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        content.addView(
            SliderRow(
                this,
                "Photo dimming",
                0f,
                Prefs.BG_DIM_MAX.toFloat(),
                5f,
                bgDim.toFloat(),
                "%",
                format = { it.roundToInt().toString() },
            ) {
                it?.let { value ->
                    bgDim = value.roundToInt()
                    schedulePreview()
                }
            },
        )
        content.addView(
            body(
                "The photo is drawn first, then map tiles are blended over it: light styles use multiply, dark styles use screen." +
                    "Satellite imagery stays opaque. Changing the photo also refreshes the system Material You colors; changing the map" +
                    "style does not.",
            )
                .apply { setPadding(0, dp(4), 0, 0) },
        )

        return pageScroll(content)
    }

    private fun buildOverlayPage(): ScrollView {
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

    private fun buildMapSettingsPage(): ScrollView {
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

    private fun buildAdvancedPage(): ScrollView {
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
                isChecked = Prefs.debug(this@SettingsActivity)
            }
        content.addView(debugSwitch)
        content.addView(
            body(
                "Records detailed diagnostics for photo import, rendering and Tasker. Warnings, errors and crashes are always recorded," +
                    "even with this off.",
            ),
        )
        debugSwitch.setOnCheckedChangeListener { _, checked ->
            Prefs.setDebug(this@SettingsActivity, checked)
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

    private fun buildInfoPage(): ScrollView {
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

    // ---------------------------------------------------------------- destinations

    private fun showDestination(id: Int) {
        currentDestination = id
        profilesPage.visibility = if (id == DEST_PROFILES) View.VISIBLE else View.GONE
        settingsPage.visibility = if (id == DEST_SETTINGS) View.VISIBLE else View.GONE
        infoPage.visibility = if (id == DEST_INFO) View.VISIBLE else View.GONE
    }

    /** Shared (global) settings hosted by the Settings destination: API keys, location, backup, debug. */
    private fun buildSharedPage(): View {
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

    /** Profile picker and its actions; selecting a profile activates it. */
    private fun profileHeader(): LinearLayout {
        val wrap =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 0, 0, dp(4))
            }
        val row =
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
        val profiles = Prefs.profiles(this)
        val active = Prefs.activeProfile(this)
        row.addView(
            dropdownField(this, "Profile", profiles, { it.name }, active) { picked ->
                if (picked != null && picked.id != Prefs.activeProfileId(this)) {
                    persistSettings()
                    activateAndReload(picked.id)
                }
            },
            LinearLayout.LayoutParams(0, -2, 1f),
        )

        fun iconButton(
            icon: Int,
            description: String,
            onClick: (View) -> Unit,
        ): ImageButton =
            ImageButton(this).apply {
                setImageResource(icon)
                contentDescription = description
                setColorFilter(MaterialColors.getColor(this@SettingsActivity, M.attr.colorOnSurfaceVariant, 0))
                val tv = android.util.TypedValue()
                theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)
                setBackgroundResource(tv.resourceId)
                setOnClickListener { onClick(it) }
            }
        row.addView(
            iconButton(R.drawable.ic_add, "New profile") {
                promptProfileName("New profile", "") { name ->
                    activateAndReload(Prefs.createProfile(this, name).id)
                }
            },
            LinearLayout.LayoutParams(dp(48), dp(48)),
        )
        row.addView(
            iconButton(R.drawable.ic_more_vert, "Profile actions") { anchor ->
                showProfileMenu(anchor, active)
            },
            LinearLayout.LayoutParams(dp(48), dp(48)),
        )
        wrap.addView(row)
        return wrap
    }

    private fun showProfileMenu(
        anchor: View,
        active: Prefs.Profile,
    ) {
        PopupMenu(this, anchor).apply {
            menu.add("Rename").setOnMenuItemClickListener {
                promptProfileName("Rename profile", active.name) { name ->
                    Prefs.renameProfile(this@SettingsActivity, active.id, name)
                    recreate()
                }
                true
            }
            menu.add("Duplicate").setOnMenuItemClickListener {
                Prefs.duplicateProfile(this@SettingsActivity, active.id)?.let { activateAndReload(it.id) }
                true
            }
            menu.add("Delete").setOnMenuItemClickListener {
                if (Prefs.profiles(this@SettingsActivity).size <= 1) {
                    Toast.makeText(this@SettingsActivity, "The last profile cannot be deleted", Toast.LENGTH_SHORT).show()
                } else {
                    MaterialAlertDialogBuilder(this@SettingsActivity)
                        .setTitle("Delete “${active.name}”?")
                        .setMessage("Its settings will be removed. Other profiles are not affected.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete") { _, _ ->
                            // The deleted profile is the active one: its in-memory settings must
                            // not be persisted into the profile that becomes active next.
                            if (Prefs.deleteProfile(this@SettingsActivity, active.id)) {
                                activateAndReload(Prefs.activeProfileId(this@SettingsActivity), persist = false)
                            }
                        }
                        .show()
                }
                true
            }
            show()
        }
    }

    private fun promptProfileName(
        titleText: String,
        initial: String,
        onOk: (String) -> Unit,
    ) {
        val box =
            TextInputLayout(this).apply {
                hint = "Profile name"
                boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            }
        val input =
            TextInputEditText(this).apply {
                setText(initial)
                setSelection(initial.length)
            }
        box.addView(input)
        val container =
            FrameLayout(this).apply {
                setPadding(dp(24), dp(8), dp(24), 0)
                addView(box)
            }
        MaterialAlertDialogBuilder(this)
            .setTitle(titleText)
            .setView(container)
            .setPositiveButton("OK") { _, _ -> onOk(input.text?.toString()?.trim().orEmpty()) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun activateAndReload(
        id: String,
        persist: Boolean = true,
    ) {
        // Save the edits made so far, then freeze this screen: recreate() runs onStop, and that
        // must not write these in-memory settings into the profile we are switching to.
        if (persist) persistSettings()
        suppressAutoSave = true
        saveRunnable?.let { main.removeCallbacks(it) }
        saveRunnable = null
        AppLog.d("Settings", "Switching to profile $id (persist=$persist)")
        Thread {
            Profiles.activate(this, id)
            runOnUiThread { recreate() }
        }.apply { isDaemon = true }.start()
    }

    /** Loads the active profile's photo for the preview and remembers whether it owns the stored file. */
    private fun loadProfilePhoto() {
        val profile = Prefs.activeProfile(this)
        previewOwnsStoredPhoto = profile.photoUri == null && profile.photoOwned
        previewBackdrop =
            profile.photoUri?.let { uri ->
                decodePreview(Uri.parse(uri)).also {
                    if (it == null) AppLog.w("Settings", "Could not decode the photo of '${profile.name}': $uri")
                }
            }
        AppLog.d(
            "Settings",
            "Profile photo: '${profile.name}' uri=${profile.photoUri ?: "none"} " +
                "owned=${profile.photoOwned} preview=${previewBackdrop != null}",
        )
    }

    /** Small in-memory copy of a profile photo, used only to render the preview. */
    private fun decodePreview(uri: Uri): Bitmap? =
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 800 && bounds.outHeight / (sample * 2) >= 400) sample *= 2
            contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        }.onFailure { AppLog.w("Settings", "Could not decode the profile photo for the preview", it) }.getOrNull()

    private fun pageContent() =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(96))
        }

    private fun pageScroll(content: LinearLayout) =
        ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(content)
        }

    private fun title(
        t: String,
        big: Boolean = false,
        top: Int = 20,
    ) = TextView(this).apply {
        text = t
        setTextAppearance(if (big) M.style.TextAppearance_Material3_HeadlineMedium else M.style.TextAppearance_Material3_TitleMedium)
        setPadding(0, dp(if (big) 0 else top), 0, dp(4))
    }

    private fun body(content: String) =
        TextView(this).apply {
            text = content
            setTextAppearance(M.style.TextAppearance_Material3_BodyMedium)
            alpha = 0.72f
        }

    private fun toggleButton(content: String) =
        MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = content
        }

    private fun label(content: String) =
        TextView(this).apply {
            text = content
            setTextAppearance(M.style.TextAppearance_Material3_TitleSmall)
            setPadding(0, dp(16), 0, dp(4))
        }

    private fun switchRow(
        text: String,
        checked: Boolean,
        onChange: (Boolean) -> Unit,
    ) = MaterialSwitch(this).apply {
        this.text = text
        isChecked = checked
        setOnCheckedChangeListener { _, value -> onChange(value) }
    }

    /** Password-style API key field with a link button, used by the weather providers. */
    private fun weatherKeySection(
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

    private fun keyProviderSection(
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

    // ---------------------------------------------------------------- state

    private fun currentSettings() =
        Settings(
            earth = earth, style = style, styleSelection = styleSelection,
            lightStyle = lightStyle, darkStyle = darkStyle, mapTheme = mapTheme,
            zoom = zoom, tilt = tilt, spin = spin, clouds = clouds, refreshMin = refreshMin,
            cartoKey = cartoKey.trim(), maptilerKey = maptilerKey.trim(), bgDim = bgDim,
            overlayDetails = overlayDetails, overlayStyle = overlayStyle,
            overlayPosition = overlayPosition, overlayShowName = overlayShowName,
            overlayShowCoords = overlayShowCoords, overlayShowUpdated = overlayShowUpdated,
            overlayShowStyle = overlayShowStyle,
            overlayOffsetX = overlayOffsetX, overlayOffsetY = overlayOffsetY,
            weatherEnabled = weatherEnabled, weatherProvider = weatherProvider,
            weatherUnit = weatherUnit, weatherPosition = weatherPosition,
            weatherOffsetX = weatherOffsetX, weatherOffsetY = weatherOffsetY,
            weatherRefreshMin = weatherRefreshMin,
            openWeatherKey = openWeatherKey.trim(),
            googleWeatherKey = googleWeatherKey.trim(),
            refreshWithoutWallpaper = refreshWithoutWallpaper,
        )

    private fun effectiveStyle(): MapStyle =
        when (styleSelection) {
            StyleSelection.MANUAL -> style
            // In auto mode the preview switch overrides the system theme without being saved.
            StyleSelection.AUTO_SYSTEM -> if (previewDark ?: Prefs.isSystemDark(this)) darkStyle else lightStyle
        }

    private fun keyFor(provider: KeyProvider?) =
        when (provider) {
            KeyProvider.CARTO -> cartoKey
            KeyProvider.MAPTILER -> maptilerKey
            null -> ""
        }

    private fun syncSections() {
        mapSection.visibility = if (earth) View.GONE else View.VISIBLE
        earthSection.visibility = if (earth) View.VISIBLE else View.GONE
        updatePreviewThemeFab()
    }

    private fun syncStyleMode() {
        val auto = styleSelection == StyleSelection.AUTO_SYSTEM
        manualStyleSection.visibility = if (auto) View.GONE else View.VISIBLE
        lightStyleSection.visibility = if (auto) View.VISIBLE else View.GONE
        darkStyleSection.visibility = if (auto) View.VISIBLE else View.GONE
        updatePreviewThemeFab()
    }

    /** Light/dark preview switch, only useful in Auto system map mode. */
    private fun updatePreviewThemeFab() {
        if (!::previewThemeFab.isInitialized || !::tabs.isInitialized) return
        val show = styleSelection == StyleSelection.AUTO_SYSTEM && !earth && tabs.selectedTabPosition != 4
        previewThemeFab.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) return
        val dark = previewDark ?: Prefs.isSystemDark(this)
        previewThemeFab.setImageResource(if (dark) R.drawable.ic_light_mode else R.drawable.ic_dark_mode)
        previewThemeFab.contentDescription = if (dark) "Preview light style" else "Preview dark style"
    }

    private fun missingKeyProviders(): List<KeyProvider> {
        if (earth) return emptyList()
        val providers =
            if (styleSelection == StyleSelection.MANUAL) {
                listOfNotNull(style.keyProvider)
            } else {
                listOfNotNull(lightStyle.keyProvider, darkStyle.keyProvider)
            }
        return providers.distinct().filter { keyFor(it).isBlank() }
    }

    private fun syncKeysStatus() {
        val missing = missingKeyProviders()
        if (::keyWarning.isInitialized) {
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
        if (!::keysStatus.isInitialized) return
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

    private fun scrollToFirstMissingKey() {
        if (!::keysScroll.isInitialized) return
        val target =
            when (missingKeyProviders().firstOrNull()) {
                KeyProvider.CARTO -> if (::cartoKeySection.isInitialized) cartoKeySection else null
                KeyProvider.MAPTILER -> if (::maptilerKeySection.isInitialized) maptilerKeySection else null
                null -> null
            } ?: return
        keysScroll.post {
            keysScroll.smoothScrollTo(0, (target.top - dp(8)).coerceAtLeast(0))
        }
    }

    private fun hasLocationPermission(): Boolean {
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
    private fun syncLocationSection() {
        if (!::locationStatus.isInitialized) return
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

    private fun syncBackground() {
        val has = Background.has(this)
        photoInfo.text = if (has) "A photo is used behind the map." else "No photo yet. Pick one to use it behind the map."
        photoInfo.alpha = 0.72f
        removePhoto.isEnabled = has
    }

    private fun refreshWallpaper() {
        WallpaperBus.request()
        schedulePreview()
    }

    private fun schedulePreview() {
        updatePreviewLabel()
        syncKeysStatus()
        scheduleAutoSave()
        if (!::preview.isInitialized) return
        // While the Settings/Info destinations cover the preview, only saving matters.
        if (::bottomNav.isInitialized && currentDestination != DEST_PROFILES) return
        val fullscreen = previewExpanded
        val backdrop = previewBackdrop
        val ignoreStored = backdrop == null && !previewOwnsStoredPhoto
        preview.schedule(
            fullscreen,
            backdropProvider = { backdrop },
            ignoreStoredPhoto = { ignoreStored },
        ) {
            currentSettings().let { settings ->
                // Apply the preview-only light/dark override without persisting it.
                if (settings.styleSelection == StyleSelection.AUTO_SYSTEM && previewDark != null) {
                    settings.copy(style = effectiveStyle(), styleSelection = StyleSelection.MANUAL)
                } else {
                    settings
                }
            }
        }
    }

    private fun scheduleAutoSave() {
        if (suppressAutoSave) return
        saveRunnable?.let { main.removeCallbacks(it) }
        val runnable =
            Runnable {
                saveRunnable = null
                persistSettings()
            }
        saveRunnable = runnable
        main.postDelayed(runnable, 600)
    }

    private fun persistSettings(
        force: Boolean = false,
        notifyWallpaper: Boolean = false,
    ) {
        if (suppressAutoSave) return
        val st = currentSettings()
        val changed = force || st != Prefs.load(this)
        if (changed) {
            Prefs.save(this, st)
            Prefs.saveGlobals(this, st)
            loadedStamp = Prefs.stamp(this)
        }
        if (notifyWallpaper && changed) WallpaperBus.request()
    }

    private fun updatePreviewLabel() {
        if (!::previewLabel.isInitialized) return
        previewLabel.text =
            if (earth) {
                buildString {
                    append("Earth · zoom ")
                    append(String.format(Locale.US, "%.1f", zoom))
                    append("× · tilt ")
                    append(tilt.roundToInt())
                    append("° · rotate ")
                    append(spin.roundToInt())
                    append("°")
                    if (clouds) append(" · clouds")
                }
            } else {
                val st = effectiveStyle()
                val provider = st.keyProvider
                val keyNeeded = provider != null && keyFor(provider).isBlank()
                val mode =
                    if (styleSelection == StyleSelection.AUTO_SYSTEM) {
                        val preview = previewDark?.let { if (it) " · preview dark" else " · preview light" } ?: ""
                        " · auto$preview"
                    } else {
                        ""
                    }
                val theme =
                    when (mapTheme) {
                        MapTheme.AUTO -> ""
                        MapTheme.LIGHT -> " · light"
                        MapTheme.DARK -> " · dark"
                    }
                val photo = if (Background.has(this)) " · photo" else ""
                "Map · ${st.label}$mode$theme$photo" + if (keyNeeded) " · key needed" else ""
            }
    }

    // ---------------------------------------------------------------- actions

    private fun setPreviewExpanded(expanded: Boolean) {
        if (previewExpanded == expanded) return
        previewExpanded = expanded
        previewLabel.visibility = if (expanded) View.GONE else View.VISIBLE
        if (::profileHeaderView.isInitialized) profileHeaderView.visibility = if (expanded) View.GONE else View.VISIBLE
        if (::bottomNav.isInitialized) bottomNav.visibility = if (expanded) View.GONE else View.VISIBLE
        bodyFrame.visibility = if (expanded) View.GONE else View.VISIBLE
        previewFrame.layoutParams =
            if (expanded) {
                LinearLayout.LayoutParams(-1, 0, 1f)
            } else {
                LinearLayout.LayoutParams(-1, previewNormalHeight)
            }
        previewFrame.setPadding(0, 0, 0, if (expanded) 0 else dp(8))
        previewCard.radius = if (expanded) 0f else dp(24).toFloat()
        // Any leftover sliver should be black, not the light surface color.
        previewCard.setCardBackgroundColor(
            if (expanded) {
                android.graphics.Color.BLACK
            } else {
                MaterialColors.getColor(
                    this,
                    M.attr.colorSurfaceContainerHighest,
                    android.graphics.Color.TRANSPARENT,
                )
            },
        )
        previewImg.setBackgroundColor(if (expanded) android.graphics.Color.BLACK else android.graphics.Color.TRANSPARENT)
        // Slight overscan so a sub-pixel gap around the card cannot show as a 1px border.
        previewImg.scaleX = if (expanded) 1.02f else 1f
        previewImg.scaleY = if (expanded) 1.02f else 1f
        // The full-screen preview is edge to edge: drop the page margins while it is shown.
        rootLayout.setPadding(
            if (expanded) 0 else dp(20),
            if (expanded) 0 else dp(16),
            if (expanded) 0 else dp(20),
            0,
        )
        rootLayout.requestApplyInsets()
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
        syncSystemBarAppearance()
        previewImg.post { schedulePreview() }
    }

    /** Dark icons on light surfaces; light icons over the black full-screen preview. */
    private fun syncSystemBarAppearance() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val darkIcons = !previewExpanded && !Prefs.isSystemDark(this)
        controller.isAppearanceLightStatusBars = darkIcons
        controller.isAppearanceLightNavigationBars = darkIcons
    }

    private fun importPhoto(uri: Uri) {
        val targetId = photoTargetProfileId ?: Prefs.activeProfileId(this)
        val targetName = Prefs.profiles(this).firstOrNull { it.id == targetId }?.name ?: targetId
        photoTargetProfileId = null
        AppLog.d("Settings", "Photo picked for '$targetName' ($targetId): $uri")
        // The pointer is only useful if the app can still read the document after a restart;
        // without this the profile photo fails to load the next time the profile is activated.
        val persisted =
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                true
            }.onFailure { AppLog.w("Settings", "Could not keep access to the picked photo", it) }
                .getOrDefault(false)
        AppLog.d("Settings", "Photo access persisted=$persisted")
        Toast.makeText(this, "Importing photo…", Toast.LENGTH_SHORT).show()
        ioExec.execute {
            // If another profile became active while the picker was open, do not overwrite the
            // current backdrop: store the pointer only, it loads when that profile is activated.
            val stillActive = Prefs.activeProfileId(applicationContext) == targetId
            val ok =
                if (stillActive) {
                    runCatching { Background.import(applicationContext, uri) }
                        .onFailure { AppLog.w("Settings", "Photo import failed", it) }
                        .getOrDefault(false)
                } else {
                    null
                }
            AppLog.d("Settings", "Photo import for '$targetName': active=$stillActive ok=$ok")
            main.post {
                if (isFinishing || isDestroyed) return@post
                // Always remember the pointer on the profile it was picked for. It only owns the
                // stored backdrop when it was active and the import succeeded.
                Prefs.setProfilePhoto(applicationContext, targetId, uri.toString(), owned = ok == true)
                if (ok == null) {
                    Toast.makeText(
                        this,
                        "Photo saved for “$targetName”. It loads when that profile is active.",
                        Toast.LENGTH_LONG,
                    ).show()
                    return@post
                }
                Toast.makeText(
                    this,
                    if (ok) {
                        "Background photo updated"
                    } else {
                        "Could not read that image. See Info → Export logs for details."
                    },
                    Toast.LENGTH_LONG,
                ).show()
                syncBackground()
                if (ok) {
                    previewBackdrop = decodePreview(uri)
                    previewOwnsStoredPhoto = true
                    Prefs.setTaskerPhoto(applicationContext, null)
                    WallpaperBus.colorsChanged?.invoke()
                    refreshWallpaper()
                }
            }
        }
    }

    private fun writeBackup(uri: Uri) {
        ioExec.execute {
            val ok =
                runCatching {
                    contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(ConfigIO.export(applicationContext).toByteArray())
                    } != null
                }.getOrDefault(false)
            main.post {
                if (isFinishing || isDestroyed) return@post
                Toast.makeText(this, if (ok) "Configuration exported" else "Export failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun writeLogs(uri: Uri) {
        ioExec.execute {
            val ok =
                runCatching {
                    contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(AppLog.export(applicationContext).toByteArray())
                    } != null
                }.onFailure { AppLog.w("Settings", "Could not export logs", it) }.getOrDefault(false)
            main.post {
                if (isFinishing || isDestroyed) return@post
                Toast.makeText(this, if (ok) "Logs exported" else "Could not export logs", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun readBackup(uri: Uri) {
        // The imported values replace the in-memory state, so never let a queued auto-save
        // overwrite them before the activity recreates.
        suppressAutoSave = true
        saveRunnable?.let { main.removeCallbacks(it) }
        saveRunnable = null
        ioExec.execute {
            val text =
                runCatching {
                    contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
            val result =
                if (text == null) {
                    ConfigIO.ImportResult(false, "Could not read that file.")
                } else {
                    runCatching { ConfigIO.import(applicationContext, text) }
                        .getOrElse { ConfigIO.ImportResult(false, "Import failed: ${it.message ?: "invalid file"}") }
                }
            main.post {
                if (isFinishing || isDestroyed) return@post
                Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
                if (result.ok) {
                    WallpaperBus.request()
                    recreate()
                } else {
                    suppressAutoSave = false
                }
            }
        }
    }

    private fun setAsWallpaper() {
        val st = currentSettings()
        val effective = st.effectiveStyle(this)
        val provider = effective.keyProvider
        val missingKey = !st.earth && provider != null && st.key(provider).isBlank()

        // Persist current choices so the picker preview and the wallpaper match what is on screen.
        persistSettings(force = true, notifyWallpaper = true)
        if (missingKey && provider != null) {
            Toast.makeText(
                this,
                "Add a ${provider.label} API key from Keys & backup to load ${effective.label}.",
                Toast.LENGTH_LONG,
            ).show()
        }
        val component = ComponentName(this, LiveWallpaperService::class.java)
        val intent =
            Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
        try {
            startActivity(intent)
        } catch (_: Exception) {
            try {
                startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
            } catch (_: Exception) {
                Toast.makeText(this, "This device has no live wallpaper picker", Toast.LENGTH_SHORT).show()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun appVersion(): String =
        try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
        } catch (_: Exception) {
            "?"
        }

    private fun openUrl(url: String?) {
        if (url.isNullOrBlank()) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (
            _: Exception,
        ) {
            Toast.makeText(this, "No browser available", Toast.LENGTH_SHORT).show()
        }
    }

    private companion object {
        const val KEY_PREVIEW_EXPANDED = "previewExpanded"

        /** Bottom navigation destinations. */
        const val DEST_PROFILES = 1
        const val DEST_SETTINGS = 2
        const val DEST_INFO = 3
    }
}
