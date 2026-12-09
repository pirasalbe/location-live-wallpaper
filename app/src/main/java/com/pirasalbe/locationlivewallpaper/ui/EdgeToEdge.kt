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
 *
 * When [bottomBar] is given, the bottom system inset is left to that view: BottomNavigationView
 * already pads itself by the navigation bar inset, so padding [view] as well would count it twice.
 * The bar then also draws its background behind the system bar, as Material intends. The keyboard
 * inset is still applied to [view] so the content stays above the keyboard.
 */
fun Activity.applyEdgeToEdge(
    view: View,
    extraLeft: Int = 0,
    extraTop: Int = 0,
    extraRight: Int = 0,
    extraBottom: Int = 0,
    bottomBar: View? = null,
    onIme: ((Boolean) -> Unit)? = null,
    useInsets: () -> Boolean = { true },
) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
        onIme?.invoke(insets.isVisible(WindowInsetsCompat.Type.ime()))
        if (!useInsets()) {
            v.setPadding(0, 0, 0, 0)
        } else {
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottom = if (bottomBar != null) ime.bottom else maxOf(bars.bottom, ime.bottom)
            v.setPadding(
                extraLeft + bars.left,
                extraTop + bars.top,
                extraRight + bars.right,
                extraBottom + bottom,
            )
        }
        insets
    }
}
