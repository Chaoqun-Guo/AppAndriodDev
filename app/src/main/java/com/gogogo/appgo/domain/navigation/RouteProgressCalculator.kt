package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.data.GpxAnalytics
import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.model.GpsTrackPoint
import kotlin.math.abs

enum class NavTravelMode {
    HIKE,
    BIKE,
    DRIVE,
}

data class SunsetMargin(
    val etaClockText: String,
    val marginMinutes: Int,
)

data class RouteProgress(
    val closestIndex: Int,
    val progressFraction: Float,
    val completedDistanceMeters: Double,
    val remainingDistanceMeters: Double,
    val remainingElevationGainMeters: Double,
    val estimatedRemainingSeconds: Long?,
)

/**
 * Pure Kotlin route progress estimator along an active reference GPX track.
 * Computes remaining distance, remaining elevation gain (with 2.0m hysteresis),
 * and transport-mode-aware ETA (Naismith's Rule for hiking, cycling/driving baselines
 * blending live speed when moving).
 */
object RouteProgressCalculator {

    private const val ELEVATION_HYSTERESIS_M = 2.0
    private const val BIKE_DEFAULT_SPEED_MPS = 4.44 // ~16 km/h
    private const val DRIVE_DEFAULT_SPEED_MPS = 9.72 // ~35 km/h

    /**
     * Compares projected arrival clock (`nowSecondsOfDay + remainingSeconds`) against
     * today's `HH:mm` sunset text. Positive margin = arrives before sunset.
     */
    fun computeSunsetMargin(
        remainingSeconds: Long?,
        sunsetTimeText: String?,
        nowSecondOfDay: Long,
    ): SunsetMargin? {
        if (remainingSeconds == null || remainingSeconds <= 0L) return null
        val text = sunsetTimeText?.trim() ?: return null
        val parts = text.split(":")
        if (parts.size < 2) return null
        val sh = parts[0].toIntOrNull() ?: return null
        val sm = parts[1].toIntOrNull() ?: return null
        if (sh !in 0..23 || sm !in 0..59) return null
        val sunsetSec = sh * 3600L + sm * 60L
        val arrivalSec = nowSecondOfDay + remainingSeconds
        val normSec = ((arrivalSec % 86400L) + 86400L) % 86400L
        val etaH = (normSec / 3600L).toInt()
        val etaM = ((normSec % 3600L) / 60L).toInt()
        val marginMin = ((sunsetSec - arrivalSec) / 60L).toInt()
        return SunsetMargin(
            etaClockText = "%02d:%02d".format(etaH, etaM),
            marginMinutes = marginMin,
        )
    }

    fun estimateRemainingSeconds(
        remainingDistanceMeters: Double,
        remainingElevationGainMeters: Double,
        travelMode: NavTravelMode = NavTravelMode.HIKE,
        currentSpeedMps: Double? = null,
    ): Long? {
        if (!remainingDistanceMeters.isFinite() || remainingDistanceMeters <= 0.0) return null
        val live = currentSpeedMps?.takeIf { it.isFinite() && it > 0.0 }
        val gain = remainingElevationGainMeters.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        return when (travelMode) {
            NavTravelMode.HIKE -> {
                if (live != null && live in 0.6..3.5) {
                    val baseSec = remainingDistanceMeters / live
                    val climbSec = (gain / 600.0) * 3600.0 * 0.5
                    (baseSec + climbSec).toLong().coerceAtLeast(1L)
                } else {
                    GpxAnalytics.estimateNaismithSeconds(remainingDistanceMeters, gain)
                }
            }
            NavTravelMode.BIKE -> {
                val speed = if (live != null && live in 2.0..18.0) live else BIKE_DEFAULT_SPEED_MPS
                val flatSec = remainingDistanceMeters / speed
                val climbSec = (gain / 350.0) * 3600.0 * 0.6
                (flatSec + climbSec).toLong().coerceAtLeast(1L)
            }
            NavTravelMode.DRIVE -> {
                val speed = if (live != null && live in 3.0..40.0) live else DRIVE_DEFAULT_SPEED_MPS
                (remainingDistanceMeters / speed).toLong().coerceAtLeast(1L)
            }
        }
    }

