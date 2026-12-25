package com.gogogo.appgo.domain.weather

import java.time.Instant
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

data class MoonPhaseInfo(
    val phaseFraction: Double, // 0 = new moon, 0.5 = full moon
    val illuminationPercent: Int,
    val phaseName: String,
    val emoji: String,
    val nightHikeHint: String,
)

/**
 * Pure astronomical math for lunar phase, illumination, and outdoor golden hour windows.
 * Zero network or third-party SDK dependencies.
 */
object MoonPhaseCalculator {
    private const val SYNODIC_MONTH_DAYS = 29.53058867
    // Reference new moon: 2000-01-06 18:14:00 UTC
    private val REF_NEW_MOON_MS = Instant.parse("2000-01-06T18:14:00Z").toEpochMilli()
    private const val DAY_MS = 86_400_000.0

    fun compute(epochMillis: Long): MoonPhaseInfo {
        val daysSinceRef = (epochMillis - REF_NEW_MOON_MS) / DAY_MS
        var cycle = (daysSinceRef % SYNODIC_MONTH_DAYS) / SYNODIC_MONTH_DAYS
        if (cycle < 0.0) cycle += 1.0

        val illumination = (((1.0 - cos(2.0 * PI * cycle)) / 2.0) * 100.0).roundToInt().coerceIn(0, 100)
        val (name, emoji) = when {
            cycle < 0.0625 || cycle >= 0.9375 -> "新月" to "🌑"
            cycle < 0.1875 -> "蛾眉月" to "🌒"
            cycle < 0.3125 -> "上弦月" to "🌓"
            cycle < 0.4375 -> "盈凸月" to "🌔"
            cycle < 0.5625 -> "满月" to "🌕"
            cycle < 0.6875 -> "亏凸月" to "🌖"
            cycle < 0.8125 -> "下弦月" to "🌗"
            else -> "残月" to "🌘"
        }
        val hint = when {
            illumination >= 70 -> "月光明亮，夜爬/露营环境佳"
            illumination >= 30 -> "中等月光，建议携带头灯"
            else -> "月光微弱，夜行请备足头灯与备用电池"
        }
        return MoonPhaseInfo(
            phaseFraction = cycle,
            illuminationPercent = illumination,
            phaseName = name,
            emoji = emoji,
            nightHikeHint = hint,
        )
    }

    /** Returns morning and evening golden hour windows (+/- 60 minutes from sunrise/sunset). */
    fun formatGoldenHourWindow(sunriseHHmm: String, sunsetHHmm: String): Pair<String, String>? {
        val sr = parseMinutes(sunriseHHmm) ?: return null
        val ss = parseMinutes(sunsetHHmm) ?: return null
        val morning = "${formatMinutes(sr)}–${formatMinutes((sr + 60).coerceAtMost(1439))}"
        val evening = "${formatMinutes((ss - 60).coerceAtLeast(0))}–${formatMinutes(ss)}"
        return morning to evening
    }

    private fun parseMinutes(raw: String): Int? {
        val parts = raw.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    private fun formatMinutes(total: Int): String = "%02d:%02d".format(total / 60, total % 60)
}
