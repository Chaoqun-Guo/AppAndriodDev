package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.model.GpsTrackPoint
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt

enum class HikeDifficulty {
    EASY,
    MODERATE,
    HARD,
    EXPERT,
}

data class HikePlanEstimate(
    val difficulty: HikeDifficulty,
    val difficultyScore: Int,
    val naismithSeconds: Long,
    val toblerSeconds: Long,
    val maxSlopePercent: Double,
    val estimatedCaloriesKcal: Int,
    val recommendedWaterLiters: Double,
    val etaLocalTimeText: String?,
    val sunsetMarginMinutes: Int?, // negative => arrives after sunset
)

/**
 * Pure Kotlin outdoor hike difficulty, dual-model ETA (Naismith & Tobler),
 * energy/hydration supply planner, and sunset safety margin evaluator.
 */
object HikePlanner {

    fun evaluate(
        distanceMeters: Double,
        elevationGainMeters: Double,
        elevationLossMeters: Double,
        points: List<GpsTrackPoint> = emptyList(),
        userWeightKg: Int = 68,
        ambientTempC: Float? = null,
        sunsetTimeText: String? = null,
        nowLocalTime: LocalTime? = null,
    ): HikePlanEstimate {
        val distKm = (distanceMeters / 1000.0).coerceAtLeast(0.0)
        val gainM = elevationGainMeters.coerceAtLeast(0.0)
        val lossM = elevationLossMeters.coerceAtLeast(0.0)
        val weight = userWeightKg.coerceIn(35, 160).toDouble()

        // 1. Naismith's Rule: 5 km/h flat + 1 h per 600 m ascent
        val naismithHours = distKm / 5.0 + gainM / 600.0
        val naismithSec = (naismithHours * 3600.0).roundToInt().toLong().coerceAtLeast(0L)

        // 2. Tobler's Hiking Function (piecewise across track points or aggregate fallback)
        val toblerSec = computeToblerSeconds(points, distKm, gainM, lossM)

        // 3. Steepest segment grade (%) smoothed over >= 25 m segments to ignore GPS spikes
        val maxSlopePct = computeMaxSlopePercent(points)

        // 4. Difficulty score inspired by Shenandoah / outdoor effort formula:
        //    sqrt(gain_ft * 2 * distance_mi) scaled to 0..100+ with steepness bonus.
        val gainFt = gainM * 3.28084
        val distMi = distKm * 0.621371
        val rawShenandoah = kotlin.math.sqrt(gainFt * 2.0 * distMi)
        val slopeBonus = when {
            maxSlopePct >= 35.0 -> 20.0
            maxSlopePct >= 25.0 -> 12.0
            maxSlopePct >= 15.0 -> 5.0
            else -> 0.0
        }
        val score = (rawShenandoah * 0.55 + slopeBonus).roundToInt().coerceIn(0, 150)
        val difficulty = when {
            score < 25 -> HikeDifficulty.EASY
            score < 50 -> HikeDifficulty.MODERATE
            score < 80 -> HikeDifficulty.HARD
            else -> HikeDifficulty.EXPERT
        }

        // 5. Energy estimate (kcal): flat walking (~0.75 kcal/kg/km) + climbing work (~2.2 kcal/kg/100m) + descent (~0.6 kcal/kg/100m)
        val calories = (weight * (0.75 * distKm + 2.2 * (gainM / 100.0) + 0.6 * (lossM / 100.0)))
            .roundToInt()
            .coerceAtLeast(0)

        // 6. Hydration recommendation (L): baseline 0.5 L/hr using Tobler time, scaled by temperature
        val effHours = (toblerSec / 3600.0).coerceAtLeast(0.25)
        val tempFactor = when {
            ambientTempC == null -> 1.0
            ambientTempC >= 30f -> 1.40
            ambientTempC >= 24f -> 1.20
            ambientTempC <= 5f -> 0.90
            else -> 1.0
        }
        val waterL = (effHours * 0.5 * tempFactor)
            .let { ((it * 10.0).roundToInt() / 10.0) }
            .coerceAtLeast(0.3)

        // 7. ETA & Sunset safety margin
        val etaTime = if (nowLocalTime != null && toblerSec > 0L) {
            nowLocalTime.plusSeconds(toblerSec)
        } else null
        val etaText = etaTime?.let { "%02d:%02d".format(it.hour, it.minute) }
        val sunsetMarginMin = if (nowLocalTime != null && !sunsetTimeText.isNullOrBlank()) {
            parseHourMinute(sunsetTimeText)?.let { sunset ->
                val sunsetSec = sunset.toSecondOfDay().toLong()
                val finishSec = nowLocalTime.toSecondOfDay().toLong() + toblerSec
                ((sunsetSec - finishSec) / 60L).toInt()
            }
        } else null

        return HikePlanEstimate(
            difficulty = difficulty,
            difficultyScore = score,
            naismithSeconds = naismithSec,
            toblerSeconds = toblerSec,
            maxSlopePercent = maxSlopePct,
            estimatedCaloriesKcal = calories,
            recommendedWaterLiters = waterL,
            etaLocalTimeText = etaText,
            sunsetMarginMinutes = sunsetMarginMin,
        )
    }