    fun compute(
        currentLat: Double,
        currentLon: Double,
        referencePoints: List<GpsTrackPoint>,
        lastMatchedIndex: Int? = null,
        travelMode: NavTravelMode = NavTravelMode.HIKE,
        currentSpeedMps: Double? = null,
        segmentBreakIndices: Set<Int> = emptySet(),
    ): RouteProgress? {
        if (referencePoints.size < 2) return null

        val closestIdx = findMatchedIndex(currentLat, currentLon, referencePoints, lastMatchedIndex)

        var completedDist = 0.0
        var remainingDist = 0.0
        for (i in 1 until referencePoints.size) {
            if (i in segmentBreakIndices) continue
            val prev = referencePoints[i - 1]
            val cur = referencePoints[i]
            val seg = ReplayDomain.haversineMeters(prev.latitude, prev.longitude, cur.latitude, cur.longitude)
            if (i <= closestIdx) {
                completedDist += seg
            } else {
                remainingDist += seg
            }
        }

        val totalDist = completedDist + remainingDist
        val progress = if (totalDist > 0.0) (completedDist / totalDist).toFloat().coerceIn(0f, 1f) else 0f

        // Compute remaining elevation gain with 2.0m hysteresis to match GpxParser/GpxAnalytics
        var remainingGain = 0.0
        var anchor: Double? = referencePoints[closestIdx].altitudeMeters?.takeIf { it.isFinite() }
        for (i in (closestIdx + 1) until referencePoints.size) {
            val ele = referencePoints[i].altitudeMeters?.takeIf { it.isFinite() } ?: continue
            val prevAnchor = anchor
            if (prevAnchor == null) {
                anchor = ele
            } else {
                val delta = ele - prevAnchor
                if (abs(delta) >= ELEVATION_HYSTERESIS_M) {
                    if (delta > 0.0) remainingGain += delta
                    anchor = ele
                }
            }
        }

        val etaSec = estimateRemainingSeconds(
            remainingDistanceMeters = remainingDist,
            remainingElevationGainMeters = remainingGain,
            travelMode = travelMode,
            currentSpeedMps = currentSpeedMps,
        )

        return RouteProgress(
            closestIndex = closestIdx,
            progressFraction = progress,
            completedDistanceMeters = completedDist,
            remainingDistanceMeters = remainingDist,
            remainingElevationGainMeters = remainingGain,
            estimatedRemainingSeconds = etaSec,
        )
    }

    /**
     * Prefers a local forward search window around [lastMatchedIndex] so out-and-back
     * or figure-8 trails do not jump backwards across intersecting segments.
     */
    private fun findMatchedIndex(
        currentLat: Double,
        currentLon: Double,
        referencePoints: List<GpsTrackPoint>,
        lastMatchedIndex: Int?,
    ): Int {
        if (lastMatchedIndex != null && lastMatchedIndex in referencePoints.indices) {
            val lo = (lastMatchedIndex - 3).coerceAtLeast(0)
            val hi = (lastMatchedIndex + 25).coerceAtMost(referencePoints.lastIndex)
            var winIdx: Int = lastMatchedIndex
            var winDist = Double.MAX_VALUE
            for (i in lo..hi) {
                val pt = referencePoints[i]
                val d = ReplayDomain.haversineMeters(currentLat, currentLon, pt.latitude, pt.longitude)
                if (d < winDist) {
                    winDist = d
                    winIdx = i
                }
            }
            if (winDist <= 80.0) return winIdx
        }
        // On initial lock for a closed loop, prefer the start half when standing near the trailhead
        val searchEnd = if (lastMatchedIndex == null && referencePoints.size >= 6) {
            val first = referencePoints.first()
            val last = referencePoints.last()
            val startToEnd = ReplayDomain.haversineMeters(first.latitude, first.longitude, last.latitude, last.longitude)
            val distToStart = ReplayDomain.haversineMeters(currentLat, currentLon, first.latitude, first.longitude)
            val distToEnd = ReplayDomain.haversineMeters(currentLat, currentLon, last.latitude, last.longitude)
            if (startToEnd <= 80.0 && distToStart <= 80.0 && distToEnd <= 80.0) {
                referencePoints.size / 2
            } else {
                referencePoints.lastIndex
            }
        } else {
            referencePoints.lastIndex
        }
        var bestIdx = 0
        var bestDist = Double.MAX_VALUE
        for (i in 0..searchEnd) {
            val pt = referencePoints[i]
            val d = ReplayDomain.haversineMeters(currentLat, currentLon, pt.latitude, pt.longitude)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return bestIdx
    }
}
