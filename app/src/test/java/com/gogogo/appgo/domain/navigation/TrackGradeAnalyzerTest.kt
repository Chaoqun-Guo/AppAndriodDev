package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.model.GpsTrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackGradeAnalyzerTest {

    private fun linePoints(steps: Int, dLat: Double, startAlt: Double, dAlt: Double): List<GpsTrackPoint> =
        (0..steps).map { i ->
            GpsTrackPoint(
                latitude = 39.9 + i * dLat,
                longitude = 116.3,
                altitudeMeters = startAlt + i * dAlt,
                timestampMillis = 1_700_000_000_000L + i * 5_000L,
                speedMps = 1.0,
            )
        }

    @Test
    fun returnsNoDataWhenFewerThanTwoAltitudePoints() {
        val report = TrackGradeAnalyzer.analyze(
            listOf(GpsTrackPoint(39.9, 116.3, altitudeMeters = null, timestampMillis = 1L, speedMps = null))
        )
        assertFalse(report.hasAltitudeData)
        assertTrue(report.buckets.isEmpty())
    }

    @Test
    fun detectsFlatTrackInFlatBucket() {
        // ~111m per 0.001 deg lat
        val pts = linePoints(steps = 10, dLat = 0.0005, startAlt = 100.0, dAlt = 0.0)
        val report = TrackGradeAnalyzer.analyze(pts)
        assertTrue(report.hasAltitudeData)
        assertEquals(0f, report.maxUphillGradePercent, 0.01f)
        val flat = report.buckets.first { it.band == GradeBand.FLAT }
        assertEquals(1f, flat.fraction, 0.01f)
    }

    @Test
    fun detectsModerateClimbAndComputesAvgGrade() {
        // Each step ~55.6m north, +5.56m up -> ~10% grade (MODERATE)
        val pts = linePoints(steps = 10, dLat = 0.0005, startAlt = 100.0, dAlt = 5.56)
        val report = TrackGradeAnalyzer.analyze(pts)
        assertTrue(report.hasAltitudeData)
        assertTrue(report.avgClimbGradePercent in 8.5f..11.5f)
        assertTrue(report.maxUphillGradePercent in 8.5f..11.5f)
        assertEquals(0.0, report.downhillMeters, 0.1)
        val mod = report.buckets.first { it.band == GradeBand.MODERATE }
        assertTrue("Expected majority in MODERATE band, got ${mod.fraction}", mod.fraction > 0.9f)
    }

    @Test
    fun clampsAltitudeSpikeSoAvgClimbNeverExceedsMaxUphill() {
        // Huge noisy spike (+300m over ~55m) must clamp grade to 60% and keep avg <= max
        val pts = linePoints(steps = 4, dLat = 0.0005, startAlt = 100.0, dAlt = 300.0)
        val report = TrackGradeAnalyzer.analyze(pts)
        assertTrue(report.hasAltitudeData)
        assertEquals(60f, report.maxUphillGradePercent, 0.01f)
        assertTrue("avgClimb=${report.avgClimbGradePercent} must be <= maxUp=${report.maxUphillGradePercent}",
            report.avgClimbGradePercent <= report.maxUphillGradePercent + 0.01f)
    }
}
