package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Importing a real image file into app storage (native graphics for real codecs). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BackgroundTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Background.clear(context)
    }

    @Test
    fun `a picked photo is stored and can be cleared`() {
        val bitmap = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.RED)
        val photo = File(context.cacheDir, "photo.png")
        FileOutputStream(photo).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

        assertTrue(Background.import(context, Uri.fromFile(photo)))
        assertTrue(Background.has(context))

        Background.clear(context)
        assertFalse(Background.has(context))
    }

    @Test
    fun `decode reads a photo without storing it`() {
        val bitmap = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.RED)
        val photo = File(context.cacheDir, "decode-photo.png")
        FileOutputStream(photo).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val decodedBitmap = Background.decode(context, Uri.fromFile(photo))

        assertNotNull(decodedBitmap)
        assertEquals(40, decodedBitmap?.width)
        assertEquals(20, decodedBitmap?.height)
        assertFalse(Background.has(context))
        decodedBitmap?.recycle()
    }

    @Test
    fun `a file that is not an image is rejected`() {
        val file = File(context.cacheDir, "note.txt").apply { writeText("hello") }
        assertFalse(Background.import(context, Uri.fromFile(file)))
        assertFalse(Background.has(context))
    }
}
