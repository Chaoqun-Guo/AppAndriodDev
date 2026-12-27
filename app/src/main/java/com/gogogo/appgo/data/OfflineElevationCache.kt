package com.gogogo.appgo.data

import android.content.Context
import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.domain.weather.OpenMeteoElevationClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class CrossSectionAxis(val label: String) {
    WEST_EAST("西→东"),
    SOUTH_NORTH("南→北"),
    SW_NE("西南→东北"),
}

data class ElevationProfilePoint(
    val distanceMeters: Double,
    val elevationMeters: Double,
    val latitude: Double,
    val longitude: Double,
)

data class ElevationTrendStats(
    val minElevationMeters: Double,
    val maxElevationMeters: Double,
    val gainMeters: Double,
    val lossMeters: Double,
    val distanceMeters: Double,
) {
    val reliefMeters: Double get() = (maxElevationMeters - minElevationMeters).coerceAtLeast(0.0)
    val avgSlopePercent: Double
        get() = if (distanceMeters > 1.0) (reliefMeters / distanceMeters) * 100.0 else 0.0
}

data class DemPoint(
    val latitude: Double,
    val longitude: Double,
    val elevationMeters: Double,
)

data class ContourSegment(
    val levelMeters: Int,
    val lat1: Double,
    val lon1: Double,
    val lat2: Double,
    val lon2: Double,
)

data class ContourLabelPoint(
    val levelMeters: Int,
    val latitude: Double,
    val longitude: Double,
    val isMajor: Boolean,
)

/**
 * Pure Kotlin DEM elevation grid stored locally per offline map region.
 * Enables 100% offline elevation lookup, peak/valley detection, contour generation
 * (marching squares), and cross-section / custom-route elevation trend profiles.
 */
