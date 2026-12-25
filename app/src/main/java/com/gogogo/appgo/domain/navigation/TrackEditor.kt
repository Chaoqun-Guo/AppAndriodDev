package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint

data class EditedTrackResult(
    val points: List<GpsTrackPoint>,
    val waypoints: List<GpsWaypoint>,
)

/**
 * Pure Kotlin GPX track editor for trimming accidental tails/starts
 * and merging multi-day tracks into a single chronological GPX.
 */
object TrackEditor {

    /**
     * Slices [points] by normalized fractions `[startFraction, endFraction]` in `0f..1f`.
     * Preserves waypoints whose timestamps fall within the kept window (or all if untimed).
     */
    fun trim(
        points: List<GpsTrackPoint>,
        waypoints: List<GpsWaypoint>,
        startFraction: Float,
        endFraction: Float,
    ): EditedTrackResult {
        if (points.size <= 2) {
            return EditedTrackResult(points = points, waypoints = waypoints)
        }
        val lo = startFraction.coerceIn(0f, 1f)
        val hi = endFraction.coerceIn(0f, 1f)
        val safeStart = minOf(lo, hi)
        val safeEnd = maxOf(lo, hi)

        var startIdx = (safeStart * points.lastIndex).toInt().coerceIn(0, points.lastIndex)
        var endIdx = (safeEnd * points.lastIndex).toInt().coerceIn(0, points.lastIndex)
        if (endIdx <= startIdx) {
            if (startIdx < points.lastIndex) endIdx = startIdx + 1 else startIdx = (endIdx - 1).coerceAtLeast(0)
        }
        val keptPoints = points.subList(startIdx, endIdx + 1).toList()

        val firstTs = keptPoints.firstOrNull { it.timestampMillis > 0L }?.timestampMillis ?: 0L
        val lastTs = keptPoints.lastOrNull { it.timestampMillis > 0L }?.timestampMillis ?: 0L
        val keptWaypoints = if (firstTs > 0L && lastTs >= firstTs) {
            waypoints.filter { wpt ->
                wpt.timestampMillis <= 0L || (wpt.timestampMillis in (firstTs - 60_000L)..(lastTs + 60_000L))
            }
        } else {
            waypoints
        }
        return EditedTrackResult(points = keptPoints, waypoints = keptWaypoints)
    }

    /**
     * Merges multiple tracks chronologically (when timestamps exist)
     * and deduplicates waypoints by [WaypointProximityDetector.waypointKey].
     */
    fun merge(tracks: List<Pair<List<GpsTrackPoint>, List<GpsWaypoint>>>): EditedTrackResult {
        val nonEmpty = tracks.filter { it.first.isNotEmpty() || it.second.isNotEmpty() }
        if (nonEmpty.isEmpty()) return EditedTrackResult(emptyList(), emptyList())

        val sorted = nonEmpty.sortedWith(
            compareBy { pair ->
                pair.first.firstOrNull { it.timestampMillis > 0L }?.timestampMillis ?: Long.MAX_VALUE
            }
        )
        val allPoints = mutableListOf<GpsTrackPoint>()
        val allWaypoints = mutableListOf<GpsWaypoint>()
        sorted.forEach { (pts, wpts) ->
            allPoints.addAll(pts)
            allWaypoints.addAll(wpts)
        }
        val dedupWaypoints = allWaypoints.distinctBy { WaypointProximityDetector.waypointKey(it) }
        return EditedTrackResult(points = allPoints, waypoints = dedupWaypoints)
    }
}
