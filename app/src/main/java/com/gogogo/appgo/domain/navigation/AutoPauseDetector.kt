package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.domain.replay.ReplayDomain

enum class AutoPauseTransition {
    NONE,
    PAUSED,
    RESUMED,
}

/**
 * Pure hysteresis-based stationary detector for automatic GPS recording pause/resume.
 * Design intent: avoids false pauses during slow climbs and avoids flapping when standing
 * still with typical GPS drift (5–10 m).
 */
class AutoPauseDetector(
    private val pauseSpeedThresholdMps: Double = 0.45,
    private val resumeSpeedThresholdMps: Double = 0.85,
    private val pauseDisplacementMeters: Double = 8.0,
    private val resumeDisplacementMeters: Double = 12.0,
    private val minStationaryDurationMillis: Long = 25_000L,
    private val minStationarySamples: Int = 3,
) {
    var isPaused: Boolean = false
        private set

    private var anchorLat: Double? = null
    private var anchorLon: Double? = null
    private var stationarySinceMillis: Long? = null
    private var stationarySamples: Int = 0

    fun reset() {
        isPaused = false
        anchorLat = null
        anchorLon = null
        stationarySinceMillis = null
        stationarySamples = 0
    }

    fun evaluate(
        latitude: Double,
        longitude: Double,
        speedMps: Double?,
        timestampMillis: Long,
    ): AutoPauseTransition {
        val aLat = anchorLat
        val aLon = anchorLon
        if (aLat == null || aLon == null) {
            anchorLat = latitude
            anchorLon = longitude
            stationarySinceMillis = timestampMillis
            stationarySamples = 1
            return AutoPauseTransition.NONE
        }

        val disp = ReplayDomain.haversineMeters(aLat, aLon, latitude, longitude)
        val effSpeed = speedMps?.takeIf { it.isFinite() && it >= 0.0 }

        if (isPaused) {
            val movingBySpeed = effSpeed != null && effSpeed >= resumeSpeedThresholdMps
            val movingByDisp = disp >= resumeDisplacementMeters
            if (movingBySpeed || movingByDisp) {
                isPaused = false
                anchorLat = latitude
                anchorLon = longitude
                stationarySinceMillis = timestampMillis
                stationarySamples = 1
                return AutoPauseTransition.RESUMED
            }
            return AutoPauseTransition.NONE
        }

        val looksMoving = (effSpeed != null && effSpeed >= pauseSpeedThresholdMps) || disp >= pauseDisplacementMeters
        if (looksMoving) {
            anchorLat = latitude
            anchorLon = longitude
            stationarySinceMillis = timestampMillis
            stationarySamples = 1
            return AutoPauseTransition.NONE
        }

        stationarySamples += 1
        val since = stationarySinceMillis ?: timestampMillis
        if (stationarySinceMillis == null) stationarySinceMillis = since
        if (stationarySamples >= minStationarySamples && (timestampMillis - since) >= minStationaryDurationMillis) {
            isPaused = true
            return AutoPauseTransition.PAUSED
        }
        return AutoPauseTransition.NONE
    }
}
