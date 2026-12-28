package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.AltitudeSmoother
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AltitudeSmootherTest {

    @Test
    fun push_rejectsSingleSpikeOutlierAndSmoothsJitter() {
        val smoother = AltitudeSmoother(windowSize = 5, emaAlpha = 0.25, maxSingleStepMeters = 25.0)
        // Baseline ~100m
        var alt = 0.0
        repeat(5) { alt = smoother.push(100.0 + (if (it % 2 == 0) 0.4 else -0.4)) }
        assertTrue(abs(alt - 100.0) < 1.0)

        // Sudden GPS glitch to 0.0m -> should NOT crash altitude down below 95m!
        val afterGlitch = smoother.push(0.0)
        assertTrue("Expected smoothed alt near 100m after glitch, got $afterGlitch", afterGlitch > 95.0)

        // Another spike upward to 250m -> stays clamped near 100m
        val afterUpSpike = smoother.push(250.0)
        assertTrue("Expected smoothed alt near 100m after up-spike, got $afterUpSpike", afterUpSpike < 110.0)
    }

    @Test
    fun push_convergesSmoothlyOnRealClimb() {
        val smoother = AltitudeSmoother(windowSize = 5, emaAlpha = 0.3, maxSingleStepMeters = 25.0)
        smoother.push(100.0)
        var alt = 100.0
        for (i in 1..20) {
            alt = smoother.push(100.0 + i * 2.0) // steady climb to 140m
        }
        assertTrue("Expected climbed alt > 125m, got $alt", alt > 125.0)
    }

    @Test
    fun shouldTrustAltitudeFix_rejectsNetworkLowAccuracyAndZeroSentinel() {
        assertFalse(AltitudeSmoother.shouldTrustAltitudeFix(false, true, 0.0, 15f, 10f))
        assertFalse(AltitudeSmoother.shouldTrustAltitudeFix(true, true, 0.0, 5f, 3f))
        assertFalse(AltitudeSmoother.shouldTrustAltitudeFix(true, true, -182.0, 8f, 6f))
        assertFalse(AltitudeSmoother.shouldTrustAltitudeFix(true, true, 100.0, 40f, 10f))
        assertFalse(AltitudeSmoother.shouldTrustAltitudeFix(true, true, 100.0, 12f, 20f))
        assertTrue(AltitudeSmoother.shouldTrustAltitudeFix(true, true, 100.0, 8f, 6f))
    }
}
