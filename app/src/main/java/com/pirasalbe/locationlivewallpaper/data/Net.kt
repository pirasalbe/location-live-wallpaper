package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object Net {
    // A few per-bucket locks keep the same URL from being written twice (preview + wallpaper can
    // render concurrently) without serialising every tile download.
    private val locks = Array(16) { Any() }

    /** Disk-cached GET. Serves stale cache if the network fails, so refreshes cost little battery/data. */
    fun get(
        c: Context,
        url: String,
        maxAgeMs: Long,
    ): File? {
        val f = File(c.cacheDir, "net/" + url.hashCode().toUInt().toString(16))
        val lock = locks[(url.hashCode() and Int.MAX_VALUE) % locks.size]
        synchronized(lock) {
            f.parentFile?.mkdirs()
            if (f.exists() && System.currentTimeMillis() - f.lastModified() < maxAgeMs) return f
            var connection: HttpURLConnection? = null
            return try {
                connection = URL(url).openConnection() as HttpURLConnection
                connection.setRequestProperty("User-Agent", "LocationLiveWallpaper/1.0 (personal Android live wallpaper)")
                connection.connectTimeout = 10_000
                connection.readTimeout = 20_000
                if (connection.responseCode != 200) return f.takeIf { it.exists() }

                val tmp = File(f.parentFile, f.name + ".tmp")
                connection.inputStream.use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
                if (!tmp.renameTo(f)) {
                    f.delete()
                    if (tmp.renameTo(f)) {
                        f
                    } else {
                        tmp.delete()
                        f.takeIf { it.exists() }
                    }
                } else {
                    f
                }
            } catch (_: Exception) {
                f.takeIf { it.exists() }
            } finally {
                connection?.disconnect()
            }
        }
    }
}
