package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object Net {
    // A few per-bucket locks keep the same URL from being written twice (preview + wallpaper can
    // render concurrently) without serialising every tile download.
    private val locks = Array(16) { Any() }

    /** Downloads [url] into [target], returning true on success. Replaced in tests. */
    internal var download: (url: String, target: File) -> Boolean = ::httpDownload

    private fun httpDownload(
        url: String,
        target: File,
    ): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            connection = URL(url).openConnection() as HttpURLConnection
            connection.setRequestProperty("User-Agent", "LocationLiveWallpaper/1.0 (personal Android live wallpaper)")
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            if (connection.responseCode != 200) return false
            target.outputStream().use { output ->
                connection.inputStream.use { input -> input.copyTo(output) }
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            connection?.disconnect()
        }
    }

    /** Disk-cached GET. Serves stale cache if the network fails, so refreshes cost little battery/data. */
    fun get(
        context: Context,
        url: String,
        maxAgeMs: Long,
    ): File? {
        val file = File(context.cacheDir, "net/" + url.hashCode().toUInt().toString(16))
        val lock = locks[(url.hashCode() and Int.MAX_VALUE) % locks.size]
        return synchronized(lock) {
            file.parentFile?.mkdirs()
            if (file.exists() && System.currentTimeMillis() - file.lastModified() < maxAgeMs) return file
            val tempFile = File(file.parentFile, file.name + ".tempFile")
            if (download(url, tempFile)) {
                if (tempFile.renameTo(file)) return file
                file.delete()
                if (tempFile.renameTo(file)) return file
                tempFile.delete()
            }
            file.takeIf { it.exists() }
        }
    }
}
