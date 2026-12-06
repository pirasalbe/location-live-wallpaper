package com.pirasalbe.locationlivewallpaper.ui

import android.app.Activity
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.pirasalbe.locationlivewallpaper.*
import com.pirasalbe.locationlivewallpaper.data.*
import com.pirasalbe.locationlivewallpaper.tasker.*

/**
 * Draws edge-to-edge and pads [view] by the system bars (and the keyboard). [useInsets] can turn the
 * padding off, for example while a full-screen wallpaper preview is showing.
 */
fun Activity.applyEdgeToEdge(
    view: View,
    extraLeft: Int = 0,
    extraTop: Int = 0,
    extraRight: Int = 0,
    extraBottom: Int = 0,
    useInsets: () -> Boolean = { true },
) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
        if (!useInsets()) {
            v.setPadding(0, 0, 0, 0)
        } else {
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(
                extraLeft + bars.left,
                extraTop + bars.top,
                extraRight + bars.right,
                extraBottom + maxOf(bars.bottom, ime.bottom),
            )
        }
        insets
    }
}
