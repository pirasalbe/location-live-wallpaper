package com.pirasalbe.locationlivewallpaper.ui

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.DynamicColors
import com.pirasalbe.locationlivewallpaper.R
import com.pirasalbe.locationlivewallpaper.tasker.TaskerPlugin
import com.pirasalbe.locationlivewallpaper.ui.widgets.dp
import com.google.android.material.R as M

/**
 * Second Tasker plug-in action: only refreshes the wallpaper's location.
 * Tasker keeps the returned Bundle and sends it to the fire receiver when the task runs.
 */
class TaskerRefreshActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)

        val content =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(16), dp(20), dp(28))
            }
        content.addView(
            TextView(this).apply {
                text = getString(R.string.tasker_refresh_name)
                setTextAppearance(M.style.TextAppearance_Material3_HeadlineSmall)
            },
        )
        content.addView(
            TextView(this).apply {
                text = getString(R.string.when_this_action_runs_the_wallpaper)
                setTextAppearance(M.style.TextAppearance_Material3_BodyMedium)
                alpha = 0.72f
                setPadding(0, dp(8), 0, dp(24))
            },
        )

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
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
                setOnClickListener {
                    val config = TaskerPluginConfig.refresh()
                    setResult(
                        RESULT_OK,
                        android.content.Intent().apply {
                            putExtra(
                                TaskerPlugin.EXTRA_BUNDLE,
                                Bundle().apply {
                                    putString(TaskerPlugin.EXTRA_CONFIG, config)
                                },
                            )
                            putExtra(TaskerPlugin.EXTRA_STRING_BLURB, "Refresh location")
                        },
                    )
                    finish()
                }
            }
        buttons.addView(cancel, LinearLayout.LayoutParams(0, -2, 1f))
        buttons.addView(save, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8) })
        content.addView(buttons)

        val scroll =
            ScrollView(this).apply {
                scrollBarStyle = View.SCROLLBARS_INSIDE_INSET
                addView(content)
            }
        setContentView(scroll)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }
    }
}

/** Builds the tiny JSON payload shared with the fire receiver. */
object TaskerPluginConfig {
    fun refresh(): String = org.json.JSONObject().put("refresh", true).toString()
}
