package com.pirasalbe.locationlivewallpaper

import android.Manifest
import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.doOnLayout
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.R as M
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.DynamicColors
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.radiobutton.MaterialRadioButton
import com.google.android.material.slider.Slider
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

class SettingsActivity : AppCompatActivity() {
    private val backgroundPermission = registerForActivityResult(RequestPermission()) { refreshWallpaper() }
    private val foregroundPermissions = registerForActivityResult(RequestMultiplePermissions()) {
        // Android 10+: background location must be requested separately, after foreground.
        if (Build.VERSION.SDK_INT >= 29) backgroundPermission.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        else refreshWallpaper()
    }
    private val pickPhoto = registerForActivityResult(OpenDocument()) { uri -> uri?.let { importPhoto(it) } }
    private val createBackup = registerForActivityResult(CreateDocument("application/json")) { uri -> uri?.let { writeBackup(it) } }
    private val openBackup = registerForActivityResult(OpenDocument()) { uri -> uri?.let { readBackup(it) } }

    private val d get() = resources.displayMetrics.density
    private fun dp(i: Int) = (i * d).toInt()

    private var earth = false
    private var style = MapStyle.VOYAGER
    private var styleSelection = StyleSelection.MANUAL
    private var lightStyle = MapStyle.LIGHT
    private var darkStyle = MapStyle.DARK
    private var mapTheme = MapTheme.AUTO
    private var cartoKey = ""
    private var maptilerKey = ""
    private var syncingKey = false
    private var zoom = 1.6f
    private var tilt = 15f
    private var spin = 0f
    private var clouds = true
    private var refreshMin = 60
    private var bgDim = 35

    private lateinit var previewImg: ImageView
    private lateinit var previewLabel: TextView
    private lateinit var modeGroup: MaterialButtonToggleGroup
    private lateinit var bMap: MaterialButton
    private lateinit var bEarth: MaterialButton
    private lateinit var styleGroup: RadioGroup
    private lateinit var lightStyleGroup: RadioGroup
    private lateinit var darkStyleGroup: RadioGroup
    private lateinit var styleModeGroup: MaterialButtonToggleGroup
    private lateinit var manualStyleSection: LinearLayout
    private lateinit var lightStyleSection: LinearLayout
    private lateinit var darkStyleSection: LinearLayout
    private lateinit var mapSection: LinearLayout
    private lateinit var earthSection: LinearLayout
    private lateinit var keySection: LinearLayout
    private lateinit var keyBox: TextInputLayout
    private lateinit var keyInput: TextInputEditText
    private lateinit var keyInfo: TextView
    private lateinit var keyButton: MaterialButton
    private lateinit var cloudsSwitch: MaterialSwitch
    private lateinit var photoInfo: TextView
    private lateinit var removePhoto: MaterialButton

