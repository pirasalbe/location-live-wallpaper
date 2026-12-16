package com.pirasalbe.locationlivewallpaper.ui.preview

import android.content.Context
import android.widget.ImageView
import androidx.test.core.app.ApplicationProvider
import com.pirasalbe.locationlivewallpaper.data.Prefs
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WallpaperPreviewTest {
    @Test
    fun `a render scheduled after destroy is dropped`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preview = WallpaperPreview(ImageView(context))
        preview.destroy()

        // The executor is already shut down: without the guard this throws
        // RejectedExecutionException (seen in the exported device log).
        preview.render(fullscreen = false, settings = Prefs.load(context))
    }
}
