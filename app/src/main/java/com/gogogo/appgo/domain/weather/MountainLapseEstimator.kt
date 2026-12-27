package com.gogogo.appgo.domain.weather

import kotlin.math.pow

enum class SummitColdRisk { SAFE, COOL, WARN, DANGER }

data class SummitWeatherEstimate(
    val gainMeters: Int,
    val baseTempC: Float,
    val estimatedTempC: Float,
    val windChillC: Float,
    val estimatedWindMs: Float,
    val risk: SummitColdRisk,
)

/**
 * Pure offline mountain temperature & wind-chill estimator.
 * - Uses the International Standard Atmosphere (ISA) lapse rate: -6.5°C per 1,000m elevation gain.
 * - Applies Environment Canada / NOAA wind-chill index when temp <= 10°C and wind >= 1.34 m/s.
 * - Models modest exposed-ridge wind increase (+12% per 500m, capped at +60%).
 */
object MountainLapseEstimator {
    const val LAPSE_RATE_C_PER_KM = 6.5f

    fun estimate(
        baseTempC: Float,
        baseWindMs: Float,
        elevationGainMeters: Int,
    ): SummitWeatherEstimate {
        val safeGain = elevationGainMeters.coerceAtLeast(0)
        val deltaKm = safeGain / 1000f
        val summitTemp = baseTempC - LAPSE_RATE_C_PER_KM * deltaKm

        // Ridges/summits experience noticeably stronger wind than valley trailheads
        val ridgeMultiplier = (1f + (safeGain / 500f) * 0.12f).coerceIn(1f, 1.6f)
        val summitWindMs = baseWindMs.coerceAtLeast(0f) * ridgeMultiplier
        val windChill = computeWindChillC(summitTemp, summitWindMs)

        val risk = when {
            windChill <= -10f -> SummitColdRisk.DANGER
            windChill <= 0f -> SummitColdRisk.WARN
            windChill <= 10f -> SummitColdRisk.COOL
            else -> SummitColdRisk.SAFE
        }
        return SummitWeatherEstimate(
            gainMeters = safeGain,
            baseTempC = baseTempC,
            estimatedTempC = summitTemp,
            windChillC = windChill,
            estimatedWindMs = summitWindMs,
            risk = risk,
        )
    }

    /**
     * Environment Canada / NOAA wind chill formula (valid for T <= 10°C and wind >= 4.8 km/h).
     */
    fun computeWindChillC(tempC: Float, windMs: Float): Float {
        val windKmh = windMs * 3.6f
        if (tempC > 10f || windKmh < 4.8f) return tempC
        val vPow = windKmh.toDouble().pow(0.16).toFloat()
        return 13.12f + 0.6215f * tempC - 11.37f * vPow + 0.3965f * tempC * vPow
    }
}
