package com.gogogo.appgo

import com.gogogo.appgo.data.TerrariumDemDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TerrariumDemDecoderTest {

    @Test
    fun decodeElevationMeters_matchesOfficialTerrariumFormula() {
        // Sea level: R=128, G=0, B=0 -> (128*256 + 0 + 0) - 32768 = 0.0m
        assertEquals(0.0, TerrariumDemDecoder.decodeElevationMeters(128, 0, 0), 0.001)
        // Mount Everest approx 8848.5m: 32768 + 8848.5 = 41616.5 -> R=162, G=144, B=128
        assertEquals(8848.5, TerrariumDemDecoder.decodeElevationMeters(162, 144, 128), 0.01)
        // Dead Sea approx -430m: 32768 - 430 = 32338 -> R=126, G=82, B=0
        assertEquals(-430.0, TerrariumDemDecoder.decodeElevationMeters(126, 82, 0), 0.01)
        // ARGB helper matches RGB decode
        val argb = (0xFF shl 24) or (130 shl 16) or (100 shl 8) or 64
        assertEquals(
            TerrariumDemDecoder.decodeElevationMeters(130, 100, 64),
            TerrariumDemDecoder.decodeArgbPixel(argb),
            0.001,
        )
    }

    @Test
    fun latLonToTilePixel_computesValidSlippyCoords() {
        val tile = TerrariumDemDecoder.latLonToTilePixel(39.99, 116.19, zoom = 13)
        assertEquals(13, tile.zoom)
        assertTrue(tile.x in 6735..6745)
        assertTrue(tile.y in 3098..3110)
        assertTrue(tile.pixelX in 0..255)
        assertTrue(tile.pixelY in 0..255)
        assertEquals(
            "https://elevation-tiles-prod.s3.amazonaws.com/terrarium/13/${tile.x}/${tile.y}.png",
            TerrariumDemDecoder.buildTileUrl(tile.zoom, tile.x, tile.y),
        )
    }

    @Test
    fun computeHillshade_distinguishesLitVsShadowedSlope() {
        val flat = TerrariumDemDecoder.computeHillshade(dzDx = 0.0, dzDy = 0.0)
        // NW sun (315 deg): terrain rising toward SE (+x, -y) faces directly into the sun
        val lit = TerrariumDemDecoder.computeHillshade(dzDx = 0.5, dzDy = -0.5, sunAzimuthDeg = 315.0, sunAltitudeDeg = 45.0)
        // Terrain rising toward NW (-x, +y) faces away from the sun (shadow)
        val shadow = TerrariumDemDecoder.computeHillshade(dzDx = -0.5, dzDy = 0.5, sunAzimuthDeg = 315.0, sunAltitudeDeg = 45.0)
        assertTrue("Flat surface should be moderately bright ($flat)", flat in 170..190)
        assertTrue("Sun-facing slope should be brighter than flat ($lit vs $flat)", lit > flat)
        assertTrue("Opposite slope should be darker than flat ($shadow vs $flat)", shadow < flat)
    }
}
