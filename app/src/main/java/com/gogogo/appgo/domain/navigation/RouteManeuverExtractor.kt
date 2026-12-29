package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.domain.safety.SosHelper
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import kotlin.math.abs

enum class TurnType {
    DEPART,
    CONTINUE,
    SLIGHT_LEFT,
    TURN_LEFT,
    SHARP_LEFT,
    SLIGHT_RIGHT,
    TURN_RIGHT,
    SHARP_RIGHT,
    U_TURN,
    WAYPOINT,
    ARRIVE,
}

data class NavManeuver(
    val pointIndex: Int,
    val distanceFromStartMeters: Double,
    val type: TurnType,
    /** Signed heading change in degrees: negative = left turn, positive = right turn. */
    val turnAngleDeg: Float,
    val latitude: Double,
    val longitude: Double,
    val elevationMeters: Double?,
    val instruction: String,
)

/**
 * Pure Kotlin maneuver extractor that turns any plain GPX track (with no turn-by-turn
 * metadata) into clean outdoor turn instructions using 20m smoothed heading vectors.
 */
object RouteManeuverExtractor {
    private const val LOOK_VECTOR_METERS = 20.0
    private const val MIN_TURN_ANGLE_DEG = 25f
    private const val DEDUP_DISTANCE_METERS = 35.0
    private const val WAYPOINT_SNAP_METERS = 50.0

    fun extract(
        points: List<GpsTrackPoint>,
        waypoints: List<GpsWaypoint> = emptyList(),
        segmentBreakIndices: Set<Int> = emptySet(),
    ): List<NavManeuver> {
        if (points.size < 2) return emptyList()

        val cumDist = DoubleArray(points.size)
        for (i in 1 until points.size) {
            cumDist[i] = cumDist[i - 1] + if (i in segmentBreakIndices) {
                0.0
            } else {
                ReplayDomain.haversineMeters(
                    points[i - 1].latitude,
                    points[i - 1].longitude,
                    points[i].latitude,
                    points[i].longitude,
                )
            }
        }

        val rawTurns = mutableListOf<NavManeuver>()
        val first = points.first()
        rawTurns += NavManeuver(
            pointIndex = 0,
            distanceFromStartMeters = 0.0,
            type = TurnType.DEPART,
            turnAngleDeg = 0f,
            latitude = first.latitude,
            longitude = first.longitude,
            elevationMeters = first.altitudeMeters,
            instruction = "出发",
        )

        for (i in 1 until points.lastIndex) {
            if (i in segmentBreakIndices || (i + 1) in segmentBreakIndices) continue
            val backIdx = walkBackMeters(points, i, LOOK_VECTOR_METERS, segmentBreakIndices) ?: continue
            val fwdIdx = walkForwardMeters(points, i, LOOK_VECTOR_METERS, segmentBreakIndices) ?: continue
            val inBearing = SosHelper.bearingDegrees(
                points[backIdx].latitude, points[backIdx].longitude,
                points[i].latitude, points[i].longitude,
            )
            val outBearing = SosHelper.bearingDegrees(
                points[i].latitude, points[i].longitude,
                points[fwdIdx].latitude, points[fwdIdx].longitude,
            )
            val delta = normalizeSignedAngle(outBearing - inBearing)
            val absDelta = abs(delta)
            if (absDelta < MIN_TURN_ANGLE_DEG) continue

            val type = classifyTurn(delta)
            val candidate = NavManeuver(
                pointIndex = i,
                distanceFromStartMeters = cumDist[i],
                type = type,
                turnAngleDeg = delta,
                latitude = points[i].latitude,
                longitude = points[i].longitude,
                elevationMeters = points[i].altitudeMeters,
                instruction = defaultInstruction(type),
            )

            // Deduplicate rapid same-direction turns inside DEDUP_DISTANCE_METERS
            val prev = rawTurns.lastOrNull()
            if (prev != null &&
                prev.type != TurnType.DEPART &&
                (candidate.distanceFromStartMeters - prev.distanceFromStartMeters) < DEDUP_DISTANCE_METERS &&
                (candidate.turnAngleDeg * prev.turnAngleDeg > 0f)
            ) {
                if (abs(candidate.turnAngleDeg) > abs(prev.turnAngleDeg)) {
                    rawTurns[rawTurns.lastIndex] = candidate
                }
            } else {
                rawTurns += candidate
            }
        }

        // Fuse nearby GPX waypoints as informative navigation cues
        waypoints.forEach { wpt ->
            var bestIdx = -1
            var bestDist = Double.MAX_VALUE
            for (i in points.indices) {
                val d = ReplayDomain.haversineMeters(wpt.latitude, wpt.longitude, points[i].latitude, points[i].longitude)
                if (d < bestDist) {
                    bestDist = d
                    bestIdx = i
                }
            }
            if (bestIdx > 0 && bestIdx < points.lastIndex && bestDist <= WAYPOINT_SNAP_METERS) {
                val wptLabel = wpt.name.ifBlank { wpt.category.label }
                rawTurns += NavManeuver(
                    pointIndex = bestIdx,
                    distanceFromStartMeters = cumDist[bestIdx],
                    type = TurnType.WAYPOINT,
                    turnAngleDeg = 0f,
                    latitude = wpt.latitude,
                    longitude = wpt.longitude,
                    elevationMeters = wpt.altitudeMeters,
                    instruction = "到达 $wptLabel",
                )
            }
        }

        val last = points.last()
        rawTurns += NavManeuver(
            pointIndex = points.lastIndex,
            distanceFromStartMeters = cumDist.last(),
            type = TurnType.ARRIVE,
            turnAngleDeg = 0f,
            latitude = last.latitude,
            longitude = last.longitude,
            elevationMeters = last.altitudeMeters,
            instruction = "到达终点",
        )

        return rawTurns.sortedWith(compareBy({ it.pointIndex }, { if (it.type == TurnType.WAYPOINT) 1 else 0 }))
    }

