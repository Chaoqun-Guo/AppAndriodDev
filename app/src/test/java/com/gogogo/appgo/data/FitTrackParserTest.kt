package com.gogogo.appgo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

class FitTrackParserTest {

    private fun degToSemicircles(deg: Double): Int =
        (deg * (2_147_483_648.0 / 180.0)).roundToInt()

    private fun buildSampleFitBytes(bigEndian: Boolean = false, withDevField: Boolean = false): ByteArray {
        val payload = ByteArrayOutputStream()
        val order = if (bigEndian) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN

        // Definition message for Record (globalMesgNum=20, local=0)
        val headerDef = 0x40 or (if (withDevField) 0x20 else 0x00)
        payload.write(headerDef)
        payload.write(0) // reserved
        payload.write(if (bigEndian) 1 else 0)
        val gmBuf = ByteBuffer.allocate(2).order(order).putShort(20).array()
        payload.write(gmBuf)
        payload.write(6) // 6 fields: ts, lat, lon, enh_alt, speed, hr
        // field_num, size, base_type
        payload.write(byteArrayOf(253.toByte(), 4, 0x86.toByte())) // timestamp
        payload.write(byteArrayOf(0, 4, 0x85.toByte())) // position_lat
        payload.write(byteArrayOf(1, 4, 0x85.toByte())) // position_long
        payload.write(byteArrayOf(78, 4, 0x86.toByte())) // enhanced_altitude
        payload.write(byteArrayOf(73, 4, 0x86.toByte())) // enhanced_speed
        payload.write(byteArrayOf(3, 1, 0x02)) // heart_rate
        if (withDevField) {
            payload.write(1) // 1 dev field
            payload.write(byteArrayOf(0, 2, 0)) // 2 bytes ignored
        }

        // Data message #1 (valid)
        payload.write(0x00) // local 0 data
        val d1 = ByteBuffer.allocate(21 + if (withDevField) 2 else 0).order(order)
        d1.putInt(1_000_000) // ts since 1989-12-31
        d1.putInt(degToSemicircles(39.9627))
        d1.putInt(degToSemicircles(116.2826))
        d1.putInt(((125.4 + 500.0) * 5.0).roundToInt())
        d1.putInt((2.75 * 1000.0).roundToInt())
        d1.put(142.toByte())
        if (withDevField) d1.putShort(0x1234)
        payload.write(d1.array())

        // Data message #2 (invalid lat sentinel -> skipped cleanly)
        payload.write(0x00)
        val d2 = ByteBuffer.allocate(21 + if (withDevField) 2 else 0).order(order)
        d2.putInt(1_000_005)
        d2.putInt(0x7FFF_FFFF)
        d2.putInt(degToSemicircles(116.2830))
        d2.putInt(((126.0 + 500.0) * 5.0).roundToInt())
        d2.putInt((2.80 * 1000.0).roundToInt())
        d2.put(145.toByte())
        if (withDevField) d2.putShort(0)
        payload.write(d2.array())

        // Data message #3 (valid)
        payload.write(0x00)
        val d3 = ByteBuffer.allocate(21 + if (withDevField) 2 else 0).order(order)
        d3.putInt(1_000_010)
        d3.putInt(degToSemicircles(39.9630))
        d3.putInt(degToSemicircles(116.2840))
        d3.putInt(((130.0 + 500.0) * 5.0).roundToInt())
        d3.putInt((3.10 * 1000.0).roundToInt())
        d3.put(148.toByte())
        if (withDevField) d3.putShort(0)
        payload.write(d3.array())

        val dataBytes = payload.toByteArray()
        val header = ByteBuffer.allocate(14).order(ByteOrder.LITTLE_ENDIAN)
        header.put(14)
        header.put(0x20) // protocol version
        header.putShort(2100) // profile version
        header.putInt(dataBytes.size)
        header.put(".FIT".toByteArray(Charsets.US_ASCII))
        header.putShort(0) // header CRC

        return header.array() + dataBytes + byteArrayOf(0, 0)
    }

    @Test
    fun parsesLittleEndianWithDevFieldsAndSkipsInvalidSentinels() {
        val bytes = buildSampleFitBytes(bigEndian = false, withDevField = true)
        assertTrue(FitTrackParser.isLikelyFitBytes(bytes))
        val pts = FitTrackParser.parseTrackPoints(bytes).getOrThrow()
        assertEquals(2, pts.size)
        assertEquals(39.9627, pts[0].latitude, 1e-4)
        assertEquals(116.2826, pts[0].longitude, 1e-4)
        assertEquals(125.4, pts[0].altitudeMeters!!, 0.25)
        assertEquals(2.75, pts[0].speedMps!!, 0.01)
        assertEquals(142, pts[0].heartRateBpm)
        assertEquals((631_065_600L + 1_000_000L) * 1000L, pts[0].timestampMillis)
        assertEquals(148, pts[1].heartRateBpm)
    }

    @Test
    fun parsesBigEndianAndIntegratesWithTrackImportParser() {
        val bytes = buildSampleFitBytes(bigEndian = true, withDevField = false)
        val norm = TrackImportParser.parseToCanonicalGpx("garmin_hike.fit", bytes).getOrThrow()
        assertEquals(TrackImportFormat.FIT, norm.format)
        assertEquals(2, norm.pointCount)
        assertNotNull(norm.gpxBytes)
        assertTrue(norm.gpxBytes.decodeToString().contains("<gpx"))
    }

    @Test
    fun rejectsCorruptOrNonFitBytes() {
        assertFalse(FitTrackParser.isLikelyFitBytes(byteArrayOf(1, 2, 3)))
        assertTrue(FitTrackParser.parseTrackPoints("not a fit file".toByteArray()).isFailure)
    }
}
