package com.gogogo.appgo.data

import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.model.GpsTrackPoint
import kotlin.math.abs
import kotlin.math.roundToInt

data class KmSplitStat(
    val splitIndex: Int,
    val distanceMeters: Double,
    val durationSeconds: Long,
    val paceSecondsPerKm: Int?,
    val elevationGainMeters: Double,
    val elevationLossMeters: Double,
)

data class TrackCumulativePoint(
    val point: GpsTrackPoint,
    val cumulativeDistanceMeters: Double,
)

data class GpxHrZoneBucket(
    val label: String,
    val count: Int,
    val ratio: Float,
    val colorHex: Long,
)

object GpxAnalytics {

    fun computeHrZones(points: List<GpsTrackPoint>): List<GpxHrZoneBucket> {
        val hrs = points.mapNotNull { it.heartRateBpm?.takeIf { bpm -> bpm in 20..260 } }
        if (hrs.size < 2) return emptyList()
        var z1 = 0
        var z2 = 0
        var z3 = 0
        var z4 = 0
        var z5 = 0
        hrs.forEach { hr ->
            when {
                hr < 120 -> z1 += 1
                hr < 140 -> z2 += 1
                hr < 160 -> z3 += 1
                hr < 180 -> z4 += 1
                else -> z5 += 1
            }
        }
        val total = hrs.size.toFloat()
        return listOf(
            GpxHrZoneBucket("Z1 轻松 (<120)", z1, z1 / total, 0xFF5C8D89),
            GpxHrZoneBucket("Z2 有氧 (120–139)", z2, z2 / total, 0xFF2E7D32),
            GpxHrZoneBucket("Z3 节奏 (140–159)", z3, z3 / total, 0xFFF9A825),
            GpxHrZoneBucket("Z4 阈值 (160–179)", z4, z4 / total, 0xFFEF6C00),
            GpxHrZoneBucket("Z5 极限 (≥180)", z5, z5 / total, 0xFFC62828),
        )
    }

    fun buildCumulativeSeries(points: List<GpsTrackPoint>): List<TrackCumulativePoint> {
        if (points.isEmpty()) return emptyList()
        var dist = 0.0
        val out = ArrayList<TrackCumulativePoint>(points.size)
        points.forEachIndexed { idx, p ->
            if (idx > 0) {
                val prev = points[idx - 1]
                dist += ReplayDomain.haversineMeters(prev.latitude, prev.longitude, p.latitude, p.longitude)
            }
            out += TrackCumulativePoint(point = p, cumulativeDistanceMeters = dist)
        }
        return out
    }

    fun computeKmSplits(points: List<GpsTrackPoint>): List<KmSplitStat> {
        if (points.size < 2) return emptyList()

        val splits = mutableListOf<KmSplitStat>()
        var segDist = 0.0
        var segDurMillis = 0L
        var segGain = 0.0
        var segLoss = 0.0
        var splitIdx = 1
        var eleAnchor = points.first().altitudeMeters?.takeIf { it.isFinite() }

        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val cur = points[i]
            val d = ReplayDomain.haversineMeters(prev.latitude, prev.longitude, cur.latitude, cur.longitude)
            segDist += d

            if (prev.timestampMillis > 0L && cur.timestampMillis > prev.timestampMillis) {
                segDurMillis += (cur.timestampMillis - prev.timestampMillis)
            }

            cur.altitudeMeters?.takeIf { it.isFinite() }?.let { ele ->
                val anchor = eleAnchor
                if (anchor == null) {
                    eleAnchor = ele
                } else {
                    val delta = ele - anchor
                    if (abs(delta) >= 2.0) {
                        if (delta > 0.0) segGain += delta else segLoss += -delta
                        eleAnchor = ele
                    }
                }
            }

            if (segDist >= 1000.0) {
                val durSec = segDurMillis / 1000L
                val pace = if (durSec > 0L) (durSec / (segDist / 1000.0)).roundToInt().takeIf { it > 0 } else null
                splits += KmSplitStat(
                    splitIndex = splitIdx,
                    distanceMeters = segDist,
                    durationSeconds = durSec,
                    paceSecondsPerKm = pace,
                    elevationGainMeters = segGain,
                    elevationLossMeters = segLoss,
                )
                splitIdx += 1
                segDist = 0.0
                segDurMillis = 0L
                segGain = 0.0
                segLoss = 0.0
            }
        }

        if (segDist >= 50.0) {
            val durSec = segDurMillis / 1000L
            val pace = if (durSec > 0L) (durSec / (segDist / 1000.0)).roundToInt().takeIf { it > 0 } else null
            splits += KmSplitStat(
                splitIndex = splitIdx,
                distanceMeters = segDist,
                durationSeconds = durSec,
                paceSecondsPerKm = pace,
                elevationGainMeters = segGain,
                elevationLossMeters = segLoss,
            )
        }
        return splits
    }

    /**
     * Naismith's Rule outdoor hiking time estimate:
     * 5.0 km/h horizontal pace + 600 m/h climbing allowance.
     */
    fun estimateNaismithSeconds(distanceMeters: Double, elevationGainMeters: Double): Long? {
        if (!distanceMeters.isFinite() || distanceMeters < 50.0) return null
        val gain = if (elevationGainMeters.isFinite() && elevationGainMeters > 0.0) elevationGainMeters else 0.0
        val horizHours = (distanceMeters / 1000.0) / 5.0
        val climbHours = gain / 600.0
        return ((horizHours + climbHours) * 3600.0).roundToInt().toLong().coerceAtLeast(60L)
    }

    fun formatCompactDuration(seconds: Long): String {
        val totalMin = (seconds / 60L).coerceAtLeast(1L)
        val hours = totalMin / 60L
        val mins = totalMin % 60L
        return when {
            hours > 0L && mins > 0L -> "${hours}h ${mins}m"
            hours > 0L -> "${hours}h"
            else -> "${mins}m"
        }
    }
}
