package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.TrackColorGrader
import com.gogogo.appgo.domain.navigation.TrackColorMode
import com.gogogo.appgo.model.GpsTrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackColorGraderTest {

    private fun samplePoints(count: Int, includeHr: Boolean = false): List<GpsTrackPoint> =
        List(count) { i ->
            GpsTrackPoint(
                latitude = 39.9 + i * 0.001,
                longitude = 116.3,
                altitudeMeters = 100.0 + i * 15.0,
                timestampMillis = 1_700_000_000_000L + i * 30_000L,
                speedMps = 1.0 + (i % 4) * 0.5,
                heartRateBpm = if (includeHr) 110 + (i % 5) * 15 else null,
            )
        }

    @Test
    fun availableModes_detectsOptionalMetrics() {
        val noHr = samplePoints(5, includeHr = false)
        val modesNoHr = TrackColorGrader.availableModes(noHr)
        assertTrue(TrackColorMode.SOLID in modesNoHr)
        assertTrue(TrackColorMode.ELEVATION in modesNoHr)
        assertTrue(TrackColorMode.SLOPE in modesNoHr)
        assertTrue(TrackColorMode.PACE in modesNoHr)
        assertFalse(TrackColorMode.HEART_RATE in modesNoHr)

        val withHr = samplePoints(5, includeHr = true)
        assertTrue(TrackColorMode.HEART_RATE in TrackColorGrader.availableModes(withHr))

        assertEquals(listOf(TrackColorMode.SOLID), TrackColorGrader.availableModes(emptyList()))
    }

    @Test
    fun buildSegments_respectsDownsamplingCapAndBreaks() {
        val large = samplePoints(1_000, includeHr = true)
        val segs = TrackColorGrader.buildSegments(large, TrackColorMode.ELEVATION)
        assertTrue(segs.isNotEmpty())
        assertTrue(segs.size <= TrackColorGrader.MAX_SEGMENTS)
        assertTrue(segs.all { it.colorHex.startsWith("#") && it.colorHex.length == 7 })

        val withBreak = samplePoints(6)
        val breakSegs = TrackColorGrader.buildSegments(withBreak, TrackColorMode.SLOPE, segmentBreakIndices = setOf(3))
        assertTrue(breakSegs.none { it.startIndex < 3 && it.endIndex >= 3 })
    }

    @Test
    fun buildSegments_classifiesSlopeAndNormalizesZero() {
        val p0 = GpsTrackPoint(39.9000, 116.3000, altitudeMeters = 100.0, timestampMillis = 1000L, speedMps = null)
        val pUp = GpsTrackPoint(39.9010, 116.3000, altitudeMeters = 128.0, timestampMillis = 2000L, speedMps = null) // ~111m, +25%
        val pDown = GpsTrackPoint(39.9020, 116.3000, altitudeMeters = 108.0, timestampMillis = 3000L, speedMps = null) // ~111m, -18%
        val segs = TrackColorGrader.buildSegments(listOf(p0, pUp, pDown), TrackColorMode.SLOPE)
        assertEquals(2, segs.size)
        assertEquals("#C62828", segs[0].colorHex) // extreme climb > +20%
        assertEquals("#1E88E5", segs[1].colorHex) // steep downhill < -6%
        assertEquals("0%", TrackColorGrader.formatSlope(-0.2))
        assertEquals("+12%", TrackColorGrader.formatSlope(12.4))
        assertEquals("-8%", TrackColorGrader.formatSlope(-7.6))
    }
}
