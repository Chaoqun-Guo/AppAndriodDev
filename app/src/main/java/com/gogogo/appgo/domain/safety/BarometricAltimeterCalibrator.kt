package com.gogogo.appgo.domain.safety

import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

/**
 * Pure offline ICAO International Standard Atmosphere barometric altimeter calibrator.
 * Supports calibrating local QNH sea-level pressure from either a known trailhead elevation
 * or a weather forecast QNH value.
 */
object BarometricAltimeterCalibrator {
    const val STANDARD_SEA_LEVEL_HPA = 1013.25
    const val MIN_VALID_QNH_HPA = 870.0
    const val MAX_VALID_QNH_HPA = 1085.0

    private const val LAPSE_EXP = 5.25588
    private const val INV_LAPSE_EXP = 0.190263
    private const val BARO_COEFF = 2.25577e-5
    private const val SCALE_HEIGHT_M = 44330.0

    fun altitudeFromPressure(
        pressureHpa: Double,
        seaLevelHpa: Double = STANDARD_SEA_LEVEL_HPA,
    ): Double? {
        if (!pressureHpa.isFinite() || !seaLevelHpa.isFinite()) return null
        if (pressureHpa <= 50.0 || seaLevelHpa <= 50.0) return null
        val ratio = pressureHpa / seaLevelHpa
        return SCALE_HEIGHT_M * (1.0 - ratio.pow(INV_LAPSE_EXP))
    }

    fun seaLevelPressureFromKnownAltitude(
        measuredPressureHpa: Double,
        knownAltitudeMeters: Double,
    ): Double? {
        if (!measuredPressureHpa.isFinite() || !knownAltitudeMeters.isFinite()) return null
        if (measuredPressureHpa <= 50.0) return null
        val base = 1.0 - BARO_COEFF * knownAltitudeMeters
        if (base <= 0.1) return null
        val qnh = measuredPressureHpa / base.pow(LAPSE_EXP)
        if (!qnh.isFinite()) return null
        return qnh.coerceIn(MIN_VALID_QNH_HPA, MAX_VALID_QNH_HPA)
    }

    fun isCustomCalibrated(qnhHpa: Double): Boolean =
        abs(qnhHpa - STANDARD_SEA_LEVEL_HPA) >= 0.1

    fun formatQnh(qnhHpa: Double): String =
        String.format(Locale.US, "%.1f hPa", qnhHpa)
}
