package com.gogogo.appgo.domain.weather

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.Instant
import java.util.Locale

data class DaylightWindow(
    val civilDawnMillis: Long?,
    val sunriseMillis: Long?,
    val morningGoldenEndMillis: Long?,
    val solarNoonMillis: Long?,
    val solarNoonElevationDeg: Float,
    val eveningGoldenStartMillis: Long?,
    val sunsetMillis: Long?,
    val civilDuskMillis: Long?,
    val daylightMinutes: Int,
) {
    fun formatClock(epochMillis: Long?, zoneId: ZoneId = ZoneId.systemDefault()): String {
        if (epochMillis == null) return "--"
        return CLOCK_FMT.format(Instant.ofEpochMilli(epochMillis).atZone(zoneId))
    }

    companion object {
        private val CLOCK_FMT = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    }
}

/**
 * Pure offline Golden Hour / Blue Hour / Civil Twilight & Solar Noon calculator
 * powered by [SolarBearingCalculator]. Samples the local day at 2-minute intervals (< 0.3 ms).
 */
object DaylightWindowCalculator {
    private const val STEP_MS = 2L * 60L * 1000L
    private const val CIVIL_TWILIGHT_DEG = -6.0f
    private const val HORIZON_DEG = -0.833f
    private const val GOLDEN_DEG = 6.0f

    fun compute(
        latitudeDeg: Double,
        longitudeDeg: Double,
        date: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): DaylightWindow {
        val startMs = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMs = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

        var civilDawn: Long? = null
        var sunrise: Long? = null
        var morningGoldenEnd: Long? = null
        var eveningGoldenStart: Long? = null
        var sunset: Long? = null
        var civilDusk: Long? = null

        var noonMillis: Long? = null
        var maxElev = -90f
        var daylightSteps = 0

        var prevElev: Float? = null
        var t = startMs
        while (t < endMs) {
            val pos = SolarBearingCalculator.compute(latitudeDeg, longitudeDeg, t)
            val elev = pos.elevationDegrees
            if (elev > maxElev) {
                maxElev = elev
                noonMillis = t
            }
            if (elev > HORIZON_DEG) daylightSteps++

            if (prevElev != null) {
                if (civilDawn == null && prevElev < CIVIL_TWILIGHT_DEG && elev >= CIVIL_TWILIGHT_DEG) civilDawn = t
                if (sunrise == null && prevElev < HORIZON_DEG && elev >= HORIZON_DEG) sunrise = t
                if (morningGoldenEnd == null && prevElev < GOLDEN_DEG && elev >= GOLDEN_DEG) morningGoldenEnd = t
                if (prevElev >= GOLDEN_DEG && elev < GOLDEN_DEG) eveningGoldenStart = t
                if (prevElev >= HORIZON_DEG && elev < HORIZON_DEG) sunset = t
                if (prevElev >= CIVIL_TWILIGHT_DEG && elev < CIVIL_TWILIGHT_DEG) civilDusk = t
            }
            prevElev = elev
            t += STEP_MS
        }

        return DaylightWindow(
            civilDawnMillis = civilDawn,
            sunriseMillis = sunrise,
            morningGoldenEndMillis = morningGoldenEnd,
            solarNoonMillis = noonMillis,
            solarNoonElevationDeg = maxElev,
            eveningGoldenStartMillis = eveningGoldenStart,
            sunsetMillis = sunset,
            civilDuskMillis = civilDusk,
            daylightMinutes = daylightSteps * 2,
        )
    }

    /**
     * Evaluates offline remaining daylight and compares optional route ETA against sunset.
     * Works with zero network/weather cache whenever device GPS coordinates are available.
     */
    fun evaluateStatus(
        window: DaylightWindow,
        nowMillis: Long,
        etaRemainingSeconds: Long? = null,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): DaylightStatus? {
        val sr = window.sunriseMillis
        val ss = window.sunsetMillis
        if (sr == null || ss == null) return null
        val etaMarginMin = etaRemainingSeconds?.takeIf { it > 0L }?.let { etaSec ->
            val arrivalMs = nowMillis + etaSec * 1000L
            ((ss - arrivalMs) / 60_000L).toInt()
        }
        return when {
            nowMillis < sr -> DaylightStatus(
                urgency = DaylightUrgency.BEFORE_SUNRISE,
                minutesUntilEvent = ((sr - nowMillis) / 60_000L).toInt().coerceAtLeast(0),
                eventClockHHmm = window.formatClock(sr, zoneId),
                etaMarginMinutes = etaMarginMin,
            )
            nowMillis < ss -> {
                val leftMin = ((ss - nowMillis) / 60_000L).toInt().coerceAtLeast(0)
                val warn = leftMin <= 60 || (etaMarginMin != null && etaMarginMin < 15)
                DaylightStatus(
                    urgency = if (warn) DaylightUrgency.APPROACHING_SUNSET else DaylightUrgency.COMFORTABLE,
                    minutesUntilEvent = leftMin,
                    eventClockHHmm = window.formatClock(ss, zoneId),
                    etaMarginMinutes = etaMarginMin,
                )
            }
            else -> DaylightStatus(
                urgency = DaylightUrgency.AFTER_SUNSET,
                minutesUntilEvent = 0,
                eventClockHHmm = window.formatClock(ss, zoneId),
                etaMarginMinutes = etaMarginMin,
            )
        }
    }
}

enum class DaylightUrgency {
    BEFORE_SUNRISE,
    COMFORTABLE,
    APPROACHING_SUNSET,
    AFTER_SUNSET,
}

data class DaylightStatus(
    val urgency: DaylightUrgency,
    val minutesUntilEvent: Int,
    val eventClockHHmm: String,
    /** Positive = finishes before sunset; negative = finishes after dark. */
    val etaMarginMinutes: Int? = null,
) {
    fun formatCompactDuration(): String {
        val h = minutesUntilEvent / 60
        val m = minutesUntilEvent % 60
        return if (h > 0) "${h}h${m.toString().padStart(2, '0')}m" else "${m}m"
    }
}
