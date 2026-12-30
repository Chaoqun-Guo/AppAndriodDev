package com.gogogo.appgo

import com.gogogo.appgo.data.MapOverlayPrefsStore
import com.gogogo.appgo.domain.navigation.GpxNameToken
import com.gogogo.appgo.domain.navigation.GpxNameTokenType
import com.gogogo.appgo.ui.common.TrackMapBasemap
import org.junit.Assert.assertEquals
import org.junit.Test

class MapOverlayPrefsStoreTest {

    @Test
    fun parseBasemap_fallsBackSafelyForNullUnknownOrOfflineCanvas() {
        assertEquals(TrackMapBasemap.OPENTOPO_HIKING, MapOverlayPrefsStore.parseBasemap(null))
        assertEquals(TrackMapBasemap.OPENTOPO_HIKING, MapOverlayPrefsStore.parseBasemap("NO_SUCH_MAP"))
        assertEquals(TrackMapBasemap.OPENTOPO_HIKING, MapOverlayPrefsStore.parseBasemap(TrackMapBasemap.OFFLINE_CANVAS.name))
        assertEquals(TrackMapBasemap.OPENTOPO_HILLSHADE, MapOverlayPrefsStore.parseBasemap(TrackMapBasemap.OPENTOPO_HILLSHADE.name))
        assertEquals(TrackMapBasemap.OPENFREEMAP_VECTOR, MapOverlayPrefsStore.parseBasemap(TrackMapBasemap.OPENFREEMAP_VECTOR.name))
    }

    @Test
    fun encodeDecodeTokens_roundTripsStandardAndCustomTokens() {
        val original = listOf(
            GpxNameToken(GpxNameTokenType.DATE),
            GpxNameToken(GpxNameTokenType.CUSTOM, "香山环线"),
            GpxNameToken(GpxNameTokenType.ALTITUDE),
        )
        val encoded = MapOverlayPrefsStore.encodeTokens(original)
        val decoded = MapOverlayPrefsStore.decodeTokens(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun decodeTokens_returnsDefaultsForBlankEmptyOrCorruptJson() {
        val expected = MapOverlayPrefsStore.defaultTokens()
        assertEquals(expected, MapOverlayPrefsStore.decodeTokens(null))
        assertEquals(expected, MapOverlayPrefsStore.decodeTokens("[]"))
        assertEquals(expected, MapOverlayPrefsStore.decodeTokens("{corrupt"))
    }
}
