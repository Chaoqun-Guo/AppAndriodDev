package com.gogogo.appgo

import com.gogogo.appgo.data.OfflineBounds
import com.gogogo.appgo.data.TerrariumElevationTileCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TerrariumTileBoundsTest {

    @Test
    fun tilesForBounds_coversSmallAreaAndRespectsMaxCap() {
        val small = OfflineBounds(north = 40.02, south = 39.96, east = 116.22, west = 116.16)
        val tiles = TerrariumElevationTileCache.tilesForBounds(small, zoom = 12, maxTiles = 25)
        assertTrue("Expected at least 1 tile for small area", tiles.isNotEmpty())
        assertTrue("Expected compact tile count (<= 6), got ${tiles.size}", tiles.size <= 6)
        assertTrue(tiles.all { it.zoom == 12 })

        val huge = OfflineBounds(north = 42.0, south = 38.0, east = 118.0, west = 114.0)
        val capped = TerrariumElevationTileCache.tilesForBounds(huge, zoom = 12, maxTiles = 25)
        assertEquals(25, capped.size)
    }
}