    private fun computeToblerSeconds(
        points: List<GpsTrackPoint>,
        fallbackDistKm: Double,
        fallbackGainM: Double,
        fallbackLossM: Double,
    ): Long {
        if (points.size >= 2) {
            var totalHours = 0.0
            for (i in 1 until points.size) {
                val p0 = points[i - 1]
                val p1 = points[i]
                val d = haversineMeters(p0.latitude, p0.longitude, p1.latitude, p1.longitude)
                if (d < 0.5 || !d.isFinite()) continue
                val dEle = if (p0.altitudeMeters != null && p1.altitudeMeters != null) {
                    (p1.altitudeMeters - p0.altitudeMeters).coerceIn(-d * 0.6, d * 0.6)
                } else 0.0
                val slope = dEle / d
                val speedKmh = (6.0 * exp(-3.5 * abs(slope + 0.05))).coerceIn(0.8, 6.5)
                totalHours += (d / 1000.0) / speedKmh
            }
            if (totalHours > 0.0) return (totalHours * 3600.0).roundToInt().toLong()
        }
        val netSlope = if (fallbackDistKm > 0.05) ((fallbackGainM - fallbackLossM) / (fallbackDistKm * 1000.0)).coerceIn(-0.4, 0.4) else 0.0
        val speedKmh = (6.0 * exp(-3.5 * abs(netSlope + 0.05))).coerceIn(1.0, 6.0)
        return ((fallbackDistKm / speedKmh) * 3600.0).roundToInt().toLong().coerceAtLeast(0L)
    }

    private fun computeMaxSlopePercent(points: List<GpsTrackPoint>): Double {
        if (points.size < 2) return 0.0
        var maxPct = 0.0
        var accDist = 0.0
        var startAlt: Double? = points.first().altitudeMeters
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val cur = points[i]
            val d = haversineMeters(prev.latitude, prev.longitude, cur.latitude, cur.longitude)
            if (!d.isFinite() || d <= 0.0) continue
            accDist += d
            if (accDist >= 25.0) {
                val curAlt = cur.altitudeMeters
                if (startAlt != null && curAlt != null) {
                    val grade = (abs(curAlt - startAlt) / accDist) * 100.0
                    if (grade <= 85.0) maxPct = max(maxPct, grade)
                }
                accDist = 0.0
                startAlt = cur.altitudeMeters
            }
        }
        return maxPct
    }

    private fun parseHourMinute(text: String): LocalTime? {
        val parts = text.trim().split(":")
        if (parts.size < 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return LocalTime.of(h, m)
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
            kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
            kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
        val c = 2 * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt((1 - a).coerceAtLeast(0.0)))
        return r * c
    }
}
