package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.domain.replay.ReplayDomain

/**
 * Result of comparing a routed path's length against the straight-line chain of its waypoints.
 * Helps surface OpenStreetMap dead-end/disconnected-footway detours and extreme one-way loops.
 */
data class DetourAnalysis(
    val straightLineMeters: Double,
    val routeDistanceMeters: Double,
    val ratio: Double,
    val isSevereDetour: Boolean,
)

object RouteDetourAnalyzer {
    const val DEFAULT_MIN_ROUTE_METERS = 1_500.0
    const val DEFAULT_MIN_RATIO = 3.0
    const val DEFAULT_MIN_STRAIGHT_METERS = 100.0

    /**
     * Sums straight-line haversine distances across consecutive waypoints so multi-stop and
     * closed-loop plans are measured leg by leg instead of start-to-end only.
     */
    fun straightLineChainMeters(waypoints: List<Pair<Double, Double>>): Double {
        if (waypoints.size < 2) return 0.0
        var sum = 0.0
        for (i in 1 until waypoints.size) {
            sum += ReplayDomain.haversineMeters(
                waypoints[i - 1].first, waypoints[i - 1].second,
                waypoints[i].first, waypoints[i].second,
            )
        }
        return sum
    }

    fun analyze(
        waypoints: List<Pair<Double, Double>>,
        routeDistanceMeters: Double,
        minRouteMeters: Double = DEFAULT_MIN_ROUTE_METERS,
        minRatio: Double = DEFAULT_MIN_RATIO,
        minStraightMeters: Double = DEFAULT_MIN_STRAIGHT_METERS,
    ): DetourAnalysis? {
        if (waypoints.size < 2 || !routeDistanceMeters.isFinite() || routeDistanceMeters <= 0.0) {
            return null
        }
        val straight = straightLineChainMeters(waypoints)
        if (!straight.isFinite() || straight < minStraightMeters) {
            return null
        }
        val ratio = routeDistanceMeters / straight
        val severe = routeDistanceMeters >= minRouteMeters && ratio >= minRatio
        return DetourAnalysis(
            straightLineMeters = straight,
            routeDistanceMeters = routeDistanceMeters,
            ratio = ratio,
            isSevereDetour = severe,
        )
    }
}
