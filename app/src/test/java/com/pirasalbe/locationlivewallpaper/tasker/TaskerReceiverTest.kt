package com.pirasalbe.locationlivewallpaper.tasker

import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.pirasalbe.locationlivewallpaper.data.MapStyle
import com.pirasalbe.locationlivewallpaper.data.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The manual intent API keeps working while TaskerReceiver is refactored. */
@RunWith(RobolectricTestRunner::class)
class TaskerReceiverTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Prefs.store(context).edit().clear().commit()
    }

    /** The receiver applies the intent on a background thread; wait for it, bounded. */
    private fun await(
        timeoutMs: Long = 5_000,
        condition: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) fail("timed out waiting for the intent to apply")
            Thread.sleep(20)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun `style and earth extras are applied to the active profile`() {
        context.sendBroadcast(
            Intent(TaskerReceiver.ACTION_SET)
                .setPackage(context.packageName)
                .putExtra("style", "DARK")
                .putExtra("earth", true)
                .putExtra("zoom", 2.5f),
        )
        shadowOf(Looper.getMainLooper()).idle()

        await { Prefs.load(context).style == MapStyle.DARK }
        val settings = Prefs.load(context)
        assertTrue(settings.earth)
        assertEquals(2.5f, settings.zoom, 0.001f)
    }

    @Test
    fun `other actions are ignored`() {
        context.sendBroadcast(Intent("some.other.action").setPackage(context.packageName))
        shadowOf(Looper.getMainLooper()).idle()
        // No crash, and the default style is untouched.
        assertEquals(MapStyle.VOYAGER, Prefs.load(context).style)
    }
}
