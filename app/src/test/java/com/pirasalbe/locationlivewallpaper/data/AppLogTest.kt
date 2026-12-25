package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** Debug logging is opt-in; warnings and errors are always recorded. */
@RunWith(RobolectricTestRunner::class)
class AppLogTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "logs.txt").delete()
        AppLog.setDebugEnabled(false)
    }

    @After
    fun tearDown() {
        AppLog.setDebugEnabled(false)
    }

    @Test
    fun `debug entries are skipped when disabled but warnings are kept`() {
        AppLog.d("Test", "debug-message")
        AppLog.w("Test", "warning-message")

        val report = AppLog.export(context)

        assertFalse(report.contains("debug-message"))
        assertTrue(report.contains("warning-message"))
    }

    @Test
    fun `debug entries are kept when enabled`() {
        AppLog.setDebugEnabled(true)
        AppLog.d("Test", "debug-message")
        assertTrue(AppLog.export(context).contains("debug-message"))
    }

    @Test
    fun `export header names the app version code, Android build and device ABI`() {
        @Suppress("DEPRECATION")
        val versionCode =
            context.packageManager.getPackageInfo(context.packageName, 0).versionCode

        val report = AppLog.export(context)

        assertTrue(report.contains("App: "))
        assertTrue(report.contains("($versionCode, ${context.packageName})"))
        assertTrue(
            report.contains(
                "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}, " +
                    "build ${Build.VERSION.INCREMENTAL})",
            ),
        )
        assertTrue(
            report.contains(
                "Device: ${Build.MANUFACTURER} ${Build.MODEL}, " +
                    "ABI ${Build.SUPPORTED_ABIS.firstOrNull() ?: "?"}",
            ),
        )
    }
}
