package com.gogogo.appgo.domain.planning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DepartureWindowPlannerTest {

    @Test
    fun computesNaismithEtaSunsetRiskAndLapseRateTemp() {
        // 10 km + 600 m climb = 2h + 1h = 180 min
        assertEquals(180, DepartureWindowPlanner.estimateDurationMinutes(10_000.0, 600.0))

        val safe = DepartureWindowPlanner.evaluate(
            distanceMeters = 10_000.0,
            elevationGainMeters = 600.0,
            departureMinutes = 8 * 60,
            sunriseClock = "07:00",
            sunsetClock = "17:00",
            baseTempC = 10f,
            baseElevationMeters = 500.0,
            maxElevationMeters = 1500.0,
        )
        assertEquals("11:00", safe.etaClock)
        assertEquals(360, safe.sunsetMarginMinutes)
        assertEquals(DepartureRisk.SAFE, safe.risk)
        // -0.65 C per 100 m * 1000 m = -6.5 C -> 3.5 C
        assertEquals(3.5f, safe.summitTempC!!, 0.05f)
        assertNotNull(safe.recommendedDepartureMinutes)

        val night = DepartureWindowPlanner.evaluate(
            distanceMeters = 15_000.0,
            elevationGainMeters = 900.0,
            departureMinutes = 14 * 60,
            sunriseClock = "07:00",
            sunsetClock = "17:00",
        )
        assertEquals(DepartureRisk.NIGHT, night.risk)
        assertTrue((night.sunsetMarginMinutes ?: 0) < 0)
    }
}
