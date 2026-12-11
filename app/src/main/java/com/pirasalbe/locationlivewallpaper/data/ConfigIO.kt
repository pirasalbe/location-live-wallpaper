package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Plain-JSON backup of every profile and global setting the app stores, except photos.
 * API keys are included verbatim, so the exported file is a secret: treat it like a password.
 */
object ConfigIO {
    const val APP_ID = "location-live-wallpaper"
    const val FORMAT = 2

    /** Backup file name: location-live-wallpaper-config-2026-12-08-143000.json */
    fun exportFileName(): String =
        "location-live-wallpaper-config-" +
            java.text.SimpleDateFormat("yyyy-MM-dd-HHmmss", java.util.Locale.US).format(java.util.Date()) +
            ".json"

    data class ImportResult(val ok: Boolean, val message: String)

    private fun settingsJson(
        s: Settings,
        fields: List<Setting<*>>,
    ): JSONObject {
        val o = JSONObject()
        fields.forEach { it.putJson(o, s) }
        return o
    }

    /** Profile-specific settings only: everything that can differ between profiles. */
    private fun profileJson(s: Settings): JSONObject = settingsJson(s, SettingsFields.PROFILE)

    /** App-wide settings: shared by every profile and stored outside them. */
    private fun globalJson(s: Settings): JSONObject = settingsJson(s, SettingsFields.GLOBAL)

    fun export(c: Context): String {
        val version =
            runCatching {
                c.packageManager.getPackageInfo(c.packageName, 0).versionName
            }.getOrNull() ?: "?"
        val profiles = JSONArray()
        Prefs.profiles(c).forEach { profile ->
            profiles.put(
                JSONObject()
                    .put("id", profile.id)
                    .put("name", profile.name)
                    .put("settings", profileJson(Prefs.loadFor(c, profile.id))),
            )
        }
        return JSONObject()
            .put("app", APP_ID)
            .put("format", FORMAT)
            .put("version", version)
            .put("activeProfile", Prefs.activeProfileId(c))
            .put("profiles", profiles)
            // App-wide settings only: per-profile values live inside each profile above.
            .put("settings", globalJson(Prefs.load(c)))
            .toString(2)
    }

    fun import(
        c: Context,
        text: String,
    ): ImportResult {
        val root =
            try {
                JSONObject(text)
            } catch (e: Exception) {
                return ImportResult(false, "Not a valid JSON file.")
            }
        val current = Prefs.load(c)
        val profiles = root.optJSONArray("profiles")
        if (profiles != null) return importProfiles(c, root, profiles, current)

        // Old single-profile backup: apply to the active profile, as before.
        val o = root.optJSONObject("settings") ?: root
        val parsed = settingsFrom(o, current)
        Prefs.save(c, parsed)
        Prefs.saveGlobals(c, parsed)
        return ImportResult(true, "Imported settings. Reopen the wallpaper to apply them everywhere.")
    }

    private fun importProfiles(
        c: Context,
        root: JSONObject,
        arr: JSONArray,
        current: Settings,
    ): ImportResult {
        val list = mutableListOf<Prefs.Profile>()
        val settingsById = LinkedHashMap<String, Settings>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
            val name = o.optString("name").takeIf { it.isNotBlank() } ?: "Profile ${i + 1}"
            // Photo pointers are deliberately not imported: they point at files on another device.
            list += Prefs.Profile(id, name)
            settingsById[id] = settingsFrom(o.optJSONObject("settings") ?: JSONObject(), current)
        }
        if (list.isEmpty()) return ImportResult(false, "The file does not contain any profile.")
        val active = root.optString("activeProfile").takeIf { id -> list.any { it.id == id } }
        // Globals live at the root of the file; a profile never carries them.
        root.optJSONObject("settings")?.let { Prefs.saveGlobals(c, settingsFrom(it, current)) }
        Prefs.replaceProfiles(c, list, active)
        settingsById.forEach { (id, settings) -> Prefs.saveFor(c, id, settings) }
        return ImportResult(true, "Imported ${list.size} profile(s). Reopen the wallpaper to apply them everywhere.")
    }

    /** Reads one settings object, keeping [current] for missing or invalid values. */
    private fun settingsFrom(
        o: JSONObject,
        current: Settings,
    ): Settings {
        var s = current
        SettingsFields.ALL.forEach { s = it.readJson(o, s) }
        return s
    }

    /** True when the file looks like one of our exports (used only for nicer error messages). */
    fun looksLikeOurs(text: String): Boolean =
        runCatching {
            JSONObject(text).optString("app") == APP_ID
        }.getOrDefault(false)
}
