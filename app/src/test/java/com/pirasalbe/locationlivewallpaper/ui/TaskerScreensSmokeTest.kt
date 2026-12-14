package com.pirasalbe.locationlivewallpaper.ui

import android.view.View
import android.view.ViewGroup
import com.google.android.material.button.MaterialButton
import com.pirasalbe.locationlivewallpaper.data.Net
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

/** The Tasker configuration screens must build and return their result bundle. */
@RunWith(RobolectricTestRunner::class)
class TaskerScreensSmokeTest {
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
}
