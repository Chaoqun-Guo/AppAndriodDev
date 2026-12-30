package com.gogogo.appgo.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.PowerManager
import android.os.StatFs
import com.gogogo.appgo.domain.system.BatteryHealthSnapshot
import com.gogogo.appgo.domain.system.EndpointProbeResult
import com.gogogo.appgo.domain.system.HardwareCheckItem
import com.gogogo.appgo.domain.system.ReadinessEvaluator
import com.gogogo.appgo.domain.system.RuntimeEstimator
import com.gogogo.appgo.domain.system.StorageBreakdown
import com.gogogo.appgo.domain.system.SystemAvailabilityReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Collects live device readiness metrics (battery endurance, sensors, storage breakdown,
 * network state, and on-demand endpoint latency probes) with zero background polling.
 */
object SystemAvailabilityCollector {

    fun collect(
        context: Context,
        hasLocationPermission: Boolean,
        hasOfflineMaps: Boolean,
        activeSamplingSeconds: Int,
        bleConnected: Boolean,
        keepScreenOn: Boolean,
        appSessionStartMillis: Long,
        recordingServiceRunning: Boolean,
        recordingDurationSeconds: Long,
        recordingDropPercent: Int,
        isOffline: Boolean,
    ): SystemAvailabilityReport {
        val nowMs = System.currentTimeMillis()
        val battery = readBattery(context)
        val runtime = RuntimeEstimator.estimate(
            battery = battery,
            activeSamplingSeconds = activeSamplingSeconds,
            bleConnected = bleConnected,
            keepScreenOn = keepScreenOn,
            liveRecordingDurationSeconds = recordingDurationSeconds,
            liveRecordingDropPercent = recordingDropPercent,
        )
        val (hardwareChecks, gpsEnabled) = readHardware(context)
        val storage = readStorage(context)
        val networkLabel = readNetworkLabel(context, isOffline)
        val readiness = ReadinessEvaluator.evaluate(
            hasLocationPermission = hasLocationPermission,
            gpsProviderEnabled = gpsEnabled,
            batteryOptimizationIgnored = battery.batteryOptimizationIgnored,
            batteryPercent = battery.levelPercent,
            isCharging = battery.isCharging,
            powerSaveMode = battery.powerSaveMode,
            isColdWarning = battery.isColdWarning,
            isLowStorage = storage.isLowStorage,
            hasOfflineMaps = hasOfflineMaps,
        )
        return SystemAvailabilityReport(
            capturedAtMillis = nowMs,
            battery = battery,
            runtime = runtime,
            appSessionUptimeSeconds = ((nowMs - appSessionStartMillis) / 1000L).coerceAtLeast(0L),
            recordingServiceRunning = recordingServiceRunning,
            recordingDurationSeconds = recordingDurationSeconds,
            hardwareChecks = hardwareChecks,
            storage = storage,
            isOffline = isOffline,
            networkLabel = networkLabel,
            readiness = readiness,
        )
    }

    private fun readBattery(context: Context): BatteryHealthSnapshot {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val levelFromIntent = intent?.let { i ->
            val rawLevel = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (rawLevel >= 0 && scale > 0) (rawLevel * 100 / scale) else -1
        } ?: -1
        val levelPct = if (levelFromIntent in 0..100) {
            levelFromIntent
        } else {
            bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        }

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val rawTemp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val tempC = if (rawTemp != Int.MIN_VALUE && rawTemp > -500 && rawTemp < 1000) rawTemp / 10f else null

        val rawCurrentUa = runCatching {
            bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        }.getOrDefault(Int.MIN_VALUE)
        val currentMa = if (rawCurrentUa != Int.MIN_VALUE && rawCurrentUa != 0) rawCurrentUa / 1000f else null

        val rawChargeUah = runCatching {
            bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        }.getOrDefault(Int.MIN_VALUE)
        val chargeMah = if (rawChargeUah > 0) rawChargeUah / 1000.0 else null

        val powerSave = runCatching { pm.isPowerSaveMode }.getOrDefault(false)
        val ignored = runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)

