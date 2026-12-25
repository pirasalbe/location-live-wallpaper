package com.pirasalbe.locationlivewallpaper.data

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Small file-backed logger so users can capture what went wrong without logcat.
 *
 * - Warnings and errors are always recorded.
 * - Verbose entries ([d]/[i]) are only recorded while debug logging is enabled in the app.
 * - The uncaught-exception handler records a crash before the system kills the process, so it
 *   survives in the log file and can be exported on the next launch.
 */
object AppLog {
    private const val TAG = "LLW"
    private const val MAX_FILE_BYTES = 256 * 1024
    private const val KEEP_ON_TRIM = 128 * 1024
    private val lock = Any()

    @Volatile private var file: File? = null

    @Volatile private var debugEnabled = false
    private var crashHandlerInstalled = false

    fun init(context: Context) {
        file = File(context.filesDir, "logs.txt")
        debugEnabled = Prefs.debug(context)
        if (crashHandlerInstalled) return
        crashHandlerInstalled = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            e("Crash", "Uncaught exception on thread '${thread.name}'", error)
            previous?.uncaughtException(thread, error)
        }
        d("AppLog", "Logging initialized (debug=$debugEnabled)")
    }

    fun setDebugEnabled(enabled: Boolean) {
        debugEnabled = enabled
    }

    fun d(
        tag: String,
        message: String,
    ) {
        if (debugEnabled) write("D", tag, message, null)
    }

    fun i(
        tag: String,
        message: String,
    ) {
        if (debugEnabled) write("I", tag, message, null)
    }

    fun w(
        tag: String,
        message: String,
        error: Throwable? = null,
    ) {
        write("W", tag, message, error)
    }

    fun e(
        tag: String,
        message: String,
        error: Throwable? = null,
    ) {
        write("E", tag, message, error)
    }

    private fun write(
        level: String,
        tag: String,
        message: String,
        error: Throwable?,
    ) {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val line =
            buildString {
                append(time).append(' ').append(level).append('/').append(tag).append(": ").append(message)
                if (error != null) append('\n').append(Log.getStackTraceString(error).trimEnd())
            }
        when (level) {
            "D" -> Log.d(TAG, line)
            "I" -> Log.i(TAG, line)
            "W" -> Log.w(TAG, line)
            else -> Log.e(TAG, line)
        }
        val logFile = file ?: return
        synchronized(lock) {
            runCatching {
                if (logFile.length() > MAX_FILE_BYTES) {
                    // Keep the newest part so long-running sessions stay bounded.
                    val kept = logFile.readText().takeLast(KEEP_ON_TRIM)
                    logFile.writeText(kept.substringAfter('\n', kept))
                }
                logFile.appendText(line + "\n")
            }
        }
    }

    /** Human-readable report for export. Never includes API keys. */
    fun export(context: Context): String {
        val packageInfo =
            runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0)
            }.getOrNull()
        val version = packageInfo?.versionName ?: "?"
        val versionCode =
            packageInfo?.let { info ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    info.versionCode.toLong()
                }
            } ?: -1
        val settings = Prefs.load(context)
        val active = Prefs.activeProfile(context)
        val header =
            buildString {
                appendLine("Location Live Wallpaper logs")
                appendLine("Generated: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
                appendLine(
                    "App: $version ($versionCode, ${
                        context.packageName
                    })",
                )
                appendLine(
                    "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}, " +
                        "build ${Build.VERSION.INCREMENTAL})",
                )
                appendLine(
                    "Device: ${Build.MANUFACTURER} ${Build.MODEL}, " +
                        "ABI ${Build.SUPPORTED_ABIS.firstOrNull() ?: "?"}",
                )
                appendLine("Debug logging: ${if (debugEnabled) "on" else "off"}")
                appendLine("Profile: ${active.name} (${active.id}) of ${Prefs.profiles(context).size}")
                appendLine(
                    "Settings: earth=${settings.earth}, style=${settings.style.name}, styleMode=${settings.styleSelection.name}, " +
                        "light=${settings.lightStyle.name}, dark=${settings.darkStyle.name}, theme=${settings.mapTheme.name}",
                )
                appendLine(
                    "API keys: CARTO=${if (settings.cartoKey.isBlank()) "not set" else "set"}, " +
                        "MapTiler=${if (settings.maptilerKey.isBlank()) "not set" else "set"}",
                )
                appendLine("Background photo: ${if (Background.has(context)) "set" else "none"}")
                appendLine()
            }
        val logs =
            synchronized(lock) {
                runCatching { file?.takeIf { it.exists() }?.readText().orEmpty() }.getOrDefault("")
            }
        return header + logs.ifBlank { "(no log entries yet)\n" }
    }
}
