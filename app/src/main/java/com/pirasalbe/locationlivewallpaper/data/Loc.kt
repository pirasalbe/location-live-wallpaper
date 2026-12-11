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
    fun hasPerm(context: Context) =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    fun stored(context: Context): Fix? {
        val prefs = Prefs.store(context)
        val lat = prefs.getString("lat", null)?.toDoubleOrNull() ?: return null
        val lon = prefs.getString("lon", null)?.toDoubleOrNull() ?: return null
        return Fix(lat, lon, prefs.getString("name", "") ?: "", prefs.getLong("t", 0))
    }

    /** Returns the freshest fix it can get cheaply, then falls back to the last one stored. */
    fun get(
        context: Context,
        fresh: Boolean,
    ): Fix? {
        val previous = stored(context)
        if (!fresh || !hasPerm(context)) return previous
        val location =
            (if (Build.VERSION.SDK_INT >= 30) current(context) ?: lastKnown(context) else lastKnown(context))
                ?: return previous
        return remember(context, location, previous)
    }

    private fun remember(
        context: Context,
        location: Location,
        previous: Fix?,
    ): Fix {
        val prefs = Prefs.store(context)
        var name = prefs.getString("name", "") ?: ""
        val moved = previous == null || distance(previous.lat, previous.lon, location.latitude, location.longitude) > 300
        if (moved || name.isBlank()) geocode(context, location.latitude, location.longitude)?.let { name = it }
        val time = location.time.takeIf { it > 0 } ?: System.currentTimeMillis()
        prefs.edit()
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
        val result = FloatArray(1)
        Location.distanceBetween(lat1, lon1, lat2, lon2, result)
        return result[0]
    }

    private fun lastKnown(context: Context): Location? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        val locationManager = context.getSystemService(LocationManager::class.java) ?: return null
        val providers =
            listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER,
            )
        var best: Location? = null
        for (provider in providers) {
            val location = runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull() ?: continue
            if (location.time > (best?.time ?: Long.MIN_VALUE)) best = location
        }
        return best
    }

    /** API 30+: ask for one current fix and wait briefly; never blocks the main thread. */
    private fun current(context: Context): Location? {
        if (Build.VERSION.SDK_INT < 30) return null
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        val locationManager = context.getSystemService(LocationManager::class.java) ?: return null
        val providers =
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .filter { runCatching { locationManager.isProviderEnabled(it) }.getOrDefault(false) }
        for (provider in providers) {
            val latch = CountDownLatch(1)
            var result: Location? = null
            val requested =
                runCatching {
                    locationManager.getCurrentLocation(provider, null, ContextCompat.getMainExecutor(context)) { location ->
                        result = location
                        latch.countDown()
                    }
                }.isSuccess
            if (!requested) continue
            runCatching { latch.await(8, TimeUnit.SECONDS) }
            result?.let { return it }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun geocode(
        context: Context,
        lat: Double,
        lon: Double,
    ): String? =
        try {
            Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()
                ?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
        } catch (_: Exception) {
            null
        }

    /** Stable-ish sample used before a real fix exists (Paris). */
    fun sample(): Fix = Fix(48.8566, 2.3522, "Sample location", System.currentTimeMillis())

    fun looksLikeSample(fix: Fix) = abs(fix.lat - 48.8566) < 1e-6 && abs(fix.lon - 2.3522) < 1e-6
}
