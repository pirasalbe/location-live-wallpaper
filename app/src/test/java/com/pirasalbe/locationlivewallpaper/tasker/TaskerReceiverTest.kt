package com.pirasalbe.locationlivewallpaper.tasker

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.pirasalbe.locationlivewallpaper.data.MapStyle
import com.pirasalbe.locationlivewallpaper.data.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** The manual intent API: a settings JSON plus the photo flags. */
@RunWith(RobolectricTestRunner::class)
class TaskerReceiverTest {
    private lateinit var context: Context
    private val receiver = TaskerReceiver()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Prefs.store(context).edit().clear().commit()
        File(context.filesDir, "background.jpg").delete()
    }

    private fun apply(intent: Intent) = receiver.apply(context, intent)

    private fun intent() = Intent(TaskerReceiver.ACTION_SET)

    @Test
    fun `settings json is applied to the active profile`() {
        apply(intent().putExtra("settings", """{"style":"DARK","earth":true,"zoom":2.5}"""))
        val settings = Prefs.load(context)
        assertEquals(MapStyle.DARK, settings.style)
        assertTrue(settings.earth)
        assertEquals(2.5f, settings.zoom, 0.001f)
    }

    @Test
    fun `api keys cannot be set through the intent`() {
        Prefs.saveGlobals(context, Prefs.load(context).copy(cartoKey = "original"))
        apply(intent().putExtra("settings", """{"cartoKey":"hacked","zoom":2.0}"""))
        assertEquals("original", Prefs.load(context).cartoKey)
        assertEquals(2f, Prefs.load(context).zoom, 0.001f)
    }

    @Test
    fun `invalid settings json is ignored`() {
        val before = Prefs.load(context)
        apply(intent().putExtra("settings", "{not json"))
        assertEquals(before, Prefs.load(context))
    }

    @Test
    fun `clear photo removes the backdrop`() {
        File(context.filesDir, "background.jpg").writeBytes(byteArrayOf(1, 2, 3))
        apply(intent().putExtra("clear_photo", "true"))
        assertFalse(File(context.filesDir, "background.jpg").exists())
    }

    @Test
    fun `other actions are ignored`() {
        receiver.onReceive(context, Intent("some.other.action"))
        // No crash, and the default style is untouched.
        assertEquals(MapStyle.VOYAGER, Prefs.load(context).style)
    }

    @Test
    fun `an unreadable photo is logged and the settings still apply`() {
        apply(intent().putExtra("settings", """{"zoom":2.0}""").putExtra("photo", "content://does/not/exist"))
        assertEquals(2f, Prefs.load(context).zoom, 0.001f)
    }

    @Test
    fun `clear photo accepts a boolean extra`() {
        File(context.filesDir, "background.jpg").writeBytes(byteArrayOf(1, 2, 3))
        apply(intent().putExtra("clear_photo", true))
        assertFalse(File(context.filesDir, "background.jpg").exists())
    }
}
