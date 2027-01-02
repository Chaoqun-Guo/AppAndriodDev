package com.gogogo.appgo.ui.common

import com.gogogo.appgo.model.UnitSystem
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private const val METERS_PER_MILE = 1609.344
private const val FEET_PER_METER = 3.28084
private val NEG_ZERO_REGEX = Regex("-0(\\.0+)?")

fun formatDistance(distanceMeters: Double, unitSystem: UnitSystem = UnitSystem.METRIC): String =
    when (unitSystem) {
        UnitSystem.METRIC ->
            if (distanceMeters >= 1000) "${"%.2f".format(Locale.US, distanceMeters / 1000.0)} km"
            else "${distanceMeters.roundToInt()} m"
        UnitSystem.IMPERIAL -> {
            val miles = distanceMeters / METERS_PER_MILE
            if (miles >= 0.1) "${"%.2f".format(Locale.US, miles)} mi"
            else "${(distanceMeters * FEET_PER_METER).roundToInt()} ft"
        }
    }

fun formatAltitude(altitudeMeters: Double, unitSystem: UnitSystem = UnitSystem.METRIC, decimals: Int = 0): String =
    when (unitSystem) {
        UnitSystem.METRIC ->
            if (decimals <= 0) "${altitudeMeters.roundToInt()} m"
            else "${"%.${decimals}f".format(Locale.US, altitudeMeters)} m"
        UnitSystem.IMPERIAL -> {
            val ft = altitudeMeters * FEET_PER_METER
            if (decimals <= 0) "${ft.roundToInt()} ft"
            else "${"%.${decimals}f".format(Locale.US, ft)} ft"
        }
    }

fun formatTemperature(tempC: Float, unitSystem: UnitSystem = UnitSystem.METRIC, decimals: Int = 1): String {
    val value = when (unitSystem) {
        UnitSystem.METRIC -> tempC
        UnitSystem.IMPERIAL -> tempC * 9f / 5f + 32f
    }
    val unit = if (unitSystem == UnitSystem.IMPERIAL) "°F" else "°C"
    val formatted = "%.${decimals}f".format(Locale.US, value)
    val normalized = if (NEG_ZERO_REGEX.matches(formatted)) formatted.drop(1) else formatted
    return "$normalized$unit"
}

fun formatWindSpeed(speedMs: Float, unitSystem: UnitSystem = UnitSystem.METRIC): String =
    when (unitSystem) {
        UnitSystem.METRIC -> "${"%.1f".format(Locale.US, speedMs)} m/s"
        UnitSystem.IMPERIAL -> "${"%.1f".format(Locale.US, speedMs * 2.23694f)} mph"
    }

fun formatDuration(totalSeconds: Long): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d:%02d".format(hours, minutes, seconds)
}

fun formatPace(secondsPerKm: Int, unitSystem: UnitSystem = UnitSystem.METRIC): String {
    if (secondsPerKm <= 0) return "--"
    val adjSec = when (unitSystem) {
        UnitSystem.METRIC -> secondsPerKm
        UnitSystem.IMPERIAL -> (secondsPerKm * 1.609344).roundToInt()
    }
    val unit = if (unitSystem == UnitSystem.IMPERIAL) "mi" else "km"
    val min = adjSec / 60
    val sec = adjSec % 60
    return "%d'%02d\"/%s".format(min, sec, unit)
}

fun formatDateTime(millis: Long): String =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDateTime())

fun weekDisplay(anchor: LocalDate): String {
    val monday = anchor.minusDays(anchor.dayOfWeek.value.toLong() - 1)
    val sunday = monday.plusDays(6)
    val fmt = DateTimeFormatter.ofPattern("MM-dd")
    return "${monday.format(fmt)} ~ ${sunday.format(fmt)}"
}

fun azimuthDirection(azimuth: Float): String {
    val normalized = ((azimuth % 360) + 360) % 360
    return when (normalized) {
        in 337.5f..360f, in 0f..22.5f -> "北"
        in 22.5f..67.5f -> "东北"
        in 67.5f..112.5f -> "东"
        in 112.5f..157.5f -> "东南"
        in 157.5f..202.5f -> "南"
        in 202.5f..247.5f -> "西南"
        in 247.5f..292.5f -> "西"
        else -> "西北"
    }
}

fun formatMps(speed: Double, unitSystem: UnitSystem = UnitSystem.METRIC): String =
    when (unitSystem) {
        UnitSystem.METRIC -> String.format(Locale.getDefault(), "%.2f m/s", speed)
        UnitSystem.IMPERIAL -> String.format(Locale.getDefault(), "%.2f mph", speed * 2.23694)
    }