    private val previewExec = Executors.newSingleThreadExecutor()
    private val ioExec = Executors.newSingleThreadExecutor()
    private val previewToken = AtomicInteger()
    private val main = Handler(Looper.getMainLooper())
    private var previewRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)
        val s = Prefs.load(this)
        earth = s.earth; style = s.style; styleSelection = s.styleSelection
        lightStyle = s.lightStyle; darkStyle = s.darkStyle; mapTheme = s.mapTheme; zoom = s.zoom
        tilt = s.tilt; spin = s.spin; clouds = s.clouds; refreshMin = s.refreshMin
        cartoKey = s.cartoKey; maptilerKey = s.maptilerKey; bgDim = s.bgDim

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), 0)
        }
        fun title(t: String, big: Boolean = false) = TextView(this).apply {
            text = t
            setTextAppearance(if (big) M.style.TextAppearance_Material3_HeadlineMedium else M.style.TextAppearance_Material3_TitleMedium)
            setPadding(0, dp(if (big) 0 else 20), 0, dp(4))
        }
        fun body(t: String) = TextView(this).apply {
            text = t
            setTextAppearance(M.style.TextAppearance_Material3_BodyMedium)
            alpha = 0.72f
        }

        // Keep the live preview pinned to the top third; only the settings scroll below it.
        val screenH = resources.displayMetrics.heightPixels / d
        val previewFrame = FrameLayout(this).apply { setPadding(0, 0, 0, dp(8)) }
        val previewCard = MaterialCardView(this).apply {
            radius = dp(24).toFloat()
            cardElevation = dp(2).toFloat()
            setContentPadding(0, 0, 0, 0)
        }
        previewImg = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Live wallpaper preview"
        }
        previewCard.addView(previewImg, FrameLayout.LayoutParams(-1, -1))
        previewFrame.addView(previewCard, FrameLayout.LayoutParams(-1, -1))
        root.addView(previewFrame, LinearLayout.LayoutParams(-1, (screenH / 3).toInt()))

        val scroll = ScrollView(this).apply { isFillViewport = true }
        val settingsRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(32))
        }
        scroll.addView(settingsRoot)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        settingsRoot.addView(title("Location Live Wallpaper", true))
        previewLabel = TextView(this).apply {
            setTextAppearance(M.style.TextAppearance_Material3_TitleSmall)
            setPadding(0, dp(8), 0, dp(6))
        }
        settingsRoot.addView(previewLabel)
        val hasLocation = Prefs.sp(this).getString("lat", null) != null
        settingsRoot.addView(body(if (hasLocation) "Preview uses your last known location."
            else "Preview uses a sample location until a location is available.").apply { setPadding(0, dp(6), 0, 0) })

        val setWallpaper = MaterialButton(this).apply {
            text = "Set as live wallpaper"
            setOnClickListener { setAsWallpaper() }
        }
        settingsRoot.addView(setWallpaper, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        settingsRoot.addView(title("Mode"))
        modeGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        fun tb(t: String) = MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId(); text = t
        }
        bMap = tb("Map"); bEarth = tb("Earth")
        modeGroup.addView(bMap); modeGroup.addView(bEarth)
        modeGroup.check(if (earth) bEarth.id else bMap.id)
        settingsRoot.addView(modeGroup, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })

        mapSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        mapSection.addView(title("Map style"))
        mapSection.addView(body("Some styles need a free API key. The key field appears below the list when you select one.")
            .apply { setPadding(0, 0, 0, dp(4)) })

        // Manual always uses one style; Auto system switches light/dark style with Android system mode.
        styleModeGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        val modeManual = tb("Manual"); val modeAuto = tb("Auto system")
        styleModeGroup.addView(modeManual); styleModeGroup.addView(modeAuto)
        styleModeGroup.check(if (styleSelection == StyleSelection.AUTO_SYSTEM) modeAuto.id else modeManual.id)
        mapSection.addView(styleModeGroup, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        styleModeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            styleSelection = if (checkedId == modeAuto.id) StyleSelection.AUTO_SYSTEM else StyleSelection.MANUAL
            syncStyleMode(); syncKeySection(); schedulePreview()
        }

        fun styleRadios(baseId: Int) = RadioGroup(this).apply {
            MapStyle.entries.forEach { st ->
                addView(MaterialRadioButton(this@SettingsActivity).apply {
                    id = baseId + st.ordinal
                    text = st.label
                })
            }
        }

        manualStyleSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        manualStyleSection.addView(styleRadios(1000).also {
            styleGroup = it
            it.check(1000 + style.ordinal)
        })
        mapSection.addView(manualStyleSection)

        lightStyleSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lightStyleSection.addView(title("Light style"))
        lightStyleSection.addView(body("Used in Android light mode.").apply { setPadding(0, 0, 0, dp(4)) })
        lightStyleSection.addView(styleRadios(2000).also {
            lightStyleGroup = it
            it.check(2000 + lightStyle.ordinal)
        })
        mapSection.addView(lightStyleSection)

        darkStyleSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        darkStyleSection.addView(title("Dark style"))
        darkStyleSection.addView(body("Used in Android dark mode.").apply { setPadding(0, 0, 0, dp(4)) })
        darkStyleSection.addView(styleRadios(3000).also {
            darkStyleGroup = it
            it.check(3000 + darkStyle.ordinal)
        })
        mapSection.addView(darkStyleSection)

        mapSection.addView(title("Overlay theme"))
        mapSection.addView(body("Choose a light or dark pin/label overlay. “Match style” follows the effective map.")
            .apply { setPadding(0, 0, 0, dp(4)) })
        val themeGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        val themeAuto = tb("Match style"); val themeLight = tb("Light"); val themeDark = tb("Dark")
        themeGroup.addView(themeAuto); themeGroup.addView(themeLight); themeGroup.addView(themeDark)
        themeGroup.check(when (mapTheme) {
            MapTheme.AUTO -> themeAuto.id
            MapTheme.LIGHT -> themeLight.id
            MapTheme.DARK -> themeDark.id
        })
        mapSection.addView(themeGroup, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        themeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            mapTheme = when (checkedId) {
                themeLight.id -> MapTheme.LIGHT
                themeDark.id -> MapTheme.DARK
                else -> MapTheme.AUTO
            }
            schedulePreview()
        }

        keySection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        keySection.addView(title("API key"))
        keyBox = TextInputLayout(this).apply {
            hint = "API key"
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
        }
        keyInput = TextInputEditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            imeOptions = EditorInfo.IME_ACTION_DONE
        }
        keyBox.addView(keyInput)
        keySection.addView(keyBox)
        keyInfo = body("")
        keySection.addView(keyInfo, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        keyButton = MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply { text = "Get a free API key" }
        keySection.addView(keyButton, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        mapSection.addView(keySection)
        settingsRoot.addView(mapSection)

        earthSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        earthSection.addView(QuantityRow(this, "Zoom", 1f, 3f, 0.1f, zoom, "×",
            format = { String.format(Locale.US, "%.1f", it) },
            onChanged = { zoom = it; schedulePreview() }))
        earthSection.addView(QuantityRow(this, "Tilt (up / down)", 0f, 50f, 1f, tilt, "°",
            format = { it.roundToInt().toString() },
            onChanged = { tilt = it; schedulePreview() }))
        earthSection.addView(QuantityRow(this, "Rotate (left / right)", -70f, 70f, 1f, spin, "°",
            format = { it.roundToInt().toString() },
            onChanged = { spin = it; schedulePreview() }))
        cloudsSwitch = MaterialSwitch(this).apply {
            text = "Show clouds / weather imagery"
            isChecked = clouds
        }
        earthSection.addView(cloudsSwitch, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        settingsRoot.addView(earthSection)

        settingsRoot.addView(title("Background"))
        photoInfo = body("")
        settingsRoot.addView(photoInfo)
        val choosePhoto = MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = "Choose photo"
            setOnClickListener { pickPhoto.launch(arrayOf("image/*")) }
        }
        settingsRoot.addView(choosePhoto, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        removePhoto = MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = "Remove photo"
            setOnClickListener {
                Background.clear(this@SettingsActivity)
                WallpaperBus.colorsChanged?.invoke()
                syncBackground(); schedulePreview(); refreshWallpaper()
            }
        }
        settingsRoot.addView(removePhoto, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        settingsRoot.addView(QuantityRow(this, "Photo dimming", 0f, Prefs.BG_DIM_MAX.toFloat(), 5f, bgDim.toFloat(), "%",
            format = { it.roundToInt().toString() },
            onChanged = { bgDim = it.roundToInt(); schedulePreview() }))
        settingsRoot.addView(body("The photo is drawn first, then map tiles are blended over it: light styles use multiply, dark styles use screen. Satellite imagery stays opaque. Changing the photo also refreshes the system Material You colors; changing the map style does not.")
            .apply { setPadding(0, dp(4), 0, 0) })

        settingsRoot.addView(QuantityRow(this, "Refresh interval", Prefs.REFRESH_MIN.toFloat(),
            Prefs.REFRESH_MAX.toFloat(), Prefs.REFRESH_STEP.toFloat(), refreshMin.toFloat(), "min",
            format = { it.roundToInt().toString() },
            onChanged = { refreshMin = it.roundToInt() }))
        settingsRoot.addView(body("The wallpaper re-renders when it becomes visible and on this interval while visible. Longer intervals use less battery.")
            .apply { setPadding(0, dp(4), 0, 0) })

        settingsRoot.addView(title("Backup"))
        settingsRoot.addView(body("Export or import your styles, API keys, and options. The file contains your API keys in plain text, so keep it private.")
            .apply { setPadding(0, 0, 0, dp(4)) })
        val export = MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = "Export configuration"
            setOnClickListener { createBackup.launch("location-live-wallpaper-config.json") }
        }
        settingsRoot.addView(export, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        val importButton = MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = "Import configuration"
            setOnClickListener { openBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        }
        settingsRoot.addView(importButton, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        val perm = MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
            text = "Grant location access (incl. background)"
            setOnClickListener {
                foregroundPermissions.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
        }
        settingsRoot.addView(perm, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })

        val apply = MaterialButton(this).apply {
            text = "Apply"
            setOnClickListener {
                val st = currentSettings()
                Prefs.save(this@SettingsActivity, st)
                refreshWallpaper()
                val effective = st.effectiveStyle(this@SettingsActivity)
                val provider = effective.keyProvider
                val missingKey = !st.earth && provider != null && st.key(provider).isBlank()
                val message = if (missingKey) {
                    keyBox.error = "Required for this style"
                    "Saved. Add a ${provider!!.label} API key to load ${effective.label}."
                } else "Applied"
                Toast.makeText(this@SettingsActivity, message, Toast.LENGTH_SHORT).show()
            }
        }
        settingsRoot.addView(apply, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        settingsRoot.addView(body("Automation: Tasker can send the intent ${TaskerReceiver.ACTION_SET} with extras such as style, earth, map_theme, bg_dim, photo, and clear_photo.")
            .apply { setPadding(0, dp(24), 0, 0) })

        settingsRoot.addView(TextView(this).apply {
            text = "Version ${appVersion()}"
            setTextAppearance(M.style.TextAppearance_Material3_BodySmall)
            alpha = 0.6f
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(24), 0, 0)
        }, LinearLayout.LayoutParams(-1, -2))

        setContentView(root)

        modeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                earth = checkedId == bEarth.id
                syncSections(); schedulePreview()
            }
        }
        styleGroup.setOnCheckedChangeListener { _, id ->
            val index = id - 1000
            if (index in MapStyle.entries.indices) {
                style = MapStyle.entries[index]
                syncKeySection(); schedulePreview()
            }
        }
        lightStyleGroup.setOnCheckedChangeListener { _, id ->
            val index = id - 2000
            if (index in MapStyle.entries.indices) {
                lightStyle = MapStyle.entries[index]
                syncKeySection(); schedulePreview()
            }
        }
        darkStyleGroup.setOnCheckedChangeListener { _, id ->
            val index = id - 3000
            if (index in MapStyle.entries.indices) {
                darkStyle = MapStyle.entries[index]
                syncKeySection(); schedulePreview()
            }
        }
        keyInput.doAfterTextChanged {
            if (syncingKey) return@doAfterTextChanged
            val value = it?.toString() ?: ""
            when (effectiveStyle().keyProvider) {
                KeyProvider.CARTO -> cartoKey = value
                KeyProvider.MAPTILER -> maptilerKey = value
                null -> {}
            }
            keyBox.error = null
            schedulePreview()
        }
        cloudsSwitch.setOnCheckedChangeListener { _, checked -> clouds = checked; schedulePreview() }
        keyButton.setOnClickListener { openUrl(effectiveStyle().keyProvider?.keyUrl) }

        syncSections(); syncStyleMode(); syncKeySection(); syncBackground()
        updatePreviewLabel()
        previewImg.doOnLayout { schedulePreview() }
        previewImg.post { schedulePreview() }
    }

    override fun onDestroy() {
        previewRunnable?.let { main.removeCallbacks(it) }
        previewToken.incrementAndGet()
        previewExec.shutdownNow()
        ioExec.shutdownNow()
        super.onDestroy()
    }

    private fun currentSettings() = Settings(
        earth = earth, style = style, styleSelection = styleSelection,
        lightStyle = lightStyle, darkStyle = darkStyle, mapTheme = mapTheme,
        zoom = zoom, tilt = tilt, spin = spin, clouds = clouds, refreshMin = refreshMin,
        cartoKey = cartoKey.trim(), maptilerKey = maptilerKey.trim(), bgDim = bgDim,
    )

    private fun effectiveStyle(): MapStyle = currentSettings().effectiveStyle(this)

    private fun keyFor(provider: KeyProvider?) = when (provider) {
        KeyProvider.CARTO -> cartoKey
        KeyProvider.MAPTILER -> maptilerKey
        null -> ""
    }

    private fun syncSections() {
        mapSection.visibility = if (earth) View.GONE else View.VISIBLE
        earthSection.visibility = if (earth) View.VISIBLE else View.GONE
    }

    private fun syncStyleMode() {
        val auto = styleSelection == StyleSelection.AUTO_SYSTEM
        manualStyleSection.visibility = if (auto) View.GONE else View.VISIBLE
        lightStyleSection.visibility = if (auto) View.VISIBLE else View.GONE
        darkStyleSection.visibility = if (auto) View.VISIBLE else View.GONE
    }

    private fun syncKeySection() {
        val provider = effectiveStyle().keyProvider
        keySection.visibility = if (provider == null) View.GONE else View.VISIBLE
        if (provider == null) return
        keyBox.hint = provider.hint
        keyInfo.text = provider.instructions
        keyButton.text = provider.button
        keyBox.error = null
        val key = keyFor(provider)
        if (keyInput.text?.toString() != key) {
            syncingKey = true
            keyInput.setText(key)
            keyInput.setSelection(key.length)
            syncingKey = false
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
        previewRunnable?.let { main.removeCallbacks(it) }
        val runnable = Runnable { renderPreview() }
        previewRunnable = runnable
        main.postDelayed(runnable, 250)
    }

    private fun updatePreviewLabel() {
        if (!::previewLabel.isInitialized) return
        previewLabel.text = if (earth) buildString {
            append("Earth · zoom ")
            append(String.format(Locale.US, "%.1f", zoom))
            append("× · tilt ")
            append(tilt.roundToInt())
            append("° · rotate ")
            append(spin.roundToInt())
            append("°")
            if (clouds) append(" · clouds")
        } else {
            val st = effectiveStyle()
            val provider = st.keyProvider
            val keyNeeded = provider != null && keyFor(provider).isBlank()
            val mode = if (styleSelection == StyleSelection.AUTO_SYSTEM) " · auto" else ""
            val theme = when (mapTheme) {
                MapTheme.AUTO -> ""
                MapTheme.LIGHT -> " · light"
                MapTheme.DARK -> " · dark"
            }
            val photo = if (Background.has(this)) " · photo" else ""
            "Map · ${st.label}$mode$theme$photo" + if (keyNeeded) " · key needed" else ""
        }
    }

    private fun renderPreview() {
        if (!::previewImg.isInitialized) return
        val settings = currentSettings()
        val token = previewToken.incrementAndGet()
        val w = previewImg.width.takeIf { it > 0 }?.let { (it / d).toInt() } ?: 240
        val h = previewImg.height.takeIf { it > 0 }?.let { (it / d).toInt() } ?: 180
        val ctx = applicationContext
        previewExec.execute {
            if (token != previewToken.get()) return@execute
            val bmp = try {
                Render.draw(ctx, settings, previewFix(ctx), w.coerceAtLeast(64), h.coerceAtLeast(64))
            } catch (_: Exception) {
                null
            }
            if (bmp != null) main.post {
                if (token == previewToken.get() && !isFinishing) previewImg.setImageBitmap(bmp)
            }
        }
    }

    private fun previewFix(c: Context): Fix = Loc.stored(c) ?: Loc.sample()

    private fun importPhoto(uri: Uri) {
        Toast.makeText(this, "Importing photo…", Toast.LENGTH_SHORT).show()
        ioExec.execute {
            val ok = runCatching { Background.import(applicationContext, uri) }.getOrDefault(false)
            main.post {
                if (isFinishing || isDestroyed) return@post
                Toast.makeText(
                    this,
                    if (ok) "Background photo updated" else "Could not read that image",
                    Toast.LENGTH_SHORT,
                ).show()
                syncBackground()
                if (ok) {
                    Prefs.setTaskerPhoto(applicationContext, null)
                    WallpaperBus.colorsChanged?.invoke()
                    refreshWallpaper()
                }
            }
        }
    }

    private fun writeBackup(uri: Uri) {
        ioExec.execute {
            val ok = runCatching {
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(ConfigIO.export(applicationContext).toByteArray())
                } != null
            }.getOrDefault(false)
            main.post {
                if (isFinishing || isDestroyed) return@post
                Toast.makeText(this, if (ok) "Configuration exported" else "Export failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun readBackup(uri: Uri) {
        ioExec.execute {
            val text = runCatching {
                contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            val result = if (text == null) ConfigIO.ImportResult(false, "Could not read that file.")
            else runCatching { ConfigIO.import(applicationContext, text) }
                .getOrElse { ConfigIO.ImportResult(false, "Import failed: ${it.message ?: "invalid file"}") }
            main.post {
                if (isFinishing || isDestroyed) return@post
                Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
                if (result.ok) {
                    refreshWallpaper()
                    recreate()
                }
            }
        }
    }

    private fun setAsWallpaper() {
        // Persist current choices so the picker preview and the wallpaper match what is on screen.
        Prefs.save(this, currentSettings())
        refreshWallpaper()
        val component = ComponentName(this, LiveWallpaperService::class.java)
        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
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
    private fun appVersion(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
    } catch (_: Exception) {
        "?"
    }

    private fun openUrl(url: String?) {
        if (url.isNullOrBlank()) return
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (_: Exception) { Toast.makeText(this, "No browser available", Toast.LENGTH_SHORT).show() }
    }
}

/** Slider + editable numeric field. Both stay in sync, and the field lets you type an exact value. */
@SuppressLint("ViewConstructor")
private class QuantityRow(
    context: Context,
    label: String,
    from: Float,
    to: Float,
    step: Float,
    initial: Float,
    unit: String,
    private val format: (Float) -> String,
    private val onChanged: (Float) -> Unit,
) : LinearLayout(context) {
    private val slider = Slider(context)
    private val input = TextInputEditText(context)
    private var syncing = false

    init {
        orientation = VERTICAL
        val d = resources.displayMetrics.density
        fun dp(i: Int) = (i * d).toInt()

        addView(TextView(context).apply {
            text = label
            setTextAppearance(M.style.TextAppearance_Material3_TitleMedium)
            setPadding(0, dp(20), 0, dp(4))
        })

        slider.valueFrom = from
        slider.valueTo = to
        slider.stepSize = step
        slider.value = snap(initial)

        input.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        input.imeOptions = EditorInfo.IME_ACTION_DONE
        input.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        input.setTextAppearance(M.style.TextAppearance_Material3_BodyLarge)
        input.setText(format(slider.value))

        val box = TextInputLayout(context).apply {
            hint = unit
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
        }
        box.addView(input)

        addView(LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(slider, LinearLayout.LayoutParams(0, -2, 1f))
            addView(box, LinearLayout.LayoutParams(dp(96), -2).apply { marginStart = dp(12) })
        })

        slider.addOnChangeListener { _, value, _ ->
            if (syncing) return@addOnChangeListener
            syncing = true
            input.setText(format(value))
            input.setSelection(input.text?.length ?: 0)
            syncing = false
            onChanged(value)
        }
        input.doAfterTextChanged {
            if (syncing) return@doAfterTextChanged
            val typed = input.text?.toString()?.toFloatOrNull() ?: return@doAfterTextChanged
            val snapped = snap(typed)
            if (snapped != slider.value) {
                syncing = true
                slider.value = snapped
                syncing = false
            }
            onChanged(snapped)
        }
        input.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                syncing = true
                input.setText(format(slider.value))
                input.setSelection(input.text?.length ?: 0)
                syncing = false
            }
        }
    }

    private fun snap(value: Float): Float {
        val steps = ((value - slider.valueFrom) / slider.stepSize).roundToInt()
        return (slider.valueFrom + steps * slider.stepSize).coerceIn(slider.valueFrom, slider.valueTo)
    }
}
