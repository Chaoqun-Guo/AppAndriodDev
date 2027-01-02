package com.gogogo.appgo.data

import com.gogogo.appgo.model.GpsTrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvTrackExporterTest {

    @Test
    fun exportsHeaderRowsAndCumulativeDistance() {
        val detail = GpxTrackDetail(
            fileName = "sample.gpx",
            trackName = "Sample",
            points = listOf(
                GpsTrackPoint(39.9000, 116.4000, 50.0, 1_700_000_000_000L, 1.5, heartRateBpm = 130),
                GpsTrackPoint(39.9010, 116.4000, 55.25, 1_700_000_060_000L, 1.85),
            ),
            waypoints = emptyList(),
            totalDistanceMeters = 111.0,
            durationSeconds = 60L,
            startTimeMillis = 1_700_000_000_000L,
            endTimeMillis = 1_700_000_060_000L,
            elevationGainMeters = 5.25,
            elevationLossMeters = 0.0,
            minElevationMeters = 50.0,
            maxElevationMeters = 55.25,
            averageSpeedMps = 1.67,
            maxSpeedMps = 1.85,
            averagePaceSecondsPerKm = 600,
        )
        val lines = CsvTrackExporter.toCsv(detail).trim().lines()
        assertEquals(3, lines.size)
        assertEquals("index,timestamp_iso,latitude,longitude,altitude_m,speed_mps,heart_rate_bpm,cumulative_distance_m", lines[0])
        assertTrue(lines[1].startsWith("0,2023-11-14T22:13:20Z,39.9000000,116.4000000,50.00,1.500,130,0.00"))
        assertTrue(lines[2].contains(",55.25,1.850,,111."))
    }
}
