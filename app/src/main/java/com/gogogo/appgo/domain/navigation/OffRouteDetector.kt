package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.model.GpsTrackPoint
import kotlin.math.cos
import kotlin.math.sqrt

data class OffRouteEvaluation(
    val distanceMeters: Double,
    val isOffRoute: Boolean,
    val nearestSegmentIndex: Int,
)

/**
 * Computes perpendicular point-to-polyline distance in meters for GPX
 * reference-route navigation and off-route alerting (FR-09 / FR-10).
 */
object OffRouteDetector {

    fun evaluate(
        latitude: Double,
        longitude: Double,
        referencePoints: List<GpsTrackPoint>,
        thresholdMeters: Double = 20.0,
    ): OffRouteEvaluation? {
        if (referencePoints.isEmpty()) return null
        if (referencePoints.size == 1) {
            val only = referencePoints.first()
            val dist = pointToPointMeters(latitude, longitude, only.latitude, only.longitude)
            return OffRouteEvaluation(
                distanceMeters = dist,
                isOffRoute = dist > thresholdMeters,
                nearestSegmentIndex = 0,
            )
        }

        var minDist = Double.MAX_VALUE
        var bestSeg = 0
        for (i in 0 until referencePoints.lastIndex) {
            val a = referencePoints[i]
            val b = referencePoints[i + 1]
            val d = pointToSegmentMeters(latitude, longitude, a.latitude, a.longitude, b.latitude, b.longitude)
            if (d < minDist) {
                minDist = d
                bestSeg = i
            }
        }
        return OffRouteEvaluation(
            distanceMeters = minDist,
            isOffRoute = minDist > thresholdMeters,
            nearestSegmentIndex = bestSeg,
        )
    }

    private fun pointToPointMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val meanLatRad = Math.toRadians((lat1 + lat2) / 2.0)
        val dx = (lon2 - lon1) * 111_320.0 * cos(meanLatRad)
        val dy = (lat2 - lat1) * 110_540.0
        return sqrt(dx * dx + dy * dy)
    }

    internal fun pointToSegmentMeters(
        lat: Double,
        lon: Double,
        latA: Double,
        lonA: Double,
        latB: Double,
        lonB: Double,
    ): Double {
        val meanLatRad = Math.toRadians((lat + latA + latB) / 3.0)
        val scaleX = 111_320.0 * cos(meanLatRad)
        val scaleY = 110_540.0

        val px = lon * scaleX
        val py = lat * scaleY
        val ax = lonA * scaleX
        val ay = latA * scaleY
        val bx = lonB * scaleX
        val by = latB * scaleY

        val abx = bx - ax
        val aby = by - ay
        val abLenSq = abx * abx + aby * aby
        if (abLenSq <= 1e-6) {
            val dx = px - ax
            val dy = py - ay
            return sqrt(dx * dx + dy * dy)
        }
        val t = (((px - ax) * abx) + ((py - ay) * aby)) / abLenSq
        val clamped = t.coerceIn(0.0, 1.0)
        val closestX = ax + abx * clamped
        val closestY = ay + aby * clamped
        val dx = px - closestX
        val dy = py - closestY
        return sqrt(dx * dx + dy * dy)
    }
}
