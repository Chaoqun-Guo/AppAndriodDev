package com.gogogo.appgo.domain.share

import com.gogogo.appgo.data.GpxTrackDetail
import com.gogogo.appgo.domain.navigation.TrackGradeAnalyzer
import com.gogogo.appgo.model.UnitSystem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure offline formatter that converts a [GpxTrackDetail] into a clean, shareable
 * plain-text trip summary report (ready for chat, email, notes, or hiking logs).
 */
object TrackReportFormatter {
    private val dateTimeFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)
    private const val METERS_PER_MILE = 1609.344
    private const val FEET_PER_METER = 3.28084

    fun format(
        detail: GpxTrackDetail,
        unitSystem: UnitSystem = UnitSystem.METRIC,
        isZh: Boolean = true,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val title = detail.trackName.ifBlank { detail.fileName.removeSuffix(".gpx") }
        val startStr = detail.startTimeMillis?.let { dateTimeFmt.format(Instant.ofEpochMilli(it).atZone(zoneId)) }
        val endStr = detail.endTimeMillis?.let { dateTimeFmt.format(Instant.ofEpochMilli(it).atZone(zoneId)) }
        val grade = if (detail.points.size >= 2) TrackGradeAnalyzer.analyze(detail.points) else null
        val hrs = detail.points.mapNotNull { it.heartRateBpm?.takeIf { h -> h in 30..240 } }

        val distStr = fmtDist(detail.totalDistanceMeters, unitSystem)
        val gainStr = "+${fmtAlt(detail.elevationGainMeters, unitSystem)}"
        val lossStr = "-${fmtAlt(detail.elevationLossMeters, unitSystem)}"
        val durStr = fmtDuration(detail.durationSeconds)
        val paceStr = detail.averagePaceSecondsPerKm?.let { fmtPace(it, unitSystem) }

        return buildString {
            appendLine(if (isZh) "【AppGo 徒步行程简报】$title" else "[AppGo Trip Summary] $title")
            if (startStr != null) {
                val range = if (endStr != null && endStr != startStr) "$startStr ~ $endStr" else startStr
                appendLine(if (isZh) "时间：$range" else "Time: $range")
            }
            appendLine(
                if (isZh) "里程：$distStr · 时长：$durStr"
                else "Distance: $distStr · Duration: $durStr"
            )
            appendLine(
                if (isZh) "爬升/下降：$gainStr / $lossStr"
                else "Gain/Loss: $gainStr / $lossStr"
            )
            if (detail.minElevationMeters != null && detail.maxElevationMeters != null) {
                val minA = fmtAlt(detail.minElevationMeters, unitSystem)
                val maxA = fmtAlt(detail.maxElevationMeters, unitSystem)
                appendLine(if (isZh) "海拔范围：$minA ~ $maxA" else "Elevation: $minA ~ $maxA")
            }
            if (paceStr != null) {
                appendLine(if (isZh) "平均配速：$paceStr" else "Avg Pace: $paceStr")
            }
            if (grade != null && grade.maxUphillGradePercent > 0.1f) {
                appendLine(
                    if (isZh) {
                        "坡度概况：平均爬坡 ${"%.1f".format(Locale.US, grade.avgClimbGradePercent)}% · 最陡上坡 ${"%.1f".format(Locale.US, grade.maxUphillGradePercent)}%"
                    } else {
                        "Grade: Avg climb ${"%.1f".format(Locale.US, grade.avgClimbGradePercent)}% · Max ${"%.1f".format(Locale.US, grade.maxUphillGradePercent)}%"
                    }
                )
            }
            if (hrs.isNotEmpty()) {
                val avgHr = hrs.average().roundToInt()
                val maxHr = hrs.max()
                appendLine(
                    if (isZh) "心率统计：均值 $avgHr bpm · 峰值 $maxHr bpm"
                    else "Heart Rate: Avg $avgHr bpm · Max $maxHr bpm"
                )
            }
            if (detail.waypoints.isNotEmpty()) {
                appendLine(if (isZh) "航点备注（${detail.waypoints.size}）：" else "Waypoints (${detail.waypoints.size}):")
                detail.waypoints.take(12).forEachIndexed { idx, wpt ->
                    val name = wpt.name.ifBlank { if (isZh) "航点 ${idx + 1}" else "WPT ${idx + 1}" }
                    val notePart = if (wpt.note.isNotBlank()) " — ${wpt.note}" else ""
                    appendLine("  • $name$notePart")
                }
                if (detail.waypoints.size > 12) {
                    val more = detail.waypoints.size - 12
                    appendLine(if (isZh) "  …（另有 $more 个航点）" else "  … (+$more more)")
                }
            }
            detail.points.firstOrNull()?.let { startPt ->
                val lat = String.format(Locale.US, "%.5f", startPt.latitude)
                val lon = String.format(Locale.US, "%.5f", startPt.longitude)
                appendLine(if (isZh) "起点坐标：$lat, $lon" else "Start: $lat, $lon")
                appendLine("OSM: https://www.openstreetmap.org/?mlat=$lat&mlon=$lon#map=14/$lat/$lon")
            }
        }.trimEnd()
    }

    private fun fmtDist(meters: Double, unitSystem: UnitSystem): String = when (unitSystem) {
        UnitSystem.METRIC -> if (meters >= 1000.0) String.format(Locale.US, "%.2f km", meters / 1000.0) else "${meters.roundToInt()} m"
        UnitSystem.IMPERIAL -> {
            val miles = meters / METERS_PER_MILE
            if (miles >= 0.1) String.format(Locale.US, "%.2f mi", miles) else "${(meters * FEET_PER_METER).roundToInt()} ft"
        }
    }

    private fun fmtAlt(meters: Double, unitSystem: UnitSystem): String = when (unitSystem) {
        UnitSystem.METRIC -> "${meters.roundToInt()} m"
        UnitSystem.IMPERIAL -> "${(meters * FEET_PER_METER).roundToInt()} ft"
    }

    private fun fmtDuration(totalSeconds: Long): String {
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    private fun fmtPace(secPerKm: Int, unitSystem: UnitSystem): String {
        if (secPerKm <= 0) return "--"
        val adj = if (unitSystem == UnitSystem.IMPERIAL) (secPerKm * 1.609344).roundToInt() else secPerKm
        val unit = if (unitSystem == UnitSystem.IMPERIAL) "mi" else "km"
        return String.format(Locale.US, "%d'%02d\"/%s", adj / 60, adj % 60, unit)
    }
}
