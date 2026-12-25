package com.pirasalbe.locationlivewallpaper.widget

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/**
 * Lets the user pick or change a widget's profile, both when the widget is
 * added and on every tap. The selection UI lands with its own test slice;
 * until then the screen makes no change and cancels, like a back press.
 */
class WidgetConfigActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        finish()
    }
}
