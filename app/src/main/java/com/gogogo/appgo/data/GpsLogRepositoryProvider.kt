package com.gogogo.appgo.data

import android.content.Context
import java.io.File

/**
 * Process-wide provider ensuring UI ViewModel and foreground GpsRecordingService
 * share the exact same GpsLogRepository instance and Mutex lock.
 */
object GpsLogRepositoryProvider {
    @Volatile
    private var instance: GpsLogRepository? = null

    fun get(context: Context): GpsLogRepository {
        return instance ?: synchronized(this) {
            instance ?: GpsLogRepository(
                logsDir = File(context.applicationContext.filesDir, "gps_logs"),
                exportsDir = File(context.applicationContext.filesDir, "gps_exports"),
            ).also { instance = it }
        }
    }
}
