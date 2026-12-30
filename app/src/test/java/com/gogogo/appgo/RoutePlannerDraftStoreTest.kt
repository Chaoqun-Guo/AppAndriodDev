package com.gogogo.appgo

import com.gogogo.appgo.data.BRouterProfile
import com.gogogo.appgo.data.RoutePlannerDraft
import com.gogogo.appgo.data.RoutePlannerDraftStore
import com.gogogo.appgo.domain.navigation.NavTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutePlannerDraftStoreTest {

    @Test
    fun draft_roundTripsStopsNullViasLoopAndProfile() {
        val original = RoutePlannerDraft(
            plannerMode = true,
            profile = BRouterProfile.FASTBIKE,
            start = NavTarget("起点", 39.95, 116.30),
            vias = listOf(NavTarget("途经1", 39.96, 116.31), null),
            end = NavTarget("终点", 39.98, 116.33),
            loopEnabled = true,
        )
        val decoded = RoutePlannerDraftStore.decodeJson(RoutePlannerDraftStore.encodeJson(original))
        assertTrue(decoded.plannerMode)
        assertEquals(BRouterProfile.FASTBIKE, decoded.profile)
        assertTrue(decoded.loopEnabled)
        assertEquals("起点", decoded.start?.name)
        assertEquals(2, decoded.vias.size)
        assertEquals("途经1", decoded.vias[0]?.name)
        assertNull(decoded.vias[1])
        assertEquals("终点", decoded.end?.name)
    }
}
