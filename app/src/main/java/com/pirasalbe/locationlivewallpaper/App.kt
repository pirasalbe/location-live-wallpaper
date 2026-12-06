package com.pirasalbe.locationlivewallpaper

import android.app.Application
import com.pirasalbe.locationlivewallpaper.data.AppLog

/** Initializes logging (and the crash recorder) as early as possible. */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
    }
}
