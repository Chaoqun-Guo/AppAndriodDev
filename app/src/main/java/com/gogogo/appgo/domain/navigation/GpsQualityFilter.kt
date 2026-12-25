package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.model.GpsTrackPoint

sealed class GpsFilterResult {
    data object Accept : GpsFilterResult()
    data class Reject(val reason: String) : GpsFilterResult()
}

/**
 * Filters out poor-accuracy fixes, impossible teleport spikes ("fly-away" lines
 * in canyons/tunnels), and tiny stationary jitter during automatic GPX recording.
 */
object GpsQualityFilter {
    const val DEFAULT_MAX_ACCURACY_METERS = 45f
    const val DEFAULT_MAX_SPEED_MPS = 35.0 // 126 km/h — guards against GPS teleport spikes
    const val DEFAULT_MIN_MOVE_METERS = 1.5

    fun evaluate(
        candidate: GpsTrackPoint,
        accuracyMeters: Float?,
        previous: GpsTrackPoint?,
        maxAccuracyMeters: Float = DEFAULT_MAX_ACCURACY_METERS,
        maxSpeedMps: Double = DEFAULT_MAX_SPEED_MPS,
        minMoveMeters: Double = DEFAULT_MIN_MOVE_METERS,
    ): GpsFilterResult {
        if (!candidate.latitude.isFinite() || !candidate.longitude.isFinite()) {
            return GpsFilterResult.Reject("无效坐标")
        }
        if (accuracyMeters != null && accuracyMeters.isFinite() && accuracyMeters > maxAccuracyMeters) {
            return GpsFilterResult.Reject("精度过低（±${accuracyMeters.toInt()}m）")
        }
        if (previous != null) {
            val dist = ReplayDomain.haversineMeters(
                previous.latitude,
                previous.longitude,
                candidate.latitude,
                candidate.longitude,
            )
            val dtMillis = candidate.timestampMillis - previous.timestampMillis
            if (dtMillis > 0L) {
                val impliedSpeed = dist / (dtMillis / 1000.0)
                if (dist > 50.0 && impliedSpeed > maxSpeedMps) {
                    return GpsFilterResult.Reject("疑似飞点（跳变 ${dist.toInt()}m）")
                }
            }
            if (dist < minMoveMeters && dtMillis in 1..15_000L) {
                return GpsFilterResult.Reject("静止微抖动（${"%.1f".format(dist)}m）")
            }
        }
        return GpsFilterResult.Accept
    }
}
