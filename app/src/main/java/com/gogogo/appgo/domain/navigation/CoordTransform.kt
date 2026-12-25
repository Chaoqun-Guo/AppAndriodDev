package com.gogogo.appgo.domain.navigation

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-math coordinate conversion between GCJ-02 and WGS-84.
 *
 * OpenStreetMap, OpenTopoMap, OpenFreeMap, and native GPS hardware all use WGS-84.
 * This utility lets users accurately convert imported GCJ-02 tracks to WGS-84
 * with zero external SDK dependencies.
 */
object CoordTransform {
    private const val SEMI_MAJOR_AXIS = 6378245.0
    private const val ECCENTRICITY_SQ = 0.006693421622965943

    /**
     * Converts a WGS-84 coordinate to GCJ-02. Coordinates outside China's rough bounding box
     * are returned unchanged.
     */
    fun wgs84ToGcj02(lat: Double, lon: Double): Pair<Double, Double> {
        if (isOutOfChina(lat, lon)) return lat to lon
        val dLat = transformLat(lon - 105.0, lat - 35.0)
        val dLon = transformLon(lon - 105.0, lat - 35.0)
        val radLat = lat / 180.0 * PI
        var magic = sin(radLat)
        magic = 1.0 - ECCENTRICITY_SQ * magic * magic
        val sqrtMagic = sqrt(magic)
        val adjLat = (dLat * 180.0) / ((SEMI_MAJOR_AXIS * (1.0 - ECCENTRICITY_SQ)) / (magic * sqrtMagic) * PI)
        val adjLon = (dLon * 180.0) / (SEMI_MAJOR_AXIS / sqrtMagic * cos(radLat) * PI)
        return (lat + adjLat) to (lon + adjLon)
    }

    /**
     * Converts a GCJ-02 coordinate back to WGS-84 using fixed-point iteration
     * for sub-meter accuracy.
     */
    fun gcj02ToWgs84(gcjLat: Double, gcjLon: Double): Pair<Double, Double> {
        if (isOutOfChina(gcjLat, gcjLon)) return gcjLat to gcjLon
        var wgsLat = gcjLat
        var wgsLon = gcjLon
        repeat(6) {
            val (estLat, estLon) = wgs84ToGcj02(wgsLat, wgsLon)
            val errLat = estLat - gcjLat
            val errLon = estLon - gcjLon
            wgsLat -= errLat
            wgsLon -= errLon
            if (abs(errLat) < 1e-8 && abs(errLon) < 1e-8) {
                return wgsLat to wgsLon
            }
        }
        return wgsLat to wgsLon
    }

    fun isOutOfChina(lat: Double, lon: Double): Boolean =
        lon < 72.004 || lon > 137.8347 || lat < 0.8293 || lat > 55.8271

    private fun transformLat(x: Double, y: Double): Double {
        var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
        ret += (160.0 * sin(y / 12.0 * PI) + 320.0 * sin(y * PI / 30.0)) * 2.0 / 3.0
        return ret
    }

    private fun transformLon(x: Double, y: Double): Double {
        var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
        ret += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0
        return ret
    }
}
