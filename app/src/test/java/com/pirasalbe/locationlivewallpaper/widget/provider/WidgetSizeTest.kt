package com.pirasalbe.locationlivewallpaper.widget.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure size rules for a widget, from the min/max sizes in its AppWidgetOptions.
 *
 * The bitmap is rendered at the maximum size (clamped to the renderer's 640 dp
 * cap, aspect preserved), while content is decided by the minimum size: a widget
 * that can shrink to a small size must not draw a details box that would only
 * become illegible when scaled down.
 */
class WidgetSizeTest {
    @Test
    fun `render size uses the maximum option sizes`() {
        val size =
            WidgetSize.fromOptions(
                minimumWidthDp = 180,
                maximumWidthDp = 360,
                minimumHeightDp = 110,
                maximumHeightDp = 220,
            )

        assertEquals(360, size.renderWidthDp)
        assertEquals(220, size.renderHeightDp)
    }

    @Test
    fun `landscape options render wider than tall`() {
        val size =
            WidgetSize.fromOptions(
                minimumWidthDp = 180,
                maximumWidthDp = 360,
                minimumHeightDp = 90,
                maximumHeightDp = 180,
            )

        assertEquals(360, size.renderWidthDp)
        assertEquals(180, size.renderHeightDp)
    }

    @Test
    fun `content is decided by the minimum size, not the render size`() {
        val size =
            WidgetSize.fromOptions(
                minimumWidthDp = 180,
                maximumWidthDp = 360,
                minimumHeightDp = 90,
                maximumHeightDp = 360,
            )

        assertFalse(size.showsDetails)
    }

    @Test
    fun `details are shown from size class two upwards`() {
        val atThreshold =
            WidgetSize.fromOptions(
                minimumWidthDp = 110,
                maximumWidthDp = 110,
                minimumHeightDp = 110,
                maximumHeightDp = 110,
            )
        val belowThreshold =
            WidgetSize.fromOptions(
                minimumWidthDp = 109,
                maximumWidthDp = 109,
                minimumHeightDp = 109,
                maximumHeightDp = 109,
            )

        assertEquals(2, atThreshold.sizeClass)
        assertTrue(atThreshold.showsDetails)
        assertEquals(1, belowThreshold.sizeClass)
        assertFalse(belowThreshold.showsDetails)
    }

    @Test
    fun `render size is clamped to 640 dp with the aspect preserved`() {
        val size =
            WidgetSize.fromOptions(
                minimumWidthDp = 450,
                maximumWidthDp = 900,
                minimumHeightDp = 300,
                maximumHeightDp = 300,
            )

        assertEquals(640, size.renderWidthDp)
        assertEquals(213, size.renderHeightDp)
    }

    @Test
    fun `missing option sizes fall back instead of throwing`() {
        val size =
            WidgetSize.fromOptions(
                minimumWidthDp = 0,
                maximumWidthDp = 0,
                minimumHeightDp = 0,
                maximumHeightDp = 0,
            )

        assertEquals(1, size.renderWidthDp)
        assertEquals(1, size.renderHeightDp)
        assertFalse(size.showsDetails)
    }
}
