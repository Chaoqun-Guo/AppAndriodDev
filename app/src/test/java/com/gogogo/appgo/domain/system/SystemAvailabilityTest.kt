package com.gogogo.appgo.domain.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemAvailabilityTest {

    @Test
    fun coldTemperatureDeratesRuntimeEstimate() {
        val warm = RuntimeEstimator.estimate(
            battery = BatteryHealthSnapshot(
                levelPercent = 80,
                isCharging = false,
                temperatureCelsius = 20f,
                currentNowMa = null,
                chargeCounterMah = 3600.0,
                powerSaveMode = false,
                batteryOptimizationIgnored = true,
            ),
            activeSamplingSeconds = 5,
            bleConnected = false,
            keepScreenOn = false,
        )
        val cold = RuntimeEstimator.estimate(
            battery = BatteryHealthSnapshot(
                levelPercent = 80,
                isCharging = false,
                temperatureCelsius = -2f,
                currentNowMa = null,
                chargeCounterMah = 3600.0,
                powerSaveMode = false,
                batteryOptimizationIgnored = true,
            ),
            activeSamplingSeconds = 5,
            bleConnected = false,
            keepScreenOn = false,
        )
        assertTrue(cold.activeHours < warm.activeHours)
        assertEquals(0.68, cold.coldFactor, 0.001)
    }

    @Test
    fun liveDrainCalibratesActiveTierWhenSufficientSample() {
        val est = RuntimeEstimator.estimate(
            battery = BatteryHealthSnapshot(
                levelPercent = 80,
                isCharging = false,
                temperatureCelsius = 22f,
                currentNowMa = null,
                chargeCounterMah = null,
                powerSaveMode = false,
                batteryOptimizationIgnored = true,
            ),
            activeSamplingSeconds = 5,
            bleConnected = false,
            keepScreenOn = false,
            liveRecordingDurationSeconds = 1800L, // 30 min
            liveRecordingDropPercent = 5,         // 10%/h => ~420 mA
        )
        assertTrue(est.isLiveCalibrated)
        val std = est.tiers.first { it.isActiveTier }
        assertTrue(std.estimatedCurrentMa > RuntimeEstimator.STANDARD_5S_MA)
    }

    @Test
    fun readinessEvaluatesActionNeededAndCautionProperly() {
        val ok = ReadinessEvaluator.evaluate(
            hasLocationPermission = true,
            gpsProviderEnabled = true,
            batteryOptimizationIgnored = true,
            batteryPercent = 85,
            isCharging = false,
            powerSaveMode = false,
            isColdWarning = false,
            isLowStorage = false,
            hasOfflineMaps = true,
        )
        assertEquals(ReadinessLevel.READY, ok.level)
        assertEquals(0, ok.issueCount)

        val warn = ReadinessEvaluator.evaluate(
            hasLocationPermission = true,
            gpsProviderEnabled = true,
            batteryOptimizationIgnored = false,
            batteryPercent = 85,
            isCharging = false,
            powerSaveMode = true,
            isColdWarning = false,
            isLowStorage = false,
            hasOfflineMaps = true,
        )
        assertEquals(ReadinessLevel.CAUTION, warn.level)
        assertEquals(2, warn.issueCount)

        val blocked = ReadinessEvaluator.evaluate(
            hasLocationPermission = true,
            gpsProviderEnabled = false,
            batteryOptimizationIgnored = true,
            batteryPercent = 10,
            isCharging = false,
            powerSaveMode = false,
            isColdWarning = false,
            isLowStorage = false,
            hasOfflineMaps = true,
        )
        assertEquals(ReadinessLevel.ACTION_NEEDED, blocked.level)
        assertFalse(blocked.issues.isEmpty())
    }

    @Test
    fun formatHelpersProduceReadableStrings() {
        assertEquals("45m", RuntimeEstimator.formatHoursCompact(0.75))
        assertEquals("2h 30m", RuntimeEstimator.formatHoursCompact(2.5))
        assertEquals("14h", RuntimeEstimator.formatHoursCompact(14.3))
        assertEquals("1.5 MB", RuntimeEstimator.formatBytes(1572864L))
    }
}
