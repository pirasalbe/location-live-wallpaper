package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.lang.reflect.Modifier

/**
 * The descriptor table is the only mapping between [Settings], prefs and JSON: every field must
 * round-trip through both, and every [Settings] field must have exactly one descriptor.
 */
@RunWith(RobolectricTestRunner::class)
class SettingsFieldsTest {
    private lateinit var context: Context
    private val seed = SettingsFields.seed()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Prefs.store(context).edit().clear().commit()
    }

    private fun jsonValue(
        s: Settings,
        field: Setting<*>,
    ): Any? {
        val json = JSONObject()
        field.putJson(json, s)
        return json.get(field.json)
    }

    private fun assertValue(
        message: String,
        expected: Any?,
        actual: Any?,
    ) {
        // Floats become doubles in JSON; compare them with a tolerance.
        if (expected is Double && actual is Double) {
            assertEquals(message, expected, actual, 0.001)
        } else {
            assertEquals(message, expected, actual)
        }
    }

    @Test
    fun `every Settings field has exactly one descriptor`() {
        val fields =
            Settings::class.java.declaredFields.count {
                !it.isSynthetic && !Modifier.isStatic(it.modifiers)
            }
        assertEquals("Settings fields without a descriptor?", fields, SettingsFields.ALL.size)
        assertEquals(
            "duplicate pref key in a scope",
            SettingsFields.ALL.size,
            SettingsFields.ALL.map { it.key to it.scope }.distinct().size,
        )
        assertEquals(
            "duplicate JSON name",
            SettingsFields.ALL.size,
            SettingsFields.ALL.map { it.json }.distinct().size,
        )
    }

    @Test
    fun `every descriptor round trips through json and prefs`() {
        for (field in SettingsFields.ALL) {
            val changed = field.alternateJson()

            val fromJson = field.readJson(JSONObject().put(field.json, changed), seed)
            assertValue("JSON read of ${field.json}", changed, jsonValue(fromJson, field))

            val editor = Prefs.store(context).edit()
            field.writeFrom(fromJson, editor, "t_")
            editor.commit()
            val fromPrefs = field.readInto(seed, Prefs.store(context), "t_")
            assertValue("prefs round trip of ${field.key}", changed, jsonValue(fromPrefs, field))
        }
    }

    @Test
    fun `global fields are exactly the shared settings`() {
        assertEquals(
            setOf("cartoKey", "maptilerKey", "openWeatherKey", "googleWeatherKey", "refreshWithoutWallpaper"),
            SettingsFields.GLOBAL.map { it.key }.toSet(),
        )
        assertEquals(SettingsFields.ALL.size, SettingsFields.GLOBAL.size + SettingsFields.PROFILE.size)
    }

    @Test
    fun `missing or invalid json keeps the current setting`() {
        val current = seed.copy(style = MapStyle.TOPO, weatherRefreshMin = 30)
        val parsed = JSONObject().put("style", "NOPE").put("weatherRefreshMin", "oops")
        var settings = current
        SettingsFields.ALL.forEach { settings = it.readJson(parsed, settings) }
        assertEquals(current, settings)
    }

    @Test
    fun `out of range values are clamped from json and prefs`() {
        val refresh = SettingsFields.ALL.first { it.json == "refreshMin" }
        val fromJson = refresh.readJson(JSONObject().put("refreshMin", 99_999), seed)
        assertEquals(Prefs.REFRESH_MAX, jsonValue(fromJson, refresh))

        Prefs.store(context).edit().putInt("t_refresh", 99_999).commit()
        val fromPrefs = refresh.readInto(seed, Prefs.store(context), "t_")
        assertEquals(Prefs.REFRESH_MAX, jsonValue(fromPrefs, refresh))
    }
}
