package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File

/**
 * Locks the storage contract: global settings live once in the root namespace, profile
 * settings are prefixed, and profiles never share values.
 */
@RunWith(RobolectricTestRunner::class)
class PrefsTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Prefs.store(context).edit().clear().commit()
        File(context.filesDir, "background.jpg").delete()
    }

    /** Keys added since [before], ignoring the global settings stamp every save bumps. */
    private fun newKeys(before: Set<String>): Set<String> = Prefs.store(context).all.keys - before - "settingsStamp"

    @Test
    fun `saving a profile writes only its prefixed keys`() {
        Prefs.profiles(context) // migrate first, so the profile list is not part of the diff
        val before = Prefs.store(context).all.keys
        Prefs.saveFor(context, "abc", Prefs.load(context).copy(zoom = 2.4f))
        val added = newKeys(before)
        assertTrue(added.isNotEmpty())
        assertTrue("unexpected keys: $added", added.all { it.startsWith("p_abc_") })
    }

    @Test
    fun `saving globals writes only global keys`() {
        Prefs.profiles(context)
        val before = Prefs.store(context).all.keys
        Prefs.saveGlobals(context, Prefs.load(context).copy(cartoKey = "k", refreshWithoutWallpaper = true))
        assertEquals(
            setOf("cartoKey", "maptilerKey", "openWeatherKey", "googleWeatherKey", "refreshWithoutWallpaper"),
            newKeys(before),
        )
    }

    @Test
    fun `profile values never override globals`() {
        Prefs.saveGlobals(context, Prefs.load(context).copy(cartoKey = "global"))
        Prefs.saveFor(context, "abc", Prefs.load(context).copy(cartoKey = "profile", zoom = 2.2f))
        // The key value is read from the root namespace, the rest from the profile.
        assertEquals("global", Prefs.loadFor(context, "abc").cartoKey)
        assertEquals(2.2f, Prefs.loadFor(context, "abc").zoom, 0.001f)
    }

    @Test
    fun `switching profile bumps the settings stamp`() {
        val first = Prefs.profiles(context).first().id
        val before = Prefs.stamp(context)
        Prefs.setActiveProfile(context, first)
        assertTrue(Prefs.stamp(context) > before)
    }

    @Test
    fun `deleting a profile removes its keys but keeps globals`() {
        Prefs.saveGlobals(context, Prefs.load(context).copy(cartoKey = "keep"))
        val second = Prefs.createProfile(context, "Second")
        Prefs.saveFor(context, second.id, Prefs.loadFor(context, second.id).copy(zoom = 2.5f))
        assertTrue(Prefs.store(context).all.keys.any { it.startsWith("p_${second.id}_") })
        assertTrue(Prefs.deleteProfile(context, second.id))
        assertFalse(Prefs.store(context).all.keys.any { it.startsWith("p_${second.id}_") })
        assertEquals("keep", Prefs.store(context).getString("cartoKey", null))
    }

    @Test
    fun `duplicated profiles do not share settings`() {
        val first = Prefs.profiles(context).first()
        Prefs.saveFor(context, first.id, Prefs.loadFor(context, first.id).copy(zoom = 1.8f))
        val copy = Prefs.duplicateProfile(context, first.id)!!
        assertEquals(1.8f, Prefs.loadFor(context, copy.id).zoom, 0.001f)
        Prefs.saveFor(context, copy.id, Prefs.loadFor(context, copy.id).copy(zoom = 2.9f))
        assertEquals(1.8f, Prefs.loadFor(context, first.id).zoom, 0.001f)
        assertEquals(2.9f, Prefs.loadFor(context, copy.id).zoom, 0.001f)
    }

    @Test
    fun `next refresh follows the interval and the Battery Saver cap`() {
        val now = 1_700_000_000_000L
        assertEquals(0L, Prefs.nextRefreshAt(context))
        Prefs.setLastRefreshAt(context, now)
        assertEquals(now + 60 * 60_000L, Prefs.nextRefreshAt(context))

        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        shadowOf(power).setIsPowerSaveMode(true)
        assertEquals(now + Prefs.BATTERY_SAVER_REFRESH_MIN * 60_000L, Prefs.nextRefreshAt(context))

        // A profile that already refreshes less often keeps its longer interval.
        Prefs.save(context, Prefs.load(context).copy(refreshMin = 360))
        assertEquals(now + 360 * 60_000L, Prefs.nextRefreshAt(context))
    }

    @Test
    fun `legacy install without a profile list migrates the stored photo`() {
        File(context.filesDir, "background.jpg").writeBytes(byteArrayOf(1, 2, 3))
        val profile = Prefs.profiles(context).single()
        assertEquals(Prefs.DEFAULT_PROFILE_ID, profile.id)
        assertTrue(profile.photoOwned)
        assertEquals(Prefs.DEFAULT_PROFILE_ID, Prefs.activeProfileId(context))
    }

    @Test
    fun `only one profile owns the stored backdrop`() {
        val first = Prefs.profiles(context).first()
        val second = Prefs.createProfile(context, "Second")
        Prefs.ownPhoto(context, first.id)
        Prefs.ownPhoto(context, second.id)
        assertFalse(Prefs.profiles(context).first { it.id == first.id }.photoOwned)
        assertTrue(Prefs.profiles(context).first { it.id == second.id }.photoOwned)
    }

    @Test
    fun `profile names stay unique`() {
        val first = Prefs.profiles(context).first()
        assertEquals("Default 2", Prefs.createProfile(context, first.name).name)
    }

    @Test
    fun `a corrupt profile list is rebuilt`() {
        Prefs.store(context).edit().putString("profiles", "not json").commit()
        val profiles = Prefs.profiles(context)
        assertEquals(1, profiles.size)
        assertEquals(Prefs.DEFAULT_PROFILE_ID, profiles.first().id)
    }

    @Test
    fun `a new profile starts from default values`() {
        val first = Prefs.profiles(context).first()
        Prefs.saveFor(context, first.id, Prefs.loadFor(context, first.id).copy(earth = true, zoom = 2.4f))

        val second = Prefs.createProfile(context, "Second")

        assertEquals(SettingsFields.seed(), Prefs.loadFor(context, second.id))
    }

    @Test
    fun `deleting a profile keeps a photo shared with another one`() {
        val shared = Uri.parse("content://photos/shared.png")
        context.contentResolver.takePersistableUriPermission(shared, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val first = Prefs.profiles(context).first()
        val second = Prefs.createProfile(context, "Second")
        Prefs.setProfilePhoto(context, first.id, shared.toString())
        Prefs.setProfilePhoto(context, second.id, shared.toString())

        assertTrue(Prefs.deleteProfile(context, second.id))

        assertEquals(shared.toString(), Prefs.profiles(context).first { it.id == first.id }.photoUri)
        assertTrue(
            "the shared photo must stay readable",
            context.contentResolver.persistedUriPermissions.any { it.uri == shared },
        )
    }

    @Test
    fun `deleting the last profile that references a photo releases it`() {
        val only = Uri.parse("content://photos/only.png")
        context.contentResolver.takePersistableUriPermission(only, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val second = Prefs.createProfile(context, "Second")
        Prefs.setProfilePhoto(context, second.id, only.toString())

        assertTrue(Prefs.deleteProfile(context, second.id))

        assertTrue(
            "the last reference is gone",
            context.contentResolver.persistedUriPermissions.none { it.uri == only },
        )
    }

    @Test
    fun `deleting the active profile activates another one`() {
        val second = Prefs.createProfile(context, "Second")
        Prefs.setActiveProfile(context, second.id)
        assertTrue(Prefs.deleteProfile(context, second.id))
        assertTrue(Prefs.activeProfileId(context) != second.id)
    }

    @Test
    fun `renaming keeps the profile's settings`() {
        val first = Prefs.profiles(context).first()
        Prefs.saveFor(context, first.id, Prefs.loadFor(context, first.id).copy(zoom = 2.7f))

        Prefs.renameProfile(context, first.id, "New name")

        val renamed = Prefs.profiles(context).first { it.name == "New name" }
        assertEquals(first.id, renamed.id)
        assertEquals(2.7f, Prefs.loadFor(context, renamed.id).zoom, 0.001f)
    }

    @Test
    fun `the last profile cannot be deleted`() {
        val only = Prefs.profiles(context).single()
        assertFalse(Prefs.deleteProfile(context, only.id))
        assertEquals(1, Prefs.profiles(context).size)
    }
}
