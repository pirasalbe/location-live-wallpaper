package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import android.net.Uri
import com.pirasalbe.locationlivewallpaper.WallpaperBus

/** Switches between saved profiles and keeps the wallpaper's backdrop in sync. */
object Profiles {
    /**
     * Makes [id] the active profile and loads its photo:
     * - a photo pointer is imported as the new backdrop;
     * - a profile that owns the current backdrop keeps it;
     * - otherwise the backdrop is cleared.
     *
     * A pointer that can no longer be read keeps the current backdrop and is only logged.
     */
    fun activate(
        context: Context,
        id: String,
    ): Boolean {
        val profile =
            Prefs.profiles(context).firstOrNull { it.id == id } ?: run {
                AppLog.w("Profiles", "activate: unknown profile id $id")
                return false
            }
        AppLog.d("Profiles", "activate: '${profile.name}' (${profile.id}) photo=${profile.photoUri ?: "none"}")
        Prefs.setActiveProfile(context, id)
        val uri = profile.photoUri
        if (uri != null) {
            val loaded =
                runCatching { Background.import(context, Uri.parse(uri)) }
                    .onFailure { AppLog.w("Profiles", "activate: photo import failed for '${profile.name}'", it) }
                    .getOrDefault(false)
            if (loaded) {
                // The backdrop can belong to one profile at a time.
                Prefs.ownPhoto(context, profile.id)
                AppLog.d("Profiles", "activate: photo loaded for '${profile.name}'")
            } else {
                AppLog.w("Profiles", "Could not load the photo for profile ${profile.name}")
            }
        } else if (!profile.photoOwned) {
            AppLog.d("Profiles", "activate: no photo, clearing backdrop")
            Background.clear(context)
        }
        WallpaperBus.colorsChanged?.invoke()
        // A profile switch only changes how the wallpaper looks: redraw with the current fix
        // instead of forcing a location refresh, and keep the refresh anchor untouched.
        WallpaperBus.redraw?.invoke()
        return true
    }
}
