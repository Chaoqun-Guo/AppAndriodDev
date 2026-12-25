package com.gogogo.appgo

import com.gogogo.appgo.domain.sensor.HeartRateParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeartRateParserTest {

    @Test
    fun parsesUint8WithSensorContactAndRrInterval() {
        // flags = 0x16 (uint8=0, contact supported+detected=0x06, RR present=0x10)
        // bpm = 142
        // RR = 432 -> 432 * 1000 / 1024 = 421 ms
        val raw = byteArrayOf(0x16, 142.toByte(), 0xB0.toByte(), 0x01)
        val parsed = HeartRateParser.parse(raw)
        assertNotNull(parsed)
        assertEquals(142, parsed!!.bpm)
        assertTrue(parsed.sensorContactSupported)
        assertTrue(parsed.sensorContactDetected)
        assertEquals(listOf(421), parsed.rrIntervalsMs)
    }

    @Test
    fun parsesUint16WithEnergyExpendedSkipped() {
        // flags = 0x09 (uint16=1, energy=0x08), bpm = 195 (0xC3, 0x00), energy = 500 (0xF4, 0x01)
        val raw = byteArrayOf(0x09, 0xC3.toByte(), 0x00, 0xF4.toByte(), 0x01)
        val parsed = HeartRateParser.parse(raw)
        assertNotNull(parsed)
        assertEquals(195, parsed!!.bpm)
        assertFalse(parsed.sensorContactSupported)
        assertTrue(parsed.rrIntervalsMs.isEmpty())
    }

    @Test
    fun rejectsMalformedOrOutOfRangePackets() {
        assertNull(HeartRateParser.parse(byteArrayOf(0x00)))
        assertNull(HeartRateParser.parse(byteArrayOf(0x00, 5)))
        assertNull(HeartRateParser.parse(byteArrayOf(0x01, 0x50)))
    }
}
