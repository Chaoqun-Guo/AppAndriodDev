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

    /**
     * Linearly interpolates elevation at [distanceMeters] along a sorted `(distance, altitude)` profile.
     * Returns `null` if the profile is empty or [distanceMeters] is outside the track's length (with tiny slack).
     */
    fun sampleElevationAtDistance(
        profile: List<Pair<Double, Double>>,
        distanceMeters: Double,
    ): Double? {
        if (profile.isEmpty() || !distanceMeters.isFinite()) return null
        if (profile.size == 1) return profile.first().second
        val maxD = profile.last().first
        if (distanceMeters > maxD + 1e-3) return null
        if (distanceMeters <= profile.first().first) return profile.first().second
        if (distanceMeters >= maxD) return profile.last().second
        for (i in 1 until profile.size) {
            val (d1, a1) = profile[i]
            if (distanceMeters <= d1) {
                val (d0, a0) = profile[i - 1]
                val span = d1 - d0
                if (span <= 1e-6) return a1
                val t = ((distanceMeters - d0) / span).coerceIn(0.0, 1.0)
                return a0 + (a1 - a0) * t
            }
        }
        return profile.last().second
    }

    /**
     * Samples an interpolated `(lat, lon)` coordinate along [points] at normalized fraction `0f..1f`.
     */
    fun sampleLatLonAtFraction(
        points: List<GpsTrackPoint>,
        fraction: Float,
    ): Pair<Double, Double>? {
        if (points.isEmpty()) return null
        if (points.size == 1) return points.first().latitude to points.first().longitude
        val clamped = fraction.coerceIn(0f, 1f).toDouble()
        val pos = clamped * (points.size - 1)
        val idx0 = pos.toInt().coerceIn(0, points.lastIndex)
        val idx1 = (idx0 + 1).coerceIn(0, points.lastIndex)
        val t = pos - idx0
        val p0 = points[idx0]
        val p1 = points[idx1]
        return (p0.latitude + (p1.latitude - p0.latitude) * t) to
            (p0.longitude + (p1.longitude - p0.longitude) * t)
    }

    /**
     * Formats a concise plain-text comparison summary for sharing via Android's share sheet.
     */
    fun formatComparisonSummary(
        tracks: List<TrackCompareSeries>,
        isZh: Boolean,
        useImperial: Boolean = false,
    ): String {
        if (tracks.isEmpty()) return ""
        val sb = StringBuilder()
        val header = if (isZh) "AppGo 轨迹对比 (${tracks.size} 条)" else "AppGo Track Compare (${tracks.size} tracks)"
        sb.appendLine(header)
        sb.appendLine("──────────")
        fun fmtDist(m: Double): String = if (useImperial) {
            String.format(java.util.Locale.US, "%.2f mi", m / 1609.344)
        } else {
            String.format(java.util.Locale.US, "%.2f km", m / 1000.0)
        }
        fun fmtAlt(m: Double): String = if (useImperial) {
            "${(m * 3.28084).toInt()} ft"
        } else {
            "${m.toInt()} m"
        }
        fun fmtDur(s: Long): String {
            val h = s / 3600L
            val min = (s % 3600L) / 60L
            val sec = s % 60L
            return if (h > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", h, min, sec)
            else String.format(java.util.Locale.US, "%02d:%02d", min, sec)
        }
        tracks.forEachIndexed { idx, t ->
            sb.appendLine("${idx + 1}. ${t.label}")
            val line = if (isZh) {
                "   距离 ${fmtDist(t.totalDistanceMeters)} · 爬升 +${fmtAlt(t.elevationGainMeters)} / -${fmtAlt(t.elevationLossMeters)} · 时长 ${fmtDur(t.durationSeconds)}"
            } else {
                "   Dist ${fmtDist(t.totalDistanceMeters)} · Elev +${fmtAlt(t.elevationGainMeters)} / -${fmtAlt(t.elevationLossMeters)} · Time ${fmtDur(t.durationSeconds)}"
            }
            sb.appendLine(line)
            val maxAlt = t.maxElevationMeters
            val minAlt = t.minElevationMeters
            if (maxAlt != null && minAlt != null) {
                sb.appendLine(
                    if (isZh) "   海拔 ${fmtAlt(minAlt)} ~ ${fmtAlt(maxAlt)}"
                    else "   Alt ${fmtAlt(minAlt)} ~ ${fmtAlt(maxAlt)}",
                )
            }
        }
        if (tracks.size >= 2) {
            val longest = tracks.maxBy { it.totalDistanceMeters }
            val shortest = tracks.minBy { it.totalDistanceMeters }
            val maxClimb = tracks.maxBy { it.elevationGainMeters }
            val minClimb = tracks.minBy { it.elevationGainMeters }
            sb.appendLine("──────────")
            val distDiff = longest.totalDistanceMeters - shortest.totalDistanceMeters
            val climbDiff = maxClimb.elevationGainMeters - minClimb.elevationGainMeters
            if (isZh) {
                sb.appendLine("距离差：${fmtDist(distDiff)}（${longest.label} vs ${shortest.label}）")
                sb.appendLine("爬升差：${fmtAlt(climbDiff)}（${maxClimb.label} vs ${minClimb.label}）")
            } else {
                sb.appendLine("Distance delta: ${fmtDist(distDiff)} (${longest.label} vs ${shortest.label})")
                sb.appendLine("Climb delta: ${fmtAlt(climbDiff)} (${maxClimb.label} vs ${minClimb.label})")
            }
        }
        return sb.toString().trimEnd()
    }
}
