package com.pirasalbe.locationlivewallpaper.render

import com.pirasalbe.locationlivewallpaper.data.OverlayPosition
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Anchor placement, offsets and clamping of the overlay boxes. */
@RunWith(RobolectricTestRunner::class)
class OverlayGeometryTest {
    private val width = 1080
    private val height = 2400
    private val boxWidth = 300f
    private val boxHeight = 100f
    private val margin = 12f

    private fun place(
        position: OverlayPosition,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
    ) = Overlay.anchored(width, height, boxWidth, boxHeight, position, margin, offsetX, offsetY)

    @Test
    fun `bottom center sits above the bottom margin`() {
        val rect = place(OverlayPosition.BOTTOM_CENTER)
        assertEquals(width / 2f - boxWidth / 2, rect.left, 0.01f)
        assertEquals(height - boxHeight - margin, rect.top, 0.01f)
    }

    @Test
    fun `top start uses the margin`() {
        val rect = place(OverlayPosition.TOP_START)
        assertEquals(margin, rect.left, 0.01f)
        assertEquals(margin, rect.top, 0.01f)
    }

    @Test
    fun `offsets are applied`() {
        val rect = place(OverlayPosition.TOP_END, offsetX = -30f, offsetY = 40f)
        assertEquals(width - boxWidth - margin - 30f, rect.left, 0.01f)
        assertEquals(margin + 40f, rect.top, 0.01f)
    }

    @Test
    fun `the box is clamped inside the screen`() {
        val near = place(OverlayPosition.TOP_START, offsetX = -500f, offsetY = -500f)
        assertEquals(margin, near.left, 0.01f)
        assertEquals(margin, near.top, 0.01f)

        val far = place(OverlayPosition.BOTTOM_END, offsetX = 500f, offsetY = 500f)
        assertEquals(width - boxWidth - margin, far.left, 0.01f)
        assertEquals(height - boxHeight - margin, far.top, 0.01f)
    }
}
