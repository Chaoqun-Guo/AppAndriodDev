package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.data.GpxAnalytics
import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.model.GpsTrackPoint
import kotlin.math.abs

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
 * and Naismith's Rule remaining hiking ETA.
 */
object RouteProgressCalculator {

    private const val ELEVATION_HYSTERESIS_M = 2.0

    fun compute(
        currentLat: Double,
        currentLon: Double,
        referencePoints: List<GpsTrackPoint>,
    ): RouteProgress? {
        if (referencePoints.size < 2) return null

        var closestIdx = 0
        var bestDist = Double.MAX_VALUE
        for (i in referencePoints.indices) {
            val pt = referencePoints[i]
            val d = ReplayDomain.haversineMeters(currentLat, currentLon, pt.latitude, pt.longitude)
            if (d < bestDist) {
                bestDist = d
                closestIdx = i
            }
        }

        var completedDist = 0.0
        var remainingDist = 0.0
        for (i in 1 until referencePoints.size) {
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

        val etaSec = GpxAnalytics.estimateNaismithSeconds(remainingDist, remainingGain)

        return RouteProgress(
            closestIndex = closestIdx,
            progressFraction = progress,
            completedDistanceMeters = completedDist,
            remainingDistanceMeters = remainingDist,
            remainingElevationGainMeters = remainingGain,
            estimatedRemainingSeconds = etaSec,
        )
    }
}
