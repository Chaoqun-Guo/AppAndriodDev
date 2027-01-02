package com.gogogo.appgo.data

import com.gogogo.appgo.domain.navigation.CoordTransform
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.WaypointCategory
import org.json.JSONArray
import org.json.JSONObject
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import javax.xml.parsers.SAXParserFactory

enum class TrackImportFormat(val label: String) {
    GPX("GPX"),
    KML("KML"),
    GEOJSON("GeoJSON"),
    FIT("FIT"),
}

data class NormalizedImportTrack(
    val format: TrackImportFormat,
    val baseName: String,
    val gpxBytes: ByteArray,
    val pointCount: Int,
    val waypointCount: Int,
    val convertedFromGcj02: Boolean,
)

/**
 * Unified track importer supporting GPX, KML (LineString / gx:Track / Point),
 * and GeoJSON (LineString / MultiLineString / Point).
 * Optionally converts coordinates from GCJ-02 to WGS-84 before persisting as GPX.
 */
object TrackImportParser {

    fun parseToCanonicalGpx(
        suggestedName: String,
        rawBytes: ByteArray,
        convertGcj02ToWgs84: Boolean = false,
    ): Result<NormalizedImportTrack> = runCatching {
        val text = rawBytes.toString(StandardCharsets.UTF_8)
        val trimmed = text.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        val lowerName = suggestedName.lowercase(Locale.ROOT)
        val stem = suggestedName
            .substringBeforeLast('.')
            .ifBlank { "imported_track" }

        val format = when {
            lowerName.endsWith(".fit") || FitTrackParser.isLikelyFitBytes(rawBytes) ->
                TrackImportFormat.FIT
            lowerName.endsWith(".kml") || trimmed.contains("<kml", ignoreCase = true) ->
                TrackImportFormat.KML
            lowerName.endsWith(".geojson") || lowerName.endsWith(".json") ||
                trimmed.startsWith("{") ->
                TrackImportFormat.GEOJSON
            lowerName.endsWith(".gpx") || GpsLogRepository.isLikelyValidGpx(trimmed) ->
                TrackImportFormat.GPX
            else -> error("不支持的文件格式，请选择 GPX、KML、GeoJSON 或 FIT 文件")
        }

        when (format) {
            TrackImportFormat.FIT -> {
                val rawPts = FitTrackParser.parseTrackPoints(rawBytes).getOrThrow()
                val pts = if (convertGcj02ToWgs84) rawPts.map(::convertPoint) else rawPts
                val outStem = if (convertGcj02ToWgs84) "${stem}_wgs84" else stem
                val gpx = buildCanonicalGpx(stem, pts, emptyList())
                NormalizedImportTrack(
                    format = TrackImportFormat.FIT,
                    baseName = outStem,
                    gpxBytes = gpx.toByteArray(StandardCharsets.UTF_8),
                    pointCount = pts.size,
                    waypointCount = 0,
                    convertedFromGcj02 = convertGcj02ToWgs84,
                )
            }

            TrackImportFormat.GPX -> {
                if (!GpsLogRepository.isLikelyValidGpx(trimmed)) {
                    error("所选文件不是有效的 GPX 格式")
                }
                if (!convertGcj02ToWgs84) {
                    val detail = runCatching {
                        GpxParser.parse(suggestedName, ByteArrayInputStream(rawBytes))
                    }.getOrNull()
                    NormalizedImportTrack(
                        format = TrackImportFormat.GPX,
                        baseName = stem,
                        gpxBytes = rawBytes,
                        pointCount = detail?.points?.size ?: 0,
                        waypointCount = detail?.waypoints?.size ?: 0,
                        convertedFromGcj02 = false,
                    )
                } else {
                    val detail = GpxParser.parse(suggestedName, ByteArrayInputStream(rawBytes))
                    val convertedPts = detail.points.map { convertPoint(it) }
                    val convertedWpts = detail.waypoints.map { convertWaypoint(it) }
                    val gpx = buildCanonicalGpx(detail.trackName.ifBlank { stem }, convertedPts, convertedWpts)
                    NormalizedImportTrack(
                        format = TrackImportFormat.GPX,
                        baseName = "${stem}_wgs84",
                        gpxBytes = gpx.toByteArray(StandardCharsets.UTF_8),
                        pointCount = convertedPts.size,
                        waypointCount = convertedWpts.size,
                        convertedFromGcj02 = true,
                    )
                }
            }

            TrackImportFormat.KML -> {
                val parsed = parseKml(rawBytes)
                if (parsed.points.isEmpty() && parsed.waypoints.isEmpty()) {
                    error("KML 文件中未找到有效轨迹点或航点")
                }
                val pts = if (convertGcj02ToWgs84) parsed.points.map(::convertPoint) else parsed.points
                val wpts = if (convertGcj02ToWgs84) parsed.waypoints.map(::convertWaypoint) else parsed.waypoints
                val name = parsed.name.ifBlank { stem }
                val outStem = if (convertGcj02ToWgs84) "${stem}_wgs84" else stem
                val gpx = buildCanonicalGpx(name, pts, wpts)
                NormalizedImportTrack(
                    format = TrackImportFormat.KML,
                    baseName = outStem,
                    gpxBytes = gpx.toByteArray(StandardCharsets.UTF_8),
                    pointCount = pts.size,
                    waypointCount = wpts.size,
                    convertedFromGcj02 = convertGcj02ToWgs84,
                )
            }

            TrackImportFormat.GEOJSON -> {
                val parsed = parseGeoJson(text)
                if (parsed.points.isEmpty() && parsed.waypoints.isEmpty()) {
                    error("GeoJSON 文件中未找到有效轨迹点或航点")
                }
                val pts = if (convertGcj02ToWgs84) parsed.points.map(::convertPoint) else parsed.points
                val wpts = if (convertGcj02ToWgs84) parsed.waypoints.map(::convertWaypoint) else parsed.waypoints
                val name = parsed.name.ifBlank { stem }
                val outStem = if (convertGcj02ToWgs84) "${stem}_wgs84" else stem
                val gpx = buildCanonicalGpx(name, pts, wpts)
                NormalizedImportTrack(
                    format = TrackImportFormat.GEOJSON,
                    baseName = outStem,
                    gpxBytes = gpx.toByteArray(StandardCharsets.UTF_8),
                    pointCount = pts.size,
                    waypointCount = wpts.size,
                    convertedFromGcj02 = convertGcj02ToWgs84,
                )
            }
        }
    }

