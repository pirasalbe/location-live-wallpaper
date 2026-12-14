package com.pirasalbe.locationlivewallpaper.ui.widgets

import android.content.Context
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import com.pirasalbe.locationlivewallpaper.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SliderRowTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        // Material widgets need the app theme, which the bare application context lacks.
        context = ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.Theme_App)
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
    fun `an optional row reports null while its switch is off`() {
        val row = SliderRow(context, "Label", 0f, 10f, 1f, null, "u", optional = true)
        assertNull(row.value())

        row.descendants().filterIsInstance<MaterialSwitch>().first().performClick()

        assertEquals(0f, row.value()!!, 0.001f)
    }

    @Test
    fun `a compact row has no input field`() {
        val row = SliderRow(context, "Label", 0f, 10f, 1f, 5f, "u", showInput = false)
        assertTrue(row.descendants().filterIsInstance<TextInputEditText>().none())
    }
}
