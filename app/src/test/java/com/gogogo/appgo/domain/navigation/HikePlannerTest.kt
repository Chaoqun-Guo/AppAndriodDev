package com.gogogo.appgo.domain.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class HikePlannerTest {

    @Test
    fun classifiesEasyVsHardHikesProperly() {
        val easy = HikePlanner.evaluate(
            distanceMeters = 3000.0,
            elevationGainMeters = 60.0,
            elevationLossMeters = 60.0,
            userWeightKg = 68,
            ambientTempC = 20f,
        )
        assertEquals(HikeDifficulty.EASY, easy.difficulty)
        assertTrue(easy.naismithSeconds > 0L)
        assertTrue(easy.estimatedCaloriesKcal > 100)

        val hard = HikePlanner.evaluate(
            distanceMeters = 18000.0,
            elevationGainMeters = 1200.0,
            elevationLossMeters = 1200.0,
            userWeightKg = 72,
            ambientTempC = 31f,
        )
        assertTrue(hard.difficulty == HikeDifficulty.HARD || hard.difficulty == HikeDifficulty.EXPERT)
        assertTrue(hard.recommendedWaterLiters > easy.recommendedWaterLiters)
    }

    @Test
    fun computesSunsetMarginAccurately() {
        val safe = HikePlanner.evaluate(
            distanceMeters = 5000.0,
            elevationGainMeters = 100.0,
            elevationLossMeters = 100.0,
            sunsetTimeText = "18:00",
            nowLocalTime = LocalTime.of(10, 0),
        )
        assertNotNull(safe.sunsetMarginMinutes)
        assertTrue((safe.sunsetMarginMinutes ?: 0) > 300)

        val late = HikePlanner.evaluate(
            distanceMeters = 15000.0,
            elevationGainMeters = 900.0,
            elevationLossMeters = 900.0,
            sunsetTimeText = "17:00",
            nowLocalTime = LocalTime.of(15, 30),
        )
        assertNotNull(late.sunsetMarginMinutes)
        assertTrue((late.sunsetMarginMinutes ?: 0) < 0)
    }
}
