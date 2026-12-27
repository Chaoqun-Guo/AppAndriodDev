package com.gogogo.appgo.domain.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MountainLapseEstimatorTest {

    @Test
    fun lapseRateDrops6_5CPer1000m() {
        val est = MountainLapseEstimator.estimate(baseTempC = 15f, baseWindMs = 0f, elevationGainMeters = 1000)
        assertEquals(8.5f, est.estimatedTempC, 0.05f)
        assertEquals(8.5f, est.windChillC, 0.05f)
        assertEquals(SummitColdRisk.COOL, est.risk)
    }

    @Test
    fun zeroGainPreservesBaseTempAndNoWindChillAbove10C() {
        val est = MountainLapseEstimator.estimate(baseTempC = 18f, baseWindMs = 5f, elevationGainMeters = 0)
        assertEquals(18f, est.estimatedTempC, 0.01f)
        assertEquals(18f, est.windChillC, 0.01f)
        assertEquals(SummitColdRisk.SAFE, est.risk)
    }

    @Test
    fun ridgeWindAndColdProduceWarnOrDangerWindChill() {
        val est = MountainLapseEstimator.estimate(baseTempC = 0f, baseWindMs = 6f, elevationGainMeters = 1500)
        assertEquals(-9.75f, est.estimatedTempC, 0.1f)
        assertTrue("Expected wind chill colder than ambient temp", est.windChillC < est.estimatedTempC)
        assertEquals(SummitColdRisk.DANGER, est.risk)
        assertTrue("Ridge wind should increase above valley base", est.estimatedWindMs > 6f)
    }
}
