package com.gogogo.appgo.domain.system

import kotlin.math.roundToInt

enum class ReadinessLevel {
    READY,
    CAUTION,
    ACTION_NEEDED,
}

data class RuntimeTierEstimate(
    val id: String,
    val samplingSeconds: Int,
    val estimatedHours: Double,
    val estimatedCurrentMa: Double,
    val isActiveTier: Boolean,
)

data class RuntimeEstimateSummary(
    val effectiveCapacityMah: Double,
    val remainingMah: Double,
    val coldFactor: Double,
    val isLiveCalibrated: Boolean,
    val liveDrainMa: Double?,
    val tiers: List<RuntimeTierEstimate>,
    val activeHours: Double,
)

data class BatteryHealthSnapshot(
    val levelPercent: Int,
    val isCharging: Boolean,
    val temperatureCelsius: Float?,
    val currentNowMa: Float?,
    val chargeCounterMah: Double?,
    val powerSaveMode: Boolean,
    val batteryOptimizationIgnored: Boolean,
) {
    val isColdWarning: Boolean
        get() = temperatureCelsius != null && temperatureCelsius < 5f

    val isSevereColdWarning: Boolean
        get() = temperatureCelsius != null && temperatureCelsius < 0f
}

data class HardwareCheckItem(
    val id: String,
    val label: String,
    val detail: String,
    val available: Boolean,
    val enabled: Boolean,
)

data class StorageBreakdown(
    val deviceAvailableBytes: Long,
    val gpxTracksBytes: Long,
    val waypointPhotosBytes: Long,
    val offlineMapsBytes: Long,
    val tempCacheBytes: Long,
    val crashLogsBytes: Long,
) {
    val totalAppBytes: Long
        get() = gpxTracksBytes + waypointPhotosBytes + offlineMapsBytes + tempCacheBytes + crashLogsBytes

    val isLowStorage: Boolean
        get() = deviceAvailableBytes in 0 until LOW_STORAGE_THRESHOLD_BYTES

    companion object {
        const val LOW_STORAGE_THRESHOLD_BYTES: Long = 500L * 1024L * 1024L // 500 MB
    }
}

data class EndpointProbeResult(
    val id: String,
    val label: String,
    val reachable: Boolean,
    val latencyMs: Long?,
    val error: String = "",
)

data class ReadinessSummary(
    val level: ReadinessLevel,
    val issueCount: Int,
    val issues: List<String>,
)

data class SystemAvailabilityReport(
    val capturedAtMillis: Long,
    val battery: BatteryHealthSnapshot,
    val runtime: RuntimeEstimateSummary,
    val appSessionUptimeSeconds: Long,
    val recordingServiceRunning: Boolean,
    val recordingDurationSeconds: Long,
    val hardwareChecks: List<HardwareCheckItem>,
    val storage: StorageBreakdown,
    val isOffline: Boolean,
    val networkLabel: String,
    val readiness: ReadinessSummary,
)

/**
 * Pure Kotlin battery endurance estimator for outdoor GPS tracking workloads.
 * Uses measured charge counter when available (clamped safely), applies cold-weather
 * lithium derating, and blends live measured drain rates during active recording.
 */
object RuntimeEstimator {
    const val DEFAULT_FULL_CAPACITY_MAH = 4200.0
    const val MIN_VALID_CAPACITY_MAH = 1500.0
    const val MAX_VALID_CAPACITY_MAH = 12000.0

    // Typical modern Android outdoor consumption estimates (mA).
    const val FINE_1S_MA = 420.0
    const val STANDARD_5S_MA = 145.0
    const val ECO_15S_MA = 85.0
    const val BLE_HR_OVERHEAD_MA = 12.0
    const val KEEP_SCREEN_ON_OVERHEAD_MA = 180.0

    fun coldCapacityFactor(temperatureCelsius: Float?): Double = when {
        temperatureCelsius == null -> 1.0
        temperatureCelsius < -5f -> 0.55
        temperatureCelsius < 0f -> 0.68
        temperatureCelsius < 5f -> 0.82
        else -> 1.0
    }

    fun inferFullCapacityMah(levelPercent: Int, chargeCounterMah: Double?): Double {
        if (chargeCounterMah == null || chargeCounterMah <= 0.0 || levelPercent < 15) {
            return DEFAULT_FULL_CAPACITY_MAH
        }
        val inferred = chargeCounterMah / (levelPercent / 100.0)
        return inferred.coerceIn(MIN_VALID_CAPACITY_MAH, MAX_VALID_CAPACITY_MAH)
    }

