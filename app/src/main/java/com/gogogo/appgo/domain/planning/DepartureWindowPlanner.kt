package com.gogogo.appgo.domain.planning

import kotlin.math.roundToInt

enum class DepartureRisk {
    SAFE,
    TIGHT,
    NIGHT,
}

data class DepartureWindowResult(
    val departureMinutes: Int,
    val estimatedDurationMinutes: Int,
    val etaMinutes: Int,
    val sunsetMarginMinutes: Int?,
    val summitTempC: Float?,
    val risk: DepartureRisk,
    val recommendedDepartureMinutes: Int?,
) {
    val departureClock: String get() = formatClock(departureMinutes)
    val etaClock: String get() = formatClock(etaMinutes)
    val recommendedClock: String? get() = recommendedDepartureMinutes?.let(::formatClock)

    companion object {
        fun formatClock(totalMinutes: Int): String {
            val wrapped = ((totalMinutes % 1440) + 1440) % 1440
            return "%02d:%02d".format(wrapped / 60, wrapped % 60)
        }
    }
}

/**
 * Pure offline departure-window planner using Naismith's rule (5 km/h + 600 m/h climb),
 * ISA lapse rate (-0.65 °C / 100 m), and local sunrise/sunset times.
 */
object DepartureWindowPlanner {
    private const val HORIZONTAL_KM_PER_HOUR = 5.0
    private const val CLIMB_M_PER_HOUR = 600.0
    private const val LAPSE_RATE_C_PER_100M = 0.65
    private const val TIGHT_MARGIN_MINUTES = 60
    private const val SAFE_BUFFER_MINUTES = 90

    fun parseClockMinutes(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.trim().split(":")
        if (parts.size < 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun estimateDurationMinutes(distanceMeters: Double, elevationGainMeters: Double): Int {
        val distKm = (distanceMeters.coerceAtLeast(0.0)) / 1000.0
        val gainM = elevationGainMeters.coerceAtLeast(0.0)
        val hours = distKm / HORIZONTAL_KM_PER_HOUR + gainM / CLIMB_M_PER_HOUR
        return (hours * 60.0).roundToInt().coerceAtLeast(15)
    }

    fun evaluate(
        distanceMeters: Double,
        elevationGainMeters: Double,
        departureMinutes: Int,
        sunriseClock: String?,
        sunsetClock: String?,
        baseTempC: Float? = null,
        baseElevationMeters: Double? = null,
        maxElevationMeters: Double? = null,
    ): DepartureWindowResult {
        val durMin = estimateDurationMinutes(distanceMeters, elevationGainMeters)
        val etaMin = departureMinutes + durMin
        val sunriseMin = parseClockMinutes(sunriseClock)
        val sunsetMin = parseClockMinutes(sunsetClock)
        val sunsetMargin = sunsetMin?.let { it - etaMin }

        val risk = when {
            sunsetMargin == null -> DepartureRisk.SAFE
            sunsetMargin < 0 -> DepartureRisk.NIGHT
            sunsetMargin < TIGHT_MARGIN_MINUTES -> DepartureRisk.TIGHT
            else -> DepartureRisk.SAFE
        }

        val summitTemp = if (baseTempC != null && baseTempC.isFinite() &&
            baseElevationMeters != null && maxElevationMeters != null &&
            maxElevationMeters > baseElevationMeters
        ) {
            val deltaM = maxElevationMeters - baseElevationMeters
            (baseTempC - (deltaM / 100.0) * LAPSE_RATE_C_PER_100M).toFloat()
        } else {
            baseTempC
        }

        val recommended = if (sunsetMin != null) {
            val latestSafe = sunsetMin - durMin - SAFE_BUFFER_MINUTES
            val floor = sunriseMin ?: (6 * 60)
            // Snap down to 30-min grid; keep within 04:00..16:00
            val snapped = ((latestSafe / 30) * 30)
            when {
                snapped < 4 * 60 -> 4 * 60
                snapped < floor -> maxOf(4 * 60, floor)
                snapped > 16 * 60 -> 16 * 60
                else -> snapped
            }
        } else {
            null
        }

        return DepartureWindowResult(
            departureMinutes = departureMinutes,
            estimatedDurationMinutes = durMin,
            etaMinutes = etaMin,
            sunsetMarginMinutes = sunsetMargin,
            summitTempC = summitTemp,
            risk = risk,
            recommendedDepartureMinutes = recommended,
        )
    }
}
