package com.gogogo.appgo.domain.sensor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeartRateAlertEvaluatorTest {

    @Test
    fun triggersOnlyWhenEnabledAboveCeilingAndOutOfCooldown() {
        assertFalse(HeartRateAlertEvaluator.shouldTriggerAlert(180, 100_000L, enabled = false, ceilingBpm = 175, lastAlertMillis = 0L))
        assertFalse(HeartRateAlertEvaluator.shouldTriggerAlert(170, 100_000L, enabled = true, ceilingBpm = 175, lastAlertMillis = 0L))
        assertFalse(HeartRateAlertEvaluator.shouldTriggerAlert(null, 100_000L, enabled = true, ceilingBpm = 175, lastAlertMillis = 0L))
        assertTrue(HeartRateAlertEvaluator.shouldTriggerAlert(176, 100_000L, enabled = true, ceilingBpm = 175, lastAlertMillis = 0L))
        // Within 60s cooldown -> suppressed
        assertFalse(HeartRateAlertEvaluator.shouldTriggerAlert(182, 130_000L, enabled = true, ceilingBpm = 175, lastAlertMillis = 100_000L))
        // After 60s cooldown -> fires again
        assertTrue(HeartRateAlertEvaluator.shouldTriggerAlert(182, 160_000L, enabled = true, ceilingBpm = 175, lastAlertMillis = 100_000L))
    }
}