    fun estimate(
        battery: BatteryHealthSnapshot,
        activeSamplingSeconds: Int,
        bleConnected: Boolean,
        keepScreenOn: Boolean,
        liveRecordingDurationSeconds: Long = 0L,
        liveRecordingDropPercent: Int = 0,
    ): RuntimeEstimateSummary {
        val clampedPct = battery.levelPercent.coerceIn(0, 100)
        val fullCapacity = inferFullCapacityMah(clampedPct, battery.chargeCounterMah)
        val coldFactor = coldCapacityFactor(battery.temperatureCelsius)
        val effectiveFull = fullCapacity * coldFactor
        val remainingMah = effectiveFull * (clampedPct / 100.0)

        // Blend measured recording drain if at least 2% dropped over >= 5 minutes.
        val liveDrainMa = if (liveRecordingDurationSeconds >= 300L && liveRecordingDropPercent >= 2) {
            val hours = liveRecordingDurationSeconds / 3600.0
            val droppedMah = effectiveFull * (liveRecordingDropPercent / 100.0)
            (droppedMah / hours).coerceIn(30.0, 2000.0)
        } else {
            null
        }

        val bleExtra = if (bleConnected) BLE_HR_OVERHEAD_MA else 0.0
        val screenExtra = if (keepScreenOn) KEEP_SCREEN_ON_OVERHEAD_MA else 0.0
        val activeBucket = when {
            activeSamplingSeconds <= 2 -> 1
            activeSamplingSeconds <= 8 -> 5
            else -> 15
        }

        val tierConfigs = listOf(
            Triple("fine", 1, FINE_1S_MA + bleExtra),
            Triple("standard", 5, STANDARD_5S_MA + bleExtra + screenExtra),
            Triple("eco", 15, ECO_15S_MA + bleExtra + screenExtra),
        )

        val tiers = tierConfigs.map { (id, sec, modelMa) ->
            val blendedMa = if (liveDrainMa != null && sec == activeBucket) {
                liveDrainMa * 0.6 + modelMa * 0.4
            } else {
                modelMa
            }
            val hours = if (blendedMa > 0.0) (remainingMah / blendedMa).coerceAtLeast(0.0) else 0.0
            RuntimeTierEstimate(
                id = id,
                samplingSeconds = sec,
                estimatedHours = hours,
                estimatedCurrentMa = blendedMa,
                isActiveTier = sec == activeBucket,
            )
        }

        val activeHours = tiers.firstOrNull { it.isActiveTier }?.estimatedHours
            ?: tiers.getOrNull(1)?.estimatedHours
            ?: 0.0

        return RuntimeEstimateSummary(
            effectiveCapacityMah = effectiveFull,
            remainingMah = remainingMah,
            coldFactor = coldFactor,
            isLiveCalibrated = liveDrainMa != null,
            liveDrainMa = liveDrainMa,
            tiers = tiers,
            activeHours = activeHours,
        )
    }

    fun formatHoursCompact(hours: Double): String {
        if (!hours.isFinite() || hours <= 0.0) return "0m"
        val totalMinutes = (hours * 60.0).roundToInt().coerceAtLeast(1)
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return when {
            h >= 10 -> "${h}h"
            h >= 1 -> if (m == 0) "${h}h" else "${h}h ${m}m"
            else -> "${m}m"
        }
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= 1024L * 1024L * 1024L -> "%.2f GB".format(safe / (1024.0 * 1024.0 * 1024.0))
            safe >= 1024L * 1024L -> "%.1f MB".format(safe / (1024.0 * 1024.0))
            safe >= 1024L -> "%.0f KB".format(safe / 1024.0)
            else -> "$safe B"
        }
    }
}

object ReadinessEvaluator {
    fun evaluate(
        hasLocationPermission: Boolean,
        gpsProviderEnabled: Boolean,
        batteryOptimizationIgnored: Boolean,
        batteryPercent: Int,
        isCharging: Boolean,
        powerSaveMode: Boolean,
        isColdWarning: Boolean,
        isLowStorage: Boolean,
        hasOfflineMaps: Boolean,
    ): ReadinessSummary {
        val actionIssues = mutableListOf<String>()
        val cautionIssues = mutableListOf<String>()

        if (!hasLocationPermission) actionIssues += "no_location_perm"
        if (!gpsProviderEnabled) actionIssues += "gps_off"
        if (batteryPercent <= 15 && !isCharging) actionIssues += "battery_critical"
        if (isLowStorage) actionIssues += "low_storage"

        if (!batteryOptimizationIgnored) cautionIssues += "battery_opt_restricted"
        if (powerSaveMode) cautionIssues += "power_save_on"
        if (batteryPercent in 16..30 && !isCharging) cautionIssues += "battery_low"
        if (isColdWarning) cautionIssues += "cold_temp"
        if (!hasOfflineMaps) cautionIssues += "no_offline_maps"

        val level = when {
            actionIssues.isNotEmpty() -> ReadinessLevel.ACTION_NEEDED
            cautionIssues.isNotEmpty() -> ReadinessLevel.CAUTION
            else -> ReadinessLevel.READY
        }
        val allIssues = actionIssues + cautionIssues
        return ReadinessSummary(
            level = level,
            issueCount = allIssues.size,
            issues = allIssues,
        )
    }
}
