package com.pirasalbe.locationlivewallpaper.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.doOnLayout
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.DynamicColors
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.pirasalbe.locationlivewallpaper.R
import com.pirasalbe.locationlivewallpaper.data.AppLog
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.data.Settings
import com.pirasalbe.locationlivewallpaper.tasker.TaskerConfig
import com.pirasalbe.locationlivewallpaper.tasker.TaskerFireReceiver
import com.pirasalbe.locationlivewallpaper.tasker.TaskerPlugin
import com.pirasalbe.locationlivewallpaper.ui.preview.WallpaperPreview
import com.pirasalbe.locationlivewallpaper.ui.widgets.dp
import com.pirasalbe.locationlivewallpaper.ui.widgets.dropdownField
import com.google.android.material.R as M

/**
 * Tasker/Locale plug-in configuration: pick one saved profile (and optionally force a location
 * refresh). Tasker keeps the returned Bundle and sends it back to [TaskerFireReceiver].
 */
class TaskerEditActivity : AppCompatActivity() {
    private var profileId: String? = null
    private var profileName: String? = null
    private var refresh = false

    /** Decoded in memory for the preview only; nothing is imported until the task fires. */
    internal var previewBackdrop: Bitmap? = null
    private var previewOwnsStoredPhoto = false

    private lateinit var previewImg: ImageView
    private lateinit var preview: WallpaperPreview
    private lateinit var root: LinearLayout
    private lateinit var previewFrame: FrameLayout
    private lateinit var previewCard: MaterialCardView
    private lateinit var previewToggle: FloatingActionButton
    private lateinit var form: LinearLayout
    private lateinit var buttons: LinearLayout
    private var previewExpanded = false
    private var previewNormalHeight = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)

        val existing =
            TaskerConfig.fromJson(
                intent.getBundleExtra(TaskerPlugin.EXTRA_BUNDLE)?.getString(TaskerPlugin.EXTRA_CONFIG),
            )
        profileId = existing.profileId ?: Prefs.activeProfileId(this)
        profileName = existing.profileName ?: Prefs.profiles(this).firstOrNull { it.id == profileId }?.name
        refresh = existing.refreshLocation
        loadProfilePhoto()

        root =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(16), dp(20), dp(8))
            }
        previewNormalHeight = dp(150)

        // Pinned preview with a full-screen toggle.
        previewImg =
            ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                contentDescription = getString(R.string.preview_of_this_profile)
            }
        preview = WallpaperPreview(previewImg)
        previewFrame = FrameLayout(this)
        previewCard =
            MaterialCardView(this).apply {
                radius = dp(16).toFloat()
                cardElevation = 0f
                setContentPadding(0, 0, 0, 0)
                addView(previewImg, FrameLayout.LayoutParams(-1, -1))
            }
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
                topMargin = dp(8)
                rightMargin = dp(8)
            },
        )
        root.addView(previewFrame, LinearLayout.LayoutParams(-1, previewNormalHeight).apply { bottomMargin = dp(8) })

        form =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(8), 0, dp(24))
            }
        form.addView(label(getString(R.string.profile)))
        val profiles = Prefs.profiles(this)
        form.addView(
            dropdownField(this, getString(R.string.profile), profiles, { it.name }, profiles.firstOrNull { it.id == profileId }) { picked ->
                profileId = picked?.id
                profileName = picked?.name
                loadProfilePhoto()
                schedulePreview()
            },
        )
        form.addView(
            MaterialSwitch(this).apply {
                text = getString(R.string.force_location_refresh)
                isChecked = refresh
                setOnCheckedChangeListener { _, checked -> refresh = checked }
            },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) },
        )
        form.addView(note(getString(R.string.tasker_note)))
        root.addView(form, LinearLayout.LayoutParams(-1, 0, 1f))

        // Save / Cancel pinned at the bottom.
        buttons =
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(8), 0, 0)
            }
        val cancel =
            MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
                text = getString(R.string.cancel)
                setOnClickListener {
                    setResult(RESULT_CANCELED)
                    finish()
                }
            }
        val save =
            MaterialButton(this).apply {
                text = getString(R.string.save)
                setOnClickListener { saveAndFinish() }
            }
        buttons.addView(cancel, LinearLayout.LayoutParams(0, -2, 1f))
        buttons.addView(save, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8) })
        root.addView(buttons)

        setContentView(root)
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (previewExpanded) {
                        setPreviewExpanded(false)
                    } else {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            },
        )
        previewImg.doOnLayout { schedulePreview() }
        previewImg.post { schedulePreview() }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(dp(20), dp(16) + bars.top, dp(20), dp(8) + bars.bottom)
            insets
        }
    }

    /** Loads the selected profile's photo for the preview (and remembers whether it owns the stored one). */
    private fun loadProfilePhoto() {
        val profile = Prefs.profiles(this).firstOrNull { it.id == profileId }
        previewOwnsStoredPhoto = profile != null && profile.photoUri == null && profile.photoOwned
        previewBackdrop = profile?.photoUri?.let { decodePreview(Uri.parse(it)) }
    }

    private fun previewSettings(): Settings = profileId?.let { Prefs.loadFor(this, it) } ?: Prefs.load(this)

    private fun schedulePreview() {
        if (!::preview.isInitialized) return
        val fullscreen = previewExpanded
        val backdrop = previewBackdrop
        val ignoreStored = backdrop == null && !previewOwnsStoredPhoto
        preview.schedule(
            fullscreen,
            backdropProvider = { backdrop },
            ignoreStoredPhoto = { ignoreStored },
        ) { previewSettings() }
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
        }.onFailure { AppLog.w("TaskerEdit", "Could not decode the profile photo for the preview", it) }.getOrNull()

    private fun saveAndFinish() {
        val config =
            TaskerConfig(
                profileId = profileId,
                profileName = profileName,
                refreshLocation = refresh,
            )
        val result =
            Intent().apply {
                putExtra(
                    TaskerPlugin.EXTRA_BUNDLE,
                    Bundle().apply { putString(TaskerPlugin.EXTRA_CONFIG, config.toJson()) },
                )
                putExtra(TaskerPlugin.EXTRA_STRING_BLURB, config.blurb())
            }
        setResult(RESULT_OK, result)
        finish()
    }

    private fun setPreviewExpanded(expanded: Boolean) {
        if (previewExpanded == expanded) return
        previewExpanded = expanded
        form.visibility = if (expanded) View.GONE else View.VISIBLE
        buttons.visibility = if (expanded) View.GONE else View.VISIBLE
        previewFrame.layoutParams =
            if (expanded) {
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
            if (expanded) getString(R.string.exit_full_screen_preview) else getString(R.string.show_full_screen_preview)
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

    private fun label(text: String) =
        TextView(this).apply {
            this.text = text
            setTextAppearance(M.style.TextAppearance_Material3_BodyMedium)
            setPadding(0, dp(12), 0, dp(2))
        }

    private fun note(text: String) =
        TextView(this).apply {
            this.text = text
            setTextAppearance(M.style.TextAppearance_Material3_BodyMedium)
            alpha = 0.72f
            setPadding(0, dp(4), 0, dp(4))
        }
}
