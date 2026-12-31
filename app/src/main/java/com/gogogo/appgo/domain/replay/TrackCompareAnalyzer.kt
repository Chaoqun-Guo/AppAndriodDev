package com.gogogo.appgo.domain.replay

import com.gogogo.appgo.model.GpsTrackPoint
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

data class GeoBounds(
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
)

data class TrackCompareSeries(
    val id: String,
    val label: String,
    val points: List<GpsTrackPoint>,
    val totalDistanceMeters: Double,
    val durationSeconds: Long,
    val elevationGainMeters: Double,
    val elevationLossMeters: Double,
    val minElevationMeters: Double?,
    val maxElevationMeters: Double?,
    val averagePaceSecondsPerKm: Int?,
    /** Downsampled `(cumulativeDistanceMeters, altitudeMeters)` pairs. */
    val elevationProfile: List<Pair<Double, Double>>,
)

/**
 * Pure offline analyzer for overlaying multiple GPX tracks on shared map and elevation axes.
 */
object TrackCompareAnalyzer {
    const val MAX_COMPARE_TRACKS = 6
    private const val MAX_PROFILE_SAMPLES = 120
    private const val MAX_MAP_SAMPLES = 220

    fun buildElevationProfile(
        points: List<GpsTrackPoint>,
        maxSamples: Int = MAX_PROFILE_SAMPLES,
    ): List<Pair<Double, Double>> {
        if (points.isEmpty()) return emptyList()
        val raw = ArrayList<Pair<Double, Double>>(points.size)
        var dist = 0.0
        var prev: GpsTrackPoint? = null
        points.forEach { pt ->
            val p = prev
            if (p != null) {
                dist += ReplayDomain.haversineMeters(p.latitude, p.longitude, pt.latitude, pt.longitude)
            }
            val alt = pt.altitudeMeters
            if (alt != null && alt.isFinite()) {
                raw.add(dist to alt)
            }
            prev = pt
        }
        return downsample(raw, maxSamples)
    }

    fun downsamplePoints(
        points: List<GpsTrackPoint>,
        maxSamples: Int = MAX_MAP_SAMPLES,
    ): List<GpsTrackPoint> = downsample(points, maxSamples)

    private fun <T> downsample(items: List<T>, maxSamples: Int): List<T> {
        if (items.size <= maxSamples || maxSamples < 2) return items
        val result = ArrayList<T>(maxSamples)
        val step = (items.size - 1).toDouble() / (maxSamples - 1).toDouble()
        for (i in 0 until maxSamples) {
            val idx = (i * step).toInt().coerceIn(0, items.lastIndex)
            result.add(items[idx])
        }
        return result
    }

    fun computeGeoBounds(tracks: List<TrackCompareSeries>): GeoBounds? {
        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var minLon = Double.POSITIVE_INFINITY
        var maxLon = Double.NEGATIVE_INFINITY
        var found = false
        tracks.forEach { track ->
            track.points.forEach { pt ->
                if (pt.latitude.isFinite() && pt.longitude.isFinite()) {
                    minLat = min(minLat, pt.latitude)
                    maxLat = max(maxLat, pt.latitude)
                    minLon = min(minLon, pt.longitude)
                    maxLon = max(maxLon, pt.longitude)
                    found = true
                }
            }
        }
        return if (found) GeoBounds(minLat, maxLat, minLon, maxLon) else null
    }

    fun computeElevationBounds(tracks: List<TrackCompareSeries>): Pair<Double, Double>? {
        var minAlt = Double.POSITIVE_INFINITY
        var maxAlt = Double.NEGATIVE_INFINITY
        var found = false
        tracks.forEach { track ->
            track.elevationProfile.forEach { (_, alt) ->
                if (alt.isFinite()) {
                    minAlt = min(minAlt, alt)
                    maxAlt = max(maxAlt, alt)
                    found = true
                }
            }
        }
        if (!found) return null
        if (maxAlt - minAlt < 10.0) {
            val mid = (maxAlt + minAlt) * 0.5
            return (mid - 5.0) to (mid + 5.0)
        }
        val pad = (maxAlt - minAlt) * 0.08
        return (minAlt - pad) to (maxAlt + pad)
    }

    fun maxDistanceMeters(tracks: List<TrackCompareSeries>): Double =
        tracks.maxOfOrNull { t ->
            max(t.totalDistanceMeters, t.elevationProfile.lastOrNull()?.first ?: 0.0)
        }?.coerceAtLeast(1.0) ?: 1.0

    /**
     * Aspect-ratio-preserving equirectangular projection with cosine latitude correction.
     * North is up (smaller Y), East is right (larger X).
     */
    fun projectEquirectangular(
        lat: Double,
        lon: Double,
        bounds: GeoBounds,
        width: Float,
        height: Float,
        padPx: Float,
    ): Pair<Float, Float> {
        val usableW = (width - padPx * 2f).coerceAtLeast(1f)
        val usableH = (height - padPx * 2f).coerceAtLeast(1f)
        val midLatRad = Math.toRadians((bounds.minLat + bounds.maxLat) * 0.5)
        val cosLat = cos(midLatRad).coerceAtLeast(0.1)
        val spanLon = ((bounds.maxLon - bounds.minLon) * cosLat).coerceAtLeast(1e-5)
        val spanLat = (bounds.maxLat - bounds.minLat).coerceAtLeast(1e-5)

        val scale = min(usableW / spanLon.toFloat(), usableH / spanLat.toFloat())
        val drawW = spanLon.toFloat() * scale
        val drawH = spanLat.toFloat() * scale
        val offsetX = padPx + (usableW - drawW) * 0.5f
        val offsetY = padPx + (usableH - drawH) * 0.5f

        val x = offsetX + ((lon - bounds.minLon) * cosLat).toFloat() * scale
        val y = offsetY + (bounds.maxLat - lat).toFloat() * scale
        return x to y
    }
}
