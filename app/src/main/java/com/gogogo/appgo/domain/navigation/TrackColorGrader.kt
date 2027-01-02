package com.gogogo.appgo.domain.navigation

import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.model.GpsTrackPoint
import kotlin.math.abs
import kotlin.math.roundToInt

enum class TrackColorMode {
    SOLID,
    ELEVATION,
    SLOPE,
    PACE,
    HEART_RATE,
}

data class ColoredTrackSegment(
    val startIndex: Int,
    val endIndex: Int,
    val colorHex: String,
    val metricValue: Double? = null,
)

data class TrackColorLegend(
    val colorsHex: List<String>,
    val minValue: Double?,
    val maxValue: Double?,
)

/**
 * Pure Kotlin track color-grading engine for offline elevation, slope/grade,
 * pace/speed, and heart-rate heatmaps on MapLibre & Compose Canvas.
 * Downsamples segments to at most [MAX_SEGMENTS] while respecting [segmentBreakIndices].
 */
object TrackColorGrader {
    const val MAX_SEGMENTS = 240

    private val ELEVATION_PALETTE = listOf(
        "#1E88E5", // cool blue (low)
        "#26A69A", // teal
        "#66BB6A", // green
        "#FBC02D", // amber
        "#FB8C00", // orange
        "#E53935", // crimson (high)
    )

    private val SLOPE_COLORS = mapOf(
        "DOWN" to "#1E88E5",    // < -6% steep downhill
        "GENTLE" to "#2E7D32",  // -6% .. +6% flat/gentle
        "MOD" to "#F9A825",     // +6% .. +12% moderate climb
        "STEEP" to "#EF6C00",   // +12% .. +20% steep climb
        "EXTREME" to "#C62828", // > +20% very steep
    )

    private val PACE_PALETTE = listOf(
        "#2E7D32", // fast
        "#00897B",
        "#1E88E5",
        "#F9A825",
        "#E53935", // slow
    )

    private val HR_ZONE_COLORS = listOf(
        "#607D8B", // Z1 recovery (< 60%)
        "#2E7D32", // Z2 aerobic (60-70%)
        "#F9A825", // Z3 tempo (70-80%)
        "#EF6C00", // Z4 threshold (80-90%)
        "#C62828", // Z5 max (>= 90%)
    )

    fun availableModes(points: List<GpsTrackPoint>): List<TrackColorMode> {
        if (points.size < 2) return listOf(TrackColorMode.SOLID)
        val modes = mutableListOf(TrackColorMode.SOLID)
        val validEle = points.count { it.altitudeMeters?.isFinite() == true }
        if (validEle >= 2) {
            modes += TrackColorMode.ELEVATION
            modes += TrackColorMode.SLOPE
        }
        val validSpeed = points.count { it.speedMps?.let { s -> s.isFinite() && s > 0.1 } == true }
        val hasTimestamps = points.first().timestampMillis > 0L && points.last().timestampMillis > points.first().timestampMillis
        if (validSpeed >= 2 || hasTimestamps) {
            modes += TrackColorMode.PACE
        }
        val validHr = points.count { it.heartRateBpm?.let { h -> h in 20..260 } == true }
        if (validHr >= 2) {
            modes += TrackColorMode.HEART_RATE
        }
        return modes
    }

    fun legendPalette(mode: TrackColorMode): List<String> = when (mode) {
        TrackColorMode.SOLID -> listOf("#1565C0")
        TrackColorMode.ELEVATION -> ELEVATION_PALETTE
        TrackColorMode.SLOPE -> listOf(
            SLOPE_COLORS.getValue("DOWN"),
            SLOPE_COLORS.getValue("GENTLE"),
            SLOPE_COLORS.getValue("MOD"),
            SLOPE_COLORS.getValue("STEEP"),
            SLOPE_COLORS.getValue("EXTREME"),
        )
        TrackColorMode.PACE -> PACE_PALETTE
        TrackColorMode.HEART_RATE -> HR_ZONE_COLORS
    }

