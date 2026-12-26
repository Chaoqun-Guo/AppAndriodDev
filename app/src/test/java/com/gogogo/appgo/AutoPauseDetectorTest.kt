package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.AutoPauseDetector
import com.gogogo.appgo.domain.navigation.AutoPauseTransition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoPauseDetectorTest {

    @Test
    fun pausesAfterSustainedStationaryPeriodAndResumesOnMovement() {
        val detector = AutoPauseDetector()
        val lat = 39.9630
        val lon = 116.2825

        assertEquals(AutoPauseTransition.NONE, detector.evaluate(lat, lon, 0.1, 0L))
        assertEquals(AutoPauseTransition.NONE, detector.evaluate(lat + 0.00001, lon, 0.05, 10_000L))
        assertFalse(detector.isPaused)

        // Third stationary sample past 25s -> triggers PAUSED
        assertEquals(AutoPauseTransition.PAUSED, detector.evaluate(lat + 0.00002, lon, 0.0, 26_000L))
        assertTrue(detector.isPaused)

        // Small GPS jitter while paused stays paused
        assertEquals(AutoPauseTransition.NONE, detector.evaluate(lat + 0.00003, lon, 0.3, 35_000L))
        assertTrue(detector.isPaused)

        // Speed above resume threshold immediately resumes
        assertEquals(AutoPauseTransition.RESUMED, detector.evaluate(lat + 0.00003, lon, 1.2, 40_000L))
        assertFalse(detector.isPaused)
    }

    @Test
    fun slowClimbingDoesNotTriggerFalsePauseWhenDisplacing() {
        val detector = AutoPauseDetector()
        // Move ~11m north every 15s (slow steep hike, speed missing/null)
        assertEquals(AutoPauseTransition.NONE, detector.evaluate(39.9630, 116.2825, null, 0L))
        assertEquals(AutoPauseTransition.NONE, detector.evaluate(39.9631, 116.2825, null, 15_000L))
        assertEquals(AutoPauseTransition.NONE, detector.evaluate(39.9632, 116.2825, null, 30_000L))
        assertFalse(detector.isPaused)
    }

    @Test
    fun resumesByDisplacementEvenWithoutSpeedSignal() {
        val detector = AutoPauseDetector()
        assertEquals(AutoPauseTransition.NONE, detector.evaluate(39.9630, 116.2825, 0.0, 0L))
        assertEquals(AutoPauseTransition.NONE, detector.evaluate(39.9630, 116.2825, 0.0, 15_000L))
        assertEquals(AutoPauseTransition.PAUSED, detector.evaluate(39.9630, 116.2825, 0.0, 30_000L))
        // Move ~22m north with null speed -> resumes
        assertEquals(AutoPauseTransition.RESUMED, detector.evaluate(39.9632, 116.2825, null, 45_000L))
        assertFalse(detector.isPaused)
    }
}
