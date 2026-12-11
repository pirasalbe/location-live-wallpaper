package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** Profile activation keeps the single stored backdrop consistent with the active profile. */
@RunWith(RobolectricTestRunner::class)
class ProfilesTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Prefs.store(context).edit().clear().commit()
        File(context.filesDir, "background.jpg").delete()
    }

    @Test
    fun `activating an unknown profile does nothing`() {
        assertFalse(Profiles.activate(context, "nope"))
        assertTrue(Prefs.activeProfileId(context) == Prefs.DEFAULT_PROFILE_ID)
    }

    @Test
    fun `activating a profile without a photo clears a backdrop it does not own`() {
        File(context.filesDir, "background.jpg").writeBytes(byteArrayOf(1, 2, 3))
        val profile = Prefs.profiles(context).first()
        Prefs.updateProfile(context, profile.copy(photoOwned = false))

        assertTrue(Profiles.activate(context, profile.id))

        assertFalse(File(context.filesDir, "background.jpg").exists())
    }

    @Test
    fun `activating a profile keeps a backdrop it owns`() {
        File(context.filesDir, "background.jpg").writeBytes(byteArrayOf(1, 2, 3))
        val profile = Prefs.profiles(context).first()
        Prefs.ownPhoto(context, profile.id)

        assertTrue(Profiles.activate(context, profile.id))

        assertTrue(File(context.filesDir, "background.jpg").exists())
    }

    @Test
    fun `activating a profile with an unreadable pointer keeps the backdrop`() {
        File(context.filesDir, "background.jpg").writeBytes(byteArrayOf(1, 2, 3))
        val profile = Prefs.profiles(context).first()
        Prefs.setProfilePhoto(context, profile.id, "content://does/not/exist", owned = true)

        assertTrue(Profiles.activate(context, profile.id))

        assertTrue(File(context.filesDir, "background.jpg").exists())
    }
}
