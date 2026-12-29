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
}
