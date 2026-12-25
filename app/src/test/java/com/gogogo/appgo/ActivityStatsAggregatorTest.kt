package com.gogogo.appgo

import com.gogogo.appgo.data.ActivityStatsAggregator
import com.gogogo.appgo.model.GpsLogFileItem
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ActivityStatsAggregatorTest {

    private val zone = ZoneId.of("UTC")

    private fun fakeItem(name: String, date: LocalDate, dist: Double, gain: Double): GpsLogFileItem {
        val millis = date.atStartOfDay(zone).plusHours(9).toInstant().toEpochMilli()
        return GpsLogFileItem(
            name = name,
            sizeBytes = 1024L,
            createdAtMillis = millis,
            lastModifiedMillis = millis,
            totalDistanceMeters = dist,
            totalElevationGainMeters = gain,
            durationSeconds = 3600L,
        )
    }

    @Test
    fun aggregateWeekly_groupsLastSixWeeksCorrectly() {
        val today = LocalDate.of(2026, 12, 25) // Friday; week starts 2026-12-21
        val files = listOf(
            fakeItem("a.gpx", LocalDate.of(2026, 12, 23), 8000.0, 400.0),
            fakeItem("b.gpx", LocalDate.of(2026, 12, 25), 5000.0, 250.0),
            fakeItem("c.gpx", LocalDate.of(2026, 12, 15), 10000.0, 600.0), // previous week
        )
        val result = ActivityStatsAggregator.aggregateWeekly(files, weeksCount = 6, today = today, zoneId = zone)
        assertEquals(6, result.size)
        assertEquals("12/21", result.last().label)
        assertEquals(13000.0, result.last().distanceMeters, 0.1)
        assertEquals(650.0, result.last().elevationGainMeters, 0.1)
        assertEquals(2, result.last().tripCount)
        assertEquals(10000.0, result[4].distanceMeters, 0.1)
        assertEquals(1, result[4].tripCount)
    }

    @Test
    fun aggregateMonthly_groupsLastSixMonthsCorrectly() {
        val today = LocalDate.of(2026, 12, 25)
        val files = listOf(
            fakeItem("a.gpx", LocalDate.of(2026, 12, 10), 12000.0, 500.0),
            fakeItem("b.gpx", LocalDate.of(2026, 11, 20), 6000.0, 200.0),
        )
        val result = ActivityStatsAggregator.aggregateMonthly(files, monthsCount = 6, today = today, zoneId = zone)
        assertEquals(6, result.size)
        assertEquals("12月", result.last().label)
        assertEquals(12000.0, result.last().distanceMeters, 0.1)
        assertEquals("11月", result[4].label)
        assertEquals(6000.0, result[4].distanceMeters, 0.1)
    }
}
