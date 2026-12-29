package com.gogogo.appgo.domain.navigation

import kotlin.math.floor

data class BRouterSegmentTile(
    val westLonDeg: Int,
    val southLatDeg: Int,
) {
    val fileName: String
        get() {
            val ew = if (westLonDeg >= 0) "E$westLonDeg" else "W${-westLonDeg}"
            val ns = if (southLatDeg >= 0) "N$southLatDeg" else "S${-southLatDeg}"
            return "${ew}_${ns}.rd5"
        }

    val downloadUrl: String
        get() = "${BRouterSegmentTileHelper.SEGMENTS_BASE_URL}$fileName"
}

/**
 * Pure Kotlin helper for BRouter's 5°×5° offline routing graph tiles (`.rd5`).
 * Prepares Phase 1 of fully offline dynamic routing without bundling large binaries in the APK.
 */
object BRouterSegmentTileHelper {
    const val SEGMENTS_BASE_URL = "https://brouter.de/brouter/segments4/"
    const val TILE_SIZE_DEG = 5

    fun tileForCoordinate(latitude: Double, longitude: Double): BRouterSegmentTile {
        val west = (floor(longitude / TILE_SIZE_DEG) * TILE_SIZE_DEG).toInt().coerceIn(-180, 175)
        val south = (floor(latitude / TILE_SIZE_DEG) * TILE_SIZE_DEG).toInt().coerceIn(-90, 85)
        return BRouterSegmentTile(westLonDeg = west, southLatDeg = south)
    }

    fun tilesForBounds(
        minLat: Double,
        minLon: Double,
        maxLat: Double,
        maxLon: Double,
    ): List<BRouterSegmentTile> {
        val loLon = (floor(minLon / TILE_SIZE_DEG) * TILE_SIZE_DEG).toInt().coerceIn(-180, 175)
        val hiLon = (floor(maxLon / TILE_SIZE_DEG) * TILE_SIZE_DEG).toInt().coerceIn(-180, 175)
        val loLat = (floor(minLat / TILE_SIZE_DEG) * TILE_SIZE_DEG).toInt().coerceIn(-90, 85)
        val hiLat = (floor(maxLat / TILE_SIZE_DEG) * TILE_SIZE_DEG).toInt().coerceIn(-90, 85)
        val tiles = mutableListOf<BRouterSegmentTile>()
        var lat = loLat
        while (lat <= hiLat) {
            var lon = loLon
            while (lon <= hiLon) {
                tiles += BRouterSegmentTile(westLonDeg = lon, southLatDeg = lat)
                lon += TILE_SIZE_DEG
            }
            lat += TILE_SIZE_DEG
        }
        return tiles
    }
}
