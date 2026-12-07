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
    fun activate(c: Context, id: String): Boolean {
        val profile = Prefs.profiles(c).firstOrNull { it.id == id } ?: return false
        Prefs.setActiveProfile(c, id)
        val uri = profile.photoUri
        if (uri != null) {
            val ok = runCatching { Background.import(c, Uri.parse(uri)) }.getOrDefault(false)
            if (ok) Prefs.updateProfile(c, profile.copy(photoOwned = true))
            else AppLog.w("Profiles", "Could not load the photo for profile ${profile.name}")
        } else if (!profile.photoOwned) {
            Background.clear(c)
        }
        WallpaperBus.colorsChanged?.invoke()
        WallpaperBus.request()
        return true
    }
}
