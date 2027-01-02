package com.gogogo.appgo.domain.navigation

import kotlin.math.abs

/**
 * Pure Kotlin heading fusion combining rotation-vector compass with GPS course-over-ground bearing.
 * When moving briskly (>= 1.2 m/s, ~4.3 km/h) GPS bearing resists magnetometer interference from
 * car frames, power lines, and vertical phone mounts; when stationary or moving slowly, the
 * compass responds immediately for orientation checks.
 */
object HeadingFusion {
    const val MIN_GPS_SPEED_MPS = 1.2f
    const val FULL_GPS_SPEED_MPS = 3.0f
    const val SMOOTHING_ALPHA_RESPONSIVE = 0.45f

    fun normalizeDegrees(degrees: Float): Float {
        if (!degrees.isFinite()) return 0f
        var norm = degrees % 360f
        if (norm < 0f) norm += 360f
        return norm
    }

    fun signedAngleDelta(fromDeg: Float, toDeg: Float): Float {
        var delta = (toDeg - fromDeg) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return delta
    }

    fun blendAngles(baseDeg: Float, targetDeg: Float, targetWeight: Float): Float {
        val w = targetWeight.coerceIn(0f, 1f)
        return normalizeDegrees(baseDeg + signedAngleDelta(baseDeg, targetDeg) * w)
    }

    /**
     * Computes the target display heading in degrees `[0, 360)`.
     */
    fun fuseHeading(
        compassDeg: Float?,
        gpsBearingDeg: Float?,
        gpsSpeedMps: Float?,
        gpsBearingFresh: Boolean,
    ): Float? {
        val validCompass = compassDeg?.takeIf { it.isFinite() }?.let(::normalizeDegrees)
        val validGps = if (gpsBearingFresh && gpsBearingDeg != null && gpsBearingDeg.isFinite()) {
            normalizeDegrees(gpsBearingDeg)
        } else null
        val speed = gpsSpeedMps?.takeIf { it.isFinite() && it >= 0f } ?: 0f

        if (validGps != null && speed >= MIN_GPS_SPEED_MPS) {
            if (validCompass == null) return validGps
            val t = ((speed - MIN_GPS_SPEED_MPS) / (FULL_GPS_SPEED_MPS - MIN_GPS_SPEED_MPS)).coerceIn(0f, 1f)
            val gpsWeight = 0.55f + 0.35f * t // 0.55 at walking speed -> 0.90 when cycling/driving
            return blendAngles(validCompass, validGps, gpsWeight)
        }
        return validCompass ?: validGps
    }

    /**
     * Applies responsive circular low-pass smoothing, snapping directly on large turns (>= 70 deg)
     * so rapid reversals feel instant rather than dragging slowly behind.
     */
    fun smoothHeading(
        previousDeg: Float?,
        targetDeg: Float,
        alpha: Float = SMOOTHING_ALPHA_RESPONSIVE,
    ): Float {
        val normTarget = normalizeDegrees(targetDeg)
        if (previousDeg == null || !previousDeg.isFinite()) return normTarget
        val delta = signedAngleDelta(previousDeg, normTarget)
        if (abs(delta) >= 70f) return normTarget
        return normalizeDegrees(previousDeg + delta * alpha.coerceIn(0.05f, 1f))
    }
}