    private fun convertPoint(p: GpsTrackPoint): GpsTrackPoint {
        val (lat, lon) = CoordTransform.gcj02ToWgs84(p.latitude, p.longitude)
        return p.copy(latitude = lat, longitude = lon)
    }

    private fun convertWaypoint(w: GpsWaypoint): GpsWaypoint {
        val (lat, lon) = CoordTransform.gcj02ToWgs84(w.latitude, w.longitude)
        return w.copy(latitude = lat, longitude = lon)
    }

    private fun buildCanonicalGpx(
        trackName: String,
        points: List<GpsTrackPoint>,
        waypoints: List<GpsWaypoint>,
    ): String {
        val startMillis = points.firstOrNull { it.timestampMillis > 0L }?.timestampMillis
            ?: System.currentTimeMillis()
        val startDt = LocalDateTime.ofInstant(Instant.ofEpochMilli(startMillis), ZoneId.systemDefault())
        val isoTime = startDt.atZone(ZoneId.systemDefault()).toInstant().toString()
        val safeName = xmlEscape(trackName)
        return buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<gpx version=\"1.1\" creator=\"AppGo\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
            append("  <metadata>\n")
            append("    <name>").append(safeName).append("</name>\n")
            append("    <time>").append(isoTime).append("</time>\n")
            append("  </metadata>\n")
            waypoints.forEach { append(GpsLogRepository.buildWaypointXml(it)) }
            append("  <trk>\n")
            append("    <name>").append(safeName).append("</name>\n")
            append("    <trkseg>\n")
            points.forEach { append(GpsLogRepository.buildTrackPointXml(it)) }
            append("    </trkseg>\n")
            append("  </trk>\n")
            append("</gpx>\n")
        }
    }

    private data class ParsedRawTrack(
        val name: String = "",
        val points: List<GpsTrackPoint> = emptyList(),
        val waypoints: List<GpsWaypoint> = emptyList(),
    )

    private fun parseKml(rawBytes: ByteArray): ParsedRawTrack {
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
            isValidating = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        }
        val handler = KmlSaxHandler()
        ByteArrayInputStream(rawBytes).use { stream ->
            factory.newSAXParser().parse(stream, handler)
        }
        return ParsedRawTrack(
            name = handler.docName,
            points = handler.points,
            waypoints = handler.waypoints,
        )
    }

    private class KmlSaxHandler : DefaultHandler() {
        var docName: String = ""
        val points = mutableListOf<GpsTrackPoint>()
        val waypoints = mutableListOf<GpsWaypoint>()

        private var inPlacemark = false
        private var inLineString = false
        private var inPoint = false
        private var inGxTrack = false
        private var placemarkName = ""
        private var placemarkDesc = ""
        private val gxTimes = mutableListOf<Long>()
        private val gxCoords = mutableListOf<Triple<Double, Double, Double?>>()
        private val textBuffer = StringBuilder()
        private var currentTag = ""

        override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
            val tag = (localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty()).lowercase(Locale.ROOT)
            currentTag = tag
            textBuffer.setLength(0)
            when (tag) {
                "placemark" -> {
                    inPlacemark = true
                    placemarkName = ""
                    placemarkDesc = ""
                }
                "linestring" -> inLineString = true
                "point" -> inPoint = true
                "gx:track", "track" -> {
                    inGxTrack = true
                    gxTimes.clear()
                    gxCoords.clear()
                }
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (currentTag.isNotEmpty()) {
                textBuffer.append(ch, start, length)
            }
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            val tag = (localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty()).lowercase(Locale.ROOT)
            val text = textBuffer.toString().trim()
            when (tag) {
                "name" -> {
                    if (inPlacemark) {
                        if (placemarkName.isBlank()) placemarkName = text
                    } else if (docName.isBlank() && text.isNotBlank()) {
                        docName = text
                    }
                }
                "description" -> if (inPlacemark && placemarkDesc.isBlank()) placemarkDesc = text
                "coordinates" -> {
                    if (inLineString) {
                        parseKmlCoordinateTuples(text).forEach { (lat, lon, ele) ->
                            points.add(
                                GpsTrackPoint(
                                    latitude = lat,
                                    longitude = lon,
                                    altitudeMeters = ele,
                                    timestampMillis = 0L,
                                    speedMps = null,
                                )
                            )
                        }
                    } else if (inPoint) {
                        parseKmlCoordinateTuples(text).firstOrNull()?.let { (lat, lon, ele) ->
                            waypoints.add(
                                GpsWaypoint(
                                    name = placemarkName.ifBlank { "航点" },
                                    category = WaypointCategory.NOTE,
                                    note = placemarkDesc,
                                    latitude = lat,
                                    longitude = lon,
                                    altitudeMeters = ele,
                                    timestampMillis = 0L,
                                )
                            )
                        }
                    }
                }
                "when" -> if (inGxTrack) {
                    val ts = runCatching { Instant.parse(text).toEpochMilli() }.getOrDefault(0L)
                    gxTimes.add(ts)
                }
                "gx:coord", "coord" -> if (inGxTrack) {
                    val parts = text.split(Regex("\\s+")).filter { it.isNotBlank() }
                    val lon = parts.getOrNull(0)?.toDoubleOrNull()
                    val lat = parts.getOrNull(1)?.toDoubleOrNull()
                    val ele = parts.getOrNull(2)?.toDoubleOrNull()
                    if (lat != null && lon != null && lat.isFinite() && lon.isFinite()) {
                        gxCoords.add(Triple(lat, lon, ele))
                    }
                }
                "gx:track", "track" -> {
                    if (inGxTrack) {
                        gxCoords.forEachIndexed { idx, (lat, lon, ele) ->
                            points.add(
                                GpsTrackPoint(
                                    latitude = lat,
                                    longitude = lon,
                                    altitudeMeters = ele,
                                    timestampMillis = gxTimes.getOrNull(idx) ?: 0L,
                                    speedMps = null,
                                )
                            )
                        }
                    }
                    inGxTrack = false
                }
                "linestring" -> inLineString = false
                "point" -> inPoint = false
                "placemark" -> inPlacemark = false
            }
            currentTag = ""
            textBuffer.setLength(0)
        }

        private fun parseKmlCoordinateTuples(raw: String): List<Triple<Double, Double, Double?>> =
            raw.split(Regex("\\s+"))
                .mapNotNull { token ->
                    val parts = token.trim().split(',')
                    if (parts.size < 2) return@mapNotNull null
                    val lon = parts[0].toDoubleOrNull() ?: return@mapNotNull null
                    val lat = parts[1].toDoubleOrNull() ?: return@mapNotNull null
                    val ele = parts.getOrNull(2)?.toDoubleOrNull()
                    if (lat.isFinite() && lon.isFinite()) Triple(lat, lon, ele) else null
                }
    }

    private fun parseGeoJson(jsonText: String): ParsedRawTrack {
        val root = JSONObject(jsonText)
        val name = root.optString("name", "")
        val points = mutableListOf<GpsTrackPoint>()
        val waypoints = mutableListOf<GpsWaypoint>()

        fun extractGeometry(geom: JSONObject?, props: JSONObject?) {
            if (geom == null) return
            val type = geom.optString("type", "")
            when (type) {
                "LineString" -> {
                    val coords = geom.optJSONArray("coordinates") ?: return
                    val coordTimes = props?.optJSONArray("coordTimes")
                    parseGeoJsonCoordArray(coords, coordTimes, points)
                }
                "MultiLineString" -> {
                    val lines = geom.optJSONArray("coordinates") ?: return
                    for (i in 0 until lines.length()) {
                        lines.optJSONArray(i)?.let { line ->
                            parseGeoJsonCoordArray(line, null, points)
                        }
                    }
                }
                "Point" -> {
                    val c = geom.optJSONArray("coordinates") ?: return
                    val lon = c.optDouble(0, Double.NaN)
                    val lat = c.optDouble(1, Double.NaN)
                    val ele = if (c.length() >= 3) c.optDouble(2, Double.NaN).takeIf { it.isFinite() } else null
                    if (lat.isFinite() && lon.isFinite()) {
                        waypoints.add(
                            GpsWaypoint(
                                name = props?.optString("name")?.takeIf { it.isNotBlank() } ?: "航点",
                                category = WaypointCategory.NOTE,
                                note = props?.optString("description")
                                    ?.takeIf { it.isNotBlank() }
                                    ?: props?.optString("desc").orEmpty(),
                                latitude = lat,
                                longitude = lon,
                                altitudeMeters = ele,
                                timestampMillis = 0L,
                            )
                        )
                    }
                }
                "GeometryCollection" -> {
                    val geometries = geom.optJSONArray("geometries") ?: return
                    for (i in 0 until geometries.length()) {
                        extractGeometry(geometries.optJSONObject(i), props)
                    }
                }
            }
        }

        when (root.optString("type", "")) {
            "FeatureCollection" -> {
                val features = root.optJSONArray("features") ?: JSONArray()
                for (i in 0 until features.length()) {
                    val feature = features.optJSONObject(i) ?: continue
                    extractGeometry(feature.optJSONObject("geometry"), feature.optJSONObject("properties"))
                }
            }
            "Feature" -> extractGeometry(root.optJSONObject("geometry"), root.optJSONObject("properties"))
            else -> extractGeometry(root, null)
        }

        return ParsedRawTrack(name = name, points = points, waypoints = waypoints)
    }

    private fun parseGeoJsonCoordArray(
        coords: JSONArray,
        coordTimes: JSONArray?,
        out: MutableList<GpsTrackPoint>,
    ) {
        for (i in 0 until coords.length()) {
            val c = coords.optJSONArray(i) ?: continue
            val lon = c.optDouble(0, Double.NaN)
            val lat = c.optDouble(1, Double.NaN)
            if (!lat.isFinite() || !lon.isFinite()) continue
            val ele = if (c.length() >= 3) c.optDouble(2, Double.NaN).takeIf { it.isFinite() } else null
            val timeRaw = coordTimes?.optString(i).orEmpty()
            val ts = if (timeRaw.isNotBlank()) {
                runCatching { Instant.parse(timeRaw).toEpochMilli() }.getOrDefault(0L)
            } else {
                0L
            }
            out.add(
                GpsTrackPoint(
                    latitude = lat,
                    longitude = lon,
                    altitudeMeters = ele,
                    timestampMillis = ts,
                    speedMps = null,
                )
            )
        }
    }

    private fun xmlEscape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
