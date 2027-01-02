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

enum class AltitudeSourceMode {
    BARO_MANUAL,
    BARO_MSL,
    BARO_GPS,
    GPS,
    BARO_RAW,
    NONE,
}

data class ResolvedAltitude(
    val altitudeMeters: Double?,
    val mode: AltitudeSourceMode,
)

/**
 * Single source of truth for prioritizing barometric and GNSS altitude fixes,
 * shared by foreground [com.gogogo.appgo.ui.AppViewModel] and background
 * [com.gogogo.appgo.service.GpsRecordingService].
 */
object BarometricAltitudeResolver {
    fun resolve(
        pressureFresh: Boolean,
        pressureHpa: Float?,
        manualQnhHpa: Double?,
        seaLevelPressureHpa: Float?,
        baroOffsetMeters: Double?,
        trustedGpsAltitudeMeters: Double?,
    ): ResolvedAltitude {
        val rawBaroAlt = if (pressureFresh && pressureHpa != null && pressureHpa.isFinite()) {
            BarometricAltimeterCalibrator.altitudeFromPressure(pressureHpa.toDouble())
        } else null
        val validMsl = seaLevelPressureHpa?.takeIf { it.isFinite() && it in 900f..1100f }
        return when {
            pressureFresh && pressureHpa != null && manualQnhHpa != null -> {
                val alt = BarometricAltimeterCalibrator.altitudeFromPressure(pressureHpa.toDouble(), manualQnhHpa)
                ResolvedAltitude(
                    altitudeMeters = alt ?: rawBaroAlt,
                    mode = if (alt != null) AltitudeSourceMode.BARO_MANUAL else AltitudeSourceMode.BARO_RAW,
                )
            }
            pressureFresh && pressureHpa != null && validMsl != null -> {
                val alt = BarometricAltimeterCalibrator.altitudeFromPressure(pressureHpa.toDouble(), validMsl.toDouble())
                ResolvedAltitude(
                    altitudeMeters = alt ?: rawBaroAlt,
                    mode = if (alt != null) AltitudeSourceMode.BARO_MSL else AltitudeSourceMode.BARO_RAW,
                )
            }
            rawBaroAlt != null && baroOffsetMeters != null && baroOffsetMeters.isFinite() ->
                ResolvedAltitude(rawBaroAlt + baroOffsetMeters, AltitudeSourceMode.BARO_GPS)
            trustedGpsAltitudeMeters != null && trustedGpsAltitudeMeters.isFinite() ->
                ResolvedAltitude(trustedGpsAltitudeMeters, AltitudeSourceMode.GPS)
            rawBaroAlt != null ->
                ResolvedAltitude(rawBaroAlt, AltitudeSourceMode.BARO_RAW)
            else ->
                ResolvedAltitude(null, AltitudeSourceMode.NONE)
        }
    }
}
