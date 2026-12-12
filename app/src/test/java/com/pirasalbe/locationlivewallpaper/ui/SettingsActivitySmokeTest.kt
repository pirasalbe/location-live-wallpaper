package com.pirasalbe.locationlivewallpaper.ui

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.pirasalbe.locationlivewallpaper.testing.IntegrationTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The activity must keep launching and navigating while its pages are split up. */
@Category(IntegrationTest::class)
@RunWith(RobolectricTestRunner::class)
class SettingsActivitySmokeTest {
    private fun descendants(group: ViewGroup): Sequence<View> =
        sequence {
            for (i in 0 until group.childCount) {
                val child = group.getChildAt(i)
                yield(child)
                if (child is ViewGroup) yieldAll(descendants(child))
            }
        }

    @Test
    fun `launches and switches between the three destinations`() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val activity = controller.get()
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        val nav = descendants(content).filterIsInstance<BottomNavigationView>().first()
        assertEquals(3, nav.menu.size())

        // Profiles, Settings, Info in this order.
        nav.selectedItemId = nav.menu.getItem(1).itemId
        shadowOf(Looper.getMainLooper()).idle()
        nav.selectedItemId = nav.menu.getItem(2).itemId
        shadowOf(Looper.getMainLooper()).idle()
        nav.selectedItemId = nav.menu.getItem(0).itemId
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(activity.isFinishing)
        controller.pause().stop().destroy()
    }
}
