package com.gogogo.appgo.data

import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lightweight bounded in-memory diagnostic ring buffer + guarded Android Log sink.
 * Avoids silent failures in offline IO paths with zero network or third-party dependencies.
 */
object AppLogger {
    private const val MAX_ENTRIES = 120
    private val buffer = ArrayDeque<String>(MAX_ENTRIES)
    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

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
    }

    @Synchronized
    private fun record(level: String, tag: String, message: String, error: Throwable?) {
        val ts = timeFmt.format(Date())
        val suffix = error?.let { " | ${it.javaClass.simpleName}: ${it.message.orEmpty()}" }.orEmpty()
        if (buffer.size >= MAX_ENTRIES) buffer.removeFirst()
        buffer.addLast("$ts [$level/$tag] $message$suffix")
    }
}
