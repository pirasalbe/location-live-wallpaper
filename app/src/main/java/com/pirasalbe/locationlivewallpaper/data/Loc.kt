package com.pirasalbe.locationlivewallpaper.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class Fix(val lat: Double, val lon: Double, val name: String, val time: Long)

/** Location via the platform LocationManager, so the app needs no proprietary Play Services. */
object Loc {
    fun hasPerm(c: Context) =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .any { ContextCompat.checkSelfPermission(c, it) == PackageManager.PERMISSION_GRANTED }

    fun stored(c: Context): Fix? {
        val sp = Prefs.sp(c)
        val lat = sp.getString("lat", null)?.toDoubleOrNull() ?: return null
        val lon = sp.getString("lon", null)?.toDoubleOrNull() ?: return null
        return Fix(lat, lon, sp.getString("name", "") ?: "", sp.getLong("t", 0))
    }

    /** Returns the freshest fix it can get cheaply, then falls back to the last one stored. */
    fun get(
        c: Context,
        fresh: Boolean,
    ): Fix? {
        val previous = stored(c)
        if (!fresh || !hasPerm(c)) return previous
        val location =
            (if (Build.VERSION.SDK_INT >= 30) current(c) ?: lastKnown(c) else lastKnown(c))
                ?: return previous
        return remember(c, location, previous)
    }

    private fun remember(
        c: Context,
        location: Location,
        previous: Fix?,
    ): Fix {
        val sp = Prefs.sp(c)
        var name = sp.getString("name", "") ?: ""
        val moved = previous == null || distance(previous.lat, previous.lon, location.latitude, location.longitude) > 300
        if (moved || name.isBlank()) geocode(c, location.latitude, location.longitude)?.let { name = it }
        val time = location.time.takeIf { it > 0 } ?: System.currentTimeMillis()
        sp.edit()
            .putString("lat", "${location.latitude}")
            .putString("lon", "${location.longitude}")
            .putLong("t", time)
            .putString("name", name)
            .apply()
        return Fix(location.latitude, location.longitude, name, time)
    }

    private fun distance(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Float {
        val r = FloatArray(1)
        Location.distanceBetween(lat1, lon1, lat2, lon2, r)
        return r[0]
    }

    private fun lastKnown(c: Context): Location? {
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        val lm = c.getSystemService(LocationManager::class.java) ?: return null
        val providers =
            listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER,
            )
        var best: Location? = null
        for (p in providers) {
            val l = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
            if (l.time > (best?.time ?: Long.MIN_VALUE)) best = l
        }
        return best
    }

    /** API 30+: ask for one current fix and wait briefly; never blocks the main thread. */
    private fun current(c: Context): Location? {
        if (Build.VERSION.SDK_INT < 30) return null
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        val lm = c.getSystemService(LocationManager::class.java) ?: return null
        val providers =
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        for (provider in providers) {
            val latch = CountDownLatch(1)
            var result: Location? = null
            val ok =
                runCatching {
                    lm.getCurrentLocation(provider, null, ContextCompat.getMainExecutor(c)) { l ->
                        result = l
                        latch.countDown()
                    }
                }.isSuccess
            if (!ok) continue
            runCatching { latch.await(8, TimeUnit.SECONDS) }
            result?.let { return it }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun geocode(
        c: Context,
        lat: Double,
        lon: Double,
    ): String? =
        try {
            Geocoder(c, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()
                ?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
        } catch (_: Exception) {
            null
        }

    /** Stable-ish sample used before a real fix exists (Paris). */
    fun sample(): Fix = Fix(48.8566, 2.3522, "Sample location", System.currentTimeMillis())

    fun looksLikeSample(f: Fix) = abs(f.lat - 48.8566) < 1e-6 && abs(f.lon - 2.3522) < 1e-6
}
