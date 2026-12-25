package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.model.GpsWaypoint

data class NearbyWaypointMatch(
    val key: String,
    val waypoint: GpsWaypoint,
    val distanceMeters: Double,
)

data class ProximityCheckResult(
    val newlyEntered: List<NearbyWaypointMatch>,
    val updatedAlertedKeys: Set<String>,
)

/**
 * Pure hysteresis proximity detector for outdoor waypoints (water, camp, junction, danger).
 * Alerts once when entering [alertRadiusMeters] and resets only after moving past 2× radius.
 */
object WaypointProximityDetector {

    fun waypointKey(wpt: GpsWaypoint): String =
        "${wpt.name}|${"%.5f".format(wpt.latitude)}|${"%.5f".format(wpt.longitude)}"

    fun check(
        currentLat: Double,
        currentLon: Double,
        waypoints: List<GpsWaypoint>,
        alertedKeys: Set<String>,
        alertRadiusMeters: Double = 80.0,
    ): ProximityCheckResult {
        if (waypoints.isEmpty()) {
            return ProximityCheckResult(emptyList(), emptySet())
        }
        val resetRadius = alertRadiusMeters * 2.0
        val nextAlerted = alertedKeys.toMutableSet()
        val entered = mutableListOf<NearbyWaypointMatch>()

        waypoints.forEach { wpt ->
            val key = waypointKey(wpt)
            val dist = ReplayDomain.haversineMeters(currentLat, currentLon, wpt.latitude, wpt.longitude)
            when {
                dist <= alertRadiusMeters && !nextAlerted.contains(key) -> {
                    nextAlerted.add(key)
                    entered.add(NearbyWaypointMatch(key, wpt, dist))
                }
                dist > resetRadius && nextAlerted.contains(key) -> {
                    nextAlerted.remove(key)
                }
            }
        }
        return ProximityCheckResult(entered, nextAlerted)
    }
}
