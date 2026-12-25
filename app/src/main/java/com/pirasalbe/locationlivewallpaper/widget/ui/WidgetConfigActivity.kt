package com.pirasalbe.locationlivewallpaper.widget.ui

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.pirasalbe.locationlivewallpaper.R
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.widget.data.WidgetStore
import com.pirasalbe.locationlivewallpaper.widget.provider.MapWidgetProvider
import com.pirasalbe.locationlivewallpaper.widget.provider.WidgetRefresh
import com.google.android.material.R as M

/**
 * Lets the user pick or change a widget's profile, both when the widget is
 * added by the launcher and on every tap. Saving writes the binding and asks
 * the provider to re-render; leaving any other way cancels and changes
 * nothing. Picking here never activates the profile.
 */
class WidgetConfigActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appWidgetId =
            intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID,
            )
        // The launcher removes the widget unless this screen finishes with
        // RESULT_OK, so canceled is the default every exit path starts from.
        setResult(RESULT_CANCELED)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val store = WidgetStore(this)
        val profileIdByViewId = mutableMapOf<Int, String>()
        val profileRadioGroup =
            RadioGroup(this).apply {
                Prefs.profiles(this@WidgetConfigActivity).forEach { profile ->
                    val radioButtonId = View.generateViewId()
                    profileIdByViewId[radioButtonId] = profile.id
                    addView(
                        RadioButton(this@WidgetConfigActivity).apply {
                            id = radioButtonId
                            text = profile.name
                            textSize = 18f
                            setPadding(0, dp(8), 0, dp(8))
                        },
                    )
                }
            }
        val boundProfileId = store.profileIdFor(appWidgetId)
        profileIdByViewId.entries
            .firstOrNull { entry -> entry.value == boundProfileId }
            ?.let { entry -> profileRadioGroup.check(entry.key) }

        val saveButton =
            MaterialButton(this).apply {
                text = getString(R.string.save)
                isEnabled = profileRadioGroup.checkedRadioButtonId != View.NO_ID
            }
        profileRadioGroup.setOnCheckedChangeListener { _, _ ->
            saveButton.isEnabled = profileRadioGroup.checkedRadioButtonId != View.NO_ID
        }
        val cancelButton =
            MaterialButton(this, null, M.attr.materialButtonOutlinedStyle).apply {
                text = getString(R.string.cancel)
                setOnClickListener { finish() }
            }
        saveButton.setOnClickListener {
            val selectedProfileId = profileIdByViewId[profileRadioGroup.checkedRadioButtonId] ?: return@setOnClickListener
            store.bind(appWidgetId = appWidgetId, profileId = selectedProfileId)
            sendBroadcast(
                Intent(this, MapWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(appWidgetId))
                },
            )
            WidgetRefresh.scheduleNext(this)
            setResult(
                RESULT_OK,
                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
            )
            finish()
        }

        val title =
            TextView(this).apply {
                text = getString(R.string.widget_choose_profile)
                setTextAppearance(M.style.TextAppearance_Material3_TitleMedium)
                setPadding(0, 0, 0, dp(12))
            }
        val buttonRow =
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                setPadding(0, dp(16), 0, 0)
                addView(cancelButton)
                addView(
                    saveButton,
                    LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(12) },
                )
            }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(24), dp(20), dp(20))
                addView(title)
                addView(profileRadioGroup)
                addView(buttonRow)
            },
        )
    }

    private fun dp(valueDp: Int): Int = (valueDp * resources.displayMetrics.density).toInt()
}
