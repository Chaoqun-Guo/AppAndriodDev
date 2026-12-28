package com.gogogo.appgo.domain.stats

import com.gogogo.appgo.model.GpsLogFileItem
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class HeatmapDay(
    val date: LocalDate,
    val distanceMeters: Double,
    val tripCount: Int,
    /** 0 = no activity, 1..4 = intensity quartile. */
    val level: Int,
    val isFuture: Boolean,
)

data class ActivityHeatmapReport(
    /** Column-major list of weeks (oldest -> newest), each containing 7 days (Mon..Sun). */
    val weeks: List<List<HeatmapDay>>,
    val activeDays: Int,
    val currentStreakDays: Int,
    val longestStreakDays: Int,
    val maxDailyDistanceMeters: Double,
)

/**
 * Pure offline 12-week hiking activity calendar heatmap & streak calculator.
 */
object ActivityHeatmap {

    fun build(
        files: List<GpsLogFileItem>,
        weeksCount: Int = 12,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): ActivityHeatmapReport {
        val dailyDist = HashMap<LocalDate, Double>()
        val dailyCount = HashMap<LocalDate, Int>()
        files.forEach { f ->
            if (f.createdAtMillis <= 0L) return@forEach
            val d = Instant.ofEpochMilli(f.createdAtMillis).atZone(zoneId).toLocalDate()
            dailyDist[d] = (dailyDist[d] ?: 0.0) + f.totalDistanceMeters
            dailyCount[d] = (dailyCount[d] ?: 0) + 1
        }

        val currentMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val startMonday = currentMonday.minusWeeks((weeksCount - 1).toLong())
        val maxDist = (0 until weeksCount * 7).maxOfOrNull { offset ->
            dailyDist[startMonday.plusDays(offset.toLong())] ?: 0.0
        } ?: 0.0

        val weeks = (0 until weeksCount).map { w ->
            (0 until 7).map { d ->
                val date = startMonday.plusDays((w * 7 + d).toLong())
                val dist = dailyDist[date] ?: 0.0
                val count = dailyCount[date] ?: 0
                val level = when {
                    count <= 0 -> 0
                    maxDist <= 10.0 -> 2
                    dist >= maxDist * 0.75 -> 4
                    dist >= maxDist * 0.45 -> 3
                    dist >= maxDist * 0.20 -> 2
                    else -> 1
                }
                HeatmapDay(
                    date = date,
                    distanceMeters = dist,
                    tripCount = count,
                    level = level,
                    isFuture = date.isAfter(today),
                )
            }
        }

        val allDays = weeks.flatten().filterNot { it.isFuture }
        val activeDays = allDays.count { it.tripCount > 0 }
        var longest = 0
        var run = 0
        allDays.forEach { day ->
            if (day.tripCount > 0) {
                run++
                if (run > longest) longest = run
            } else {
                run = 0
            }
        }
        var currentStreak = 0
        var cursor = today
        if ((dailyCount[cursor] ?: 0) == 0) cursor = cursor.minusDays(1)
        while ((dailyCount[cursor] ?: 0) > 0) {
            currentStreak++
            cursor = cursor.minusDays(1)
        }

        return ActivityHeatmapReport(
            weeks = weeks,
            activeDays = activeDays,
            currentStreakDays = currentStreak,
            longestStreakDays = longest,
            maxDailyDistanceMeters = maxDist,
        )
    }
}
