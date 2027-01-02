package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt

enum class CheckpointKind {
    START,
    WAYPOINT,
    HIGHEST_POINT,
    END,
}

data class RouteCheckpoint(
    val index: Int,
    val label: String,
    val kind: CheckpointKind,
    val pointIndex: Int,
    val latitude: Double,
    val longitude: Double,
    val elevationMeters: Double?,
    val cumulativeDistanceMeters: Double,
    val segmentDistanceMeters: Double,
    val segmentGainMeters: Double,
    val segmentLossMeters: Double,
    val cumulativeSeconds: Long,
    val segmentSeconds: Long,
    val etaClockHHmm: String?,
    val segmentWaterLiters: Double,
    val isAfterSunset: Boolean,
)

/**
 * Pure Kotlin offline checkpoint/split planner that converts a GPX track + waypoints
 * into a chronological timeline with Naismith segment ETAs, elevation splits,
 * hydration estimates, and sunset cutoff warnings.
 */
object RouteCheckpointPlanner {
    private const val MIN_ELE_HYSTERESIS_M = 2.0
    private const val MIN_PEAK_PROMINENCE_M = 30.0
    private const val DEDUP_DIST_M = 120.0

    fun buildCheckpoints(
        points: List<GpsTrackPoint>,
        waypoints: List<GpsWaypoint> = emptyList(),
        startLabel: String = "Start",
        peakLabel: String = "High Point",
        endLabel: String = "Finish",
        startTime: LocalTime? = null,
        sunsetTimeText: String? = null,
        ambientTempC: Float? = null,
    ): List<RouteCheckpoint> {
        if (points.size < 2) return emptyList()
        val n = points.size
        val cumDist = DoubleArray(n)
        val cumGain = DoubleArray(n)
        val cumLoss = DoubleArray(n)
        var eleAnchor = points.first().altitudeMeters?.takeIf { it.isFinite() }

        for (i in 1 until n) {
            val prev = points[i - 1]
            val cur = points[i]
            val d = ReplayDomain.haversineMeters(prev.latitude, prev.longitude, cur.latitude, cur.longitude)
            cumDist[i] = cumDist[i - 1] + if (d.isFinite()) d else 0.0
            var dg = 0.0
            var dl = 0.0
            cur.altitudeMeters?.takeIf { it.isFinite() }?.let { e ->
                val anchor = eleAnchor
                if (anchor == null) {
                    eleAnchor = e
                } else {
                    val diff = e - anchor
                    if (abs(diff) >= MIN_ELE_HYSTERESIS_M) {
                        if (diff > 0.0) dg = diff else dl = -diff
                        eleAnchor = e
                    }
                }
            }
            cumGain[i] = cumGain[i - 1] + dg
            cumLoss[i] = cumLoss[i - 1] + dl
        }

        // Candidate stops: (pointIndex, kind, label)
        val rawStops = mutableListOf<Triple<Int, CheckpointKind, String>>()
        rawStops += Triple(0, CheckpointKind.START, startLabel)

        waypoints.forEach { wpt ->
            val nearestIdx = nearestPointIndex(points, wpt.latitude, wpt.longitude)
            val label = wpt.name.trim().ifBlank { wpt.category.label }
            rawStops += Triple(nearestIdx, CheckpointKind.WAYPOINT, label)
        }

        // Add highest point if meaningfully above start/end
        var peakIdx = -1
        var peakEle = Double.NEGATIVE_INFINITY
        for (i in 1 until n - 1) {
            val e = points[i].altitudeMeters?.takeIf { it.isFinite() } ?: continue
            if (e > peakEle) {
                peakEle = e
                peakIdx = i
            }
        }
        val baseEle = points.first().altitudeMeters?.takeIf { it.isFinite() } ?: peakEle
        if (peakIdx in 1 until n - 1 && peakEle.isFinite() && (peakEle - baseEle) >= MIN_PEAK_PROMINENCE_M) {
            rawStops += Triple(peakIdx, CheckpointKind.HIGHEST_POINT, peakLabel)
        }

        rawStops += Triple(n - 1, CheckpointKind.END, endLabel)

        // Sort along route and deduplicate very close non-anchor stops
        val ordered = rawStops.sortedWith(compareBy({ it.first }, { kindPriority(it.second) }))
        val picked = mutableListOf<Triple<Int, CheckpointKind, String>>()
        for (cand in ordered) {
            val prev = picked.lastOrNull()
            if (prev != null && abs(cumDist[cand.first] - cumDist[prev.first]) < DEDUP_DIST_M) {
                // Keep START/END always; otherwise prefer WAYPOINT over HIGHEST_POINT
                if (cand.second == CheckpointKind.END) {
                    if (prev.second != CheckpointKind.START) picked[picked.lastIndex] = cand else picked += cand
                } else if (prev.second == CheckpointKind.START) {
                    // skip duplicates right on start
                } else if (cand.second == CheckpointKind.WAYPOINT && prev.second == CheckpointKind.HIGHEST_POINT) {
                    picked[picked.lastIndex] = cand
                }
                continue
            }
            picked += cand
        }

        val sunsetSecOfDay = parseHourMinute(sunsetTimeText)?.toSecondOfDay()?.toLong()
        val tempFactor = when {
            ambientTempC == null -> 1.0
            ambientTempC >= 30f -> 1.40
            ambientTempC >= 24f -> 1.20
            ambientTempC <= 5f -> 0.90
            else -> 1.0
        }

        val out = mutableListOf<RouteCheckpoint>()
        var prevIdx = 0
        var cumSec = 0L
        picked.forEachIndexed { order, (ptIdx, kind, label) ->
            val segDist = (cumDist[ptIdx] - cumDist[prevIdx]).coerceAtLeast(0.0)
            val segGain = (cumGain[ptIdx] - cumGain[prevIdx]).coerceAtLeast(0.0)
            val segLoss = (cumLoss[ptIdx] - cumLoss[prevIdx]).coerceAtLeast(0.0)
            val segSec = if (order == 0) 0L else (((segDist / 1000.0) / 5.0 + segGain / 600.0) * 3600.0).roundToInt().toLong()
            cumSec += segSec
            val segWater = if (order == 0) 0.0 else ((segSec / 3600.0) * 0.5 * tempFactor * 10.0).roundToInt() / 10.0
            val totalSecOfDay = startTime?.let { it.toSecondOfDay().toLong() + cumSec }
            val etaText = totalSecOfDay?.let {
                val mod = ((it % 86_400L) + 86_400L) % 86_400L
                "%02d:%02d".format((mod / 3600L).toInt(), ((mod % 3600L) / 60L).toInt())
            }
            val afterSunset = totalSecOfDay != null && sunsetSecOfDay != null && totalSecOfDay > sunsetSecOfDay
            val pt = points[ptIdx]
            out += RouteCheckpoint(
                index = order,
                label = label,
                kind = kind,
                pointIndex = ptIdx,
                latitude = pt.latitude,
                longitude = pt.longitude,
                elevationMeters = pt.altitudeMeters?.takeIf { it.isFinite() },
                cumulativeDistanceMeters = cumDist[ptIdx],
                segmentDistanceMeters = segDist,
                segmentGainMeters = segGain,
                segmentLossMeters = segLoss,
                cumulativeSeconds = cumSec,
                segmentSeconds = segSec,
                etaClockHHmm = etaText,
                segmentWaterLiters = segWater,
                isAfterSunset = afterSunset,
            )
            prevIdx = ptIdx
        }
        return out
    }

    private fun kindPriority(kind: CheckpointKind): Int = when (kind) {
        CheckpointKind.START -> 0
        CheckpointKind.WAYPOINT -> 1
        CheckpointKind.HIGHEST_POINT -> 2
        CheckpointKind.END -> 3
    }

    private fun nearestPointIndex(points: List<GpsTrackPoint>, lat: Double, lon: Double): Int {
        var bestIdx = 0
        var bestDist = Double.MAX_VALUE
        for (i in points.indices) {
            val d = ReplayDomain.haversineMeters(lat, lon, points[i].latitude, points[i].longitude)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return bestIdx
    }

    private fun parseHourMinute(text: String?): LocalTime? {
        val clean = text?.trim() ?: return null
        val parts = clean.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return LocalTime.of(h, m)
    }
}
