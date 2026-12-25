package com.pirasalbe.locationlivewallpaper.ui

import android.Manifest
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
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
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.doOnLayout
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.button.MaterialSplitButton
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
import com.pirasalbe.locationlivewallpaper.ui.preview.WallpaperPreview
import com.pirasalbe.locationlivewallpaper.ui.settings.ProfileTarget
import com.pirasalbe.locationlivewallpaper.ui.settings.buildConfigurationPage
import com.pirasalbe.locationlivewallpaper.ui.settings.buildInfoPage
import com.pirasalbe.locationlivewallpaper.ui.settings.buildOverlayPage
import com.pirasalbe.locationlivewallpaper.ui.settings.buildPhotoPage
import com.pirasalbe.locationlivewallpaper.ui.settings.buildSharedPage
import com.pirasalbe.locationlivewallpaper.ui.settings.syncBackground
import com.pirasalbe.locationlivewallpaper.ui.settings.syncKeysStatus
import com.pirasalbe.locationlivewallpaper.ui.settings.syncLocationSection
import com.pirasalbe.locationlivewallpaper.ui.settings.syncSections
import com.pirasalbe.locationlivewallpaper.ui.settings.syncStyleMode
import com.pirasalbe.locationlivewallpaper.ui.widgets.dp
import com.pirasalbe.locationlivewallpaper.widget.provider.WidgetRefresh
import java.util.Locale
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import com.google.android.material.R as M

class SettingsActivity : AppCompatActivity() {
    private val backgroundPermission =
        registerForActivityResult(RequestPermission()) {
            syncLocationSection()
            refreshWallpaper()
        }
    internal val foregroundPermissions =
        registerForActivityResult(RequestMultiplePermissions()) {
            // Android 10+: background location must be requested separately, after foreground.
            if (Build.VERSION.SDK_INT >= 29) {
                backgroundPermission.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            } else {
                syncLocationSection()
                refreshWallpaper()
            }
        }
    internal val pickPhoto = registerForActivityResult(OpenDocument()) { uri -> uri?.let { importPhoto(it) } }
    internal val createBackup = registerForActivityResult(CreateDocument("application/json")) { uri -> uri?.let { writeBackup(it) } }
    internal val openBackup = registerForActivityResult(OpenDocument()) { uri -> uri?.let { readBackup(it) } }
    internal val createLogs = registerForActivityResult(CreateDocument("text/plain")) { uri -> uri?.let { writeLogs(it) } }

    internal var earth = false
    internal var style = MapStyle.VOYAGER
    internal var styleSelection = StyleSelection.MANUAL
    internal var lightStyle = MapStyle.LIGHT
    internal var darkStyle = MapStyle.DARK
    internal var mapTheme = MapTheme.AUTO
    internal var cartoKey = ""
    internal var maptilerKey = ""
    internal var zoom = 1.6f
    internal var tilt = 15f
    internal var spin = 0f
    internal var clouds = true
    internal var refreshMin = 60
    internal var bgDim = 35
    internal var overlayDetails = OverlayDetails.AUTO
    internal var overlayStyle = OverlayStyle.MATERIAL
    internal var overlayPosition = OverlayPosition.BOTTOM_CENTER
    internal var overlayShowName = true
    internal var overlayShowCoords = true
    internal var overlayShowUpdated = true
    internal var overlayShowStyle = true
    internal var overlayOffsetX = 0
    internal var overlayOffsetY = 0
    internal var weatherEnabled = false
    internal var weatherProvider = WeatherProvider.OPEN_METEO
    internal var weatherUnit = TempUnit.CELSIUS
    internal var weatherPosition = OverlayPosition.TOP_END
    internal var weatherOffsetX = 0
    internal var weatherOffsetY = 0
    internal var weatherRefreshMin = 0
    internal var openWeatherKey = ""
    internal var googleWeatherKey = ""
    internal var refreshWithoutWallpaper = false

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
    internal lateinit var tabs: TabLayout
    internal lateinit var pages: List<View>
    internal lateinit var bottomNav: BottomNavigationView
    private lateinit var pagesHost: FrameLayout
    private lateinit var profilesPage: LinearLayout
    private lateinit var settingsPage: View
    private lateinit var infoPage: View
    private var currentDestination = DEST_PROFILES
    internal lateinit var keysStatus: TextView
    internal lateinit var keysScroll: ScrollView
    internal lateinit var keyWarning: MaterialCardView
    internal lateinit var keyWarningText: TextView
    internal lateinit var cartoKeySection: LinearLayout
    internal lateinit var maptilerKeySection: LinearLayout
    internal lateinit var locationStatus: TextView
    internal lateinit var grantLocation: MaterialButton
    private var previewNormalHeight = 0
    private var previewExpanded = false

