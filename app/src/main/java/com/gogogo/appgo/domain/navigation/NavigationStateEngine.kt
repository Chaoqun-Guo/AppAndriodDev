package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.domain.safety.SosHelper
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import kotlin.math.roundToInt

enum class NavSessionStatus { IDLE, FOLLOWING, OFF_ROUTE, ARRIVED }

data class NavigationSnapshot(
    val status: NavSessionStatus = NavSessionStatus.IDLE,
    val routeName: String = "",
    val routeTotalMeters: Double = 0.0,
    val matchedIndex: Int = 0,
    val completedMeters: Double = 0.0,
    val remainingMeters: Double = 0.0,
    val remainingGainMeters: Double = 0.0,
    val etaSeconds: Long? = null,
    val nextManeuver: NavManeuver? = null,
    val distanceToNextManeuverMeters: Double? = null,
    val followingManeuver: NavManeuver? = null,
    val distanceToFollowingManeuverMeters: Double? = null,
    val bearingToTargetDeg: Float? = null,
    val offRouteDistanceMeters: Double? = null,
    val rejoinPoint: Pair<Double, Double>? = null,
    val progressFraction: Float = 0f,
    val voicePromptToSpeak: String? = null,
    val shouldVibrate: Boolean = false,
)

/**
 * Pure Kotlin stateful turn-by-turn navigation engine with:
 * - Forward-window progress matching (prevents back-jumping on loops/out-and-backs)
 * - Hysteresis off-route state machine (2 consecutive hits to enter / recover)
 * - Automatic rejoin vector pointing back to the nearest trail point
 * - Throttled voice prompts (80m preview & 25m imminent per maneuver, 30s off-route cooldown)
 */
class NavigationStateEngine {
    private var status: NavSessionStatus = NavSessionStatus.IDLE
    private var travelMode: NavTravelMode = NavTravelMode.HIKE
    private var routeName: String = ""
    private var routePoints: List<GpsTrackPoint> = emptyList()
    private var maneuvers: List<NavManeuver> = emptyList()
    private var routeTotalMeters: Double = 0.0
    private var segmentBreakIndices: Set<Int> = emptySet()
    private var lastMatchedIndex: Int? = null
    private var offRouteStreak: Int = 0
    private var onRouteStreak: Int = 0
    private var lastOffRoutePromptMillis: Long = 0L
    private var hasPromptedOffRoute: Boolean = false
    private var arrivalAnnounced: Boolean = false
    private val previewAnnounced = mutableSetOf<Int>()
    private val imminentAnnounced = mutableSetOf<Int>()

    fun start(
        routeName: String,
        points: List<GpsTrackPoint>,
        waypoints: List<GpsWaypoint> = emptyList(),
        segmentBreakIndices: Set<Int> = emptySet(),
        travelMode: NavTravelMode = NavTravelMode.HIKE,
    ) {
        this.routeName = routeName
        this.travelMode = travelMode
        this.routePoints = points
        this.segmentBreakIndices = segmentBreakIndices
        this.maneuvers = RouteManeuverExtractor.extract(points, waypoints, segmentBreakIndices)
        this.routeTotalMeters = computeTotalMeters(points, segmentBreakIndices)
        this.status = if (points.size >= 2) NavSessionStatus.FOLLOWING else NavSessionStatus.IDLE
        this.lastMatchedIndex = null
        this.offRouteStreak = 0
        this.onRouteStreak = 0
        this.lastOffRoutePromptMillis = 0L
        this.hasPromptedOffRoute = false
        this.arrivalAnnounced = false
        this.previewAnnounced.clear()
        this.imminentAnnounced.clear()
    }

    fun stop() {
        status = NavSessionStatus.IDLE
        routePoints = emptyList()
        maneuvers = emptyList()
        lastMatchedIndex = null
        previewAnnounced.clear()
        imminentAnnounced.clear()
    }

    fun currentStatus(): NavSessionStatus = status

    fun activeManeuvers(): List<NavManeuver> = maneuvers

