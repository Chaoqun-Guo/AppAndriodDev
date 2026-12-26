package com.gogogo.appgo.data

import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight bounded local crash log store (`filesDir/crash_logs/`).
 * Design intent: captures uncaught exceptions offline in the backcountry so field crashes
 * can be diagnosed later without adding any third-party analytics/telemetry SDK.
 */
object CrashLogStore {
    private const val DIR_NAME = "crash_logs"
    private const val MAX_FILES = 5
    private const val MAX_BYTES_PER_FILE = 64 * 1024
    private val installed = AtomicBoolean(false)

    fun install(filesDir: File) {
        if (!installed.compareAndSet(false, true)) return
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { record(filesDir, thread.name, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun record(filesDir: File, threadName: String, throwable: Throwable, nowMillis: Long = System.currentTimeMillis()): File {
        val dir = File(filesDir, DIR_NAME).apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(nowMillis))
        val out = File(dir, "crash_$stamp.log")
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val content = buildString {
            appendLine("time=$stamp")
            appendLine("thread=$threadName")
            appendLine("type=${throwable.javaClass.name}")
            appendLine("message=${throwable.message.orEmpty()}")
            appendLine("---")
            append(sw.toString())
        }.take(MAX_BYTES_PER_FILE)
        out.writeText(content)
        pruneOldest(dir)
        return out
    }

    fun listLogs(filesDir: File): List<File> {
        val dir = File(filesDir, DIR_NAME)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".log") }
            ?.sortedByDescending { it.name }
            .orEmpty()
    }

    fun readLatest(filesDir: File): String? =
        listLogs(filesDir).firstOrNull()?.let { runCatching { it.readText() }.getOrNull() }

    fun clearAll(filesDir: File) {
        val dir = File(filesDir, DIR_NAME)
        if (!dir.exists()) return
        dir.listFiles()?.forEach { runCatching { it.delete() } }
    }

    private fun pruneOldest(dir: File) {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".log") }
            ?.sortedByDescending { it.name }
            .orEmpty()
        files.drop(MAX_FILES).forEach { runCatching { it.delete() } }
    }
}