    /** In-memory copy of the active profile's photo, so the preview shows it before import. */
    internal var previewBackdrop: Bitmap? = null
    internal var previewOwnsStoredPhoto = false
    private lateinit var profileHeaderView: LinearLayout

    /**
     * The profile the whole screen targets: the active one, or a picked draft that was not
     * applied yet. Every control, the preview, the label and autosave go through it.
     */
    internal lateinit var target: ProfileTarget

    internal val selectedProfileId: String get() = target.selectedId

    internal fun selectedProfile(): Prefs.Profile =
        Prefs.profiles(this).firstOrNull { it.id == target.selectedId } ?: Prefs.activeProfile(this)

    /**
     * True when [profile] has a photo to show or remove: its own pointer, or - only for the active
     * profile - the stored backdrop.
     */
    internal fun selectedProfileHasPhoto(profile: Prefs.Profile): Boolean =
        profile.photoUri != null || (profile.id == target.activeId && Background.has(this))

    private var applyProfileButton: MaterialButton? = null
    private var profileStatus: TextView? = null

    internal lateinit var modeGroup: MaterialButtonToggleGroup
    internal lateinit var bMap: MaterialButton
    internal lateinit var bEarth: MaterialButton
    internal lateinit var styleModeGroup: MaterialButtonToggleGroup
    internal lateinit var manualStyleSection: LinearLayout
    internal lateinit var lightStyleSection: LinearLayout
    internal lateinit var darkStyleSection: LinearLayout
    internal lateinit var mapSection: LinearLayout
    internal lateinit var earthSection: LinearLayout
    internal lateinit var cloudsSwitch: MaterialSwitch
    internal lateinit var photoInfo: TextView
    internal lateinit var removePhoto: MaterialButton

    internal lateinit var preview: WallpaperPreview

    /** Background work for photos, exports and imports; tests swap in a direct executor. */
    internal var ioExec: Executor = Executors.newSingleThreadExecutor()

    /** Runs profile activation off the main thread; tests swap in a direct call. */
    internal var runInBackground: (Runnable) -> Unit = { work ->
        Thread(work).apply { isDaemon = true }.start()
    }
    private val main = Handler(Looper.getMainLooper())
    private var saveRunnable: Runnable? = null
    private var suppressAutoSave = false
    private var loadedStamp = 0L