    fun update(
        latitude: Double,
        longitude: Double,
        thresholdMeters: Double = 30.0,
        nowMillis: Long = System.currentTimeMillis(),
        currentSpeedMps: Double? = null,
    ): NavigationSnapshot {
        if (routePoints.size < 2 || status == NavSessionStatus.IDLE) {
            return NavigationSnapshot(status = NavSessionStatus.IDLE)
        }

        val offEval = OffRouteDetector.evaluate(
            latitude = latitude,
            longitude = longitude,
            referencePoints = routePoints,
            thresholdMeters = thresholdMeters,
        ) ?: return NavigationSnapshot(status = status, routeName = routeName)

        val progress = RouteProgressCalculator.compute(
            currentLat = latitude,
            currentLon = longitude,
            referencePoints = routePoints,
            lastMatchedIndex = lastMatchedIndex,
            travelMode = travelMode,
            currentSpeedMps = currentSpeedMps,
            segmentBreakIndices = segmentBreakIndices,
        )
        val matchedIdx = progress?.closestIndex ?: offEval.nearestSegmentIndex
        lastMatchedIndex = matchedIdx

        val endPt = routePoints.last()
        val distToEnd = ReplayDomain.haversineMeters(latitude, longitude, endPt.latitude, endPt.longitude)
        val prevStatus = status
        var voicePrompt: String? = null
        var shouldVibrate = false

        if (distToEnd <= ARRIVAL_RADIUS_METERS && (progress?.progressFraction ?: 0f) >= 0.65f) {
            status = NavSessionStatus.ARRIVED
            if (!arrivalAnnounced) {
                arrivalAnnounced = true
                voicePrompt = "已到达目的地"
                shouldVibrate = true
            }
        } else {
            val recoverThreshold = thresholdMeters * HYSTERESIS_RECOVER_FACTOR
            val extremeOffRouteThreshold = maxOf(thresholdMeters * 3.0, EXTREME_OFF_ROUTE_MIN_METERS)
            if (offEval.distanceMeters > extremeOffRouteThreshold) {
                // Far from trail (e.g. opening a saved route from home) -> flag OFF_ROUTE immediately
                offRouteStreak = STREAK_REQUIRED
                onRouteStreak = 0
                status = NavSessionStatus.OFF_ROUTE
            } else if (offEval.distanceMeters > thresholdMeters) {
                offRouteStreak += 1
                onRouteStreak = 0
                if (offRouteStreak >= STREAK_REQUIRED) {
                    status = NavSessionStatus.OFF_ROUTE
                }
            } else if (offEval.distanceMeters <= recoverThreshold) {
                onRouteStreak += 1
                offRouteStreak = 0
                if (prevStatus == NavSessionStatus.OFF_ROUTE && onRouteStreak >= STREAK_REQUIRED) {
                    status = NavSessionStatus.FOLLOWING
                    hasPromptedOffRoute = false
                    voicePrompt = "已回到航线"
                }
            } else {
                offRouteStreak = 0
                onRouteStreak = 0
            }
        }

        val completedMeters = progress?.completedDistanceMeters ?: 0.0
        val remainingMeters = progress?.remainingDistanceMeters ?: 0.0
        val rejoinPt = routePoints.getOrNull(offEval.nearestSegmentIndex)?.let { it.latitude to it.longitude }
        val nextManeuverIdx = maneuvers.indexOfFirst { m ->
            m.type != TurnType.DEPART && (
                m.pointIndex > matchedIdx ||
                    (m.pointIndex == matchedIdx && m.type != TurnType.ARRIVE && m.pointIndex !in imminentAnnounced)
                )
        }
        val nextManeuver = if (nextManeuverIdx >= 0) maneuvers[nextManeuverIdx] else maneuvers.lastOrNull()
        val followingManeuver = if (nextManeuverIdx >= 0) maneuvers.getOrNull(nextManeuverIdx + 1) else null
        val distToNext = nextManeuver?.let { m ->
            if (status == NavSessionStatus.OFF_ROUTE || offEval.distanceMeters > thresholdMeters) {
                ReplayDomain.haversineMeters(latitude, longitude, m.latitude, m.longitude)
            } else {
                // Measure along-route distance so curves/loops stay consistent with remainingMeters
                (m.distanceFromStartMeters - completedMeters).coerceIn(0.0, remainingMeters.coerceAtLeast(0.0))
            }
        }
        val distToFollowing = followingManeuver?.let { f ->
            if (nextManeuver != null) {
                (f.distanceFromStartMeters - nextManeuver.distanceFromStartMeters).coerceAtLeast(0.0)
            } else null
        }

        val bearingToTarget = when {
            status == NavSessionStatus.OFF_ROUTE && rejoinPt != null ->
                SosHelper.bearingDegrees(latitude, longitude, rejoinPt.first, rejoinPt.second)
            nextManeuver != null ->
                SosHelper.bearingDegrees(latitude, longitude, nextManeuver.latitude, nextManeuver.longitude)
            else -> null
        }

        if (voicePrompt == null) {
            when (status) {
                NavSessionStatus.OFF_ROUTE -> {
                    if (!hasPromptedOffRoute || nowMillis - lastOffRoutePromptMillis >= OFF_ROUTE_COOLDOWN_MS) {
                        hasPromptedOffRoute = true
                        lastOffRoutePromptMillis = nowMillis
                        voicePrompt = "已偏离航线约 ${offEval.distanceMeters.roundToInt()} 米，请按指示方向回归"
                        shouldVibrate = true
                    }
                }
                NavSessionStatus.FOLLOWING -> {
                    if (nextManeuver != null && distToNext != null && nextManeuver.type != TurnType.DEPART) {
                        val key = nextManeuver.pointIndex
                        if (distToNext <= IMMINENT_PROMPT_METERS && imminentAnnounced.add(key)) {
                            voicePrompt = "前方${nextManeuver.instruction}"
                        } else if (distToNext <= PREVIEW_PROMPT_METERS && previewAnnounced.add(key)) {
                            voicePrompt = "前方约 ${distToNext.roundToInt()} 米${nextManeuver.instruction}"
                        }
                    }
                }
                else -> Unit
            }
        }

        return NavigationSnapshot(
            status = status,
            routeName = routeName,
            routeTotalMeters = routeTotalMeters,
            matchedIndex = matchedIdx,
            completedMeters = progress?.completedDistanceMeters ?: 0.0,
            remainingMeters = progress?.remainingDistanceMeters ?: 0.0,
            remainingGainMeters = progress?.remainingElevationGainMeters ?: 0.0,
            etaSeconds = progress?.estimatedRemainingSeconds,
            nextManeuver = nextManeuver,
            distanceToNextManeuverMeters = distToNext,
            followingManeuver = followingManeuver,
            distanceToFollowingManeuverMeters = distToFollowing,
            bearingToTargetDeg = bearingToTarget,
            offRouteDistanceMeters = offEval.distanceMeters,
            rejoinPoint = if (status == NavSessionStatus.OFF_ROUTE) rejoinPt else null,
            progressFraction = progress?.progressFraction ?: 0f,
            voicePromptToSpeak = voicePrompt,
            shouldVibrate = shouldVibrate,
        )
    }