        return BatteryHealthSnapshot(
            levelPercent = levelPct,
            isCharging = isCharging,
            temperatureCelsius = tempC,
            currentNowMa = currentMa,
            chargeCounterMah = chargeMah,
            powerSaveMode = powerSave,
            batteryOptimizationIgnored = ignored,
        )
    }

    private fun readHardware(context: Context): Pair<List<HardwareCheckItem>, Boolean> {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

        val gpsEnabled = runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        val netEnabled = runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
        val hasPressure = sm.getDefaultSensor(Sensor.TYPE_PRESSURE) != null
        val hasRotation = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null
        val hasMag = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null

        val items = listOf(
            HardwareCheckItem("gps", "GPS", if (gpsEnabled) "ON" else "OFF", available = true, enabled = gpsEnabled),
            HardwareCheckItem("network_loc", "Network Loc", if (netEnabled) "ON" else "OFF", available = true, enabled = netEnabled),
            HardwareCheckItem("pressure", "Barometer", if (hasPressure) "OK" else "N/A", available = hasPressure, enabled = hasPressure),
            HardwareCheckItem("rotation", "Rotation/Gyro", if (hasRotation) "OK" else "N/A", available = hasRotation, enabled = hasRotation),
            HardwareCheckItem("magnetometer", "Magnetometer", if (hasMag) "OK" else "N/A", available = hasMag, enabled = hasMag),
        )
        return items to gpsEnabled
    }

    private fun readStorage(context: Context): StorageBreakdown {
        val availableBytes = runCatching {
            StatFs(context.filesDir.absolutePath).availableBytes
        }.onFailure { err ->
            AppLogger.warn("SysAvail", "StatFs availableBytes failed", err)
        }.getOrDefault(-1L)

        val gpxBytes = dirSize(File(context.filesDir, "gps_logs"))
        val photoBytes = dirSize(File(context.filesDir, "waypoint_photos"))
        val crashBytes = dirSize(File(context.filesDir, "crash_logs"))
        val tempCacheBytes = dirSize(context.cacheDir)

        // Include MapLibre offline db and Terrarium DEM tiles.
        val offlineDbBytes = File(context.filesDir, "mbgl-offline.db").takeIf { it.exists() }?.length() ?: 0L
        val offlineDbShm = File(context.filesDir, "mbgl-offline.db-shm").takeIf { it.exists() }?.length() ?: 0L
        val offlineDbWal = File(context.filesDir, "mbgl-offline.db-wal").takeIf { it.exists() }?.length() ?: 0L
        val demBytes = dirSize(File(context.filesDir, "terrarium_dem")) +
            dirSize(File(context.filesDir, "offline_dem"))
        val offlineMapsBytes = offlineDbBytes + offlineDbShm + offlineDbWal + demBytes

        return StorageBreakdown(
            deviceAvailableBytes = availableBytes,
            gpxTracksBytes = gpxBytes,
            waypointPhotosBytes = photoBytes,
            offlineMapsBytes = offlineMapsBytes,
            tempCacheBytes = tempCacheBytes,
            crashLogsBytes = crashBytes,
        )
    }

    private fun readNetworkLabel(context: Context, isOffline: Boolean): String {
        if (isOffline) return "OFFLINE"
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return "OFFLINE"
        val caps = cm.getNetworkCapabilities(network) ?: return "OFFLINE"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
            else -> "ONLINE"
        }
    }

    /**
     * Safely clears ONLY temporary app cache (`cacheDir`).
     * Never deletes GPX tracks, waypoint photos, offline maps, DEM tiles, or preferences.
     */
    fun clearTemporaryCache(context: Context): Long {
        val before = dirSize(context.cacheDir)
        runCatching {
            context.cacheDir.listFiles()?.forEach { child ->
                child.deleteRecursively()
            }
        }.onFailure { err ->
            AppLogger.warn("SysAvail", "Failed to clear temp cacheDir", err)
        }
        val after = dirSize(context.cacheDir)
        return (before - after).coerceAtLeast(0L)
    }

    suspend fun probeEndpoints(): List<EndpointProbeResult> = withContext(Dispatchers.IO) {
        listOf(
            probeOne(
                id = "weather",
                label = "Open-Meteo",
                url = "https://api.open-meteo.com/v1/forecast?latitude=39.9&longitude=116.4&current=temperature_2m",
            ),
            probeOne(
                id = "tiles",
                label = "OpenTopoMap",
                url = "https://tile.opentopomap.org/0/0/0.png",
            ),
        )
    }

    private fun probeOne(id: String, label: String, url: String): EndpointProbeResult {
        val start = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4000
                readTimeout = 4000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", MapLibreStyleRegistry.TILE_USER_AGENT)
            }
            val code = conn.responseCode
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            if (code in 200..399) {
                EndpointProbeResult(id = id, label = label, reachable = true, latencyMs = latency)
            } else {
                EndpointProbeResult(id = id, label = label, reachable = false, latencyMs = latency, error = "HTTP $code")
            }
        } catch (e: Exception) {
            EndpointProbeResult(
                id = id,
                label = label,
                reachable = false,
                latencyMs = null,
                error = e.javaClass.simpleName,
            )
        } finally {
            conn?.disconnect()
        }
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }
}
