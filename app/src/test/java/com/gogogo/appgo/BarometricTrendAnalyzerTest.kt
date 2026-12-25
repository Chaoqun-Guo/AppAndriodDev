package com.gogogo.appgo

import com.gogogo.appgo.domain.safety.BaroTrendLevel
import com.gogogo.appgo.domain.safety.BarometricTrendAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BarometricTrendAnalyzerTest {

    @Test
    fun recordSample_throttlesAndPrunesOldHistory() {
        val base = 1_700_000_000_000L
        var list = BarometricTrendAnalyzer.recordSample(emptyList(), base, 1015f)
        // Within 5 min -> ignored
        list = BarometricTrendAnalyzer.recordSample(list, base + 2 * 60_000L, 1014f)
        assertEquals(1, list.size)
        // After 6 min -> accepted
        list = BarometricTrendAnalyzer.recordSample(list, base + 6 * 60_000L, 1013f)
        assertEquals(2, list.size)
        // After 7 hours -> old samples pruned
        list = BarometricTrendAnalyzer.recordSample(list, base + 7 * 60 * 60_000L, 1010f)
        assertEquals(1, list.size)
        assertEquals(1010f, list.first().pressureHpa, 0.01f)
    }

    @Test
    fun analyze_detectsStormDropWarnRisingStableAndCollecting() {
        val base = 1_700_000_000_000L
        val h = 60 * 60_000L

        val collecting = BarometricTrendAnalyzer.recordSample(emptyList(), base, 1015f)
        assertEquals(BaroTrendLevel.COLLECTING, BarometricTrendAnalyzer.analyze(collecting).level)

        val storm = listOf(
            com.gogogo.appgo.domain.safety.BaroSample(base, 1020f),
            com.gogogo.appgo.domain.safety.BaroSample(base + 3 * h, 1014.5f),
        )
        val stormTrend = BarometricTrendAnalyzer.analyze(storm)
        assertEquals(BaroTrendLevel.STORM_ALERT, stormTrend.level)
        assertTrue(stormTrend.deltaHpa!! <= -5.0f)

        val warn = listOf(
            com.gogogo.appgo.domain.safety.BaroSample(base, 1020f),
            com.gogogo.appgo.domain.safety.BaroSample(base + 3 * h, 1017.2f),
        )
        assertEquals(BaroTrendLevel.FALLING_WARN, BarometricTrendAnalyzer.analyze(warn).level)

        val rising = listOf(
            com.gogogo.appgo.domain.safety.BaroSample(base, 1012f),
            com.gogogo.appgo.domain.safety.BaroSample(base + 3 * h, 1015.5f),
        )
        assertEquals(BaroTrendLevel.RISING, BarometricTrendAnalyzer.analyze(rising).level)

        val stable = listOf(
            com.gogogo.appgo.domain.safety.BaroSample(base, 1015f),
            com.gogogo.appgo.domain.safety.BaroSample(base + 3 * h, 1015.4f),
        )
        assertEquals(BaroTrendLevel.STABLE, BarometricTrendAnalyzer.analyze(stable).level)
    }

    @Test
    fun encodeDecode_roundTripsSamples() {
        val base = 1_700_000_000_000L
        val original = listOf(
            com.gogogo.appgo.domain.safety.BaroSample(base, 1013.25f),
            com.gogogo.appgo.domain.safety.BaroSample(base + 300_000L, 1012.75f),
        )
        val encoded = BarometricTrendAnalyzer.encode(original)
        val decoded = BarometricTrendAnalyzer.decode(encoded)
        assertEquals(2, decoded.size)
        assertEquals(base, decoded[0].timestampMillis)
        assertEquals(1013.25f, decoded[0].pressureHpa, 0.02f)
        assertEquals(1012.75f, decoded[1].pressureHpa, 0.02f)
    }
}
