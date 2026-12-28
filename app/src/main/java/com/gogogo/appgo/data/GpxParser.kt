package com.gogogo.appgo.data

import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.WaypointCategory
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import java.time.Instant
import javax.xml.parsers.SAXParserFactory
import kotlin.math.abs
import kotlin.math.max

data class GpxTrackDetail(
    val fileName: String,
    val trackName: String,
    val points: List<GpsTrackPoint>,
    val waypoints: List<GpsWaypoint> = emptyList(),
    val totalDistanceMeters: Double,
    val durationSeconds: Long,
    val startTimeMillis: Long?,
    val endTimeMillis: Long?,
    val elevationGainMeters: Double,
    val elevationLossMeters: Double,
    val minElevationMeters: Double?,
    val maxElevationMeters: Double?,
    val averageSpeedMps: Double?,
    val maxSpeedMps: Double?,
    val averagePaceSecondsPerKm: Int?,
    val segmentBreakIndices: Set<Int> = emptySet(),
)

/**
 * Memory-efficient, XXE-hardened SAX parser for GPX 1.0/1.1 files.
 * Uses only standard JDK/Android XML APIs (no external dependencies).
 */
object GpxParser {

    /**
     * Quickly reads the first valid track/route coordinate from a GPX stream
     * without loading the entire file into memory.
     */
    fun peekFirstCoordinate(inputStream: InputStream): Pair<Double, Double>? {
        val pattern = Regex("""<(?:trkpt|rtept)\b[^>]*>""")
        val latPattern = Regex("""\blat\s*=\s*["']([^"']+)["']""")
        val lonPattern = Regex("""\blon\s*=\s*["']([^"']+)["']""")
        return inputStream.bufferedReader().useLines { lines ->
            for (line in lines) {
                val match = pattern.find(line) ?: continue
                val tag = match.value
                val lat = latPattern.find(tag)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                val lon = lonPattern.find(tag)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                if (lat != null && lon != null && lat.isFinite() && lon.isFinite()) {
                    return@useLines lat to lon
                }
            }
            null
        }
    }