data class OfflineDemGrid(
    val regionId: Long,
    val north: Double,
    val south: Double,
    val east: Double,
    val west: Double,
    val rows: Int,
    val cols: Int,
    /** Row-major from north (row 0) to south (row rows-1), west (col 0) to east (col cols-1). */
    val values: List<Double?>,
    val updatedAtMillis: Long,
) {
    private val validValues: List<Double>
        get() = values.filterNotNull().filter { it.isFinite() }

    val hasData: Boolean get() = validValues.isNotEmpty()
    val minElevation: Double? get() = validValues.minOrNull()
    val maxElevation: Double? get() = validValues.maxOrNull()
    val reliefMeters: Double?
        get() {
            val lo = minElevation ?: return null
            val hi = maxElevation ?: return null
            return (hi - lo).coerceAtLeast(0.0)
        }
    val centerElevation: Double? get() = sampleAt((north + south) / 2.0, (east + west) / 2.0)

    fun contains(lat: Double, lon: Double): Boolean =
        lat in south..north && lon in west..east

    fun valueAtIndex(row: Int, col: Int): Double? {
        if (row !in 0 until rows || col !in 0 until cols) return null
        val idx = row * cols + col
        return values.getOrNull(idx)?.takeIf { it.isFinite() }
    }

    fun latForRow(row: Int): Double {
        if (rows <= 1) return (north + south) / 2.0
        val t = row.toDouble() / (rows - 1).toDouble()
        return north + (south - north) * t
    }

    fun lonForCol(col: Int): Double {
        if (cols <= 1) return (east + west) / 2.0
        val t = col.toDouble() / (cols - 1).toDouble()
        return west + (east - west) * t
    }

    fun highestPoint(): DemPoint? {
        var best: DemPoint? = null
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val v = valueAtIndex(r, c) ?: continue
                if (best == null || v > best.elevationMeters) {
                    best = DemPoint(latForRow(r), lonForCol(c), v)
                }
            }
        }
        return best
    }

    fun lowestPoint(): DemPoint? {
        var best: DemPoint? = null
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val v = valueAtIndex(r, c) ?: continue
                if (best == null || v < best.elevationMeters) {
                    best = DemPoint(latForRow(r), lonForCol(c), v)
                }
            }
        }
        return best
    }

    /** Bilinear interpolation inside grid bounds. Returns null if outside or missing data. */
    fun sampleAt(lat: Double, lon: Double): Double? {
        if (!contains(lat, lon) || rows < 2 || cols < 2) return null
        val latSpan = north - south
        val lonSpan = east - west
        if (latSpan <= 0.0 || lonSpan <= 0.0) return null

        val rf = ((north - lat) / latSpan).coerceIn(0.0, 1.0) * (rows - 1)
        val cf = ((lon - west) / lonSpan).coerceIn(0.0, 1.0) * (cols - 1)

        val r0 = floor(rf).toInt().coerceIn(0, rows - 2)
        val c0 = floor(cf).toInt().coerceIn(0, cols - 2)
        val r1 = r0 + 1
        val c1 = c0 + 1

        val dr = rf - r0
        val dc = cf - c0

        val q00 = valueAtIndex(r0, c0)
        val q01 = valueAtIndex(r0, c1)
        val q10 = valueAtIndex(r1, c0)
        val q11 = valueAtIndex(r1, c1)

        if (q00 != null && q01 != null && q10 != null && q11 != null) {
            val top = q00 * (1.0 - dc) + q01 * dc
            val bot = q10 * (1.0 - dc) + q11 * dc
            return top * (1.0 - dr) + bot * dr
        }
        // Fallback: average of available neighboring cells
        val available = listOfNotNull(q00, q01, q10, q11)
        return if (available.isNotEmpty()) available.average() else null
    }

    fun crossSectionEndpoints(axis: CrossSectionAxis): Pair<Pair<Double, Double>, Pair<Double, Double>> {
        val midLat = (north + south) / 2.0
        val midLon = (east + west) / 2.0
        return when (axis) {
            CrossSectionAxis.WEST_EAST -> (midLat to west) to (midLat to east)
            CrossSectionAxis.SOUTH_NORTH -> (south to midLon) to (north to midLon)
            CrossSectionAxis.SW_NE -> (south to west) to (north to east)
        }
    }

    fun crossSectionProfile(axis: CrossSectionAxis, samples: Int = 28): List<ElevationProfilePoint> {
        val (a, b) = crossSectionEndpoints(axis)
        return profileAlongLine(listOf(a, b), samples = samples)
    }

    /**
     * Samples elevation values evenly along a polyline using bilinear interpolation.
     */
    fun profileAlongLine(
        polyline: List<Pair<Double, Double>>,
        samples: Int = 28,
    ): List<ElevationProfilePoint> {
        if (polyline.size < 2 || samples < 2) return emptyList()
        val cumDist = DoubleArray(polyline.size)
        for (i in 1 until polyline.size) {
            cumDist[i] = cumDist[i - 1] + ReplayDomain.haversineMeters(
                polyline[i - 1].first,
                polyline[i - 1].second,
                polyline[i].first,
                polyline[i].second,
            )
        }
        val total = cumDist.last()
        if (total <= 0.1) return emptyList()

        val result = ArrayList<ElevationProfilePoint>(samples)
        var segIdx = 0
        for (k in 0 until samples) {
            val targetD = total * (k.toDouble() / (samples - 1).toDouble())
            while (segIdx < polyline.size - 2 && cumDist[segIdx + 1] < targetD) {
                segIdx++
            }
            val segStart = cumDist[segIdx]
            val segEnd = cumDist[segIdx + 1]
            val frac = if (segEnd > segStart) ((targetD - segStart) / (segEnd - segStart)).coerceIn(0.0, 1.0) else 0.0
            val p0 = polyline[segIdx]
            val p1 = polyline[segIdx + 1]
            val lat = p0.first + (p1.first - p0.first) * frac
            val lon = p0.second + (p1.second - p0.second) * frac
            val ele = sampleAt(lat, lon) ?: continue
            result.add(ElevationProfilePoint(targetD, ele, lat, lon))
        }
        return result
    }

    /**
     * Selects a readable contour interval in meters based on region relief.
     */
    fun autoContourIntervalMeters(): Int {
        val r = reliefMeters ?: return 50
        return when {
            r <= 40.0 -> 5
            r <= 100.0 -> 10
            r <= 250.0 -> 25
            r <= 600.0 -> 50
            r <= 1400.0 -> 100
            else -> 200
        }
    }

    /**
     * Smoothly upsamples the DEM grid using Catmull-Rom-clamped bicubic / cosine interpolation
     * so marching-squares contour rings follow natural ridge curves instead of angular diamonds.
     */
    private fun buildSmoothedGrid(factor: Int = 3): Triple<Int, Int, DoubleArray> {
        val outRows = (rows - 1) * factor + 1
        val outCols = (cols - 1) * factor + 1
        val out = DoubleArray(outRows * outCols) { Double.NaN }
        fun getVal(r: Int, c: Int): Double? =
            valueAtIndex(r.coerceIn(0, rows - 1), c.coerceIn(0, cols - 1))

        fun cubic(p0: Double, p1: Double, p2: Double, p3: Double, t: Double): Double {
            val t2 = t * t
            val t3 = t2 * t
            val v = 0.5 * (
                (2.0 * p1) +
                    (-p0 + p2) * t +
                    (2.0 * p0 - 5.0 * p1 + 4.0 * p2 - p3) * t2 +
                    (-p0 + 3.0 * p1 - 3.0 * p2 + p3) * t3
                )
            // Clamp against overshoot past local min/max (avoids fake peaks/pits in flat water)
            val lo = minOf(p0, p1, p2, p3)
            val hi = maxOf(p0, p1, p2, p3)
            return v.coerceIn(lo, hi)
        }

        for (or in 0 until outRows) {
            val rf = or.toDouble() / factor
            val r0 = floor(rf).toInt().coerceIn(0, (rows - 2).coerceAtLeast(0))
            val dr = rf - r0
            for (oc in 0 until outCols) {
                val cf = oc.toDouble() / factor
                val c0 = floor(cf).toInt().coerceIn(0, (cols - 2).coerceAtLeast(0))
                val dc = cf - c0

                val rowInterp = DoubleArray(4)
                var valid = true
                for (ri in -1..2) {
                    val v0 = getVal(r0 + ri, c0 - 1)
                    val v1 = getVal(r0 + ri, c0)
                    val v2 = getVal(r0 + ri, c0 + 1)
                    val v3 = getVal(r0 + ri, c0 + 2)
                    if (v0 == null || v1 == null || v2 == null || v3 == null) {
                        valid = false
                        break
                    }
                    rowInterp[ri + 1] = cubic(v0, v1, v2, v3, dc)
                }
                if (valid) {
                    out[or * outCols + oc] = cubic(rowInterp[0], rowInterp[1], rowInterp[2], rowInterp[3], dr)
                } else {
                    val fallback = sampleAt(
                        north + (south - north) * (or.toDouble() / (outRows - 1).coerceAtLeast(1)),
                        west + (east - west) * (oc.toDouble() / (outCols - 1).coerceAtLeast(1)),
                    )
                    if (fallback != null) out[or * outCols + oc] = fallback
                }
            }
        }
        return Triple(outRows, outCols, out)
    }

    /**
     * Generates contour line segments using marching squares directly from the smoothed DEM grid.
     * Ideal for offline vector maps (e.g., OpenFreeMap) that lack baked-in contour lines.
     */
    fun generateContourSegments(intervalMeters: Int = autoContourIntervalMeters()): List<ContourSegment> {
        val lo = minElevation ?: return emptyList()
        val hi = maxElevation ?: return emptyList()
        if (hi - lo < 1.0 || intervalMeters <= 0 || rows < 2 || cols < 2) return emptyList()

        val startLevel = (ceil(lo / intervalMeters).toInt()) * intervalMeters
        val endLevel = (floor(hi / intervalMeters).toInt()) * intervalMeters
        if (startLevel > endLevel) return emptyList()

        val (gRows, gCols, gVals) = buildSmoothedGrid(factor = if (rows <= 15 && cols <= 15) 3 else 1)
        fun sVal(r: Int, c: Int): Double? {
            val v = gVals[r * gCols + c]
            return if (v.isFinite()) v else null
        }
        fun sLat(r: Int): Double = north + (south - north) * (r.toDouble() / (gRows - 1).coerceAtLeast(1))
        fun sLon(c: Int): Double = west + (east - west) * (c.toDouble() / (gCols - 1).coerceAtLeast(1))

        // Cap number of contour levels for mobile performance & visual clarity
        val levels = buildList {
            var lv = startLevel
            while (lv <= endLevel && size < 24) {
                add(lv)
                lv += intervalMeters
            }
        }

        val segments = ArrayList<ContourSegment>()
        for (level in levels) {
            val lv = level.toDouble()
            for (r in 0 until gRows - 1) {
                val latN = sLat(r)
                val latS = sLat(r + 1)
                for (c in 0 until gCols - 1) {
                    val vTL = sVal(r, c) ?: continue
                    val vTR = sVal(r, c + 1) ?: continue
                    val vBR = sVal(r + 1, c + 1) ?: continue
                    val vBL = sVal(r + 1, c) ?: continue

                    val lonW = sLon(c)
                    val lonE = sLon(c + 1)

                    var mask = 0
                    if (vTL >= lv) mask = mask or 8
                    if (vTR >= lv) mask = mask or 4
                    if (vBR >= lv) mask = mask or 2
                    if (vBL >= lv) mask = mask or 1
                    if (mask == 0 || mask == 15) continue

                    fun interp(a: Double, b: Double, va: Double, vb: Double): Double {
                        val d = vb - va
                        val t = if (abs(d) > 1e-6) ((lv - va) / d).coerceIn(0.0, 1.0) else 0.5
                        return a + (b - a) * t
                    }

                    val top = latN to interp(lonW, lonE, vTL, vTR)
                    val right = interp(latN, latS, vTR, vBR) to lonE
                    val bottom = latS to interp(lonW, lonE, vBL, vBR)
                    val left = interp(latN, latS, vTL, vBL) to lonW

                    fun addSeg(p1: Pair<Double, Double>, p2: Pair<Double, Double>) {
                        if (hypot(p1.first - p2.first, p1.second - p2.second) > 1e-6) {
                            segments.add(ContourSegment(level, p1.first, p1.second, p2.first, p2.second))
                        }
                    }

                    when (mask) {
                        1, 14 -> addSeg(left, bottom)
                        2, 13 -> addSeg(bottom, right)
                        3, 12 -> addSeg(left, right)
                        4, 11 -> addSeg(top, right)
                        5 -> {
                            val center = (vTL + vTR + vBR + vBL) / 4.0
                            if (center >= lv) {
                                addSeg(left, top)
                                addSeg(bottom, right)
                            } else {
                                addSeg(left, bottom)
                                addSeg(top, right)
                            }
                        }
                        6, 9 -> addSeg(top, bottom)
                        7, 8 -> addSeg(left, top)
                        10 -> {
                            val center = (vTL + vTR + vBR + vBL) / 4.0
                            if (center >= lv) {
                                addSeg(left, bottom)
                                addSeg(top, right)
                            } else {
                                addSeg(left, top)
                                addSeg(bottom, right)
                            }
                        }
                    }
                }
            }
        }
        return segments
    }

    /**
     * Picks well-spaced label anchor coordinates for every contour elevation level so
     * numeric labels (e.g. `100m`, `200m`) can be rendered crisply without missing-glyph failures
     * on offline raster or vector basemaps.
     */
    fun generateContourLabelPoints(
        segments: List<ContourSegment> = generateContourSegments(),
        intervalMeters: Int = autoContourIntervalMeters(),
        minSpacingFraction: Double = 0.095,
    ): List<ContourLabelPoint> {
        if (segments.isEmpty()) return emptyList()
        val latSpan = (north - south).coerceAtLeast(1e-4)
        val lonSpan = (east - west).coerceAtLeast(1e-4)
        val minSpacing = minSpacingFraction * maxOf(latSpan, lonSpan)
        val majorStep = (intervalMeters * 2).coerceAtLeast(1)

        val placed = ArrayList<ContourLabelPoint>()
        fun isFarEnough(lat: Double, lon: Double, threshold: Double): Boolean =
            placed.none { hypot(it.latitude - lat, it.longitude - lon) < threshold }

        // Group by level; place major index contours first so they win tight spaces
        val grouped = segments.groupBy { it.levelMeters }.entries
            .sortedWith(compareByDescending<Map.Entry<Int, List<ContourSegment>>> { it.key % majorStep == 0 }.thenByDescending { it.key })

        for ((level, segs) in grouped) {
            val isMajor = level % majorStep == 0
            // Sort candidate midpoints by segment length (prefer clear open slopes)
            val candidates = segs.sortedByDescending { hypot(it.lat2 - it.lat1, it.lon2 - it.lon1) }
                .map { seg -> ((seg.lat1 + seg.lat2) / 2.0) to ((seg.lon1 + seg.lon2) / 2.0) }
                // Keep slightly inside region border for readability
                .filter { (lat, lon) ->
                    lat in (south + latSpan * 0.06)..(north - latSpan * 0.06) &&
                        lon in (west + lonSpan * 0.06)..(east - lonSpan * 0.06)
                }
                .ifEmpty {
                    segs.map { seg -> ((seg.lat1 + seg.lat2) / 2.0) to ((seg.lon1 + seg.lon2) / 2.0) }
                }

            val best = candidates.firstOrNull { (lat, lon) -> isFarEnough(lat, lon, minSpacing) }
                ?: candidates.firstOrNull { (lat, lon) -> isFarEnough(lat, lon, minSpacing * 0.55) }
                ?: candidates.maxByOrNull { (lat, lon) ->
                    placed.minOfOrNull { hypot(it.latitude - lat, it.longitude - lon) } ?: Double.MAX_VALUE
                }

            if (best != null) {
                placed.add(ContourLabelPoint(level, best.first, best.second, isMajor))
            }
        }
        return placed
    }

    fun toJson(): String {
        val obj = JSONObject().apply {
            put("regionId", regionId)
            put("north", north)
            put("south", south)
            put("east", east)
            put("west", west)
            put("rows", rows)
            put("cols", cols)
            put("updatedAtMillis", updatedAtMillis)
            val arr = JSONArray()
            values.forEach { v -> if (v == null || !v.isFinite()) arr.put(JSONObject.NULL) else arr.put(v) }
            put("values", arr)
        }
        return obj.toString()
    }

    companion object {
        fun fromJson(jsonText: String): OfflineDemGrid? = runCatching {
            val obj = JSONObject(jsonText)
            val arr = obj.getJSONArray("values")
            val list = buildList<Double?>(arr.length()) {
                for (i in 0 until arr.length()) {
                    if (arr.isNull(i)) add(null)
                    else add(arr.optDouble(i, Double.NaN).takeIf { it.isFinite() })
                }
            }
            OfflineDemGrid(
                regionId = obj.getLong("regionId"),
                north = obj.getDouble("north"),
                south = obj.getDouble("south"),
                east = obj.getDouble("east"),
                west = obj.getDouble("west"),
                rows = obj.getInt("rows"),
                cols = obj.getInt("cols"),
                values = list,
                updatedAtMillis = obj.optLong("updatedAtMillis", 0L),
            )
        }.getOrNull()

        fun buildSamplingPoints(bounds: OfflineBounds, rows: Int = 9, cols: Int = 9): List<Pair<Double, Double>> {
            val pts = ArrayList<Pair<Double, Double>>(rows * cols)
            for (r in 0 until rows) {
                val lat = if (rows <= 1) bounds.centerLat else bounds.north + (bounds.south - bounds.north) * (r.toDouble() / (rows - 1))
                for (c in 0 until cols) {
                    val lon = if (cols <= 1) bounds.centerLon else bounds.west + (bounds.east - bounds.west) * (c.toDouble() / (cols - 1))
                    pts.add(lat to lon)
                }
            }
            return pts
        }

        fun computeStats(profile: List<ElevationProfilePoint>, hysteresisMeters: Double = 2.0): ElevationTrendStats? {
            if (profile.isEmpty()) return null
            var minE = Double.POSITIVE_INFINITY
            var maxE = Double.NEGATIVE_INFINITY
            var gain = 0.0
            var loss = 0.0
            var anchor = profile.first().elevationMeters
            for (p in profile) {
                if (p.elevationMeters < minE) minE = p.elevationMeters
                if (p.elevationMeters > maxE) maxE = p.elevationMeters
                val delta = p.elevationMeters - anchor
                if (delta >= hysteresisMeters) {
                    gain += delta
                    anchor = p.elevationMeters
                } else if (delta <= -hysteresisMeters) {
                    loss += -delta
                    anchor = p.elevationMeters
                }
            }
            val dist = (profile.last().distanceMeters - profile.first().distanceMeters).coerceAtLeast(0.0)
            return ElevationTrendStats(
                minElevationMeters = minE,
                maxElevationMeters = maxE,
                gainMeters = gain,
                lossMeters = loss,
                distanceMeters = dist,
            )
        }

        fun buildPolylineSamples(polyline: List<Pair<Double, Double>>, samples: Int = 24): List<Triple<Double, Double, Double>> {
            if (polyline.size < 2 || samples < 2) return emptyList()
            val cumDist = DoubleArray(polyline.size)
            for (i in 1 until polyline.size) {
                cumDist[i] = cumDist[i - 1] + ReplayDomain.haversineMeters(
                    polyline[i - 1].first,
                    polyline[i - 1].second,
                    polyline[i].first,
                    polyline[i].second,
                )
            }
            val total = cumDist.last()
            if (total <= 0.1) return emptyList()
            val out = ArrayList<Triple<Double, Double, Double>>(samples)
            var segIdx = 0
            for (k in 0 until samples) {
                val targetD = total * (k.toDouble() / (samples - 1).toDouble())
                while (segIdx < polyline.size - 2 && cumDist[segIdx + 1] < targetD) segIdx++
                val s0 = cumDist[segIdx]
                val s1 = cumDist[segIdx + 1]
                val frac = if (s1 > s0) ((targetD - s0) / (s1 - s0)).coerceIn(0.0, 1.0) else 0.0
                val p0 = polyline[segIdx]
                val p1 = polyline[segIdx + 1]
                out.add(Triple(p0.first + (p1.first - p0.first) * frac, p0.second + (p1.second - p0.second) * frac, targetD))
            }
            return out
        }
    }
}

