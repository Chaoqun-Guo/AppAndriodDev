package com.gogogo.appgo.domain.stats

import com.gogogo.appgo.model.GpsLogFileItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ActivityHeatmapTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun track(date: LocalDate, dist: Double): GpsLogFileItem {
        val ms = date.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        return GpsLogFileItem(
            name = "${date}.gpx",
            createdAtMillis = ms,
            lastModifiedMillis = ms,
            sizeBytes = 1024L,
            totalDistanceMeters = dist,
            totalElevationGainMeters = 50.0,
            durationSeconds = 1800L,
        )
    }

    @Test
    fun computesActiveDaysStreaksAndIntensityLevels() {
        val today = LocalDate.of(2026, 12, 28)
        val files = listOf(
            track(today, 12_000.0),
            track(today.minusDays(1), 6_000.0),
            track(today.minusDays(2), 3_000.0),
            track(today.minusDays(10), 1_000.0),
        )
        val report = ActivityHeatmap.build(files, weeksCount = 12, today = today, zoneId = zone)
        assertEquals(12, report.weeks.size)
        assertEquals(4, report.activeDays)
        assertEquals(3, report.currentStreakDays)
        assertEquals(3, report.longestStreakDays)

        val todayCell = report.weeks.flatten().first { it.date == today }
        assertEquals(4, todayCell.level)
        val smallCell = report.weeks.flatten().first { it.date == today.minusDays(10) }
        assertEquals(1, smallCell.level)
        assertTrue(report.weeks.flatten().none { it.date.isAfter(today) && it.tripCount > 0 })
    }
}