    /** Last keyboard visibility reported by the inset listener, used to log transitions only. */
    private var imeVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)
        loadedStamp = Prefs.stamp(this)
        // A picked profile is edited as a draft: loaded here, saved only on Apply.
        val draftId =
            (savedInstanceState?.getString(KEY_DRAFT_PROFILE) ?: intent.getStringExtra(EXTRA_DRAFT_PROFILE))
                ?.takeIf { id -> Prefs.profiles(this).any { it.id == id } }
        target = ProfileTarget(Prefs.activeProfileId(this), draftId)
        suppressAutoSave = false
        val settings = draftId?.let { Prefs.loadFor(this, it) } ?: Prefs.load(this)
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
                contentDescription = getString(R.string.live_wallpaper_preview)
            }
        preview = WallpaperPreview(previewImg)
        previewCard.addView(previewImg, FrameLayout.LayoutParams(-1, -1))
        previewToggle =
            FloatingActionButton(this).apply {
                id = View.generateViewId()
                setImageResource(R.drawable.ic_fullscreen)
                contentDescription = getString(R.string.show_full_screen_preview)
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
        profileStatus =
            TextView(this).apply {
                setTextAppearance(M.style.TextAppearance_Material3_TitleSmall)
                setPadding(dp(8), dp(2), 0, dp(6))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp(180)
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
                alpha = 0.72f
            }
        profilesPage.addView(
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(previewLabel, LinearLayout.LayoutParams(0, -2, 1f))
                addView(profileStatus, LinearLayout.LayoutParams(-2, -2))
            },
            LinearLayout.LayoutParams(-1, -2),
        )
        profileHeaderView = profileHeader()
        profilesPage.addView(profileHeaderView, LinearLayout.LayoutParams(-1, -2))

        bodyFrame =
            FrameLayout(this).apply {
                // The FAB shadow extends past the button: never clip it.
                clipChildren = false
                clipToPadding = false
            }
        val bodyColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tabs =
            TabLayout(this).apply {
                tabMode = TabLayout.MODE_SCROLLABLE
                tabGravity = TabLayout.GRAVITY_FILL
                addTab(newTab().setText(getString(R.string.configure)))
                addTab(newTab().setText(getString(R.string.photo)))
                addTab(newTab().setText(getString(R.string.overlay)))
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
                text = getString(R.string.set_wallpaper)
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
                rightMargin = dp(16)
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
                menu.add(0, DEST_PROFILES, 0, getString(R.string.profiles)).setIcon(R.drawable.ic_wallpaper)
                menu.add(0, DEST_SETTINGS, 1, getString(R.string.settings)).setIcon(R.drawable.ic_settings)
                menu.add(0, DEST_INFO, 2, getString(R.string.info)).setIcon(R.drawable.ic_info)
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
        outState.putString(KEY_DRAFT_PROFILE, target.draftId())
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
        (ioExec as? ExecutorService)?.shutdownNow()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- destinations

    private fun showDestination(id: Int) {
        currentDestination = id
        profilesPage.visibility = if (id == DEST_PROFILES) View.VISIBLE else View.GONE
        settingsPage.visibility = if (id == DEST_SETTINGS) View.VISIBLE else View.GONE
        infoPage.visibility = if (id == DEST_INFO) View.VISIBLE else View.GONE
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
        // A profile is only activated on purpose: pick one, then Apply (Material split button).
        val split = MaterialSplitButton(this)
        applyProfileButton =
            MaterialButton(this, null, M.attr.materialButtonTonalStyle).apply {
                setOnClickListener {
                    if (!target.isDraft) return@setOnClickListener
                    // Commit the draft into its own profile, then activate it.
                    val id = target.selectedId
                    val draft = currentSettings()
                    Prefs.saveFor(this@SettingsActivity, id, draft)
                    Prefs.saveGlobals(this@SettingsActivity, draft)
                    intent.removeExtra(EXTRA_DRAFT_PROFILE)
                    activateAndReload(id, persist = false)
                }
            }
        split.addView(applyProfileButton, LinearLayout.LayoutParams(0, -2, 1f))
        split.addView(
            MaterialButton(this, null, M.attr.materialButtonTonalStyle).apply {
                setIconResource(R.drawable.ic_arrow_drop_down)
                contentDescription = getString(R.string.select_profile)
                setOnClickListener { showProfilePicker() }
            },
            LinearLayout.LayoutParams(dp(48), -2),
        )
        row.addView(split, LinearLayout.LayoutParams(0, -2, 1f))

        fun iconButton(
            icon: Int,
            description: String,
            onClick: (View) -> Unit,
        ): ImageButton =
            ImageButton(this).apply {
                setImageResource(icon)
                contentDescription = description
                setColorFilter(MaterialColors.getColor(this@SettingsActivity, M.attr.colorOnSurfaceVariant, 0))
                val typedValue = android.util.TypedValue()
                theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, typedValue, true)
                setBackgroundResource(typedValue.resourceId)
                setOnClickListener { onClick(it) }
            }
        row.addView(
            iconButton(R.drawable.ic_add, getString(R.string.new_profile)) {
                promptProfileName(getString(R.string.new_profile), "") { name ->
                    // Creating is not activating, and the new profile has default values:
                    // reload the screen as its draft so nothing from this one leaks into it.
                    reloadAsDraft(Prefs.createProfile(this, name).id)
                }
            },
            LinearLayout.LayoutParams(dp(48), dp(48)),
        )
        row.addView(
            iconButton(R.drawable.ic_more_vert, getString(R.string.profile_actions)) { anchor ->
                showProfileMenu(anchor, selectedProfile())
            },
            LinearLayout.LayoutParams(dp(48), dp(48)),
        )
        wrap.addView(row)
        updateProfileSelection()
        return wrap
    }

    /** Reflects the selected profile in the header; Apply is only offered for a draft. */
    private fun updateProfileSelection() {
        val profiles = Prefs.profiles(this)
        target.sync(Prefs.activeProfileId(this), profiles.map { it.id })
        val selected = profiles.firstOrNull { it.id == target.selectedId }
        applyProfileButton?.apply {
            text = getString(R.string.apply)
            isEnabled = selected != null && target.isDraft
        }
        val activeName = profiles.firstOrNull { it.id == target.activeId }?.name.orEmpty()
        profileStatus?.text =
            if (target.isDraft) {
                selected?.let { getString(R.string.selected_profile_not_applied, it.name) }
            } else {
                getString(R.string.active_profile, activeName)
            }
        profileStatus?.visibility = if (profiles.size > 1) View.VISIBLE else View.GONE
    }

    /** Picks a profile for the header; it is not activated until Apply is pressed. */
    private fun showProfilePicker() {
        val profiles = Prefs.profiles(this)
        val checked = profiles.indexOfFirst { it.id == target.selectedId }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.profile))
            .setSingleChoiceItems(profiles.map { it.name }.toTypedArray(), checked) { dialog, which ->
                dialog.dismiss()
                reloadAsDraft(profiles[which].id)
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .show()
    }

    /** Reloads the screen as [id]'s draft, or as the active profile when [id] is null. */
    private fun reloadAsDraft(id: String?) {
        target.select(id)
        val draftId = target.draftId()
        if (draftId == null) intent.removeExtra(EXTRA_DRAFT_PROFILE) else intent.putExtra(EXTRA_DRAFT_PROFILE, draftId)
        // The old instance must not save its values into the profile being loaded.
        suppressAutoSave = true
        recreate()
    }

    private fun showProfileMenu(
        anchor: View,
        active: Prefs.Profile,
    ) {
        PopupMenu(this, anchor).apply {
            menu.add(getString(R.string.rename)).setOnMenuItemClickListener {
                promptProfileName(getString(R.string.rename_profile), active.name) { name ->
                    renameSelectedProfile(name)
                }
                true
            }
            menu.add(getString(R.string.duplicate)).setOnMenuItemClickListener {
                duplicateSelectedProfile()
                true
            }
            menu.add(getString(R.string.delete)).setOnMenuItemClickListener {
                if (Prefs.profiles(this@SettingsActivity).size <= 1) {
                    Toast.makeText(this@SettingsActivity, getString(R.string.profile_delete_last_toast), Toast.LENGTH_SHORT).show()
                } else {
                    MaterialAlertDialogBuilder(this@SettingsActivity)
                        .setTitle(getString(R.string.delete_2, active.name))
                        .setMessage(getString(R.string.profile_delete_message))
                        .setNegativeButton(getString(R.string.cancel), null)
                        .setPositiveButton(getString(R.string.delete)) { _, _ -> deleteProfile(active.id) }
                        .show()
                }
                true
            }
            show()
        }
    }

    /** Renames the selected profile (the draft when one is picked) and reloads the screen. */
    internal fun renameSelectedProfile(name: String) {
        Prefs.renameProfile(this, selectedProfileId, name)
        recreate()
    }

    /**
     * Copies the selected profile and selects the copy: like creating, it is not activated
     * until Apply.
     */
    internal fun duplicateSelectedProfile(): Prefs.Profile? {
        val copy = Prefs.duplicateProfile(this, target.selectedId)
        if (copy != null) {
            target.select(copy.id)
            updateProfileSelection()
        }
        return copy
    }

    /**
     * Deletes [id]; deleting a draft returns to the active profile, deleting the active one
     * applies the next.
     */
    internal fun deleteProfile(id: String) {
        val wasActive = id == target.activeId
        if (!Prefs.deleteProfile(this, id)) return
        intent.removeExtra(EXTRA_DRAFT_PROFILE)
        // The deleted profile cannot stay selected, nor be the pending photo target.
        target.sync(Prefs.activeProfileId(this), Prefs.profiles(this).map { it.id })
        if (wasActive) {
            // Its in-memory settings must not be persisted into the profile that becomes
            // active next.
            activateAndReload(target.selectedId, persist = false)
        } else {
            suppressAutoSave = true
            recreate()
        }
    }

    private fun promptProfileName(
        titleText: String,
        initial: String,
        onOk: (String) -> Unit,
    ) {
        val box =
            TextInputLayout(this).apply {
                hint = getString(R.string.profile_name)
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
            .setPositiveButton(getString(R.string.ok)) { _, _ -> onOk(input.text?.toString()?.trim().orEmpty()) }
            .setNegativeButton(getString(R.string.cancel), null)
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
        runInBackground {
            Profiles.activate(this, id)
            runOnUiThread { recreate() }
        }
    }

    /** Loads the selected profile's photo for the preview and remembers whether it owns the stored file. */
    private fun loadProfilePhoto() {
        val profile = selectedProfile()
        previewOwnsStoredPhoto =
            profile.id == target.activeId && profile.photoUri == null && profile.photoOwned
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

    internal fun effectiveStyle(): MapStyle =
        when (styleSelection) {
            StyleSelection.MANUAL -> style
            // In auto mode the preview switch overrides the system theme without being saved.
            StyleSelection.AUTO_SYSTEM -> if (previewDark ?: Prefs.isSystemDark(this)) darkStyle else lightStyle
        }

    internal fun keyFor(provider: KeyProvider?) =
        when (provider) {
            KeyProvider.CARTO -> cartoKey
            KeyProvider.MAPTILER -> maptilerKey
            null -> ""
        }

    /** Light/dark preview switch, only useful in Auto system map mode. */
    internal fun updatePreviewThemeFab() {
        if (!::previewThemeFab.isInitialized || !::tabs.isInitialized) return
        val show = styleSelection == StyleSelection.AUTO_SYSTEM && !earth && tabs.selectedTabPosition != 4
        previewThemeFab.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) return
        val dark = previewDark ?: Prefs.isSystemDark(this)
        previewThemeFab.setImageResource(if (dark) R.drawable.ic_light_mode else R.drawable.ic_dark_mode)
        previewThemeFab.contentDescription = if (dark) getString(R.string.preview_light_style) else getString(R.string.preview_dark_style)
    }

    internal fun refreshWallpaper() {
        WallpaperBus.request()
        schedulePreview()
    }

    internal fun schedulePreview() {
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

    internal fun persistSettings(
        force: Boolean = false,
        notifyWallpaper: Boolean = false,
    ) {
        if (suppressAutoSave) return
        // Edits belong to the selected profile: the draft when one is picked, else the active one.
        val profileId = target.selectedId
        val settings = currentSettings()
        val changed = force || settings != Prefs.loadFor(this, profileId)
        if (changed) {
            Prefs.saveFor(this, profileId, settings)
            Prefs.saveGlobals(this, settings)
            loadedStamp = Prefs.stamp(this)
            // Widgets bound to the edited profile redraw from the last fix;
            // their refresh anchors do not move.
            WidgetRefresh.updateWidgetsForProfile(this, profileId)
        }
        if (notifyWallpaper && changed && profileId == target.activeId) WallpaperBus.request()
    }

    private fun updatePreviewLabel() {
        if (!::previewLabel.isInitialized) return
        previewLabel.text =
            if (earth) {
                getString(
                    R.string.preview_earth,
                    String.format(Locale.US, "%.1f", zoom),
                    tilt.roundToInt(),
                    spin.roundToInt(),
                ) + if (clouds) getString(R.string.preview_clouds) else ""
            } else {
                val mapStyle = effectiveStyle()
                val provider = mapStyle.keyProvider
                val keyNeeded = provider != null && keyFor(provider).isBlank()
                val mode =
                    if (styleSelection == StyleSelection.AUTO_SYSTEM) {
                        previewDark?.let {
                            if (it) getString(R.string.preview_auto_dark) else getString(R.string.preview_auto_light)
                        } ?: getString(R.string.preview_auto)
                    } else {
                        ""
                    }
                val theme =
                    when (mapTheme) {
                        MapTheme.AUTO -> ""
                        MapTheme.LIGHT -> getString(R.string.preview_theme_light)
                        MapTheme.DARK -> getString(R.string.preview_theme_dark)
                    }
                val photo = if (Background.has(this)) getString(R.string.preview_photo) else ""
                getString(R.string.preview_map, getString(mapStyle.labelRes)) + mode + theme + photo +
                    if (keyNeeded) getString(R.string.preview_key_needed) else ""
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
            if (expanded) getString(R.string.exit_full_screen_preview) else getString(R.string.show_full_screen_preview)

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

    internal fun importPhoto(uri: Uri) {
        val targetId = target.consumePhotoTarget()
        val targetProfile = targetId?.let { id -> Prefs.profiles(this).firstOrNull { it.id == id } }
        if (targetProfile == null) {
            // The profile the picker was opened for was deleted meanwhile: never retarget it.
            AppLog.w("Settings", "Photo picked for a deleted profile, ignored: $uri")
            Toast.makeText(this, getString(R.string.profile_deleted_photo_ignored), Toast.LENGTH_LONG).show()
            return
        }
        val targetName = targetProfile.name
        AppLog.d("Settings", "Photo picked for '$targetName' (${targetProfile.id}): $uri")
        // The pointer is only useful if the app can still read the document after a restart;
        // without this the profile photo fails to load the next time the profile is activated.
        val persisted =
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                true
            }.onFailure { AppLog.w("Settings", "Could not keep access to the picked photo", it) }
                .getOrDefault(false)
        AppLog.d("Settings", "Photo access persisted=$persisted")
        Toast.makeText(this, getString(R.string.importing_photo), Toast.LENGTH_SHORT).show()
        ioExec.execute {
            // If another profile became active while the picker was open, do not overwrite the
            // current backdrop: store the pointer only, it loads when that profile is activated.
            val stillActive = Prefs.activeProfileId(applicationContext) == targetId
            val imported =
                if (stillActive) {
                    runCatching { Background.import(applicationContext, uri) }
                        .onFailure { AppLog.w("Settings", "Photo import failed", it) }
                        .getOrDefault(false)
                } else {
                    null
                }
            AppLog.d("Settings", "Photo import for '$targetName': active=$stillActive imported=$imported")
            main.post {
                if (isFinishing || isDestroyed) return@post
                // Always remember the pointer on the profile it was picked for. It only owns the
                // stored backdrop when it was active and the import succeeded.
                Prefs.setProfilePhoto(applicationContext, targetId, uri.toString(), owned = imported == true)
                if (imported == null) {
                    // The preview shows the selected profile: pick the new photo up.
                    if (targetId == selectedProfileId) {
                        loadProfilePhoto()
                        syncBackground()
                        schedulePreview()
                    }
                    Toast.makeText(
                        this,
                        getString(R.string.photo_saved_for_it_loads_when, targetName),
                        Toast.LENGTH_LONG,
                    ).show()
                    return@post
                }
                Toast.makeText(
                    this,
                    if (imported) {
                        getString(R.string.background_photo_updated)
                    } else {
                        getString(R.string.photo_import_failed)
                    },
                    Toast.LENGTH_LONG,
                ).show()
                syncBackground()
                if (imported) {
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
            val exported =
                runCatching {
                    contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(ConfigIO.export(applicationContext).toByteArray())
                    } != null
                }.getOrDefault(false)
            main.post {
                if (isFinishing || isDestroyed) return@post
                Toast.makeText(
                    this,
                    if (exported) getString(R.string.configuration_exported) else getString(R.string.export_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    private fun writeLogs(uri: Uri) {
        ioExec.execute {
            val written =
                runCatching {
                    contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(AppLog.export(applicationContext).toByteArray())
                    } != null
                }.onFailure { AppLog.w("Settings", "Could not export logs", it) }.getOrDefault(false)
            main.post {
                if (isFinishing || isDestroyed) return@post
                Toast.makeText(
                    this,
                    if (written) getString(R.string.logs_exported) else getString(R.string.could_not_export_logs),
                    Toast.LENGTH_SHORT,
                ).show()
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
                    WidgetRefresh.updateAllWidgets(this)
                    recreate()
                } else {
                    suppressAutoSave = false
                }
            }
        }
    }

    private fun setAsWallpaper() {
        val settings = currentSettings()
        val effective = settings.effectiveStyle(this)
        val provider = effective.keyProvider
        val missingKey = !settings.earth && provider != null && settings.key(provider).isBlank()

        // Persist current choices so the picker preview and the wallpaper match what is on screen.
        persistSettings(force = true, notifyWallpaper = true)
        if (missingKey && provider != null) {
            Toast.makeText(
                this,
                getString(R.string.add_a_api_key_from_keys, getString(provider.labelRes), getString(effective.labelRes)),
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
                Toast.makeText(this, getString(R.string.error_no_live_wallpaper_picker), Toast.LENGTH_SHORT).show()
            }
        }
    }

    @Suppress("DEPRECATION")
    internal fun appVersion(): String =
        try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
        } catch (_: Exception) {
            "?"
        }

    internal fun openUrl(url: String?) {
        if (url.isNullOrBlank()) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (
            _: Exception,
        ) {
            Toast.makeText(this, getString(R.string.error_no_browser), Toast.LENGTH_SHORT).show()
        }
    }

    // The page extensions cannot use `::property.isInitialized` on another class, so they ask here.
    internal fun keyWarningReady() = ::keyWarning.isInitialized

    internal fun keysStatusReady() = ::keysStatus.isInitialized

    internal fun keysScrollReady() = ::keysScroll.isInitialized

    internal fun cartoKeySectionReady() = ::cartoKeySection.isInitialized

    internal fun maptilerKeySectionReady() = ::maptilerKeySection.isInitialized

    internal fun locationStatusReady() = ::locationStatus.isInitialized

    internal companion object {
        const val KEY_PREVIEW_EXPANDED = "previewExpanded"
        const val EXTRA_DRAFT_PROFILE = "draftProfile"
        const val KEY_DRAFT_PROFILE = "draftProfileState"

        /** Bottom navigation destinations. */
        const val DEST_PROFILES = 1
        const val DEST_SETTINGS = 2
        const val DEST_INFO = 3
    }
}
