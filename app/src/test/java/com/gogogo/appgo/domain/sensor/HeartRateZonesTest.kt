package com.gogogo.appgo.domain.sensor

import com.gogogo.appgo.model.GpsTrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeartRateZonesTest {

    @Test
    fun returnsNullWhenInsufficientHeartRateData() {
        val noHr = listOf(
            GpsTrackPoint(39.9, 116.3, 50.0, 1000L, 1.0, null, null),
            GpsTrackPoint(39.9001, 116.3, 50.0, 6000L, 1.0, null, null),
        )
        assertNull(HeartRateZones.analyze(noHr, age = 30))
    }

    @Test
    fun bucketsZonesProperlyAndCapsLargeGaps() {
        // age 30 => Tanaka maxHr = round(208 - 21) = 187 bpm
        // Z1 <112, Z2 112..130, Z3 131..149, Z4 150..167, Z5 >=168
        val maxHr = HeartRateZones.estimateMaxHrTanaka(30)
        assertEquals(187, maxHr)

        val base = 1_700_000_000_000L
        val points = listOf(
            GpsTrackPoint(39.9, 116.3, 50.0, base, 1.0, null, 100),            // start
            GpsTrackPoint(39.9001, 116.3, 50.0, base + 10_000L, 1.0, null, 120), // +10s Z2
            GpsTrackPoint(39.9002, 116.3, 50.0, base + 20_000L, 1.0, null, 140), // +10s Z3
            GpsTrackPoint(39.9003, 116.3, 50.0, base + 30_000L, 1.0, null, 160), // +10s Z4
            GpsTrackPoint(39.9004, 116.3, 50.0, base + 500_000L, 1.0, null, 175),// huge gap capped to 60s Z5
        )
        val report = HeartRateZones.analyze(points, age = 30)
        assertNotNull(report)
        report!!
        assertEquals(90L, report.totalDurationSeconds)
        assertEquals(10L, report.zones[1].durationSeconds)
        assertEquals(10L, report.zones[2].durationSeconds)
        assertEquals(10L, report.zones[3].durationSeconds)
        assertEquals(60L, report.zones[4].durationSeconds)
        assertEquals(100, report.minBpm)
        assertEquals(175, report.maxBpm)
        assertTrue(report.avgBpm in 135..142)
    }
}
