package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.TrackCleaner
import com.gogogo.appgo.model.GpsTrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackCleanerTest {

    @Test
    fun removesImpossibleSpikeAndDuplicateWhileKeepingEndpoints() {
        val t = 1_798_000_000_000L
        val pts = listOf(
            GpsTrackPoint(39.9000, 116.3000, 50.0, t, 1.5),
            GpsTrackPoint(39.9000, 116.3000, 50.0, t + 1_000L, 0.0), // duplicate
            GpsTrackPoint(39.9500, 116.3500, 50.0, t + 2_000L, 50.0), // ~7km jump in 1s -> spike!
            GpsTrackPoint(39.9002, 116.3000, 51.0, t + 15_000L, 1.5), // valid
            GpsTrackPoint(39.9004, 116.3000, 52.0, t + 30_000L, 1.5), // end
        )
        val res = TrackCleaner.clean(pts)
        assertEquals(3, res.cleanedPoints.size)
        assertEquals(1, res.removedSpikes)
        assertEquals(1, res.removedDuplicates)
        assertEquals(0, res.repairedAltitudeSpikes)
        assertEquals(pts.first(), res.cleanedPoints.first())
        assertEquals(pts.last(), res.cleanedPoints.last())
    }

    @Test
    fun repairsSingleAndBurstAltitudeSpikesWithoutMovingCoordinates() {
        val t = 1_798_000_000_000L
        val alts = listOf(50.0, 51.0, 50.0, -208.0, 52.0, 53.0, -208.0, -208.0, 55.0, 56.0, 57.0)
        val pts = alts.mapIndexed { idx, alt ->
            GpsTrackPoint(39.9000 + idx * 0.0002, 116.3000, alt, t + idx * 10_000L, 1.5)
        }
        val res = TrackCleaner.clean(pts)
        assertEquals(pts.size, res.cleanedPoints.size)
        assertEquals(3, res.repairedAltitudeSpikes)
        assertTrue(res.hasActionableFixes)
        // Repaired points interpolate smoothly around 50..56m and keep exact coordinates
        assertEquals(51.0, res.cleanedPoints[3].altitudeMeters!!, 0.5)
        assertEquals(pts[3].latitude, res.cleanedPoints[3].latitude, 1e-9)
        assertTrue(res.cleanedPoints.all { it.altitudeMeters!! in 49.0..58.0 })
    }

    @Test
    fun repairsLongColdStartBurstAndZeroDropoutsWhileKeepingDepressions() {
        val t = 1_798_000_000_000L
        // Mirrors real S23 indoor cold-start burst + 0.0m dropouts
        val alts = listOf(
            -155.0, -155.0, 0.0, 0.0, -156.0, -159.0, -178.0, -179.0,
            46.8, 44.7, 39.7, -180.5, 42.8, 40.0, 0.0, 40.9, 42.6, 42.8, 43.2, 0.0, 43.4, 43.5, 43.3, 42.9,
        )
        val pts = alts.mapIndexed { idx, alt ->
            GpsTrackPoint(39.9000 + idx * 0.0002, 116.3000, alt, t + idx * 10_000L, 1.5)
        }
        val res = TrackCleaner.clean(pts)
        assertEquals(11, res.repairedAltitudeSpikes)
        assertTrue(res.cleanedPoints.all { it.altitudeMeters!! in 39.0..48.0 })

        // Real depression track (e.g., Turpan -145m) must remain completely untouched
        val depPts = (0 until 15).map { i ->
            GpsTrackPoint(42.7 + i * 0.0002, 89.2, -145.0 + (i % 4), t + i * 10_000L, 1.2)
        }
        val depRes = TrackCleaner.clean(depPts)
        assertEquals(0, depRes.repairedAltitudeSpikes)
    }

    @Test
    fun bimodalCorruptedTrackDoesNotErasePositiveOutdoorPoints() {
        val t = 1_798_000_000_000L
        // Mirrors heavily corrupted indoor track where -180m outnumbers +45m fixes
        val alts = listOf(
            44.3, 43.0, -179.5, -180.1, -181.3, -183.3, 101.3, -182.4, -182.9, -182.2,
            44.5, 39.8, 38.5, -183.8, 44.9, 46.1, -183.7, -182.8, 47.3, -182.8, -184.8, -182.9, 43.0,
        )
        val pts = alts.mapIndexed { idx, alt ->
            GpsTrackPoint(39.9000 + idx * 0.0002, 116.3000, alt, t + idx * 10_000L, 1.5)
        }
        val res = TrackCleaner.clean(pts)
        // Must NOT wipe out the valid +45m..+101m readings down to -180m
        assertTrue(res.cleanedPoints.maxOf { it.altitudeMeters!! } >= 45.0)
    }

    @Test
    fun doesNotAlterLegitimateSteadyMountainClimb() {
        val t = 1_798_000_000_000L
        val pts = (0 until 20).map { i ->
            GpsTrackPoint(39.9000 + i * 0.0005, 116.3000, 100.0 + i * 12.0, t + i * 30_000L, 1.2)
        }
        val res = TrackCleaner.clean(pts)
        assertEquals(0, res.removedSpikes)
        assertEquals(0, res.removedDuplicates)
        assertEquals(0, res.repairedAltitudeSpikes)
        assertEquals(false, res.hasActionableFixes)
    }
}
