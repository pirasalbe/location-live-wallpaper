package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** Locks the export/import format: globals at the root, profile-specific values in profiles. */
@RunWith(RobolectricTestRunner::class)
class ConfigIOTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Prefs.store(context).edit().clear().commit()
    }

    @Test
    fun `export keeps globals out of every profile`() {
        Prefs.saveGlobals(context, Prefs.load(context).copy(cartoKey = "root-key", openWeatherKey = "ow"))
        Prefs.createProfile(context, "Second")
        val root = JSONObject(ConfigIO.export(context))
        val profiles = root.getJSONArray("profiles")
        assertTrue(profiles.length() >= 2)
        for (i in 0 until profiles.length()) {
            val settings = profiles.getJSONObject(i).getJSONObject("settings")
            assertFalse("profile $i leaks cartoKey", settings.has("cartoKey"))
            assertFalse("profile $i leaks openWeatherKey", settings.has("openWeatherKey"))
            assertFalse("profile $i leaks the override", settings.has("refreshWithoutWallpaper"))
            assertTrue(settings.has("style"))
        }
        assertEquals("root-key", root.getJSONObject("settings").getString("cartoKey"))
    }

    @Test
    fun `export import round trip restores globals and every profile`() {
        Prefs.saveGlobals(context, Prefs.load(context).copy(cartoKey = "c", googleWeatherKey = "g"))
        val second = Prefs.createProfile(context, "Second")
        Prefs.saveFor(context, second.id, Prefs.loadFor(context, second.id).copy(zoom = 2.2f, overlayOffsetX = 30))
        val exported = ConfigIO.export(context)

        Prefs.store(context).edit().clear().commit()
        val result = ConfigIO.import(context, exported)

        assertTrue(result.message, result.ok)
        assertEquals("c", Prefs.load(context).cartoKey)
        assertEquals("g", Prefs.load(context).googleWeatherKey)
        val imported = Prefs.profiles(context).first { it.name == "Second" }
        val settings = Prefs.loadFor(context, imported.id)
        assertEquals(2.2f, settings.zoom, 0.001f)
        assertEquals(30, settings.overlayOffsetX)
    }

    @Test
    fun `legacy single profile file still imports`() {
        val legacy = JSONObject().put("style", "DARK").put("cartoKey", "x").put("zoom", 2.0).toString()
        val result = ConfigIO.import(context, legacy)
        assertTrue(result.ok)
        assertEquals(MapStyle.DARK, Prefs.load(context).style)
        assertEquals("x", Prefs.load(context).cartoKey)
        assertEquals(2f, Prefs.load(context).zoom, 0.001f)
    }

    @Test
    fun `invalid values fall back to the current settings`() {
        val current = Prefs.load(context).copy(style = MapStyle.TOPO, zoom = 1.4f)
        Prefs.save(context, current)
        val json =
            JSONObject()
                .put("style", "NOT_A_STYLE")
                .put("zoom", 99)
                .put("overlayDetails", "NOT")
                .toString()

        val result = ConfigIO.import(context, json)

        assertTrue(result.ok)
        val loaded = Prefs.load(context)
        assertEquals(MapStyle.TOPO, loaded.style)
        assertEquals(3f, loaded.zoom, 0.001f)
        assertEquals(current.overlayDetails, loaded.overlayDetails)
    }

    @Test
    fun `import restores the exported active profile`() {
        val second = Prefs.createProfile(context, "Second")
        Prefs.setActiveProfile(context, second.id)
        val exported = ConfigIO.export(context)

        Prefs.store(context).edit().clear().commit()
        assertTrue(ConfigIO.import(context, exported).ok)

        assertEquals(second.id, Prefs.activeProfileId(context))
    }

    @Test
    fun `invalid json is rejected`() {
        assertFalse(ConfigIO.import(context, "{not json").ok)
    }

    @Test
    fun `an empty profile list is rejected`() {
        val result = ConfigIO.import(context, JSONObject().put("profiles", org.json.JSONArray()).toString())
        assertFalse(result.ok)
    }

    @Test
    fun `an unknown active profile falls back to the first`() {
        val exported = JSONObject(ConfigIO.export(context)).put("activeProfile", "does-not-exist").toString()
        Prefs.store(context).edit().clear().commit()
        assertTrue(ConfigIO.import(context, exported).ok)
        assertEquals(Prefs.profiles(context).first().id, Prefs.activeProfileId(context))
    }

    @Test
    fun `export keeps the profile photo pointers`() {
        val first = Prefs.profiles(context).first()
        Prefs.setProfilePhoto(context, first.id, "content://photos/first.png")
        val second = Prefs.createProfile(context, "Second")

        val profiles = JSONObject(ConfigIO.export(context)).getJSONArray("profiles")
        val exported = (0 until profiles.length()).map { profiles.getJSONObject(it) }

        assertEquals(
            "content://photos/first.png",
            exported.first { it.getString("id") == first.id }.getString("photoUri"),
        )
        assertFalse(
            "a profile without a photo exports no pointer",
            exported.first { it.getString("id") == second.id }.has("photoUri"),
        )
    }

    @Test
    fun `import restores a photo pointer that still resolves`() {
        val photo = File(context.cacheDir, "kept.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val first = Prefs.profiles(context).first()
        Prefs.setProfilePhoto(context, first.id, Uri.fromFile(photo).toString())
        val exported = ConfigIO.export(context)

        Prefs.store(context).edit().clear().commit()
        val result = ConfigIO.import(context, exported)

        assertTrue(result.message, result.ok)
        val imported = Prefs.profiles(context).first { it.id == first.id }
        assertEquals(Uri.fromFile(photo).toString(), imported.photoUri)
        assertFalse("an import never claims the stored backdrop", imported.photoOwned)
    }

    @Test
    fun `import skips a photo pointer that no longer resolves`() {
        val first = Prefs.profiles(context).first()
        Prefs.setProfilePhoto(context, first.id, "content://photos/gone.png")
        val exported = ConfigIO.export(context)

        Prefs.store(context).edit().clear().commit()
        val result = ConfigIO.import(context, exported)

        assertTrue("the import must still succeed", result.ok)
        assertEquals(1, Prefs.profiles(context).size)
        assertNull("an unreadable pointer is dropped", Prefs.profiles(context).first().photoUri)
    }
}
