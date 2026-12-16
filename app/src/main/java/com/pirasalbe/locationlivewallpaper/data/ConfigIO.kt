package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Plain-JSON backup of every profile and global setting the app stores. Profile photo pointers are
 * included, but the image files are not: an import only keeps a pointer it can still read.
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
        settings: Settings,
        fields: List<Setting<*>>,
    ): JSONObject {
        val json = JSONObject()
        fields.forEach { it.putJson(json, settings) }
        return json
    }

    /** Profile-specific settings only: everything that can differ between profiles. */
    private fun profileJson(settings: Settings): JSONObject = settingsJson(settings, SettingsFields.PROFILE)

    /** App-wide settings: shared by every profile and stored outside them. */
    private fun globalJson(settings: Settings): JSONObject = settingsJson(settings, SettingsFields.GLOBAL)

    fun export(context: Context): String {
        val version =
            runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            }.getOrNull() ?: "?"
        val profiles = JSONArray()
        Prefs.profiles(context).forEach { profile ->
            val entry =
                JSONObject()
                    .put("id", profile.id)
                    .put("name", profile.name)
                    .put("settings", profileJson(Prefs.loadFor(context, profile.id)))
            // The pointer, not the image: an import keeps it only if it still resolves.
            profile.photoUri?.let { entry.put("photoUri", it) }
            profiles.put(entry)
        }
        return JSONObject()
            .put("app", APP_ID)
            .put("format", FORMAT)
            .put("version", version)
            .put("activeProfile", Prefs.activeProfileId(context))
            .put("profiles", profiles)
            // App-wide settings only: per-profile values live inside each profile above.
            .put("settings", globalJson(Prefs.load(context)))
            .toString(2)
    }

    fun import(
        context: Context,
        text: String,
    ): ImportResult {
        val root =
            try {
                JSONObject(text)
            } catch (e: Exception) {
                return ImportResult(false, "Not a valid JSON file.")
            }
        val current = Prefs.load(context)
        val profiles = root.optJSONArray("profiles")
        if (profiles != null) return importProfiles(context, root, profiles, current)

        // Old single-profile backup: apply to the active profile, as before.
        val json = root.optJSONObject("settings") ?: root
        val parsed = settingsFrom(json, current)
        Prefs.save(context, parsed)
        Prefs.saveGlobals(context, parsed)
        return ImportResult(true, "Imported settings. Reopen the wallpaper to apply them everywhere.")
    }

    private fun importProfiles(
        context: Context,
        root: JSONObject,
        arr: JSONArray,
        current: Settings,
    ): ImportResult {
        val list = mutableListOf<Prefs.Profile>()
        val settingsById = LinkedHashMap<String, Settings>()
        for (i in 0 until arr.length()) {
            val entry = arr.optJSONObject(i) ?: continue
            val id = entry.optString("id").takeIf { it.isNotBlank() } ?: continue
            val name = entry.optString("name").takeIf { it.isNotBlank() } ?: "Profile ${i + 1}"
            // A pointer from another device may not resolve here: keep it only when it does.
            val photoUri = entry.optString("photoUri").takeIf { it.isNotBlank() && resolves(context, it) }
            list += Prefs.Profile(id, name, photoUri = photoUri)
            settingsById[id] = settingsFrom(entry.optJSONObject("settings") ?: JSONObject(), current)
        }
        if (list.isEmpty()) return ImportResult(false, "The file does not contain any profile.")
        val active = root.optString("activeProfile").takeIf { id -> list.any { it.id == id } }
        // Globals live at the root of the file; a profile never carries them.
        root.optJSONObject("settings")?.let { Prefs.saveGlobals(context, settingsFrom(it, current)) }
        Prefs.replaceProfiles(context, list, active)
        settingsById.forEach { (id, settings) -> Prefs.saveFor(context, id, settings) }
        return ImportResult(true, "Imported ${list.size} profile(s). Reopen the wallpaper to apply them everywhere.")
    }

    /** True when the document behind [uri] can still be opened and is not empty. */
    private fun resolves(
        context: Context,
        uri: String,
    ): Boolean =
        runCatching {
            context.contentResolver.openInputStream(android.net.Uri.parse(uri))?.use { it.read() >= 0 } ?: false
        }.getOrDefault(false)

    /** Reads one settings object, keeping [current] for missing or invalid values. */
    private fun settingsFrom(
        o: JSONObject,
        current: Settings,
    ): Settings {
        var settings = current
        SettingsFields.ALL.forEach { settings = it.readJson(o, settings) }
        return settings
    }

    /** True when the file looks like one of our exports (used only for nicer error messages). */
    fun looksLikeOurs(text: String): Boolean =
        runCatching {
            JSONObject(text).optString("app") == APP_ID
        }.getOrDefault(false)
}
