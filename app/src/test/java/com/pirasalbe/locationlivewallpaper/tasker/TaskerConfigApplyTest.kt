package com.pirasalbe.locationlivewallpaper.tasker

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.pirasalbe.locationlivewallpaper.data.Prefs
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the Tasker plug-in action does when it fires. */
@RunWith(RobolectricTestRunner::class)
class TaskerConfigApplyTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Prefs.store(context).edit().clear().commit()
    }

    @Test
    fun `applying a config activates the selected profile`() {
        val second = Prefs.createProfile(context, "Second")
        TaskerConfig(profileId = second.id, profileName = second.name).apply(context)
        assertEquals(second.id, Prefs.activeProfileId(context))
    }

    @Test
    fun `an unknown profile leaves the active one unchanged`() {
        val active = Prefs.activeProfileId(context)
        TaskerConfig(profileId = "does-not-exist", profileName = "Nope").apply(context)
        assertEquals(active, Prefs.activeProfileId(context))
    }
}
