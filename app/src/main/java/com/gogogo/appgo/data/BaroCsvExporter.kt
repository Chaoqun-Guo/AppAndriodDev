package com.gogogo.appgo.data

import com.gogogo.appgo.domain.safety.BaroSample
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Exports recorded local barometric pressure samples as RFC 4180 CSV.
 */
object BaroCsvExporter {
    private val isoFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneOffset.UTC)

    fun toCsv(samples: List<BaroSample>): String {
        val sb = StringBuilder()
        sb.appendLine("timestamp_iso,epoch_ms,pressure_hpa")
        samples.forEach { s ->
            val iso = isoFormatter.format(Instant.ofEpochMilli(s.timestampMillis))
            sb.appendLine(String.format(Locale.US, "%s,%d,%.2f", iso, s.timestampMillis, s.pressureHpa))
        }
        return sb.toString()
    }
}
