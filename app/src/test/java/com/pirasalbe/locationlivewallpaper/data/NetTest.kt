package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** The disk cache of [Net], tested through the injected downloader. */
@RunWith(RobolectricTestRunner::class)
class NetTest {
    private lateinit var context: Context
    private val realDownload = Net.download

    private var downloads = 0
    private var success = true

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.cacheDir, "net").deleteRecursively()
        downloads = 0
        success = true
        Net.download = { _, target ->
            downloads++
            if (success) target.writeText("payload-$downloads")
            success
        }
    }

    @After
    fun tearDown() {
        Net.download = realDownload
    }

    @Test
    fun `a fresh cache entry is served without downloading`() {
        val first = Net.get(context, "https://example.test/a", 60_000L)!!
        val second = Net.get(context, "https://example.test/a", 60_000L)!!
        assertEquals(1, downloads)
        assertEquals(first.path, second.path)
    }

    @Test
    fun `an expired entry is downloaded again`() {
        val file = Net.get(context, "https://example.test/b", 60_000L)!!
        file.setLastModified(System.currentTimeMillis() - 120_000L)
        val refreshed = Net.get(context, "https://example.test/b", 60_000L)!!
        assertEquals(2, downloads)
        assertEquals("payload-2", refreshed.readText())
    }

    @Test
    fun `a failed download keeps the stale entry`() {
        val file = Net.get(context, "https://example.test/c", 60_000L)!!
        file.setLastModified(System.currentTimeMillis() - 120_000L)
        success = false
        val served = Net.get(context, "https://example.test/c", 60_000L)
        assertEquals(file.path, served?.path)
        assertEquals("payload-1", served?.readText())
    }

    @Test
    fun `a failed download without cache returns null`() {
        success = false
        assertNull(Net.get(context, "https://example.test/d", 60_000L))
    }
}
