package com.gogogo.appgo.data

import com.gogogo.appgo.domain.replay.ReplayDomain
import java.time.Instant
import java.util.Locale

/**
 * Pure Kotlin RFC-4180 CSV exporter for GPX track telemetry (compatible with Excel,
 * Google Sheets, pandas, and QGIS). Zero external dependencies.
 */
object CsvTrackExporter {
    fun toCsv(detail: GpxTrackDetail): String = buildString {
        appendLine("index,timestamp_iso,latitude,longitude,altitude_m,speed_mps,heart_rate_bpm,cumulative_distance_m")
        var cumDist = 0.0
        var prevLat: Double? = null
        var prevLon: Double? = null
        detail.points.forEachIndexed { idx, pt ->
            val pLat = prevLat
            val pLon = prevLon
            if (pLat != null && pLon != null) {
                cumDist += ReplayDomain.haversineMeters(pLat, pLon, pt.latitude, pt.longitude)
            }
            prevLat = pt.latitude
            prevLon = pt.longitude
            val iso = if (pt.timestampMillis > 0L) Instant.ofEpochMilli(pt.timestampMillis).toString() else ""
            val alt = pt.altitudeMeters?.let { String.format(Locale.US, "%.2f", it) }.orEmpty()
            val spd = pt.speedMps?.let { String.format(Locale.US, "%.3f", it) }.orEmpty()
            val hr = pt.heartRateBpm?.toString().orEmpty()
            appendLine(
                "$idx,$iso,${String.format(Locale.US, "%.7f", pt.latitude)},${String.format(Locale.US, "%.7f", pt.longitude)},$alt,$spd,$hr,${String.format(Locale.US, "%.2f", cumDist)}",
            )
        }
    }
}
