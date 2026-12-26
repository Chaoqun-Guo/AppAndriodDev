package com.gogogo.appgo.domain.navigation

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Pure Kotlin outdoor coordinate & clinometer formatting utilities.
 * Supports WGS-84 Decimal Degrees (DD), Degrees-Minutes-Seconds (DMS),
 * UTM Grid Reference, 16-wind cardinal headings, and slope percentages.
 */
object CoordFormatter {

    private val CARDINALS_16 = arrayOf(
        "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
        "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW",
    )

    private val CARDINALS_16_ZH = arrayOf(
        "北", "北偏东", "东北", "东偏北", "东", "东偏南", "东南", "南偏东",
        "南", "南偏西", "西南", "西偏南", "西", "西偏北", "西北", "北偏西",
    )

    fun formatDms(lat: Double, lon: Double): String =
        "${toDms(lat, 'N', 'S')}  ${toDms(lon, 'E', 'W')}"

    private fun toDms(value: Double, pos: Char, neg: Char): String {
        val hemi = if (value >= 0.0) pos else neg
        val absVal = abs(value)
        val deg = floor(absVal).toInt()
        val minFull = (absVal - deg) * 60.0
        val min = floor(minFull).toInt()
        val sec = (minFull - min) * 60.0
        return String.format(Locale.US, "%d°%02d'%04.1f\"%c", deg, min, sec, hemi)
    }

    /**
     * Converts WGS-84 lat/lon to standard UTM grid string (e.g. "50S 442819E 4422546N").
     */
    fun formatUtm(lat: Double, lon: Double): String {
        if (lat !in -80.0..84.0 || !lon.isFinite()) return "--"
        val a = 6378137.0
        val f = 1.0 / 298.257223563
        val e2 = f * (2.0 - f)
        val ePrime2 = e2 / (1.0 - e2)
        val k0 = 0.9996

        val zone = (floor((lon + 180.0) / 6.0).toInt() + 1).coerceIn(1, 60)
        val bandLetters = "CDEFGHJKLMNPQRSTUVWXX"
        val bandIdx = floor((lat + 80.0) / 8.0).toInt().coerceIn(0, bandLetters.lastIndex)
        val band = bandLetters[bandIdx]

        val lonOrigin = (zone - 1) * 6.0 - 180.0 + 3.0
        val latRad = lat * PI / 180.0
        val lonRad = lon * PI / 180.0
        val lonOriginRad = lonOrigin * PI / 180.0

        val nVal = a / sqrt(1.0 - e2 * sin(latRad) * sin(latRad))
        val t = tan(latRad) * tan(latRad)
        val c = ePrime2 * cos(latRad) * cos(latRad)
        val aTerm = cos(latRad) * (lonRad - lonOriginRad)

        val m = a * (
            (1 - e2 / 4 - 3 * e2 * e2 / 64 - 5 * e2 * e2 * e2 / 256) * latRad -
                (3 * e2 / 8 + 3 * e2 * e2 / 32 + 45 * e2 * e2 * e2 / 1024) * sin(2 * latRad) +
                (15 * e2 * e2 / 256 + 45 * e2 * e2 * e2 / 1024) * sin(4 * latRad) -
                (35 * e2 * e2 * e2 / 3072) * sin(6 * latRad)
            )

        val easting = k0 * nVal * (
            aTerm +
                (1 - t + c) * aTerm * aTerm * aTerm / 6.0 +
                (5 - 18 * t + t * t + 72 * c - 58 * ePrime2) *
                aTerm * aTerm * aTerm * aTerm * aTerm / 120.0
            ) + 500000.0

        var northing = k0 * (
            m + nVal * tan(latRad) * (
                aTerm * aTerm / 2.0 +
                    (5 - t + 9 * c + 4 * c * c) * aTerm * aTerm * aTerm * aTerm / 24.0 +
                    (61 - 58 * t + t * t + 600 * c - 330 * ePrime2) *
                    aTerm * aTerm * aTerm * aTerm * aTerm * aTerm / 720.0
                )
            )
        if (lat < 0.0) northing += 10000000.0

        return String.format(Locale.US, "%d%c %06dE %07dN", zone, band, easting.roundToInt(), northing.roundToInt())
    }

    fun cardinal16(azimuthDeg: Float): String {
        var norm = azimuthDeg % 360f
        if (norm < 0f) norm += 360f
        val idx = ((norm + 11.25f) / 22.5f).toInt() % 16
        return "${CARDINALS_16_ZH[idx]} (${CARDINALS_16[idx]})"
    }

    fun signedDeltaDeg(fromDeg: Float, toDeg: Float): Float {
        var d = (toDeg - fromDeg + 540f) % 360f - 180f
        if (!d.isFinite()) d = 0f
        return d
    }

    fun combinedSlopeDeg(pitchDeg: Float, rollDeg: Float): Float =
        hypot(pitchDeg.toDouble(), rollDeg.toDouble()).toFloat().coerceIn(0f, 89.9f)

    fun slopePercent(angleDeg: Float): Int =
        (tan(Math.toRadians(angleDeg.coerceIn(0f, 85f).toDouble())) * 100.0).roundToInt()

    /**
     * Outdoor slope/clinometer safety guideline (including backcountry snowpack range).
     */
    fun slopeRating(angleDeg: Float): Pair<String, Long> = when {
        angleDeg < 5f -> "平缓 · 适合行进" to 0xFF2E7D32L
        angleDeg < 15f -> "缓坡 · 稳步攀升" to 0xFF0277BDL
        angleDeg < 28f -> "中坡 · 常规攀登" to 0xFFEF6C00L
        angleDeg < 35f -> "陡坡 · 注意防滑" to 0xFFD84315L
        else -> "极陡 · 注意滑坠/雪崩风险" to 0xFFC62828L
    }
}
