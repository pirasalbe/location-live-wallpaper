package com.pirasalbe.locationlivewallpaper.data

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class LocTest {
    private val context: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun `sample fixes are recognised`() {
        assertTrue(Loc.looksLikeSample(Fix(48.8566, 2.3522, "Paris", 0)))
        assertFalse(Loc.looksLikeSample(Fix(1.0, 2.0, "Elsewhere", 0)))
    }

    @Test
    fun `the location permission is reported`() {
        assertFalse(Loc.hasPerm(context))
        shadowOf(context).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        assertTrue(Loc.hasPerm(context))
    }

    @Test
    fun `there is no stored fix initially`() {
        assertNull(Loc.stored(context))
    }
}