    fun buildSegments(
        points: List<GpsTrackPoint>,
        mode: TrackColorMode,
        segmentBreakIndices: Set<Int> = emptySet(),
        maxHrBpm: Int = 192,
    ): List<ColoredTrackSegment> {
        if (points.size < 2 || mode == TrackColorMode.SOLID) return emptyList()
        val totalPairs = points.size - 1
        val stride = ((totalPairs + MAX_SEGMENTS - 1) / MAX_SEGMENTS).coerceAtLeast(1)

        // Precompute normalization bounds once
        val eleVals = if (mode == TrackColorMode.ELEVATION) {
            points.mapNotNull { it.altitudeMeters?.takeIf { e -> e.isFinite() } }
        } else emptyList()
        val minEle = eleVals.minOrNull() ?: 0.0
        val maxEle = eleVals.maxOrNull() ?: 1.0

        val rawSpeeds = if (mode == TrackColorMode.PACE) {
            buildSpeedSamples(points)
        } else DoubleArray(0)
        val sortedPosSpeeds = if (mode == TrackColorMode.PACE) {
            rawSpeeds.filter { it.isFinite() && it > 0.25 }.sorted()
        } else emptyList()
        val p10Speed = quantile(sortedPosSpeeds, 0.10) ?: 0.5
        val p90Speed = quantile(sortedPosSpeeds, 0.90) ?: 2.5

        val safeMaxHr = maxHrBpm.coerceIn(120, 220).toDouble()
        val out = ArrayList<ColoredTrackSegment>(minOf(totalPairs, MAX_SEGMENTS))

        var i = 0
        while (i < totalPairs) {
            val end = minOf(i + stride, totalPairs)
            // Skip spans that cross an explicit recording break
            val hasBreak = (i + 1..end).any { it in segmentBreakIndices }
            if (hasBreak) {
                var subStart = i
                for (j in i until end) {
                    if ((j + 1) in segmentBreakIndices) {
                        subStart = j + 1
                        continue
                    }
                    val color = colorForSpan(points, mode, j, j + 1, minEle, maxEle, rawSpeeds, p10Speed, p90Speed, safeMaxHr)
                    out += ColoredTrackSegment(j, j + 1, color.first, color.second)
                    subStart = j + 1
                }
                if (subStart < end) {
                    // Already emitted per-edge inside break window
                }
            } else {
                val color = colorForSpan(points, mode, i, end, minEle, maxEle, rawSpeeds, p10Speed, p90Speed, safeMaxHr)
                out += ColoredTrackSegment(i, end, color.first, color.second)
            }
            i = end
        }
        return out
    }

    fun slopePercent(from: GpsTrackPoint, to: GpsTrackPoint): Double? {
        val e1 = from.altitudeMeters?.takeIf { it.isFinite() } ?: return null
        val e2 = to.altitudeMeters?.takeIf { it.isFinite() } ?: return null
        val dist = ReplayDomain.haversineMeters(from.latitude, from.longitude, to.latitude, to.longitude)
        if (!dist.isFinite() || dist < 3.0) return null
        return ((e2 - e1) / dist) * 100.0
    }

    fun elevationRange(points: List<GpsTrackPoint>): Pair<Double, Double>? {
        val vals = points.mapNotNull { it.altitudeMeters?.takeIf { e -> e.isFinite() } }
        if (vals.size < 2) return null
        return vals.min() to vals.max()
    }

