package com.gogogo.appgo.data

import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lightweight bounded diagnostic ring buffer + guarded Android Log sink with
 * optional rolling file persistence (`filesDir/app_logger.txt`) so warnings survive restarts.
 */
object AppLogger {
    private const val MAX_ENTRIES = 150
    private val buffer = ArrayDeque<String>(MAX_ENTRIES)
    private val timeFmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    @Volatile
    private var logFile: File? = null

    @Synchronized
    fun install(filesDir: File) {
        val target = File(filesDir, "app_logger.txt")
        logFile = target
        runCatching {
            if (target.exists() && target.isFile) {
                buffer.clear()
                target.readLines(Charsets.UTF_8).takeLast(MAX_ENTRIES).forEach { line ->
                    if (line.isNotBlank()) buffer.addLast(line)
                }
            }
        }
    }

    fun warn(tag: String, message: String, error: Throwable? = null) {
        record("W", tag, message, error)
        runCatching {
            if (error != null) Log.w("AppGo/$tag", message, error) else Log.w("AppGo/$tag", message)
        }
    }

    fun error(tag: String, message: String, error: Throwable? = null) {
        record("E", tag, message, error)
        runCatching {
            if (error != null) Log.e("AppGo/$tag", message, error) else Log.e("AppGo/$tag", message)
        }
    }

    @Synchronized
    fun snapshot(): List<String> = buffer.toList()

    @Synchronized
    fun clear() {
        buffer.clear()
        runCatching { logFile?.delete() }
    }

    @Synchronized
    private fun record(level: String, tag: String, message: String, error: Throwable?) {
        val ts = timeFmt.format(Date())
        val suffix = error?.let { " | ${it.javaClass.simpleName}: ${it.message.orEmpty()}" }.orEmpty()
        if (buffer.size >= MAX_ENTRIES) buffer.removeFirst()
        buffer.addLast("$ts [$level/$tag] $message$suffix")
        val target = logFile ?: return
        runCatching {
            target.writeText(buffer.joinToString("\n"), Charsets.UTF_8)
        }
    }
}
