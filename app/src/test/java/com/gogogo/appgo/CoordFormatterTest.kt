package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.CoordFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoordFormatterTest {

    @Test
    fun formatsDmsAndUtmForBeijing() {
        val dms = CoordFormatter.formatDms(39.9087, 116.3975)
        assertTrue("Expected N/E DMS, got $dms", dms.contains("39°54'") && dms.contains("N") && dms.contains("116°23'") && dms.contains("E"))

        val utm = CoordFormatter.formatUtm(39.9087, 116.3975)
        assertTrue("Expected zone 50S UTM, got $utm", utm.startsWith("50S ") && utm.contains("E ") && utm.endsWith("N"))
    }

    @Test
    fun cardinal16AndSlopeCalculations() {
        assertEquals("北 (N)", CoordFormatter.cardinal16(358f))
        assertEquals("北偏东 (NNE)", CoordFormatter.cardinal16(22f))
        assertEquals("西南 (SW)", CoordFormatter.cardinal16(225f))

        assertEquals(100, CoordFormatter.slopePercent(45f))
        assertEquals(0, CoordFormatter.slopePercent(0f))
        assertTrue(CoordFormatter.slopeRating(2f).first.contains("平缓"))
        assertTrue(CoordFormatter.slopeRating(10.5f).first.contains("缓坡"))
        assertTrue(CoordFormatter.slopeRating(20f).first.contains("中坡"))
        assertTrue(CoordFormatter.slopeRating(32f).first.contains("陡坡"))
        assertTrue(CoordFormatter.slopeRating(38f).first.contains("极陡"))
    }
}
