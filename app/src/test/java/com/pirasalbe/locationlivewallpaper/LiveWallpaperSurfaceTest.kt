package com.pirasalbe.locationlivewallpaper

import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.pirasalbe.locationlivewallpaper.data.Net
import com.pirasalbe.locationlivewallpaper.data.Prefs
import com.pirasalbe.locationlivewallpaper.data.RefreshSurface
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers

/** The wallpaper surface answers settings changes for the active profile only. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveWallpaperSurfaceTest {
    private lateinit var context: Context
    private val realDownload = Net.download

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Net.download = { _, _ -> false }
    }

    @After
    fun tearDown() {
        Net.download = realDownload
    }

    @Test
    fun `a settings change for the active profile redraws the wallpaper`() {
        val surface = createEngine() as RefreshSurface
        val activeProfileId = Prefs.activeProfileId(context)

        surface.onProfileSettingsChanged(context, activeProfileId)

        assertNotNull(awaitFrame(surface))
    }

    @Test
    fun `a settings change for everything redraws the wallpaper`() {
        val surface = createEngine() as RefreshSurface

        surface.onProfileSettingsChanged(context, null)

        assertNotNull(awaitFrame(surface))
    }

    @Test
    fun `a settings change for another profile does not redraw the wallpaper`() {
        val surface = createEngine() as RefreshSurface
        val otherProfile = Prefs.createProfile(context, "Other")

        surface.onProfileSettingsChanged(context, otherProfile.id)

        assertNull(awaitFrame(surface, timeoutMillis = 600L))
    }

    private fun createEngine(): Any {
        val service = Robolectric.buildService(LiveWallpaperService::class.java).create().get()
        val engine = service.onCreateEngine()
        ReflectionHelpers.setField(engine, "width", 200)
        ReflectionHelpers.setField(engine, "height", 200)
        return engine
    }

    private fun awaitFrame(
        surface: RefreshSurface,
        timeoutMillis: Long = 5_000L,
    ): Bitmap? {
        val deadlineMillis = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadlineMillis) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val frameBitmap = ReflectionHelpers.getField<Any>(surface, "frame") as Bitmap?
            if (frameBitmap != null) return frameBitmap
            Thread.sleep(50L)
        }
        return ReflectionHelpers.getField<Any>(surface, "frame") as Bitmap?
    }
}