    private fun colorForSpan(
        points: List<GpsTrackPoint>,
        mode: TrackColorMode,
        startIdx: Int,
        endIdx: Int,
        minEle: Double,
        maxEle: Double,
        rawSpeeds: DoubleArray,
        p10Speed: Double,
        p90Speed: Double,
        safeMaxHr: Double,
    ): Pair<String, Double?> {
        val p1 = points[startIdx]
        val p2 = points[endIdx]
        return when (mode) {
            TrackColorMode.SOLID -> "#1565C0" to null
            TrackColorMode.ELEVATION -> {
                val e1 = p1.altitudeMeters?.takeIf { it.isFinite() }
                val e2 = p2.altitudeMeters?.takeIf { it.isFinite() }
                val avg = when {
                    e1 != null && e2 != null -> (e1 + e2) / 2.0
                    e1 != null -> e1
                    e2 != null -> e2
                    else -> return "#64748B" to null
                }
                val t = if (maxEle - minEle > 0.5) ((avg - minEle) / (maxEle - minEle)).coerceIn(0.0, 1.0) else 0.5
                sampleGradient(ELEVATION_PALETTE, t) to avg
            }
            TrackColorMode.SLOPE -> {
                val grade = slopePercent(p1, p2) ?: return "#64748B" to null
                val hex = when {
                    grade < -6.0 -> SLOPE_COLORS.getValue("DOWN")
                    grade <= 6.0 -> SLOPE_COLORS.getValue("GENTLE")
                    grade <= 12.0 -> SLOPE_COLORS.getValue("MOD")
                    grade <= 20.0 -> SLOPE_COLORS.getValue("STEEP")
                    else -> SLOPE_COLORS.getValue("EXTREME")
                }
                hex to grade
            }
            TrackColorMode.PACE -> {
                val spd = if (endIdx < rawSpeeds.size) {
                    var sum = 0.0
                    var cnt = 0
                    for (k in startIdx until endIdx) {
                        val s = rawSpeeds[k]
                        if (s.isFinite() && s > 0.05) {
                            sum += s
                            cnt += 1
                        }
                    }
                    if (cnt > 0) sum / cnt else Double.NaN
                } else Double.NaN
                if (!spd.isFinite()) return "#64748B" to null
                // Faster speed -> green (t=0); slower speed -> red (t=1)
                val span = (p90Speed - p10Speed).coerceAtLeast(0.25)
                val t = (1.0 - ((spd - p10Speed) / span)).coerceIn(0.0, 1.0)
                sampleGradient(PACE_PALETTE, t) to spd
            }
            TrackColorMode.HEART_RATE -> {
                val h1 = p1.heartRateBpm?.takeIf { it in 20..260 }
                val h2 = p2.heartRateBpm?.takeIf { it in 20..260 }
                val hr = when {
                    h1 != null && h2 != null -> (h1 + h2) / 2.0
                    h1 != null -> h1.toDouble()
                    h2 != null -> h2.toDouble()
                    else -> return "#64748B" to null
                }
                val pct = hr / safeMaxHr
                val idx = when {
                    pct < 0.60 -> 0
                    pct < 0.70 -> 1
                    pct < 0.80 -> 2
                    pct < 0.90 -> 3
                    else -> 4
                }
                HR_ZONE_COLORS[idx] to hr
            }
        }
    }

    private fun buildSpeedSamples(points: List<GpsTrackPoint>): DoubleArray {
        val speeds = DoubleArray(points.size - 1) { Double.NaN }
        for (i in 0 until points.size - 1) {
            val a = points[i]
            val b = points[i + 1]
            val direct = b.speedMps?.takeIf { it.isFinite() && it > 0.05 }
                ?: a.speedMps?.takeIf { it.isFinite() && it > 0.05 }
            if (direct != null) {
                speeds[i] = direct
            } else {
                val dt = (b.timestampMillis - a.timestampMillis) / 1000.0
                if (dt > 0.5 && dt < 3600.0) {
                    val dist = ReplayDomain.haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)
                    val derived = dist / dt
                    if (derived.isFinite() && derived in 0.05..60.0) {
                        speeds[i] = derived
                    }
                }
            }
        }
        return speeds
    }

    private fun quantile(sorted: List<Double>, q: Double): Double? {
        if (sorted.isEmpty()) return null
        val idx = ((sorted.size - 1) * q.coerceIn(0.0, 1.0)).roundToInt().coerceIn(0, sorted.lastIndex)
        return sorted[idx]
    }

    internal fun sampleGradient(palette: List<String>, t: Double): String {
        if (palette.isEmpty()) return "#1565C0"
        if (palette.size == 1) return palette.first()
        val clamped = t.coerceIn(0.0, 1.0)
        val scaled = clamped * (palette.size - 1)
        val idx = scaled.toInt().coerceIn(0, palette.size - 2)
        val localT = scaled - idx
        val c1 = parseHex(palette[idx])
        val c2 = parseHex(palette[idx + 1])
        val r = (c1.first + (c2.first - c1.first) * localT).roundToInt().coerceIn(0, 255)
        val g = (c1.second + (c2.second - c1.second) * localT).roundToInt().coerceIn(0, 255)
        val b = (c1.third + (c2.third - c1.third) * localT).roundToInt().coerceIn(0, 255)
        return "#%02X%02X%02X".format(r, g, b)
    }

    private fun parseHex(hex: String): Triple<Int, Int, Int> {
        val clean = hex.removePrefix("#")
        val v = clean.toLong(16).toInt()
        return Triple((v shr 16) and 0xFF, (v shr 8) and 0xFF, v and 0xFF)
    }

    /** Formats a signed slope grade percentage cleanly (normalizing `-0%` to `0%`). */
    fun formatSlope(slopePercent: Double): String {
        val rounded = slopePercent.roundToInt()
        return when {
            rounded == 0 -> "0%"
            rounded > 0 -> "+$rounded%"
            else -> "$rounded%"
        }
    }
}