    fun parse(fileName: String, inputStream: InputStream): GpxTrackDetail {
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
            isValidating = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        }
        val handler = GpxSaxHandler()
        inputStream.use { stream ->
            factory.newSAXParser().parse(stream, handler)
        }
        return buildDetail(
            fileName = fileName,
            trackName = handler.trackName.ifBlank { fileName.removeSuffix(".gpx") },
            points = handler.points,
            waypoints = handler.waypoints,
            segmentBreakIndices = handler.segmentBreakIndices,
        )
    }

    fun buildDetail(
        fileName: String,
        trackName: String,
        points: List<GpsTrackPoint>,
        waypoints: List<GpsWaypoint> = emptyList(),
        segmentBreakIndices: Set<Int> = emptySet(),
    ): GpxTrackDetail {
        if (points.isEmpty()) {
            return GpxTrackDetail(
                fileName = fileName,
                trackName = trackName,
                points = emptyList(),
                waypoints = waypoints,
                totalDistanceMeters = 0.0,
                durationSeconds = 0L,
                startTimeMillis = null,
                endTimeMillis = null,
                elevationGainMeters = 0.0,
                elevationLossMeters = 0.0,
                minElevationMeters = null,
                maxElevationMeters = null,
                averageSpeedMps = null,
                maxSpeedMps = null,
                averagePaceSecondsPerKm = null,
            )
        }

        var totalDistance = 0.0
        var gain = 0.0
        var loss = 0.0
        var minEle: Double? = null
        var maxEle: Double? = null
        var maxSpeed: Double? = null

        val timedPoints = points.filter { it.timestampMillis > 0L }
        val startMillis = timedPoints.minOfOrNull { it.timestampMillis }
        val endMillis = timedPoints.maxOfOrNull { it.timestampMillis }
        val durationSeconds = if (startMillis != null && endMillis != null && endMillis >= startMillis) {
            (endMillis - startMillis) / 1000L
        } else {
            0L
        }

        // Hysteresis elevation anchor filters out sub-2m GPS/barometer noise
        var eleAnchor: Double? = null
        val elevationDeadbandMeters = 2.0
        val effectiveBreakIndices = segmentBreakIndices.toMutableSet()

        points.forEachIndexed { index, point ->
            var isSegmentBoundary = index in effectiveBreakIndices
            var segDist = 0.0
            var dtMillis = 0L
            if (index > 0 && !isSegmentBoundary) {
                val prev = points[index - 1]
                dtMillis = if (prev.timestampMillis > 0L && point.timestampMillis > prev.timestampMillis) {
                    point.timestampMillis - prev.timestampMillis
                } else 0L
                segDist = ReplayDomain.haversineMeters(
                    prev.latitude,
                    prev.longitude,
                    point.latitude,
                    point.longitude,
                )
                // Do not bridge multi-minute recording gaps (e.g., 3.5h pause) into fake teleport distance/speed/line
                if (dtMillis > 5L * 60L * 1000L && segDist > 100.0) {
                    isSegmentBoundary = true
                    effectiveBreakIndices.add(index)
                }
            }
            if (isSegmentBoundary) {
                eleAnchor = null
            }
            point.altitudeMeters?.takeIf { it.isFinite() }?.let { ele ->
                minEle = if (minEle == null) ele else minOf(minEle!!, ele)
                maxEle = if (maxEle == null) ele else maxOf(maxEle!!, ele)
                val anchor = eleAnchor
                if (anchor == null) {
                    eleAnchor = ele
                } else {
                    val deltaEle = ele - anchor
                    if (abs(deltaEle) >= elevationDeadbandMeters) {
                        if (deltaEle > 0.0) gain += deltaEle else loss += -deltaEle
                        eleAnchor = ele
                    }
                }
            }
            point.speedMps?.takeIf { it.isFinite() && it >= 0.0 }?.let { spd ->
                maxSpeed = if (maxSpeed == null) spd else max(maxSpeed!!, spd)
            }

            if (index > 0 && !isSegmentBoundary) {
                totalDistance += segDist

                if (point.speedMps == null && dtMillis > 0L) {
                    val dtSec = dtMillis / 1000.0
                    if (dtSec > 0.0) {
                        val derived = segDist / dtSec
                        if (derived.isFinite() && derived >= 0.0 && derived <= 35.0) {
                            maxSpeed = if (maxSpeed == null) derived else max(maxSpeed!!, derived)
                        }
                    }
                }
            }
        }

        val avgSpeed = if (durationSeconds > 0L && totalDistance > 0.0) {
            totalDistance / durationSeconds.toDouble()
        } else {
            null
        }
        val avgPace = if (totalDistance >= 10.0 && durationSeconds > 0L) {
            (durationSeconds / (totalDistance / 1000.0)).toInt().takeIf { it > 0 }
        } else {
            null
        }

        return GpxTrackDetail(
            fileName = fileName,
            trackName = trackName,
            points = points,
            waypoints = waypoints,
            totalDistanceMeters = totalDistance,
            durationSeconds = durationSeconds,
            startTimeMillis = startMillis,
            endTimeMillis = endMillis,
            elevationGainMeters = gain,
            elevationLossMeters = loss,
            minElevationMeters = minEle,
            maxElevationMeters = maxEle,
            averageSpeedMps = avgSpeed,
            maxSpeedMps = maxSpeed,
            averagePaceSecondsPerKm = avgPace,
            segmentBreakIndices = effectiveBreakIndices,
        )
    }

    private class GpxSaxHandler : DefaultHandler() {
        val points = mutableListOf<GpsTrackPoint>()
        val waypoints = mutableListOf<GpsWaypoint>()
        val segmentBreakIndices = mutableSetOf<Int>()
        var trackName: String = ""

        private var inTrk = false
        private var inTrkPt = false
        private var inWpt = false
        private var currentLat: Double? = null
        private var currentLon: Double? = null
        private var currentEle: Double? = null
        private var currentTimeMillis: Long = 0L
        private var currentSpeed: Double? = null
        private var currentPressure: Float? = null
        private var currentHeartRate: Int? = null
        private var wptName: String = ""
        private var wptDesc: String = ""
        private var wptSym: String = ""
        private var wptPhotoFile: String? = null
        private val textBuffer = StringBuilder()
        private var currentTag: String = ""

        override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
            val tag = (localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty())
                .substringAfter(':')
                .lowercase()
            currentTag = tag
            textBuffer.setLength(0)

            when (tag) {
                "trk" -> inTrk = true
                "trkseg" -> if (points.isNotEmpty()) segmentBreakIndices.add(points.size)
                "trkpt", "rtept" -> {
                    inTrkPt = true
                    currentLat = attributes?.getValue("lat")?.toDoubleOrNull()
                    currentLon = attributes?.getValue("lon")?.toDoubleOrNull()
                    currentEle = null
                    currentTimeMillis = 0L
                    currentSpeed = null
                    currentPressure = null
                    currentHeartRate = null
                }
                "wpt" -> {
                    inWpt = true
                    currentLat = attributes?.getValue("lat")?.toDoubleOrNull()
                    currentLon = attributes?.getValue("lon")?.toDoubleOrNull()
                    currentEle = null
                    currentTimeMillis = 0L
                    wptName = ""
                    wptDesc = ""
                    wptSym = ""
                    wptPhotoFile = null
                }
                "link" -> {
                    if (inWpt) {
                        val href = attributes?.getValue("href").orEmpty().trim()
                        if (href.startsWith("waypoint_photos/") && !href.contains("..")) {
                            wptPhotoFile = href.substringAfterLast('/').takeIf { it.isNotBlank() }
                        }
                    }
                }
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (currentTag.isNotEmpty()) {
                textBuffer.append(ch, start, length)
            }
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            val tag = (localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty())
                .substringAfter(':')
                .lowercase()
            val text = textBuffer.toString().trim()

            when (tag) {
                "name" -> {
                    if (inWpt) {
                        wptName = text
                    } else if (inTrk && !inTrkPt && trackName.isBlank() && text.isNotBlank()) {
                        trackName = text
                    }
                }
                "desc", "cmt" -> if (inWpt && wptDesc.isBlank()) wptDesc = text
                "sym", "type" -> if (inWpt && wptSym.isBlank()) wptSym = text
                "ele" -> if (inTrkPt || inWpt) currentEle = text.toDoubleOrNull()
                "time" -> if (inTrkPt || inWpt) {
                    currentTimeMillis = runCatching { Instant.parse(text).toEpochMilli() }.getOrDefault(0L)
                }
                "speed" -> if (inTrkPt) currentSpeed = text.toDoubleOrNull()
                "pressure_hpa" -> if (inTrkPt) currentPressure = text.toFloatOrNull()
                "hr" -> if (inTrkPt) currentHeartRate = text.toIntOrNull()?.takeIf { it in 20..260 }
                "trkpt", "rtept" -> {
                    val lat = currentLat
                    val lon = currentLon
                    if (lat != null && lon != null && lat.isFinite() && lon.isFinite()) {
                        points.add(
                            GpsTrackPoint(
                                latitude = lat,
                                longitude = lon,
                                altitudeMeters = currentEle,
                                timestampMillis = currentTimeMillis,
                                speedMps = currentSpeed,
                                pressureHpa = currentPressure,
                                heartRateBpm = currentHeartRate,
                            )
                        )
                    }
                    inTrkPt = false
                    currentLat = null
                    currentLon = null
                }
                "wpt" -> {
                    val lat = currentLat
                    val lon = currentLon
                    if (lat != null && lon != null && lat.isFinite() && lon.isFinite()) {
                        val category = WaypointCategory.fromSymbol(wptSym)
                        waypoints.add(
                            GpsWaypoint(
                                name = wptName.ifBlank { category.label },
                                category = category,
                                note = wptDesc,
                                latitude = lat,
                                longitude = lon,
                                altitudeMeters = currentEle,
                                timestampMillis = currentTimeMillis,
                                photoFileName = wptPhotoFile,
                            )
                        )
                    }
                    inWpt = false
                    currentLat = null
                    currentLon = null
                }
                "trk" -> inTrk = false
            }

            currentTag = ""
            textBuffer.setLength(0)
        }
    }
}
