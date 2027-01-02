package com.gogogo.appgo.domain.replay

import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint

data class TrackSplitHalf(
    val points: List<GpsTrackPoint>,
    val waypoints: List<GpsWaypoint>,
    val distanceMeters: Double,
    val elevationGainMeters: Double,
    val durationSeconds: Long,
)

data class TrackSplitResult(
    val first: TrackSplitHalf,
    val second: TrackSplitHalf,
    val splitIndex: Int,
)

/**
 * Pure offline splitter dividing a GPX track cleanly into two non-overlapping halves
 * (sharing the boundary point so no gap appears on either segment).
 */
object TrackSplitter {

    fun splitAt(
        points: List<GpsTrackPoint>,
        waypoints: List<GpsWaypoint>,
        splitIndex: Int,
    ): TrackSplitResult? {
        if (points.size < 4) return null
        val safeIdx = splitIndex.coerceIn(1, points.lastIndex - 1)
        val firstPts = points.subList(0, safeIdx + 1).toList()
        val secondPts = points.subList(safeIdx, points.size).toList()

        val splitTs = points[safeIdx].timestampMillis
        val firstWpts = mutableListOf<GpsWaypoint>()
        val secondWpts = mutableListOf<GpsWaypoint>()
        waypoints.forEach { wpt ->
            val goFirst = if (wpt.timestampMillis > 0L && splitTs > 0L) {
                wpt.timestampMillis <= splitTs
            } else {
                val dFirst = ReplayDomain.haversineMeters(
                    wpt.latitude, wpt.longitude,
                    firstPts[firstPts.size / 2].latitude, firstPts[firstPts.size / 2].longitude,
                )
                val dSecond = ReplayDomain.haversineMeters(
                    wpt.latitude, wpt.longitude,
                    secondPts[secondPts.size / 2].latitude, secondPts[secondPts.size / 2].longitude,
                )
                dFirst <= dSecond
            }
            if (goFirst) firstWpts.add(wpt) else secondWpts.add(wpt)
        }

        return TrackSplitResult(
            first = summarizeHalf(firstPts, firstWpts),
            second = summarizeHalf(secondPts, secondWpts),
            splitIndex = safeIdx,
        )
    }

    private fun summarizeHalf(
        points: List<GpsTrackPoint>,
        waypoints: List<GpsWaypoint>,
    ): TrackSplitHalf {
        var dist = 0.0
        var gain = 0.0
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            dist += ReplayDomain.haversineMeters(prev.latitude, prev.longitude, curr.latitude, curr.longitude)
            val a0 = prev.altitudeMeters
            val a1 = curr.altitudeMeters
            if (a0 != null && a1 != null && a0.isFinite() && a1.isFinite() && a1 - a0 > 0.5) {
                gain += (a1 - a0)
            }
        }
        val t0 = points.first().timestampMillis
        val t1 = points.last().timestampMillis
        val dur = if (t0 > 0L && t1 > t0) (t1 - t0) / 1000L else 0L
        return TrackSplitHalf(
            points = points,
            waypoints = waypoints,
            distanceMeters = dist,
            elevationGainMeters = gain,
            durationSeconds = dur,
        )
    }
}