data class ElevationSummary(
    val minMeters: Int,
    val maxMeters: Int,
    val centerMeters: Int?,
) {
    val reliefMeters: Int get() = (maxMeters - minMeters).coerceAtLeast(0)
}

/**
 * Local file-backed cache for per-region DEM grids (`filesDir/offline_dem/region_<id>.json`).
 */
object OfflineElevationCache {
    private const val DIR_NAME = "offline_dem"
    const val DEFAULT_ROWS = 11
    const val DEFAULT_COLS = 11

    private fun dir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }

    private fun fileFor(context: Context, regionId: Long): File =
        File(dir(context), "region_$regionId.json")

    fun load(context: Context, regionId: Long): OfflineDemGrid? = runCatching {
        val f = fileFor(context, regionId)
        if (!f.exists()) return null
        OfflineDemGrid.fromJson(f.readText(Charsets.UTF_8))
    }.onFailure { err ->
        AppLogger.warn("OfflineDem", "Failed to load region_$regionId.json", err)
    }.getOrNull()

    fun save(context: Context, grid: OfflineDemGrid) {
        runCatching {
            fileFor(context, grid.regionId).writeText(grid.toJson(), Charsets.UTF_8)
        }.onFailure { err ->
            AppLogger.warn("OfflineDem", "Failed to save region_${grid.regionId}.json", err)
        }
    }

    fun delete(context: Context, regionId: Long) {
        runCatching { fileFor(context, regionId).delete() }
    }

    fun loadAllGrids(context: Context): List<OfflineDemGrid> {
        val list = ArrayList<OfflineDemGrid>()
        dir(context).listFiles { f -> f.name.startsWith("region_") && f.name.endsWith(".json") }?.forEach { f ->
            val grid = runCatching { OfflineDemGrid.fromJson(f.readText(Charsets.UTF_8)) }.getOrNull()
            if (grid != null && grid.hasData) list.add(grid)
        }
        return list
    }

    fun loadAllSummaries(context: Context): Map<Long, ElevationSummary> {
        val map = mutableMapOf<Long, ElevationSummary>()
        loadAllGrids(context).forEach { grid ->
            val lo = grid.minElevation?.roundToInt() ?: return@forEach
            val hi = grid.maxElevation?.roundToInt() ?: return@forEach
            map[grid.regionId] = ElevationSummary(
                minMeters = lo,
                maxMeters = hi,
                centerMeters = grid.centerElevation?.roundToInt(),
            )
        }
        return map
    }

    /** Offline fallback elevation lookup across all cached offline region DEM grids. */
    fun findCoveringElevation(context: Context, lat: Double, lon: Double): Double? {
        val files = dir(context).listFiles { f -> f.name.startsWith("region_") && f.name.endsWith(".json") }
            ?: return null
        for (f in files) {
            val grid = runCatching { OfflineDemGrid.fromJson(f.readText(Charsets.UTF_8)) }.getOrNull() ?: continue
            if (grid.contains(lat, lon)) {
                val ele = grid.sampleAt(lat, lon)
                if (ele != null) return ele
            }
        }
        return null
    }

    suspend fun fetchGridForBounds(
        regionId: Long,
        bounds: OfflineBounds,
        rows: Int = DEFAULT_ROWS,
        cols: Int = DEFAULT_COLS,
    ): OfflineDemGrid? {
        val pts = OfflineDemGrid.buildSamplingPoints(bounds, rows, cols)
        val vals = OpenMeteoElevationClient.fetchElevationsMeters(pts)
        if (vals.none { it != null && it.isFinite() }) return null
        return OfflineDemGrid(
            regionId = regionId,
            north = bounds.north,
            south = bounds.south,
            east = bounds.east,
            west = bounds.west,
            rows = rows,
            cols = cols,
            values = vals,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }

    /** Returns locally cached grid immediately; otherwise fetches from Copernicus DEM via Open-Meteo and saves. */
    suspend fun ensureForRegion(
        context: Context,
        region: OfflineMapRegionItem,
        forceRefresh: Boolean = false,
    ): OfflineDemGrid? = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            val cached = load(context, region.id)
            if (cached != null && cached.hasData &&
                abs(cached.north - region.north) < 0.001 &&
                abs(cached.south - region.south) < 0.001 &&
                abs(cached.east - region.east) < 0.001 &&
                abs(cached.west - region.west) < 0.001
            ) {
                return@withContext cached
            }
        }
        val fetched = fetchGridForBounds(region.id, region.bounds) ?: return@withContext load(context, region.id)
        save(context, fetched)
        fetched
    }
}