    private fun computeTotalMeters(points: List<GpsTrackPoint>, segmentBreakIndices: Set<Int>): Double {
        var total = 0.0
        for (i in 1 until points.size) {
            if (i in segmentBreakIndices) continue
            total += ReplayDomain.haversineMeters(
                points[i - 1].latitude, points[i - 1].longitude,
                points[i].latitude, points[i].longitude,
            )
        }
        return total
    }

    companion object {
        const val ARRIVAL_RADIUS_METERS = 25.0
        const val PREVIEW_PROMPT_METERS = 80.0
        const val IMMINENT_PROMPT_METERS = 25.0
        const val HYSTERESIS_RECOVER_FACTOR = 0.7
        const val STREAK_REQUIRED = 2
        const val EXTREME_OFF_ROUTE_MIN_METERS = 150.0
        const val OFF_ROUTE_COOLDOWN_MS = 30_000L

        /**
         * Computes an adaptive MapLibre zoom level based on upcoming turn proximity
         * and current travel speed / transport mode.
         */
        fun computeAdaptiveZoom(
            distanceToNextManeuverMeters: Double?,
            speedMps: Double?,
            isDriving: Boolean = false,
            isCycling: Boolean = false,
        ): Double {
            if (distanceToNextManeuverMeters != null && distanceToNextManeuverMeters.isFinite()) {
                when {
                    distanceToNextManeuverMeters <= 80.0 -> return 17.0
                    distanceToNextManeuverMeters <= 220.0 -> return 16.0
                }
            }
            val spd = speedMps?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            return when {
                spd >= 20.0 -> 12.8
                isDriving || spd >= 10.0 -> 13.6
                isCycling || spd >= 4.0 -> 14.6
                else -> 15.5
            }
        }
    }
}
