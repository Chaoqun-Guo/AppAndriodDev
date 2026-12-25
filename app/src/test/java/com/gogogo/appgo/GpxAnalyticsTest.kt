package com.gogogo.appgo

import com.gogogo.appgo.data.GpxAnalytics
import com.gogogo.appgo.model.GpsTrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxAnalyticsTest {

    @Test
    fun computeKmSplits_splitsIntoFullAndPartialSegments() {
        // ~0.009 deg latitude ~= 1.00 km
        val base = 1_798_000_000_000L
        val pts = listOf(
            GpsTrackPoint(39.9000, 116.3000, 100.0, base, 2.0),
            GpsTrackPoint(39.9095, 116.3000, 115.0, base + 480_000L, 2.0), // ~1.05 km in 8m
            GpsTrackPoint(39.9140, 116.3000, 110.0, base + 720_000L, 2.0), // ~0.50 km in 4m
        )
        val splits = GpxAnalytics.computeKmSplits(pts)
        assertEquals(2, splits.size)
        assertEquals(1, splits[0].splitIndex)
        assertTrue(splits[0].distanceMeters in 1000.0..1120.0)
        assertEquals(480L, splits[0].durationSeconds)
        assertNotNull(splits[0].paceSecondsPerKm)
        assertEquals(15.0, splits[0].elevationGainMeters, 0.01)

        assertEquals(2, splits[1].splitIndex)
        assertTrue(splits[1].distanceMeters in 450.0..550.0)
        assertEquals(5.0, splits[1].elevationLossMeters, 0.01)
    }

    @Test
    fun buildCumulativeSeries_accumulatesMonotonically() {
        val pts = listOf(
            GpsTrackPoint(39.9000, 116.3000, 100.0, 0L, 0.0),
            GpsTrackPoint(39.9010, 116.3000, 101.0, 1000L, 1.0),
            GpsTrackPoint(39.9020, 116.3000, 102.0, 2000L, 1.0),
        )
        val series = GpxAnalytics.buildCumulativeSeries(pts)
        assertEquals(3, series.size)
        assertEquals(0.0, series[0].cumulativeDistanceMeters, 1e-6)
        assertTrue(series[1].cumulativeDistanceMeters > 100.0)
        assertTrue(series[2].cumulativeDistanceMeters > series[1].cumulativeDistanceMeters)
    }

    @Test
    fun computeHrZones_bucketsValuesAccurately() {
        val pts = listOf(
            GpsTrackPoint(39.9, 116.3, 100.0, 1L, null, heartRateBpm = 110), // Z1
            GpsTrackPoint(39.9, 116.3, 100.0, 2L, null, heartRateBpm = 130), // Z2
            GpsTrackPoint(39.9, 116.3, 100.0, 3L, null, heartRateBpm = 150), // Z3
            GpsTrackPoint(39.9, 116.3, 100.0, 4L, null, heartRateBpm = 170), // Z4
            GpsTrackPoint(39.9, 116.3, 100.0, 5L, null, heartRateBpm = 185), // Z5
        )
        val zones = GpxAnalytics.computeHrZones(pts)
        assertEquals(5, zones.size)
        zones.forEach { bucket ->
            assertEquals(1, bucket.count)
            assertEquals(0.2f, bucket.ratio, 1e-4f)
        }
    }

    @Test
    fun estimateNaismithSeconds_appliesFlatAndClimbRule() {
        // 10 km flat -> 2h (7200s); +600m climb -> +1h (3600s); total = 10800s (3h)
        assertEquals(10_800L, GpxAnalytics.estimateNaismithSeconds(10_000.0, 600.0))
        assertEquals("3h", GpxAnalytics.formatCompactDuration(10_800L))
        // 5 km + 300m -> 1h + 0.5h = 1h 30m
        assertEquals(5_400L, GpxAnalytics.estimateNaismithSeconds(5_000.0, 300.0))
        assertEquals("1h 30m", GpxAnalytics.formatCompactDuration(5_400L))
        // Tiny track returns null
        assertEquals(null, GpxAnalytics.estimateNaismithSeconds(10.0, 0.0))
    }
}
