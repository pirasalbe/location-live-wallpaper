package com.pirasalbe.locationlivewallpaper.widget.provider

import com.pirasalbe.locationlivewallpaper.render.Render

/**
 * Size of one widget placement: the bitmap size to render at, and the content
 * class decided by the minimum size (see [WidgetSize.fromOptions]).
 */
data class WidgetSize(
    val renderWidthDp: Int,
    val renderHeightDp: Int,
    val sizeClass: Int,
) {
    /** Mirrors the overlay's AUTO rule: the details box needs at least size class 2. */
    val showsDetails: Boolean get() = sizeClass >= DETAILS_MINIMUM_SIZE_CLASS

    companion object {
        /** Longest rendered side, matching the cap inside Render.draw. */
        private const val MAX_RENDER_DP = 640
        private const val DETAILS_MINIMUM_SIZE_CLASS = 2

        fun fromOptions(
            minimumWidthDp: Int,
            maximumWidthDp: Int,
            minimumHeightDp: Int,
            maximumHeightDp: Int,
        ): WidgetSize {
            val requestedWidthDp = maxOf(minimumWidthDp, maximumWidthDp).coerceAtLeast(1)
            val requestedHeightDp = maxOf(minimumHeightDp, maximumHeightDp).coerceAtLeast(1)
            val longestDp = maxOf(requestedWidthDp, requestedHeightDp)
            val renderWidthDp =
                if (longestDp > MAX_RENDER_DP) {
                    requestedWidthDp * MAX_RENDER_DP / longestDp
                } else {
                    requestedWidthDp
                }
            val renderHeightDp =
                if (longestDp > MAX_RENDER_DP) {
                    requestedHeightDp * MAX_RENDER_DP / longestDp
                } else {
                    requestedHeightDp
                }
            return WidgetSize(
                renderWidthDp = renderWidthDp.coerceAtLeast(1),
                renderHeightDp = renderHeightDp.coerceAtLeast(1),
                sizeClass =
                    Render.sizeClass(
                        widthDp = minimumWidthDp.coerceAtLeast(1),
                        heightDp = minimumHeightDp.coerceAtLeast(1),
                    ),
            )
        }
    }
}
