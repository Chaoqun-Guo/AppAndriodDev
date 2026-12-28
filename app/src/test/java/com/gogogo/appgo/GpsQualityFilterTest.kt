package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.GpsFilterResult
import com.gogogo.appgo.domain.navigation.GpsQualityFilter
import com.gogogo.appgo.model.GpsTrackPoint
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsQualityFilterTest {

    @Test
    fun evaluate_rejectsLowAccuracySpikeAndStationaryJitter() {
        val prev = GpsTrackPoint(39.9496, 116.3312, 50.0, 1000L, 1.2)

        // Too inaccurate (±80m > 28m)
        val badAcc = GpsTrackPoint(39.9497, 116.3313, 50.0, 5000L, 1.2)
        assertTrue(GpsQualityFilter.evaluate(badAcc, 80f, prev) is GpsFilterResult.Reject)

        // Sloppy indoor/cell fix (±35m > 28m)
        assertTrue(GpsQualityFilter.evaluate(badAcc, 35f, prev) is GpsFilterResult.Reject)

        // Teleport spike (~1.1 km in 2 seconds -> ~550 m/s)
        val spike = GpsTrackPoint(39.9596, 116.3312, 50.0, 3000L, 1.0)
        assertTrue(GpsQualityFilter.evaluate(spike, 10f, prev) is GpsFilterResult.Reject)

        // Short teleport jump (~44m in 1s -> 44 m/s > 35 m/s)
        val shortSpike = GpsTrackPoint(39.9500, 116.3312, 50.0, 2000L, 1.0)
        assertTrue(GpsQualityFilter.evaluate(shortSpike, 10f, prev) is GpsFilterResult.Reject)

        // Stationary jitter (< 1.8m in 3 seconds)
        val jitter = GpsTrackPoint(39.949605, 116.331205, 50.0, 4000L, 0.1)
        assertTrue(GpsQualityFilter.evaluate(jitter, 8f, prev) is GpsFilterResult.Reject)

        // Accuracy-circle wander (~7m move under ±20m accuracy -> 7 < 9m)
        val wander = GpsTrackPoint(39.94966, 116.3312, 50.0, 6000L, 0.5)
        assertTrue(GpsQualityFilter.evaluate(wander, 20f, prev) is GpsFilterResult.Reject)

        // Valid outdoor step (~11m in 5 seconds)
        val good = GpsTrackPoint(39.9497, 116.3312, 51.0, 6000L, 2.2)
        assertTrue(GpsQualityFilter.evaluate(good, 8f, prev) is GpsFilterResult.Accept)
    }

    @Test
    fun shouldAcceptLocationUpdate_prefersFreshGpsOverNetwork() {
        // Fresh GPS fix (2s old) must NOT be overwritten by NETWORK fix
        assertTrue(
            !GpsQualityFilter.shouldAcceptLocationUpdate(
                candidateIsGps = false,
                candidateAccuracy = 25f,
                currentIsGps = true,
                currentAccuracy = 5f,
                currentAgeMillis = 2_000L,
            )
        )
        // Stale GPS fix (20s old) allows NETWORK fallback
        assertTrue(
            GpsQualityFilter.shouldAcceptLocationUpdate(
                candidateIsGps = false,
                candidateAccuracy = 25f,
                currentIsGps = true,
                currentAccuracy = 5f,
                currentAgeMillis = 20_000L,
            )
        )
        // GPS candidate always wins
        assertTrue(
            GpsQualityFilter.shouldAcceptLocationUpdate(
                candidateIsGps = true,
                candidateAccuracy = 10f,
                currentIsGps = true,
                currentAccuracy = 5f,
                currentAgeMillis = 1_000L,
            )
        )
    }
}
