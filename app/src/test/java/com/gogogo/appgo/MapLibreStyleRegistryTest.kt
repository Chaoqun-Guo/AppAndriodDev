package com.gogogo.appgo

import com.gogogo.appgo.data.MapLibreStyleRegistry
import com.gogogo.appgo.data.OfflineBasemapOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapLibreStyleRegistryTest {

    @Test
    fun styleUriFor_usesInterceptedHttpsUrlsForRasterStyles() {
        assertEquals(
            "https://appgo-styles.local/map_styles/opentopo_hiking.json",
            MapLibreStyleRegistry.styleUriFor(OfflineBasemapOption.OPENTOPO_HIKING),
        )
        assertEquals(
            "https://appgo-styles.local/map_styles/opentopo.json",
            MapLibreStyleRegistry.styleUriFor(OfflineBasemapOption.OPENTOPO_RASTER),
        )
        assertEquals(
            "https://appgo-styles.local/map_styles/osm.json",
            MapLibreStyleRegistry.styleUriFor(OfflineBasemapOption.OSM_RASTER),
        )
        assertEquals(
            "https://tiles.openfreemap.org/styles/liberty",
            MapLibreStyleRegistry.styleUriFor(OfflineBasemapOption.OPENFREEMAP_VECTOR),
        )
    }

    @Test
    fun normalizeLegacyStyleUri_migratesFileAndAssetUrisToHttpsLocal() {
        assertTrue(MapLibreStyleRegistry.isLegacyNonHttpStyleUri("file:///data/user/0/com.gogogo.appgo/files/map_styles/opentopo_hiking.json"))
        assertTrue(MapLibreStyleRegistry.isLegacyNonHttpStyleUri("asset://map_styles/opentopo_hiking.json"))
        assertFalse(MapLibreStyleRegistry.isLegacyNonHttpStyleUri("https://appgo-styles.local/map_styles/opentopo_hiking.json"))
        assertEquals(
            "https://appgo-styles.local/map_styles/opentopo_hiking.json",
            MapLibreStyleRegistry.normalizeLegacyStyleUri("file:///data/user/0/com.gogogo.appgo/files/map_styles/opentopo_hiking.json"),
        )
        assertEquals(
            "https://appgo-styles.local/map_styles/opentopo_hiking.json",
            MapLibreStyleRegistry.normalizeLegacyStyleUri("asset://map_styles/opentopo_hiking.json"),
        )
        assertEquals(
            "https://appgo-styles.local/map_styles/osm.json",
            MapLibreStyleRegistry.normalizeLegacyStyleUri(null, OfflineBasemapOption.OSM_RASTER.id),
        )
    }

    @Test
    fun retryPolicy_retriesTransientErrorsAndCapsBackoff() {
        assertTrue(MapLibreStyleRegistry.shouldRetryStatus(429))
        assertTrue(MapLibreStyleRegistry.shouldRetryStatus(503))
        assertFalse(MapLibreStyleRegistry.shouldRetryStatus(404))
        assertFalse(MapLibreStyleRegistry.shouldRetryStatus(403))
        assertEquals(500L, MapLibreStyleRegistry.computeRetryDelayMs(0, null))
        assertEquals(1_500L, MapLibreStyleRegistry.computeRetryDelayMs(1, null))
        assertEquals(3_500L, MapLibreStyleRegistry.computeRetryDelayMs(2, null))
        assertEquals(2_000L, MapLibreStyleRegistry.computeRetryDelayMs(0, "2"))
        assertEquals(5_000L, MapLibreStyleRegistry.computeRetryDelayMs(0, "60"))
    }

    @Test
    fun isPoisonedTileResponse_blocksCaptivePortalHtmlAndEmpty200() {
        assertTrue(MapLibreStyleRegistry.isPoisonedTileResponse("/12/3372/1551.png", 200, "text/html; charset=utf-8", 1200L))
        assertTrue(MapLibreStyleRegistry.isPoisonedTileResponse("/12/3372/1551.png", 200, "image/png", 0L))
        assertTrue(MapLibreStyleRegistry.isPoisonedTileResponse("/planet/12/3372/1551.pbf", 200, "text/html", 500L))
        assertFalse(MapLibreStyleRegistry.isPoisonedTileResponse("/12/3372/1551.png", 200, "image/png", 12345L))
        assertFalse(MapLibreStyleRegistry.isPoisonedTileResponse("/12/3372/1551.png", 200, "image/png", -1L))
        assertFalse(MapLibreStyleRegistry.isPoisonedTileResponse("/12/3372/1551.png", 204, null, 0L))
        assertFalse(MapLibreStyleRegistry.isPoisonedTileResponse("/styles/liberty", 200, "text/html", 1200L))
    }

    @Test
    fun tilePayloadValidator_acceptsValidHeadersAndRejectsCorruptOrHtml() {
        val validPng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13)
        val validJpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val validWebp = "RIFF\u0000\u0000\u0000\u0000WEBP".toByteArray(Charsets.US_ASCII)
        val htmlPortal = "<!DOCTYPE html><html><body>Login</body></html>".toByteArray(Charsets.US_ASCII)
        val junk = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        assertTrue(com.gogogo.appgo.data.OfflineMapIntegrityVerifier.isValidTilePayload(validPng, isVector = false))
        assertTrue(com.gogogo.appgo.data.OfflineMapIntegrityVerifier.isValidTilePayload(validJpg, isVector = false))
        assertTrue(com.gogogo.appgo.data.OfflineMapIntegrityVerifier.isValidTilePayload(validWebp, isVector = false))
        assertTrue(com.gogogo.appgo.data.OfflineMapIntegrityVerifier.isValidTilePayload(junk, isVector = true))
        assertFalse(com.gogogo.appgo.data.OfflineMapIntegrityVerifier.isValidTilePayload(htmlPortal, isVector = false))
        assertFalse(com.gogogo.appgo.data.OfflineMapIntegrityVerifier.isValidTilePayload(htmlPortal, isVector = true))
        assertFalse(com.gogogo.appgo.data.OfflineMapIntegrityVerifier.isValidTilePayload(junk, isVector = false))
        assertFalse(com.gogogo.appgo.data.OfflineMapIntegrityVerifier.isValidTilePayload(byteArrayOf(), isVector = false))
    }
}
