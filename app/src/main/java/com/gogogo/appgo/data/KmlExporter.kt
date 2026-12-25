package com.gogogo.appgo.data

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure Kotlin exporter converting parsed GPX track details into standard KML 2.2 XML
 * (supported by Google Earth, OsmAnd, Organic Maps, and 3D terrain viewers).
 */
object KmlExporter {

    fun toKml(detail: GpxTrackDetail): String {
        val safeName = xmlEscape(detail.trackName.ifBlank { detail.fileName.removeSuffix(".gpx") })
        return buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<kml xmlns=\"http://www.opengis.net/kml/2.2\">\n")
            append("  <Document>\n")
            append("    <name>").append(safeName).append("</name>\n")
            append("    <Style id=\"appgoTrack\">\n")
            append("      <LineStyle><color>ffd16515</color><width>4</width></LineStyle>\n")
            append("    </Style>\n")

            if (detail.points.isNotEmpty()) {
                append("    <Placemark>\n")
                append("      <name>").append(safeName).append("</name>\n")
                append("      <description>")
                append(
                    xmlEscape(
                        String.format(
                            Locale.US,
                            "Distance: %.2f km, Climb: %d m, Points: %d",
                            detail.totalDistanceMeters / 1000.0,
                            detail.elevationGainMeters.roundToInt(),
                            detail.points.size,
                        )
                    )
                )
                append("</description>\n")
                append("      <styleUrl>#appgoTrack</styleUrl>\n")
                append("      <LineString>\n")
                append("        <tessellate>1</tessellate>\n")
                append("        <coordinates>\n")
                detail.points.forEach { p ->
                    val lon = String.format(Locale.US, "%.7f", p.longitude)
                    val lat = String.format(Locale.US, "%.7f", p.latitude)
                    val ele = p.altitudeMeters?.takeIf { it.isFinite() }?.let {
                        String.format(Locale.US, "%.2f", it)
                    } ?: "0"
                    append("          ").append(lon).append(',').append(lat).append(',').append(ele).append('\n')
                }
                append("        </coordinates>\n")
                append("      </LineString>\n")
                append("    </Placemark>\n")
            }

            detail.waypoints.forEach { wpt ->
                val lon = String.format(Locale.US, "%.7f", wpt.longitude)
                val lat = String.format(Locale.US, "%.7f", wpt.latitude)
                val ele = wpt.altitudeMeters?.takeIf { it.isFinite() }?.let {
                    String.format(Locale.US, "%.2f", it)
                } ?: "0"
                append("    <Placemark>\n")
                append("      <name>").append(xmlEscape(wpt.name.ifBlank { wpt.category.label })).append("</name>\n")
                val desc = listOf(wpt.category.label, wpt.note).filter { it.isNotBlank() }.joinToString(" · ")
                if (desc.isNotBlank()) {
                    append("      <description>").append(xmlEscape(desc)).append("</description>\n")
                }
                append("      <Point><coordinates>").append(lon).append(',').append(lat).append(',').append(ele).append("</coordinates></Point>\n")
                append("    </Placemark>\n")
            }

            append("  </Document>\n")
            append("</kml>\n")
        }
    }

    private fun xmlEscape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
