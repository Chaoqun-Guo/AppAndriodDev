package com.gogogo.appgo.domain.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveSamplingAdvisorTest {

    @Test
    fun preservesUserCadenceAboveEcoThreshold() {
        val plan = AdaptiveSamplingAdvisor.compute(baseIntervalMillis = 2_000L, batteryPercent = 80, isAutoPaused = false)
        assertEquals(SamplingTier.NORMAL, plan.tier)
        assertEquals(2_000L, plan.intervalMillis)

        val paused = AdaptiveSamplingAdvisor.compute(baseIntervalMillis = 2_000L, batteryPercent = 80, isAutoPaused = true)
        assertEquals(SamplingTier.NORMAL, paused.tier)
        assertEquals(4_000L, paused.intervalMillis)
    }

    @Test
    fun throttlesProgressivelyUnderEcoAndCriticalBattery() {
        val eco = AdaptiveSamplingAdvisor.compute(baseIntervalMillis = 2_000L, batteryPercent = 25, isAutoPaused = false)
        assertEquals(SamplingTier.ECO, eco.tier)
        assertEquals(5_000L, eco.intervalMillis)

        val ecoPaused = AdaptiveSamplingAdvisor.compute(baseIntervalMillis = 2_000L, batteryPercent = 25, isAutoPaused = true)
        assertEquals(10_000L, ecoPaused.intervalMillis)

        val crit = AdaptiveSamplingAdvisor.compute(baseIntervalMillis = 2_000L, batteryPercent = 10, isAutoPaused = false)
        assertEquals(SamplingTier.CRITICAL, crit.tier)
        assertEquals(10_000L, crit.intervalMillis)

        val critPaused = AdaptiveSamplingAdvisor.compute(baseIntervalMillis = 2_000L, batteryPercent = 10, isAutoPaused = true)
        assertEquals(20_000L, critPaused.intervalMillis)
    }

    @Test
    fun neverSpeedsUpUserConfiguredLongInterval() {
        val eco = AdaptiveSamplingAdvisor.compute(baseIntervalMillis = 12_000L, batteryPercent = 20, isAutoPaused = false)
        assertEquals(12_000L, eco.intervalMillis)
    }
}
