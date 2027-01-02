package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.data.FavoritePlace
import com.gogogo.appgo.data.FavoritePlaceCategory
import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.WaypointCategory
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

enum class OfflinePoiCategory(val glyph: String) {
    ALL("◎"),
    PEAK("▲"),
    WATER("≈"),
    CAMP("△"),
    PARKING("P"),
    OTHER("★"),
}

enum class OfflinePoiSource {
    FAVORITE,
    GPX_WAYPOINT,
}

data class OfflinePoiItem(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val elevationMeters: Double? = null,
    val category: OfflinePoiCategory = OfflinePoiCategory.OTHER,
    val source: OfflinePoiSource,
    val sourceLabel: String = "",
    val note: String = "",
)

data class RankedOfflinePoi(
    val item: OfflinePoiItem,
    val distanceMeters: Double?,
    val bearingDegrees: Float?,
    val elevationDeltaMeters: Double?,
)

/**
 * Pure Kotlin offline POI indexer aggregating saved favorites and local GPX waypoints.
 * Supports category filtering, keyword search, proximity deduplication, and nearest-first
 * bearing/distance/elevation-delta ranking with zero network calls.
 */
object OfflinePoiIndex {
    private const val DEDUP_EPS_DEG = 0.00015 // ~15m

    fun fromFavorite(place: FavoritePlace): OfflinePoiItem = OfflinePoiItem(
        id = "fav:${place.id}",
        name = place.name,
        latitude = place.latitude,
        longitude = place.longitude,
        elevationMeters = null,
        category = when (place.category) {
            FavoritePlaceCategory.PEAK -> OfflinePoiCategory.PEAK
            FavoritePlaceCategory.WATER -> OfflinePoiCategory.WATER
            FavoritePlaceCategory.CAMP -> OfflinePoiCategory.CAMP
            FavoritePlaceCategory.PARKING -> OfflinePoiCategory.PARKING
            FavoritePlaceCategory.HOME,
            FavoritePlaceCategory.GENERAL,
            -> OfflinePoiCategory.OTHER
        },
        source = OfflinePoiSource.FAVORITE,
        sourceLabel = "★",
    )

    fun fromWaypoint(
        trackName: String,
        waypoint: GpsWaypoint,
        index: Int,
    ): OfflinePoiItem = OfflinePoiItem(
        id = "wpt:$trackName:$index",
        name = waypoint.name.ifBlank { trackName },
        latitude = waypoint.latitude,
        longitude = waypoint.longitude,
        elevationMeters = waypoint.altitudeMeters,
        category = mapWaypointCategory(waypoint.category, waypoint.name),
        source = OfflinePoiSource.GPX_WAYPOINT,
        sourceLabel = trackName,
        note = waypoint.note,
    )

    fun mapWaypointCategory(cat: WaypointCategory, name: String): OfflinePoiCategory {
        // Explicit GPX waypoint category always wins over heuristic name matching
        when (cat) {
            WaypointCategory.WATER -> return OfflinePoiCategory.WATER
            WaypointCategory.CAMP -> return OfflinePoiCategory.CAMP
            WaypointCategory.VIEW -> return OfflinePoiCategory.PEAK
            WaypointCategory.DANGER,
            WaypointCategory.JUNCTION,
            WaypointCategory.NOTE,
            -> Unit
        }
        val low = name.lowercase(Locale.ROOT)
        return when {
            low.contains("水") || low.contains("泉") || low.contains("spring") || low.contains("water") ->
                OfflinePoiCategory.WATER
            low.contains("营") || low.contains("camp") || low.contains("hut") || low.contains("shelter") ->
                OfflinePoiCategory.CAMP
            low.contains("峰") || low.contains("顶") || low.contains("山口") || low.contains("peak") || low.contains("summit") || low.contains("pass") ->
                OfflinePoiCategory.PEAK
            low.contains("停车") || low.contains("park") || low.contains("trailhead") ->
                OfflinePoiCategory.PARKING
            else -> OfflinePoiCategory.OTHER
        }
    }

    fun deduplicate(items: List<OfflinePoiItem>): List<OfflinePoiItem> {
        val out = mutableListOf<OfflinePoiItem>()
        // Favorites first so they always win ties against GPX waypoints at the same coordinate
        val ordered = items.sortedBy { if (it.source == OfflinePoiSource.FAVORITE) 0 else 1 }
        for (item in ordered) {
            if (!item.latitude.isFinite() || !item.longitude.isFinite()) continue
            if (item.latitude !in -90.0..90.0 || item.longitude !in -180.0..180.0) continue
            val dup = out.any { existing ->
                existing.name.equals(item.name, ignoreCase = true) &&
                    abs(existing.latitude - item.latitude) < DEDUP_EPS_DEG &&
                    abs(existing.longitude - item.longitude) < DEDUP_EPS_DEG
            }
            if (!dup) out += item
        }
        return out
    }

    fun query(
        items: List<OfflinePoiItem>,
        currentLatLon: Pair<Double, Double>?,
        currentAltMeters: Double?,
        category: OfflinePoiCategory = OfflinePoiCategory.ALL,
        searchQuery: String = "",
        maxResults: Int = 80,
    ): List<RankedOfflinePoi> {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        val filtered = deduplicate(items).filter { item ->
            val catOk = category == OfflinePoiCategory.ALL || item.category == category
            val queryOk = q.isEmpty() ||
                item.name.lowercase(Locale.ROOT).contains(q) ||
                item.sourceLabel.lowercase(Locale.ROOT).contains(q) ||
                item.note.lowercase(Locale.ROOT).contains(q)
            catOk && queryOk
        }
        val ranked = filtered.map { item ->
            val dist = currentLatLon?.let { (lat, lon) ->
                ReplayDomain.haversineMeters(lat, lon, item.latitude, item.longitude)
            }
            val bearing = currentLatLon?.let { (lat, lon) ->
                initialBearingDegrees(lat, lon, item.latitude, item.longitude)
            }
            val deltaAlt = if (currentAltMeters != null && currentAltMeters.isFinite() && item.elevationMeters != null && item.elevationMeters.isFinite()) {
                item.elevationMeters - currentAltMeters
            } else null
            RankedOfflinePoi(
                item = item,
                distanceMeters = dist,
                bearingDegrees = bearing,
                elevationDeltaMeters = deltaAlt,
            )
        }
        val sorted = if (currentLatLon != null) {
            ranked.sortedBy { it.distanceMeters ?: Double.MAX_VALUE }
        } else {
            ranked.sortedBy { it.item.name.lowercase(Locale.ROOT) }
        }
        return sorted.take(maxResults.coerceAtLeast(1))
    }

    fun initialBearingDegrees(lat1Deg: Double, lon1Deg: Double, lat2Deg: Double, lon2Deg: Double): Float {
        val phi1 = Math.toRadians(lat1Deg)
        val phi2 = Math.toRadians(lat2Deg)
        val dLon = Math.toRadians(lon2Deg - lon1Deg)
        val y = sin(dLon) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLon)
        val deg = Math.toDegrees(atan2(y, x))
        return (((deg % 360.0) + 360.0) % 360.0).toFloat()
    }
}
