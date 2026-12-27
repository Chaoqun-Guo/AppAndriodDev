package com.gogogo.appgo.domain.replay

/**
 * Pure playback timing helper for the interactive GPX track replay bar.
 * Ensures smooth, predictable playback across both short 20-point walks and multi-hour hikes.
 */
object TrackReplayController {
    val SPEED_OPTIONS: List<Int> = listOf(1, 2, 4, 8)
    const val BASE_DURATION_MS: Long = 24_000L

    fun nextSpeed(currentSpeed: Int): Int {
        val idx = SPEED_OPTIONS.indexOf(currentSpeed)
        return if (idx < 0) SPEED_OPTIONS.first() else SPEED_OPTIONS[(idx + 1) % SPEED_OPTIONS.size]
    }

    /**
     * Advances normalized progress in [0f, 1f] by [deltaMillis] at [speedMultiplier].
     * Returns a pair of (newFraction, reachedEnd).
     */
    fun advanceFraction(
        currentFraction: Float,
        deltaMillis: Long,
        speedMultiplier: Int,
        baseDurationMillis: Long = BASE_DURATION_MS,
    ): Pair<Float, Boolean> {
        if (deltaMillis <= 0L || speedMultiplier <= 0 || baseDurationMillis <= 0L) {
            return currentFraction.coerceIn(0f, 1f) to false
        }
        val step = (deltaMillis.toFloat() * speedMultiplier.toFloat()) / baseDurationMillis.toFloat()
        val next = (currentFraction.coerceIn(0f, 1f) + step).coerceAtMost(1f)
        return next to (next >= 1f)
    }
}
