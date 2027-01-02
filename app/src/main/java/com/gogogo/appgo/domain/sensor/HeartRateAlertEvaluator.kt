package com.gogogo.appgo.domain.sensor

/**
 * Evaluates live heart rate against a user-configurable ceiling with cooldown to prevent alert spam.
 */
object HeartRateAlertEvaluator {
    const val DEFAULT_MAX_BPM = 175
    const val COOLDOWN_MS = 60_000L

    fun shouldTriggerAlert(
        currentBpm: Int?,
        nowMillis: Long,
        enabled: Boolean,
        ceilingBpm: Int,
        lastAlertMillis: Long,
    ): Boolean {
        if (!enabled || currentBpm == null || currentBpm !in 30..250) return false
        if (currentBpm < ceilingBpm.coerceIn(100, 220)) return false
        return (nowMillis - lastAlertMillis) >= COOLDOWN_MS
    }
}
