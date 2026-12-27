package com.gogogo.appgo.domain.share

import com.gogogo.appgo.data.GpxTrackDetail
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.model.WaypointCategory
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class TrackReportFormatterTest {

    private fun sampleDetail(): GpxTrackDetail {
        val zone = ZoneId.of("Asia/Shanghai")
        val startMs = ZonedDateTime.of(2026, 12, 27, 8, 30, 0, 0, zone).toInstant().toEpochMilli()
        val endMs = startMs + 7200_000L
        val pts = (0..10).map { i ->
            GpsTrackPoint(
                latitude = 39.98 + i * 0.002,
                longitude = 116.18 + i * 0.001,
                altitudeMeters = 100.0 + i * 35.0,
                timestampMillis = startMs + i * 600_000L,
                speedMps = 1.1,
                heartRateBpm = 130 + i * 2,
            )
        }
        return GpxTrackDetail(
            fileName = "xiangshan.gpx",
            trackName = "香山环线",
            points = pts,
            waypoints = listOf(
                GpsWaypoint(
                    name = "观景台",
                    category = WaypointCategory.VIEW,
                    note = "视野开阔",
                    latitude = 39.99,
                    longitude = 116.185,
                    altitudeMeters = 240.0,
                    timestampMillis = startMs + 3600_000L,
                ),
            ),
            totalDistanceMeters = 8450.0,
            durationSeconds = 7200L,
            startTimeMillis = startMs,
            endTimeMillis = endMs,
            elevationGainMeters = 350.0,
            elevationLossMeters = 20.0,
            minElevationMeters = 100.0,
            maxElevationMeters = 450.0,
            averageSpeedMps = 1.17,
            maxSpeedMps = 1.8,
            averagePaceSecondsPerKm = 852,
        )
    }

    @Test
    fun formatsChineseMetricReportWithTelemetryAndWaypoints() {
        val report = TrackReportFormatter.format(
            detail = sampleDetail(),
            unitSystem = UnitSystem.METRIC,
            isZh = true,
            zoneId = ZoneId.of("Asia/Shanghai"),
        )
        assertTrue(report.contains("【AppGo 徒步行程简报】香山环线"))
        assertTrue(report.contains("8.45 km"))
        assertTrue(report.contains("+350 m / -20 m"))
        assertTrue(report.contains("心率统计"))
        assertTrue(report.contains("观景台 — 视野开阔"))
        assertTrue(report.contains("openstreetmap.org"))
    }

    @Test
    fun formatsEnglishImperialReport() {
        val report = TrackReportFormatter.format(
            detail = sampleDetail(),
            unitSystem = UnitSystem.IMPERIAL,
            isZh = false,
            zoneId = ZoneId.of("Asia/Shanghai"),
        )
        assertTrue(report.contains("[AppGo Trip Summary] 香山环线"))
        assertTrue(report.contains("5.25 mi"))
        assertTrue(report.contains("ft"))
        assertTrue(report.contains("/mi"))
        assertTrue(report.contains("Heart Rate:"))
    }
}
