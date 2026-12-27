package com.gogogo.appgo.domain.weather

import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

data class SolarPosition(
    val azimuthDegrees: Float,
    val elevationDegrees: Float,
    val isDaylight: Boolean,
)

/**
 * Pure offline NOAA-style solar position calculator (accurate to ~0.5–1° anywhere on Earth).
 * Used to overlay a live sun marker on the compass rim for instant magnetometer sanity checks
 * and afternoon shade/exposure awareness in the backcountry.
 */
object SolarBearingCalculator {

    fun compute(
        latitudeDeg: Double,
        longitudeDeg: Double,
        epochMillis: Long,
    ): SolarPosition {
        val jd = epochMillis / 86_400_000.0 + 2_440_587.5
        val d = jd - 2_451_545.0 // days since J2000.0

        val meanLong = normalizeDeg(280.460 + 0.9856474 * d)
        val meanAnom = Math.toRadians(normalizeDeg(357.528 + 0.9856003 * d))
        val eclipticLong = Math.toRadians(
            meanLong + 1.915 * sin(meanAnom) + 0.020 * sin(2.0 * meanAnom)
        )
        val obliquity = Math.toRadians(23.439 - 0.0000004 * d)

        val rightAscension = Math.toDegrees(
            atan2(cos(obliquity) * sin(eclipticLong), cos(eclipticLong))
        )
        val declination = asin(sin(obliquity) * sin(eclipticLong))

        // Greenwich Mean Sidereal Time in degrees
        val gmst = normalizeDeg(280.46061837 + 360.98564736629 * d)
        val hourAngleDeg = normalizeSignedDeg(gmst + longitudeDeg - rightAscension)
        val ha = Math.toRadians(hourAngleDeg)
        val lat = Math.toRadians(latitudeDeg.coerceIn(-89.9, 89.9))

        val sinAlt = sin(lat) * sin(declination) + cos(lat) * cos(declination) * cos(ha)
        val elevationRad = asin(sinAlt.coerceIn(-1.0, 1.0))
        val elevationDeg = Math.toDegrees(elevationRad).toFloat()

        val y = -sin(ha)
        val x = tan(declination) * cos(lat) - sin(lat) * cos(ha)
        val azimuthDeg = normalizeDeg(Math.toDegrees(atan2(y, x))).toFloat()

        return SolarPosition(
            azimuthDegrees = azimuthDeg,
            elevationDegrees = elevationDeg,
            isDaylight = elevationDeg > -0.833f,
        )
    }

    private fun normalizeDeg(deg: Double): Double {
        val m = deg % 360.0
        return if (m < 0.0) m + 360.0 else m
    }

    private fun normalizeSignedDeg(deg: Double): Double {
        val m = normalizeDeg(deg)
        return if (m > 180.0) m - 360.0 else m
    }
}
