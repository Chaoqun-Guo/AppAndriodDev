package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.model.GpsTrackPoint

data class TrackCleanResult(
    val cleanedPoints: List<GpsTrackPoint>,
    val removedSpikes: Int,
    val removedDuplicates: Int,
) {
    val totalRemoved: Int get() = removedSpikes + removedDuplicates
}

/**
 * Post-recording GPX quality cleaner that removes physically impossible GPS jumps
 * (> 35 m/s) and consecutive near-identical stationary duplicates (< 0.5 m),
 * always preserving the start and end points.
 */
object TrackCleaner {
    private const val MAX_SPEED_MPS = 35.0
    private const val MIN_DUPLICATE_METERS = 0.5

    fun clean(points: List<GpsTrackPoint>): TrackCleanResult {
        if (points.size <= 2) {
            return TrackCleanResult(cleanedPoints = points, removedSpikes = 0, removedDuplicates = 0)
        }

        val kept = mutableListOf(points.first())
        var spikes = 0
        var dupes = 0

        for (i in 1 until points.lastIndex) {
            val prev = kept.last()
            val cur = points[i]
            val dist = ReplayDomain.haversineMeters(prev.latitude, prev.longitude, cur.latitude, cur.longitude)
            val dtSec = if (prev.timestampMillis > 0L && cur.timestampMillis > prev.timestampMillis) {
                (cur.timestampMillis - prev.timestampMillis) / 1000.0
            } else 0.0

            val isSpike = dtSec > 0.0 && (dist / dtSec) > MAX_SPEED_MPS
            val isDuplicate = dist < MIN_DUPLICATE_METERS && dtSec <= 5.0

            when {
                isSpike -> spikes += 1
                isDuplicate -> dupes += 1
                else -> kept += cur
            }
        }

        // Always keep final point to preserve track terminus
        kept += points.last()
        return TrackCleanResult(
            cleanedPoints = kept,
            removedSpikes = spikes,
            removedDuplicates = dupes,
        )
    }
}
