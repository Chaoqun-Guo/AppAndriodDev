package com.gogogo.appgo.domain.navigation

import kotlin.math.abs

/**
 * Pure Kotlin altitude stabilizer for outdoor GPS / barometric tracking.
 * Uses a sliding median-of-5 filter to reject sudden spike outliers followed by
 * an exponential moving average (EMA) low-pass filter to remove sensor jitter.
 */
class AltitudeSmoother(
    private val windowSize: Int = 5,
    private val emaAlpha: Double = 0.22,
    private val maxSingleStepMeters: Double = 25.0,
) {
    private val window = ArrayDeque<Double>(windowSize)
    private var smoothed: Double? = null

    fun reset() {
        window.clear()
        smoothed = null
    }

    fun current(): Double? = smoothed

    fun push(rawMeters: Double): Double {
        if (!rawMeters.isFinite()) return smoothed ?: 0.0

        val prev = smoothed
        // Hard reject implausible instantaneous jumps once initialized (e.g. indoor 0m <-> 76m glitch)
        val clampedInput = if (prev != null && abs(rawMeters - prev) > maxSingleStepMeters) {
            // Pull gently toward reading instead of teleporting; real sustained climbs quickly converge
            prev + if (rawMeters > prev) maxSingleStepMeters * 0.25 else -maxSingleStepMeters * 0.25
        } else {
            rawMeters
        }

        if (window.size >= windowSize) {
            window.removeFirst()
        }
        window.addLast(clampedInput)

        val sorted = window.sorted()
        val median = if (sorted.size % 2 == 1) {
            sorted[sorted.size / 2]
        } else {
            (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2.0
        }

        val next = if (prev == null) {
            median
        } else {
            prev + (median - prev) * emaAlpha
        }
        smoothed = next
        return next
    }

    companion object {
        const val BARO_CALIBRATION_ALPHA = 0.03
        const val BARO_MAX_OFFSET_DELTA_METERS = 15.0

        /**
         * Determines whether a raw location fix altitude should be trusted to calibrate
         * the barometer or fall back directly (rejecting bogus NETWORK_PROVIDER fixes).
         */
        fun shouldTrustAltitudeFix(
            isGpsProvider: Boolean,
            hasAltitude: Boolean,
            altitudeMeters: Double,
            accuracyMeters: Float?,
            verticalAccuracyMeters: Float?,
            strictForBaroCalibration: Boolean = false,
        ): Boolean {
            if (!isGpsProvider || !hasAltitude || !altitudeMeters.isFinite()) return false
            // Reject exact 0.0m GNSS missing-elevation sentinel & implausible extreme dropouts
            if (abs(altitudeMeters) <= 0.05) return false
            if (altitudeMeters < -100.0 || altitudeMeters > 9000.0) return false
            val maxHoriz = if (strictForBaroCalibration) 15f else 25f
            val maxVert = if (strictForBaroCalibration) 8f else 15f
            if (accuracyMeters != null && accuracyMeters > maxHoriz) return false
            if (verticalAccuracyMeters != null && verticalAccuracyMeters > maxVert) return false
            return true
        }

        /**
         * Heavily damped barometer offset estimator that prevents noisy consumer GNSS
         * vertical fixes from yanking the otherwise smooth barometric altitude curve.
         */
        fun updateBaroOffsetMeters(
            currentOffset: Double?,
            targetOffset: Double,
            alpha: Double = BARO_CALIBRATION_ALPHA,
            maxDeltaMeters: Double = BARO_MAX_OFFSET_DELTA_METERS,
        ): Double {
            if (!targetOffset.isFinite()) return currentOffset ?: 0.0
            if (currentOffset == null || !currentOffset.isFinite()) return targetOffset
            val delta = targetOffset - currentOffset
            if (abs(delta) > maxDeltaMeters) return currentOffset
            return currentOffset + delta * alpha
        }
    }
}
