package com.gogogo.appgo.domain.navigation

enum class SamplingTier {
    NORMAL,
    ECO,
    CRITICAL,
}

data class AdaptiveSamplingPlan(
    val intervalMillis: Long,
    val tier: SamplingTier,
)

/**
 * Pure offline battery-adaptive GPS sampling policy for all-day backcountry endurance.
 * Preserves full user-configured cadence above 30% battery and progressively relaxes
 * intervals below 30% / 15% or while stationary.
 */
object AdaptiveSamplingAdvisor {
    const val ECO_BATTERY_PERCENT = 30
    const val CRITICAL_BATTERY_PERCENT = 15

    fun compute(
        baseIntervalMillis: Long,
        batteryPercent: Int?,
        isAutoPaused: Boolean = false,
    ): AdaptiveSamplingPlan {
        val base = baseIntervalMillis.coerceIn(1_000L, 15_000L)
        val pct = batteryPercent?.takeIf { it in 0..100 }
        return when {
            pct != null && pct <= CRITICAL_BATTERY_PERCENT -> {
                val target = if (isAutoPaused) maxOf(base, 20_000L) else maxOf(base, 10_000L)
                AdaptiveSamplingPlan(intervalMillis = target, tier = SamplingTier.CRITICAL)
            }
            pct != null && pct <= ECO_BATTERY_PERCENT -> {
                val target = if (isAutoPaused) maxOf(base, 10_000L) else maxOf(base, 5_000L)
                AdaptiveSamplingPlan(intervalMillis = target, tier = SamplingTier.ECO)
            }
            isAutoPaused -> AdaptiveSamplingPlan(intervalMillis = maxOf(base, 4_000L), tier = SamplingTier.NORMAL)
            else -> AdaptiveSamplingPlan(intervalMillis = base, tier = SamplingTier.NORMAL)
        }
    }
}