    fun classifyTurn(signedDeltaDeg: Float): TurnType {
        val a = abs(signedDeltaDeg)
        return when {
            a < MIN_TURN_ANGLE_DEG -> TurnType.CONTINUE
            a > 160f -> TurnType.U_TURN
            signedDeltaDeg > 0f && a < 55f -> TurnType.SLIGHT_RIGHT
            signedDeltaDeg > 0f && a <= 125f -> TurnType.TURN_RIGHT
            signedDeltaDeg > 0f -> TurnType.SHARP_RIGHT
            a < 55f -> TurnType.SLIGHT_LEFT
            a <= 125f -> TurnType.TURN_LEFT
            else -> TurnType.SHARP_LEFT
        }
    }

    fun defaultInstruction(type: TurnType): String = when (type) {
        TurnType.DEPART -> "出发"
        TurnType.CONTINUE -> "直行"
        TurnType.SLIGHT_LEFT -> "靠左微转"
        TurnType.TURN_LEFT -> "左转"
        TurnType.SHARP_LEFT -> "左急转"
        TurnType.SLIGHT_RIGHT -> "靠右微转"
        TurnType.TURN_RIGHT -> "右转"
        TurnType.SHARP_RIGHT -> "右急转"
        TurnType.U_TURN -> "掉头"
        TurnType.WAYPOINT -> "经过航点"
        TurnType.ARRIVE -> "到达终点"
    }

    fun normalizeSignedAngle(deg: Float): Float {
        var d = deg % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return d
    }

    private fun walkBackMeters(
        points: List<GpsTrackPoint>,
        startIdx: Int,
        targetMeters: Double,
        segmentBreakIndices: Set<Int>,
    ): Int? {
        var acc = 0.0
        var i = startIdx
        while (i > 0) {
            if (i in segmentBreakIndices) return null
            acc += ReplayDomain.haversineMeters(
                points[i].latitude, points[i].longitude,
                points[i - 1].latitude, points[i - 1].longitude,
            )
            i -= 1
            if (acc >= targetMeters) return i
        }
        return null
    }

    private fun walkForwardMeters(
        points: List<GpsTrackPoint>,
        startIdx: Int,
        targetMeters: Double,
        segmentBreakIndices: Set<Int>,
    ): Int? {
        var acc = 0.0
        var i = startIdx
        while (i < points.lastIndex) {
            if ((i + 1) in segmentBreakIndices) return null
            acc += ReplayDomain.haversineMeters(
                points[i].latitude, points[i].longitude,
                points[i + 1].latitude, points[i + 1].longitude,
            )
            i += 1
            if (acc >= targetMeters) return i
        }
        return null
    }
}
