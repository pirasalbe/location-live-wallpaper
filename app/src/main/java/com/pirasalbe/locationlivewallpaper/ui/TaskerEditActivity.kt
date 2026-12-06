package com.pirasalbe.locationlivewallpaper.ui

import android.content.Intent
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
import androidx.core.view.doOnLayout
import com.google.android.material.R as M
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.DynamicColors
import com.google.android.material.radiobutton.MaterialRadioButton
import java.util.Locale
import kotlin.math.roundToInt
import com.pirasalbe.locationlivewallpaper.*
import com.pirasalbe.locationlivewallpaper.data.*
import com.pirasalbe.locationlivewallpaper.tasker.*

/**
 * Tasker/Locale plug-in configuration screen. Tasker launches this with ACTION_EDIT_SETTING and
 * keeps the Bundle we return; when the task runs it sends the Bundle back to [TaskerFireReceiver].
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

    private var styleChoice: MapStyle? = null
    private var lightStyleChoice: MapStyle? = null
    private var darkStyleChoice: MapStyle? = null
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

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode != RESULT_OK || uri == null) {
            // Canceled. If there was no previous photo, fall back to the action's saved state.
            if (photoUri == null) {
                photoUri = savedPhotoUri
                clearPhoto = false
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
        syncingPhoto = true
        replacePhoto.isChecked = true
        syncingPhoto = false
        updatePhotoLabel()
    }

    private val d get() = resources.displayMetrics.density
    private fun dp(value: Int) = (value * d).toInt()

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

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(28))
        }

        content.addView(TextView(this).apply {
            text = "Location Live Wallpaper"
            setTextAppearance(M.style.TextAppearance_Material3_HeadlineSmall)
        })

        // Preview of the current app settings with this action's changes applied. It is computed in
        // memory only: nothing here is persisted until Tasker fires the action.
        previewImg = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Preview of this action"
        }
        preview = WallpaperPreview(previewImg)
        content.addView(MaterialCardView(this).apply {
            radius = dp(16).toFloat()
            cardElevation = 0f
            setContentPadding(0, 0, 0, 0)
            addView(previewImg, FrameLayout.LayoutParams(-1, -1))
        }, LinearLayout.LayoutParams(-1, dp(150)).apply { bottomMargin = dp(8) })
        content.addView(note("Choose what this Tasker action changes. “Unchanged” keeps the current value."))

        // Type: map or Earth.
        content.addView(heading("Type"))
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
            schedulePreview()
        }
        content.addView(typeGroup)

        // Map style and how it is chosen.
        content.addView(heading("Style"))
        content.addView(note("Manual always uses Style. Auto system switches between Light style and Dark style with Android's light/dark mode."))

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
            schedulePreview()
        }
        content.addView(label("Style mode"))
        content.addView(modeGroup)

        styleChoice = existing.style
        lightStyleChoice = existing.lightStyle
        darkStyleChoice = existing.darkStyle

        content.addView(label("Style (manual)"))
        content.addView(dropdownField(this, "Style", MapStyle.entries, { it.label }, styleChoice, unchangedLabel = "Unchanged") {
            styleChoice = it; schedulePreview()
        })

        content.addView(label("Light style (auto system)"))
        content.addView(dropdownField(this, "Light style", MapStyle.entries, { it.label }, lightStyleChoice, unchangedLabel = "Unchanged") {
            lightStyleChoice = it; schedulePreview()
        })

        content.addView(label("Dark style (auto system)"))
        content.addView(dropdownField(this, "Dark style", MapStyle.entries, { it.label }, darkStyleChoice, unchangedLabel = "Unchanged") {
            darkStyleChoice = it; schedulePreview()
        })

        // Overlay theme.
        content.addView(heading("Overlay theme"))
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
        content.addView(themeGroup)

        // Earth controls.
        content.addView(heading("Earth"))
        zoomRow = SliderRow(this, "Zoom", 1f, 3f, 0.1f, existing.zoom, "×",
            optional = true, showInput = false, default = 1.6f,
            format = { String.format(Locale.US, "%.1f×", it) }) { schedulePreview() }
        tiltRow = SliderRow(this, "Tilt", 0f, 50f, 1f, existing.tilt, "°",
            optional = true, showInput = false, default = 15f,
            format = { "${it.roundToInt()}°" }) { schedulePreview() }
        spinRow = SliderRow(this, "Spin", -70f, 70f, 1f, existing.spin, "°",
            optional = true, showInput = false, default = 0f,
            format = { "${it.roundToInt()}°" }) { schedulePreview() }
        content.addView(zoomRow)
        content.addView(tiltRow)
        content.addView(spinRow)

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
        content.addView(label("Clouds / weather imagery"))
        content.addView(cloudsGroup)

        // Background photo.
        content.addView(heading("Background photo"))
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
                    updatePhotoLabel()
                }
                clearPhotoChoice.id -> {
                    clearPhoto = true
                    photoUri = null
                    updatePhotoLabel()
                }
                else -> {
                    clearPhoto = false
                    photoUri = savedPhotoUri
                    updatePhotoLabel()
                }
            }
            schedulePreview()
        }
        replacePhoto.setOnClickListener { choosePhoto() }
        content.addView(photoGroup)
        photoLabel = note("")
        content.addView(photoLabel)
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
        content.addView(choosePhotoButton, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        content.addView(note("The photo is imported when the task runs. It must stay available to this app."))
        updatePhotoLabel()

        dimRow = SliderRow(this, "Photo dimming", 0f, Prefs.BG_DIM_MAX.toFloat(), 5f, existing.bgDim?.toFloat(), "%",
            optional = true, showInput = false, default = 35f,
            format = { "${it.roundToInt()}%" }) { schedulePreview() }
        content.addView(dimRow)

        // Refresh interval.
        content.addView(heading("Refresh"))
        refreshRow = SliderRow(
            this, "Refresh interval", Prefs.REFRESH_MIN.toFloat(), Prefs.REFRESH_MAX.toFloat(),
            Prefs.REFRESH_STEP.toFloat(), existing.refreshMin?.toFloat(), "min",
            optional = true, showInput = false, default = 60f,
            format = { "${it.roundToInt()} min" },
        ) { schedulePreview() }
        content.addView(refreshRow)
        content.addView(note("The wallpaper also refreshes when it becomes visible."))

        // Save / cancel.
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(24), 0, 0)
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
        content.addView(buttons)

        val scroll = ScrollView(this).apply { addView(content) }
        setContentView(scroll)
        previewImg.doOnLayout { schedulePreview() }
        previewImg.post { schedulePreview() }

        // targetSdk 35 enforces edge-to-edge on Android 15; keep the form clear of the system bars
        // (and the keyboard) instead of drawing underneath them.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(0, bars.top, 0, maxOf(bars.bottom, ime.bottom))
            insets
        }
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
        // A photo picked here is imported when the task runs, so the preview keeps the current one.
        return s
    }

    private fun schedulePreview() {
        if (!::preview.isInitialized) return
        preview.schedule { previewSettings() }
    }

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
}
