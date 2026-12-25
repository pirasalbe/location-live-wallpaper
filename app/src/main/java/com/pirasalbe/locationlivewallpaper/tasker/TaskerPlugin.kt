package com.pirasalbe.locationlivewallpaper.tasker

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.pirasalbe.locationlivewallpaper.LiveWallpaperService
import com.pirasalbe.locationlivewallpaper.data.Loc
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.data.Profiles
import com.pirasalbe.locationlivewallpaper.data.RefreshHub
import org.json.JSONObject

/** Constants from the Locale/Tasker plug-in API. */
object TaskerPlugin {
    const val ACTION_EDIT_SETTING = "com.twofortyfouram.locale.intent.action.EDIT_SETTING"
    const val ACTION_FIRE_SETTING = "com.twofortyfouram.locale.intent.action.FIRE_SETTING"
    const val EXTRA_BUNDLE = "com.twofortyfouram.locale.intent.extra.BUNDLE"
    const val EXTRA_STRING_BLURB = "com.twofortyfouram.locale.intent.extra.BLURB"
    const val EXTRA_CONFIG = "config"
}

/**
 * What a Tasker action does: switch to a saved profile and/or force a location refresh.
 * Tasker stores this as JSON inside the plug-in Bundle. API keys are never part of it.
 */
data class TaskerConfig(
    val profileId: String? = null,
    val profileName: String? = null,
    val refreshLocation: Boolean = false,
) {
    fun toJson(): String {
        val json = JSONObject()
        profileId?.let { json.put("profile", it) }
        profileName?.let { json.put("profileName", it) }
        if (refreshLocation) json.put("refresh", true)
        return json.toString()
    }

    fun blurb(): String {
        val parts = mutableListOf<String>()
        profileName?.let { parts += it }
        if (refreshLocation) parts += "refresh location"
        return if (parts.isEmpty()) "No changes" else parts.joinToString(" · ")
    }

    fun apply(context: Context) {
        // No point in fetching a fix when the wallpaper is not even applied. Lock-screen-only
        // setups aren't detected by WallpaperManager, so the user can override this in settings.
        val canRefresh = LiveWallpaperService.isSet(context) || Prefs.load(context).refreshWithoutWallpaper
        if (refreshLocation && canRefresh) Loc.get(context, true)
        val id = profileId
        if (id != null) {
            // Activation loads the profile's photo and asks the wallpaper to redraw.
            if (!Profiles.activate(context, id)) {
                Log.w("TaskerPlugin", "Unknown profile $id")
                RefreshHub.requestWallpaperRefresh(context)
            }
        } else {
            RefreshHub.requestWallpaperRefresh(context)
        }
    }

    companion object {
        fun fromJson(text: String?): TaskerConfig {
            if (text.isNullOrBlank()) return TaskerConfig()
            return runCatching {
                val json = JSONObject(text)
                TaskerConfig(
                    profileId = json.optString("profile", "").takeIf { it.isNotBlank() },
                    profileName = json.optString("profileName", "").takeIf { it.isNotBlank() },
                    refreshLocation = json.optBoolean("refresh", false),
                )
            }.getOrDefault(TaskerConfig())
        }
    }
}

/** Fired by Tasker/Locale when the task reaches this plug-in action. */
class TaskerFireReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != TaskerPlugin.ACTION_FIRE_SETTING) return
        val raw =
            intent.getBundleExtra(TaskerPlugin.EXTRA_BUNDLE)
                ?.getString(TaskerPlugin.EXTRA_CONFIG)
        if (raw.isNullOrBlank()) return

        val pending = goAsync()
        val app = context.applicationContext
        Thread {
            try {
                TaskerConfig.fromJson(raw).apply(app)
                pending.setResultCode(Activity.RESULT_OK)
            } catch (e: Exception) {
                Log.e("TaskerFireReceiver", "Failed to apply plug-in configuration", e)
                pending.setResultCode(Activity.RESULT_CANCELED)
            } finally {
                pending.finish()
            }
        }.apply { isDaemon = true }.start()
    }
}
