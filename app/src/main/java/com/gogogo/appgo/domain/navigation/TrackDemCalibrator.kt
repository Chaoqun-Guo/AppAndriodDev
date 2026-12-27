package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.model.GpsTrackPoint

data class DemBackfillResult(
    val calibratedPoints: List<GpsTrackPoint>,
    val updatedCount: Int,
    val totalCount: Int,
    val offlineHitCount: Int,
    val networkHitCount: Int,
    val beforeMinAlt: Double?,
    val beforeMaxAlt: Double?,
    val afterMinAlt: Double?,
    val afterMaxAlt: Double?,
)

/**
 * Pure helper that applies ground-elevation DEM lookups to GPX track points
 * while preserving coordinates, timestamps, speed, pressure, and heart rate untouched.
 */
object TrackDemCalibrator {

    fun applyElevations(
        points: List<GpsTrackPoint>,
        demElevations: List<Double?>,
        offlineHitCount: Int = 0,
        networkHitCount: Int = 0,
    ): DemBackfillResult {
        val calibrated = ArrayList<GpsTrackPoint>(points.size)
        var updated = 0
        points.forEachIndexed { idx, pt ->
            val demAlt = demElevations.getOrNull(idx)?.takeIf { it.isFinite() }
            if (demAlt != null) {
                calibrated.add(pt.copy(altitudeMeters = demAlt))
                updated++
            } else {
                calibrated.add(pt)
            }
        }
        val beforeAlts = points.mapNotNull { it.altitudeMeters?.takeIf(Double::isFinite) }
        val afterAlts = calibrated.mapNotNull { it.altitudeMeters?.takeIf(Double::isFinite) }
        return DemBackfillResult(
            calibratedPoints = calibrated,
            updatedCount = updated,
            totalCount = points.size,
            offlineHitCount = offlineHitCount,
            networkHitCount = networkHitCount,
            beforeMinAlt = beforeAlts.minOrNull(),
            beforeMaxAlt = beforeAlts.maxOrNull(),
            afterMinAlt = afterAlts.minOrNull(),
            afterMaxAlt = afterAlts.maxOrNull(),
        )
    }
}
