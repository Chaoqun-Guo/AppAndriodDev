package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.model.GpsTrackPoint
import kotlin.math.abs

data class TrackCleanResult(
    val cleanedPoints: List<GpsTrackPoint>,
    val removedSpikes: Int,
    val removedDuplicates: Int,
    val repairedAltitudeSpikes: Int = 0,
) {
    val totalRemoved: Int get() = removedSpikes + removedDuplicates
    val hasActionableFixes: Boolean get() = totalRemoved + repairedAltitudeSpikes > 0
}

/**
 * Post-recording GPX quality cleaner that:
 * 1) Removes physically impossible GPS horizontal jumps (> 35 m/s) and consecutive
 *    stationary duplicates (< 0.5 m within 5 s), always preserving start/end points.
 * 2) Detects abrupt vertical altitude spikes (e.g., indoor/tunnel -200 m glitches) via
 *    a local Hampel/MAD filter (window radius 4, >= 40 m deviation & >= 4.5x MAD) and
 *    repairs only the altitude via linear interpolation between clean neighbors.
 */
object TrackCleaner {
    private const val MAX_SPEED_MPS = 35.0
    private const val MIN_DUPLICATE_METERS = 0.5
    private const val ALT_WINDOW_RADIUS = 4
    private const val MIN_ALT_SPIKE_METERS = 40.0
    private const val MIN_GLOBAL_BURST_METERS = 80.0
    private const val ALT_MAD_FACTOR = 4.5
    private const val ZERO_DROPOUT_MIN_MEDIAN = 25.0

    fun clean(points: List<GpsTrackPoint>): TrackCleanResult {
        if (points.size <= 2) {
            return TrackCleanResult(cleanedPoints = points, removedSpikes = 0, removedDuplicates = 0)
        }

        val kept = mutableListOf(points.first())
        var spikes = 0
        var dupes = 0

        for (i in 1 until points.lastIndex) {
            val prev = kept.last()
            val cur = points[i]
            val dist = ReplayDomain.haversineMeters(prev.latitude, prev.longitude, cur.latitude, cur.longitude)
            val dtSec = if (prev.timestampMillis > 0L && cur.timestampMillis > prev.timestampMillis) {
                (cur.timestampMillis - prev.timestampMillis) / 1000.0
            } else 0.0

            val isSpike = dtSec > 0.0 && (dist / dtSec) > MAX_SPEED_MPS
            val isDuplicate = dist < MIN_DUPLICATE_METERS && dtSec <= 5.0

            when {
                isSpike -> spikes += 1
                isDuplicate -> dupes += 1
                else -> kept += cur
            }
        }

        // Always keep final point to preserve track terminus
        kept += points.last()

        val (repairedPoints, repairedAltCount) = repairAltitudeSpikes(kept)
        return TrackCleanResult(
            cleanedPoints = repairedPoints,
            removedSpikes = spikes,
            removedDuplicates = dupes,
            repairedAltitudeSpikes = repairedAltCount,
        )
    }

    private fun repairAltitudeSpikes(points: List<GpsTrackPoint>): Pair<List<GpsTrackPoint>, Int> {
        if (points.size < 5) return points to 0
        val alts = points.map { it.altitudeMeters?.takeIf { a -> a.isFinite() } }
        val finiteCount = alts.count { it != null }
        if (finiteCount < 5) return points to 0

        val isSpike = BooleanArray(points.size)
        val nonZeroAlts = alts.filterNotNull().filter { abs(it) > 0.05 }

        // Pass A: Track-wide robust Hampel/MAD check catches long cold-start/indoor altitude bursts
        // (e.g., 15+ consecutive -180m samples) while leaving steady climbs, real depressions, and
        // heavily bimodal corrupted tracks (where negative median would erase valid >0m fixes) safe.
        if (nonZeroAlts.size >= 8) {
            val globalMed = median(nonZeroAlts)
            val positiveFrac = nonZeroAlts.count { it > 0.0 }.toDouble() / nonZeroAlts.size.toDouble()
            val isBimodalNegativeGlitch = globalMed < -50.0 && positiveFrac >= 0.25
            if (isBimodalNegativeGlitch) {
                // Too corrupted to safely auto-correct without an external DEM reference; preserve raw values.
                return points to 0
            }
            val globalMad = median(nonZeroAlts.map { abs(it - globalMed) })
            val globalThreshold = maxOf(MIN_GLOBAL_BURST_METERS, ALT_MAD_FACTOR * globalMad)
            for (i in points.indices) {
                val curAlt = alts[i] ?: continue
                if (abs(curAlt) <= 0.05 && globalMed >= ZERO_DROPOUT_MIN_MEDIAN) {
                    // GNSS missing-elevation sentinel (0.0m) in a higher-elevation track
                    isSpike[i] = true
                } else if (abs(curAlt - globalMed) >= globalThreshold) {
                    isSpike[i] = true
                }
            }
        }

        // Pass B: Local sliding-window Hampel/MAD check catches isolated vertical spikes
        // even on long climbs where track-wide MAD is intentionally large.
        val neighbors = ArrayList<Double>(ALT_WINDOW_RADIUS * 2)
        val deviations = ArrayList<Double>(ALT_WINDOW_RADIUS * 2)

        for (i in points.indices) {
            if (isSpike[i]) continue
            val curAlt = alts[i] ?: continue
            neighbors.clear()
            val start = (i - ALT_WINDOW_RADIUS).coerceAtLeast(0)
            val end = (i + ALT_WINDOW_RADIUS).coerceAtMost(points.lastIndex)
            for (j in start..end) {
                if (j == i || isSpike[j]) continue
                alts[j]?.let { neighbors.add(it) }
            }
            if (neighbors.size < 3) continue
            val med = median(neighbors)
            deviations.clear()
            neighbors.forEach { deviations.add(abs(it - med)) }
            val mad = median(deviations)
            val threshold = maxOf(MIN_ALT_SPIKE_METERS, ALT_MAD_FACTOR * mad)
            if (abs(curAlt - med) >= threshold) {
                isSpike[i] = true
            }
        }

        val spikeCount = isSpike.count { it }
        if (spikeCount == 0) return points to 0

        // Guard against pathological case where nearly all points are flagged
        if (spikeCount >= finiteCount - 1) return points to 0

        val result = points.toMutableList()
        for (i in points.indices) {
            if (!isSpike[i]) continue
            var prevIdx = i - 1
            while (prevIdx >= 0 && (isSpike[prevIdx] || alts[prevIdx] == null)) prevIdx--
            var nextIdx = i + 1
            while (nextIdx <= points.lastIndex && (isSpike[nextIdx] || alts[nextIdx] == null)) nextIdx++

            val prevAlt = if (prevIdx >= 0) alts[prevIdx] else null
            val nextAlt = if (nextIdx <= points.lastIndex) alts[nextIdx] else null
            val replacement = when {
                prevAlt != null && nextAlt != null -> {
                    val frac = (i - prevIdx).toDouble() / (nextIdx - prevIdx).toDouble()
                    prevAlt + (nextAlt - prevAlt) * frac
                }
                prevAlt != null -> prevAlt
                nextAlt != null -> nextAlt
                else -> continue
            }
            result[i] = points[i].copy(altitudeMeters = replacement)
        }
        return result to spikeCount
    }

    private fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) * 0.5
    }
}
