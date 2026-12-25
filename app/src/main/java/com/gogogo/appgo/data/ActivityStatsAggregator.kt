package com.gogogo.appgo.data

import com.gogogo.appgo.model.GpsLogFileItem
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

data class ActivityPeriodBucket(
    val label: String,
    val distanceMeters: Double,
    val elevationGainMeters: Double,
    val durationSeconds: Long,
    val tripCount: Int,
)

/**
 * Pure local aggregator for History weekly / monthly distance & climb trend charts.
 */
object ActivityStatsAggregator {
    private val weekLabelFmt = DateTimeFormatter.ofPattern("MM/dd")

    fun aggregateWeekly(
        files: List<GpsLogFileItem>,
        weeksCount: Int = 6,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<ActivityPeriodBucket> {
        val currentMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val buckets = (weeksCount - 1 downTo 0).map { offset ->
            val start = currentMonday.minusWeeks(offset.toLong())
            val end = start.plusDays(6)
            val matched = files.filter { item ->
                if (item.createdAtMillis <= 0L) return@filter false
                val date = Instant.ofEpochMilli(item.createdAtMillis).atZone(zoneId).toLocalDate()
                !date.isBefore(start) && !date.isAfter(end)
            }
            ActivityPeriodBucket(
                label = start.format(weekLabelFmt),
                distanceMeters = matched.sumOf { it.totalDistanceMeters },
                elevationGainMeters = matched.sumOf { it.totalElevationGainMeters },
                durationSeconds = matched.sumOf { it.durationSeconds },
                tripCount = matched.size,
            )
        }
        return buckets
    }

    fun aggregateMonthly(
        files: List<GpsLogFileItem>,
        monthsCount: Int = 6,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<ActivityPeriodBucket> {
        val currentYm = YearMonth.from(today)
        return (monthsCount - 1 downTo 0).map { offset ->
            val ym = currentYm.minusMonths(offset.toLong())
            val matched = files.filter { item ->
                if (item.createdAtMillis <= 0L) return@filter false
                val dateYm = YearMonth.from(
                    Instant.ofEpochMilli(item.createdAtMillis).atZone(zoneId).toLocalDate()
                )
                dateYm == ym
            }
            ActivityPeriodBucket(
                label = "${ym.monthValue}月",
                distanceMeters = matched.sumOf { it.totalDistanceMeters },
                elevationGainMeters = matched.sumOf { it.totalElevationGainMeters },
                durationSeconds = matched.sumOf { it.durationSeconds },
                tripCount = matched.size,
            )
        }
    }
}
