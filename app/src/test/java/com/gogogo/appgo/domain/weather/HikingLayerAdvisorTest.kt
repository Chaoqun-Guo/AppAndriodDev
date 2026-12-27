package com.gogogo.appgo.domain.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HikingLayerAdvisorTest {

    @Test
    fun extremeColdWinterRecommendsFullInsulationAndHardshell() {
        val plan = HikingLayerAdvisor.recommend(
            tempC = -8f,
            feelsLikeC = -13f,
            windMs = 8.5f,
            precipMm = 0f,
            intensity = HikeIntensity.EASY,
        )
        assertEquals(LayerComfortBand.EXTREME_COLD, plan.band)
        assertEquals(BaseLayerKind.HEAVY_MERINO, plan.base)
        assertEquals(MidLayerKind.DOWN_OR_THICK_INSULATION, plan.mid)
        assertEquals(ShellLayerKind.WATERPROOF_HARDSHELL, plan.shell)
        assertTrue(LayerAccessoryKind.BEANIE_GLOVES_BUFF in plan.accessories)
        assertTrue(LayerAccessoryKind.THERMOS_HOT_WATER in plan.accessories)
    }

    @Test
    fun rainOverridesWarmShellToWaterproofHardshell() {
        val plan = HikingLayerAdvisor.recommend(
            tempC = 23f,
            feelsLikeC = 24f,
            windMs = 2f,
            precipMm = 1.8f,
            intensity = HikeIntensity.MODERATE,
        )
        assertEquals(ShellLayerKind.WATERPROOF_HARDSHELL, plan.shell)
        assertEquals(BaseLayerKind.LIGHT_WICKING_TEE, plan.base)
    }

    @Test
    fun strenuousClimbShiftsEffectiveTempWarmer() {
        val easy = HikingLayerAdvisor.recommend(tempC = 0f, feelsLikeC = -2f, intensity = HikeIntensity.EASY)
        val hard = HikingLayerAdvisor.recommend(tempC = 0f, feelsLikeC = -2f, intensity = HikeIntensity.STRENUOUS)
        assertTrue(hard.effectiveTempC > easy.effectiveTempC)
        assertEquals(LayerComfortBand.COLD, easy.band)
        assertEquals(LayerComfortBand.COOL, hard.band)
    }

    @Test
    fun hotSunnyDayAddsElectrolytesAndSunProtection() {
        val plan = HikingLayerAdvisor.recommend(
            tempC = 29f,
            feelsLikeC = 31f,
            windMs = 1.5f,
            uvIndex = 8f,
            intensity = HikeIntensity.MODERATE,
        )
        assertEquals(LayerComfortBand.WARM, plan.band)
        assertEquals(MidLayerKind.NONE_NEEDED, plan.mid)
        assertEquals(ShellLayerKind.NONE_NEEDED, plan.shell)
        assertTrue(LayerAccessoryKind.EXTRA_ELECTROLYTES in plan.accessories)
        assertTrue(LayerAccessoryKind.SUN_HAT_SPF_SHADES in plan.accessories)
    }
}
