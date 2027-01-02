package com.gogogo.appgo.data

import com.gogogo.appgo.domain.safety.BaroSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BaroCsvExporterTest {

    @Test
    fun exportsRfc4180CsvWithHeaderAndIsoTimestamp() {
        val samples = listOf(
            BaroSample(1_700_000_000_000L, 1013.25f),
            BaroSample(1_700_000_300_000L, 1012.80f),
        )
        val lines = BaroCsvExporter.toCsv(samples).trim().lines()
        assertEquals(3, lines.size)
        assertEquals("timestamp_iso,epoch_ms,pressure_hpa", lines[0])
        assertTrue(lines[1].contains("1700000000000,1013.25"))
        assertTrue(lines[2].contains("1700000300000,1012.80"))
    }
}
