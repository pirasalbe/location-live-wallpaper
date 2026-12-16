package com.pirasalbe.locationlivewallpaper.ui

import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.pirasalbe.locationlivewallpaper.data.Net
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.tasker.TaskerPlugin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File

/** The Tasker configuration screens must build and return their result bundle. */
@RunWith(RobolectricTestRunner::class)
class TaskerScreensSmokeTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val realDownload = Net.download

    @Before
    fun setUp() {
        // The preview renders after a debounce; keep it off the network.
        Net.download = { _, target ->
            target.writeText("not an image")
            true
        }
    }

    @After
    fun tearDown() {
        Net.download = realDownload
    }

    private fun ViewGroup.descendants(): Sequence<View> =
        sequence {
            for (index in 0 until childCount) {
                val child = getChildAt(index)
                yield(child)
                if (child is ViewGroup) yieldAll(child.descendants())
            }
        }

    @Test
    fun `the edit screen saves a Tasker config`() {
        val controller = Robolectric.buildActivity(TaskerEditActivity::class.java).setup()
        val activity = controller.get()
        val content = activity.findViewById<ViewGroup>(android.R.id.content)

        val save = content.descendants().filterIsInstance<MaterialButton>().first { it.text == "Save" }
        save.performClick()

        assertTrue(activity.isFinishing)
        val shadow = shadowOf(activity)
        assertEquals(android.app.Activity.RESULT_OK, shadow.resultCode)
        val bundle = shadow.resultIntent?.getBundleExtra(TaskerPlugin.EXTRA_BUNDLE)
        assertNotNull(bundle?.getString(TaskerPlugin.EXTRA_CONFIG))
        controller.pause().stop().destroy()
    }

    @Test
    fun `the refresh screen builds and saves`() {
        val controller = Robolectric.buildActivity(TaskerRefreshActivity::class.java).setup()
        val activity = controller.get()
        val content = activity.findViewById<ViewGroup>(android.R.id.content)

        val save = content.descendants().filterIsInstance<MaterialButton>().first { it.text == "Save" }
        save.performClick()

        assertTrue(activity.isFinishing)
        assertEquals(android.app.Activity.RESULT_OK, shadowOf(activity).resultCode)
        controller.pause().stop().destroy()
    }

    @Test
    fun `the Tasker preview shows the chosen profile photo without activating it`() {
        val active = Prefs.activeProfileId(context)
        val second = Prefs.createProfile(context, "Second")
        val photo =
            File(context.cacheDir, "tasker-photo.png").apply {
                writeBytes(
                    android.util.Base64.decode(
                        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==",
                        android.util.Base64.DEFAULT,
                    ),
                )
            }
        Prefs.setProfilePhoto(context, second.id, android.net.Uri.fromFile(photo).toString())
        val controller = Robolectric.buildActivity(TaskerEditActivity::class.java).setup()
        val activity = controller.get()
        val field =
            activity.findViewById<ViewGroup>(android.R.id.content)
                .descendants()
                .filterIsInstance<MaterialAutoCompleteTextView>()
                .first { it.text.toString() == "Default" }

        field.onItemClickListener!!.onItemClick(null, field, 1, 1)
        shadowOf(Looper.getMainLooper()).idle()

        assertNotNull("the preview must use the chosen profile's photo", activity.previewBackdrop)
        assertEquals(active, Prefs.activeProfileId(context))
        controller.pause().stop().destroy()
    }

    @Test
    fun `choosing a profile in the Tasker screen does not activate it`() {
        val active = Prefs.activeProfileId(context)
        Prefs.createProfile(context, "Second")
        val controller = Robolectric.buildActivity(TaskerEditActivity::class.java).setup()
        val activity = controller.get()
        val field =
            activity.findViewById<ViewGroup>(android.R.id.content)
                .descendants()
                .filterIsInstance<MaterialAutoCompleteTextView>()
                .first { it.text.toString() == "Default" }

        field.onItemClickListener!!.onItemClick(null, field, 1, 1)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(active, Prefs.activeProfileId(context))
        controller.pause().stop().destroy()
    }
}
