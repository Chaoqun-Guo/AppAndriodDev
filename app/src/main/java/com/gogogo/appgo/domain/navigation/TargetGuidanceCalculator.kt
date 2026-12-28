package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.domain.safety.SosHelper
import kotlin.math.roundToInt

data class NavTarget(
    val name: String,
    val latitude: Double,
    val longitude: Double,
)

data class TargetGuidance(
    val target: NavTarget,
    val bearingDeg: Float,
    val distanceMeters: Double,
    val etaMinutes: Int?,
)

/**
 * Pure offline bearing, haversine distance, ETA, and coordinate/geo-URI parser
 * for temporary waypoint/camp/car compass guidance.
 */
object TargetGuidanceCalculator {
    const val DEFAULT_HIKING_SPEED_MPS = 1.1 // ~4.0 km/h fallback when stationary

    fun compute(
        currentLat: Double,
        currentLon: Double,
        target: NavTarget,
        speedMps: Double? = null,
    ): TargetGuidance {
        val dist = ReplayDomain.haversineMeters(currentLat, currentLon, target.latitude, target.longitude)
        val bearing = SosHelper.bearingDegrees(currentLat, currentLon, target.latitude, target.longitude)
        val effSpeed = speedMps?.takeIf { it.isFinite() && it >= 0.4 } ?: DEFAULT_HIKING_SPEED_MPS
        val etaMin = if (dist >= 15.0) (dist / effSpeed / 60.0).roundToInt().coerceAtLeast(1) else 0
        return TargetGuidance(
            target = target,
            bearingDeg = bearing,
            distanceMeters = dist,
            etaMinutes = etaMin,
        )
    }

    /**
     * Parses plain `"lat, lon"` / `"lat lon"` strings or `"geo:lat,lon?q=Label"` URIs.
     */
    fun parseCoordinateOrGeoUri(raw: String, fallbackName: String = ""): NavTarget? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        var label = fallbackName.trim()
        val coordPart = if (trimmed.startsWith("geo:", ignoreCase = true)) {
            val withoutScheme = trimmed.substring(4)
            val qIdx = withoutScheme.indexOf('?')
            if (qIdx >= 0) {
                val query = withoutScheme.substring(qIdx + 1)
                query.split('&').forEach { pair ->
                    val kv = pair.split('=', limit = 2)
                    if (kv.size == 2 && kv[0].equals("q", ignoreCase = true)) {
                        val decoded = runCatching {
                            java.net.URLDecoder.decode(kv[1], "UTF-8")
                        }.getOrDefault(kv[1])
                        // Handle geo:0,0?q=39.98,116.18(Label)
                        val parenStart = decoded.indexOf('(')
                        val parenEnd = decoded.indexOf(')')
                        if (parenStart >= 0 && parenEnd > parenStart) {
                            label = decoded.substring(parenStart + 1, parenEnd).trim()
                        } else if (label.isEmpty() && !decoded.contains(',')) {
                            label = decoded.trim()
                        }
                    }
                }
                withoutScheme.substring(0, qIdx)
            } else {
                withoutScheme
            }
        } else {
            trimmed
        }

        // Also extract coords from geo:0,0?q=lat,lon(...) if leading coords are 0,0
        val parts = coordPart.split(',', ' ', '，', '\t').mapNotNull { it.trim().takeIf(String::isNotEmpty) }
        var lat = parts.getOrNull(0)?.toDoubleOrNull()
        var lon = parts.getOrNull(1)?.toDoubleOrNull()
        if (trimmed.startsWith("geo:", ignoreCase = true) && (lat == null || lon == null || (lat == 0.0 && lon == 0.0))) {
            val qMatch = Regex("q=([-+]?\\d+(?:\\.\\d+)?)\\s*,\\s*([-+]?\\d+(?:\\.\\d+)?)").find(
                runCatching { java.net.URLDecoder.decode(trimmed, "UTF-8") }.getOrDefault(trimmed)
            )
            if (qMatch != null) {
                lat = qMatch.groupValues[1].toDoubleOrNull()
                lon = qMatch.groupValues[2].toDoubleOrNull()
            }
        }
        if (lat == null || lon == null || !lat.isFinite() || !lon.isFinite()) return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return NavTarget(
            name = label,
            latitude = lat,
            longitude = lon,
        )
    }
}
