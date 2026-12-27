package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.model.GpsTrackPoint
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackDemCalibratorTest {

    @Test
    fun replacesOnlyMatchedDemElevationsAndPreservesAllTelemetry() {
        val t = 1_798_000_000_000L
        val pts = listOf(
            GpsTrackPoint(39.90, 116.30, -182.0, t, 1.4, pressureHpa = 1015.2f, heartRateBpm = 128),
            GpsTrackPoint(39.91, 116.31, 101.0, t + 10_000L, 1.6, pressureHpa = 1015.0f, heartRateBpm = 132),
            GpsTrackPoint(39.92, 116.32, 46.0, t + 20_000L, 1.5, pressureHpa = 1014.9f, heartRateBpm = 130),
        )
        val result = TrackDemCalibrator.applyElevations(
            points = pts,
            demElevations = listOf(43.2, 44.8, null),
            offlineHitCount = 2,
            networkHitCount = 0,
        )
        assertEquals(2, result.updatedCount)
        assertEquals(3, result.totalCount)
        assertEquals(43.2, result.calibratedPoints[0].altitudeMeters!!, 1e-6)
        assertEquals(44.8, result.calibratedPoints[1].altitudeMeters!!, 1e-6)
        assertEquals(46.0, result.calibratedPoints[2].altitudeMeters!!, 1e-6) // kept original
        // Telemetry untouched
        assertEquals(39.90, result.calibratedPoints[0].latitude, 1e-9)
        assertEquals(1015.2f, result.calibratedPoints[0].pressureHpa!!, 1e-4f)
        assertEquals(128, result.calibratedPoints[0].heartRateBpm)
        // Before / after bounds
        assertEquals(-182.0, result.beforeMinAlt!!, 1e-6)
        assertEquals(101.0, result.beforeMaxAlt!!, 1e-6)
        assertEquals(43.2, result.afterMinAlt!!, 1e-6)
        assertEquals(46.0, result.afterMaxAlt!!, 1e-6)
    }
}
