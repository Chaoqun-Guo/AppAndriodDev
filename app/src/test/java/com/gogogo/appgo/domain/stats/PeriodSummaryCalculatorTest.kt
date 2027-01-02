package com.gogogo.appgo.domain.stats

import com.gogogo.appgo.model.GpsLogFileItem
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class PeriodSummaryCalculatorTest {

    private fun item(name: String, date: LocalDate, distM: Double, gainM: Double, durS: Long) = GpsLogFileItem(
        name = name,
        createdAtMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() + 3600_000L,
        lastModifiedMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() + 3600_000L,
        sizeBytes = 1000L,
        totalDistanceMeters = distM,
        totalElevationGainMeters = gainM,
        durationSeconds = durS,
    )

    @Test
    fun aggregatesMonthQuarterYearAndAllProperly() {
        val now = LocalDate.of(2027, 2, 15).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val tracks = listOf(
            item("empty.gpx", LocalDate.of(2027, 2, 10), 0.0, 0.0, 0L),
            item("2026_hike.gpx", LocalDate.of(2026, 12, 20), 10_000.0, 500.0, 7200L),
            item("jan_hike.gpx", LocalDate.of(2027, 1, 10), 12_000.0, 700.0, 9000L),
            item("feb_run.gpx", LocalDate.of(2027, 2, 5), 5_000.0, 120.0, 1800L),
        )
        val month = PeriodSummaryCalculator.summarize(tracks, SummaryPeriod.MONTH, now, ZoneOffset.UTC, isZh = true)
        assertEquals(1, month.trackCount)
        assertEquals(5_000.0, month.totalDistanceMeters, 1e-6)

        val quarter = PeriodSummaryCalculator.summarize(tracks, SummaryPeriod.QUARTER, now, ZoneOffset.UTC, isZh = false)
        assertEquals(2, quarter.trackCount)
        assertEquals(17_000.0, quarter.totalDistanceMeters, 1e-6)
        assertEquals("jan_hike", quarter.longestTrackName)
        assertEquals(820.0, quarter.totalElevationGainMeters, 1e-6)

        val all = PeriodSummaryCalculator.summarize(tracks, SummaryPeriod.ALL, now, ZoneOffset.UTC, isZh = true)
        assertEquals(3, all.trackCount)
        assertEquals(27_000.0, all.totalDistanceMeters, 1e-6)

        assertEquals(4, month.trendBuckets.size)
        assertEquals(5_000.0, month.trendBuckets[0].second, 1e-6)

        assertEquals(3, quarter.trendBuckets.size)
        assertEquals(12_000.0, quarter.trendBuckets[0].second, 1e-6)
        assertEquals(5_000.0, quarter.trendBuckets[1].second, 1e-6)
        assertEquals(0.0, quarter.trendBuckets[2].second, 1e-6)

        val year = PeriodSummaryCalculator.summarize(tracks, SummaryPeriod.YEAR, now, ZoneOffset.UTC, isZh = true)
        assertEquals(12, year.trendBuckets.size)
        assertEquals(12_000.0, year.trendBuckets[0].second, 1e-6)

        assertEquals(3, all.trendBuckets.size)
        assertEquals("26/12", all.trendBuckets[0].first)
        assertEquals("27/02", all.trendBuckets[2].first)
    }
}
