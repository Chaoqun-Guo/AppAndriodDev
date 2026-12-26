package com.gogogo.appgo.domain.sensor

import com.gogogo.appgo.model.GpsTrackPoint
import kotlin.math.roundToInt

enum class HrZoneId {
    Z1_RECOVERY,
    Z2_AEROBIC,
    Z3_TEMPO,
    Z4_THRESHOLD,
    Z5_MAX,
}

data class HrZoneBucket(
    val id: HrZoneId,
    val minBpm: Int,
    val maxBpm: Int,
    val durationSeconds: Long,
    val percentage: Float,
)

data class HeartRateZoneReport(
    val estimatedMaxHr: Int,
    val sampleCount: Int,
    val avgBpm: Int,
    val minBpm: Int,
    val maxBpm: Int,
    val totalDurationSeconds: Long,
    val zones: List<HrZoneBucket>,
)

/**
 * Pure Kotlin heart-rate training zone analyzer (Z1–Z5) based on Tanaka's max-HR formula:
 * `maxHr = round(208 - 0.7 * age)`.
 */
object HeartRateZones {
    private const val MIN_VALID_BPM = 30
    private const val MAX_VALID_BPM = 230
    private const val MAX_GAP_SECONDS = 60L

    fun estimateMaxHrTanaka(age: Int): Int {
        val safeAge = age.coerceIn(10, 100)
        return (208.0 - 0.7 * safeAge).roundToInt().coerceIn(120, 210)
    }

    fun analyze(points: List<GpsTrackPoint>, age: Int = 28): HeartRateZoneReport? {
        val valid = points.filter {
            val hr = it.heartRateBpm
            hr != null && hr in MIN_VALID_BPM..MAX_VALID_BPM
        }
        if (valid.size < 2) return null

        val maxHr = estimateMaxHrTanaka(age)
        val z1Min = (maxHr * 0.50).roundToInt()
        val z2Min = (maxHr * 0.60).roundToInt()
        val z3Min = (maxHr * 0.70).roundToInt()
        val z4Min = (maxHr * 0.80).roundToInt()
        val z5Min = (maxHr * 0.90).roundToInt()

        val durations = LongArray(5)
        var totalDur = 0L

        for (i in 1 until valid.size) {
            val prev = valid[i - 1]
            val cur = valid[i]
            val dtSec = if (prev.timestampMillis > 0L && cur.timestampMillis > prev.timestampMillis) {
                ((cur.timestampMillis - prev.timestampMillis) / 1000L).coerceIn(1L, MAX_GAP_SECONDS)
            } else {
                5L
            }
            val bpm = cur.heartRateBpm ?: continue
            val bucketIdx = when {
                bpm >= z5Min -> 4
                bpm >= z4Min -> 3
                bpm >= z3Min -> 2
                bpm >= z2Min -> 1
                else -> 0
            }
            durations[bucketIdx] += dtSec
            totalDur += dtSec
        }

        val denom = totalDur.coerceAtLeast(1L).toFloat()
        val hrValues = valid.mapNotNull { it.heartRateBpm }
        val avg = hrValues.average().roundToInt()
        val min = hrValues.minOrNull() ?: avg
        val max = hrValues.maxOrNull() ?: avg

        val buckets = listOf(
            HrZoneBucket(HrZoneId.Z1_RECOVERY, z1Min, z2Min - 1, durations[0], durations[0] / denom * 100f),
            HrZoneBucket(HrZoneId.Z2_AEROBIC, z2Min, z3Min - 1, durations[1], durations[1] / denom * 100f),
            HrZoneBucket(HrZoneId.Z3_TEMPO, z3Min, z4Min - 1, durations[2], durations[2] / denom * 100f),
            HrZoneBucket(HrZoneId.Z4_THRESHOLD, z4Min, z5Min - 1, durations[3], durations[3] / denom * 100f),
            HrZoneBucket(HrZoneId.Z5_MAX, z5Min, maxHr, durations[4], durations[4] / denom * 100f),
        )

        return HeartRateZoneReport(
            estimatedMaxHr = maxHr,
            sampleCount = valid.size,
            avgBpm = avg,
            minBpm = min,
            maxBpm = max,
            totalDurationSeconds = totalDur,
            zones = buckets,
        )
    }
}
